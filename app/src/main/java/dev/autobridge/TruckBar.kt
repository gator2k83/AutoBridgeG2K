package dev.autobridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the bar shows, worked out from [Truck] (pure, so it's unit-tested). "—" where the truck shares nothing. */
object BarText {
    enum class Tone { NORMAL, GOOD, BAD }
    enum class Port { HIDDEN, CLOSED, PLUGGED, OPEN }
    data class Bar(
        val gear: String, val gearWord: String,
        val range: String, val rangeUnit: String, val energy: String,
        val mid: String, val midUnit: String, val midLabel: String,          // speed
        val timeLeft: String, val timeLabel: String,                         // while charging: "1 h 45 min", "to 80%"
        val charging: Boolean,
        val meterLeft: String, val meterCenter: String, val meterRight: String,
        val meterFrom: Float, val meterTo: Float, val meterMark: Float,      // 0..1 across the meter
        val meterTone: Tone, val power: String, val powerTone: Tone, val caption: String,
        val brakeOn: Boolean, val port: Port,
        val percent: String,
        val showSpeed: Boolean = true,  // only out of Park (also when the gear is unknown)
        val showPort: Boolean = true,   // only while the port is open, plugged in or charging
        val meterIcons: Boolean = false,  // driving: GM's regen and power icons at the meter's ends, no words
        val regenNow: Boolean = false,    // regen is filling the battery (the battery icon's bolt turns green)
    )

    private const val NONE = "—"
    /**
     * The driving meter, like GM's on the driver display: 0 a quarter of the way in, so regen (which never gets
     * very big) has the short side and power the long one. Straight-line scales, so 200 kW reads as 200 kW.
     */
    const val METER_ZERO = 0.25f
    private const val REGEN_KW = 150f
    private const val POWER_KW = 400f

    /** Where [kw] sits across the driving meter (0..1); negative kW is regen. */
    fun meterAt(kw: Float): Float = if (kw < 0f) METER_ZERO * (1 - (-kw / REGEN_KW).coerceAtMost(1f))
        else METER_ZERO + (1 - METER_ZERO) * (kw / POWER_KW).coerceAtMost(1f)

    fun of(t: Truck, localeMiles: Boolean): Bar {
        val miles = t.miles ?: localeMiles
        val gear = t.gear?.let(Truck::gearName) ?: NONE
        val kw = t.rateMw?.let { it / 1_000_000f }
        val pct = t.batteryPercent
        val common = Bar(
            gear = gear,
            gearWord = when (gear) { "P" -> "Park"; "R" -> "Reverse"; "N" -> "Neutral"; "D" -> "Drive"; NONE -> ""; else -> "Gear $gear" },
            range = t.rangeM?.let { "${(if (miles) it / 1609.344f else it / 1000).toInt()}" } ?: NONE,  // rounded down, like GM's own display
            rangeUnit = if (miles) "mi" else "km",
            energy = t.batteryWh?.let { "${(it / 1000).roundToInt()}" + (t.capacityWh?.let { c -> " / ${(c / 1000).roundToInt()}" } ?: "") + " kWh" } ?: "",
            mid = t.speedMs?.let { "${(it * if (miles) 2.23694f else 3.6f).roundToInt()}" } ?: NONE,
            midUnit = if (miles) "mph" else "km/h", midLabel = "Speed", timeLeft = "", timeLabel = "", charging = t.charging,
            meterLeft = "", meterCenter = "", meterRight = "", meterFrom = 0f, meterTo = 0f, meterMark = -1f,
            meterTone = Tone.GOOD, power = NONE, powerTone = Tone.NORMAL, caption = "",
            brakeOn = t.parkingBrake == true,
            port = when {
                t.portConnected == true -> Port.PLUGGED; t.portOpen == true -> Port.OPEN
                t.portOpen == false || t.portConnected == false -> Port.CLOSED; else -> Port.HIDDEN
            },
            percent = pct?.toString() ?: NONE,
            showSpeed = gear != "P",
            showPort = t.charging || t.portOpen == true || t.portConnected == true,
        )
        return if (t.charging) common.copy(
            timeLeft = t.chargeSec?.let(::duration) ?: "",
            timeLabel = "left",  // the limit is already on the meter's right ("Limit 80%")
            meterLeft = "", meterRight = t.chargeLimit?.let { "Limit ${it.roundToInt()}%" } ?: "",
            meterFrom = 0f, meterTo = (pct ?: 0) / 100f, meterMark = t.chargeLimit?.let { it / 100f } ?: -1f,
            power = kw?.let { number(abs(it)) } ?: NONE, powerTone = Tone.GOOD,
            caption = t.currentA?.let { "${it.roundToInt()} A max" } ?: "",
        ) else {
            // Truck reports power positive when the battery is drained, negative when regen fills it.
            val at = meterAt(kw ?: 0f)
            common.copy(
                meterIcons = true, regenNow = (kw ?: 0f) < 0f,
                meterFrom = minOf(METER_ZERO, at), meterTo = maxOf(METER_ZERO, at), meterMark = at,
                meterTone = if ((kw ?: 0f) < 0f) Tone.GOOD else Tone.BAD,
                power = kw?.let { if (it < 0f) "−" + number(-it) else number(it) } ?: NONE,
                powerTone = when { kw == null || kw == 0f -> Tone.NORMAL; kw < 0f -> Tone.GOOD; else -> Tone.BAD },
                caption = when (t.regen) { 1 -> "Regen off"; 2 -> "Partial regen"; 3 -> "One-pedal"; else -> "" },
            )
        }
    }

    /** 900 -> "15 min", 6300 -> "1 h 45 min", 3600 -> "1 h" (minutes rounded up, so it never says 0 while charging). */
    fun duration(sec: Int): String {
        val min = (sec.coerceAtLeast(0) + 59) / 60
        return when { min < 60 -> "$min min"; min % 60 == 0 -> "${min / 60} h"; else -> "${min / 60} h ${min % 60} min" }
    }

    /** 8 -> "8", 7.36 -> "7.4", 62.4 -> "62" (whole kW once it's 10 or more). */
    fun number(kw: Float): String = if (kw >= 10) "${kw.roundToInt()}" else String.format(java.util.Locale.US, "%.1f", kw).removeSuffix(".0")
}

/**
 * The truck bar under Android Auto, laid out like a dashboard strip on black: a gear icon (with the
 * parking brake as red brackets), the range gauge, a regen-to-power meter, the trip gauge or the charge door (also the
 * hidden door to settings) and the battery ring with the truck.
 */
class TruckBar(context: Context) : FrameLayout(context) {
    // Everything inside scales from this. The shorter side, so a portrait screen doesn't get a giant bar (the Sierra's
    // screen is wider than tall, so it's unchanged). Wide, short screens never show the bar (Settings.barEnabled).
    private val barH = resources.displayMetrics.let { (minOf(it.heightPixels, it.widthPixels) * 0.14f).roundToInt() - 15 }
    /** The charge door icon is also the hidden door to AutoBridge settings. */
    var onSettings: (() -> Unit)? = null
    /** Holding P while parked (Sierra): the weather card. */
    var onWeather: (() -> Unit)? = null
    private val big = barH * 0.25f
    private val unit = barH * 0.1f
    private val small = barH * 0.085f
    private val pad = (barH * 0.08f).roundToInt()

    private val gearIcon = GearIcon(context)
    private val meterLeft = text(small * 1.1f, WHITE)
    private val meterCenter = text(small * 1.1f, WHITE)
    private val meterRight = text(small * 1.1f, WHITE)
    private val meter = Meter(context)
    private val meterWords = spread(meterLeft, meterCenter, meterRight)
    private val regenIcon = RegenIcon(context)
    private val powerIcon = PowerIcon(context)
    private val power = text(big * 0.85f, WHITE, true)
    private val caption = text(small * 1.1f, WHITE)
    private val portIcon = PortIcon(context)
    private val batteryIcon = BatteryIcon(context)
    private val rangeIcon = RangeIcon(context)
    private val tripIcon = TripIcon(context)
    private val portBox = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }

    init {
        setBackgroundColor(BLACK)
        val icon = (barH * 0.7f).roundToInt()
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad * 2, pad / 2, pad * 2, pad / 2)
            // No outline: the truck's own black screen edge frames it.
            addView(gearIcon.apply { setOnTouchListener { _, e -> onWeather != null && hold(e) { onWeather?.invoke() } } }, LinearLayout.LayoutParams(icon, icon))
            gap()
            // Range in a ring, the battery's kWh under it; a tap brings the driver map back after GM's page switches.
            addView(rangeIcon.apply { setOnClickListener { BridgeService.instance?.showDriverMap() } }, LinearLayout.LayoutParams(icon, icon))
            // The port only while it's open: when hidden, the meter takes its room. Speed is inside the gear icon.
            gap()
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(meterWords)
                // GM's layout while driving: regen icon, the meter, power icon, on one line.
                val iconH = (barH * 0.2f).roundToInt()
                addView(LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(regenIcon, LinearLayout.LayoutParams((iconH * 1.7f).roundToInt(), iconH).apply { marginEnd = pad })
                    addView(meter, LinearLayout.LayoutParams(0, iconH, 1f))
                    addView(powerIcon, LinearLayout.LayoutParams((iconH * 1.3f).roundToInt(), iconH).apply { marginStart = pad })
                }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, pad / 2, 0, pad / 2) })
                addView(LinearLayout(context).apply {  // power (and time left) gets the room, the caption only what it needs
                    gravity = Gravity.BOTTOM
                    addView(power, LinearLayout.LayoutParams(0, -2, 1f))
                    addView(caption, LinearLayout.LayoutParams(-2, -2))
                })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(portBox.apply {
                gap()
                addView(portIcon.apply { setOnClickListener { onSettings?.invoke() } }, LinearLayout.LayoutParams(icon, icon))  // no ripple or hint: only the owner knows
                // The trip gauge has the charge door's place, except while the door is open or the truck charges.
                addView(tripIcon.apply { setOnClickListener { onSettings?.invoke() } }, LinearLayout.LayoutParams(icon, icon))
            })
            gap()
            addView(batteryIcon, LinearLayout.LayoutParams(icon, icon))
        }
        addView(row, LayoutParams(-1, -1).apply { setMargins(pad * 4 / 5, pad, pad * 4 / 5, pad + pad / 2) })  // lines up with Android Auto's card edges
        layoutParams = LinearLayout.LayoutParams(-1, barH)
    }

    private var shown: Pair<Truck, Trip.State>? = null

    fun show(t: Truck) {
        if (shown == t to Trip.now) return  // nothing changed: no new text, no relayout
        shown = t to Trip.now
        val b = BarText.of(t, Truck.localeMiles())
        gearIcon.set(b.gear, b.gearWord, b.brakeOn, b.mid.takeIf { b.showSpeed && it != "—" })
        rangeIcon.set(b.range, b.rangeUnit, b.energy.replace(" / ", "/"), b.percent.toIntOrNull())
        val miles = t.miles ?: Truck.localeMiles(); val trip = Trip.now; val meters = trip.meters(t.odometerKm)
        tripIcon.set(Trip.perKwh(trip.wh, meters, miles), CardText.trip(meters, miles).removePrefix("Trip "), trip.wh, miles)
        meterLeft.text = b.meterLeft; meterCenter.text = b.meterCenter; meterRight.text = b.meterRight
        meter.from = b.meterFrom; meter.to = b.meterTo; meter.mark = b.meterMark; meter.gm = b.meterIcons
        meter.fill = if (b.meterTone == BarText.Tone.BAD) RED else GREEN; meter.invalidate()
        meterWords.visibility = if (b.meterIcons) View.GONE else View.VISIBLE
        regenIcon.visibility = if (b.meterIcons) View.VISIBLE else View.GONE; powerIcon.visibility = regenIcon.visibility
        regenIcon.set(b.regenNow)
        power.text = withUnit(b.power, "kW", whiteUnit = false).apply {  // "11 kW" takes the power colour
            if (b.timeLeft.isNotEmpty()) {
                append("   "); val s = length; append(b.timeLeft)
                setSpan(AbsoluteSizeSpan((big * 0.62f).roundToInt()), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(WHITE), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)  // only the kW is coloured
                val l = length; append(" ${b.timeLabel}")
                setSpan(AbsoluteSizeSpan(unit.roundToInt()), l, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(WHITE), l, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        power.setTextColor(tone(b.powerTone)); caption.text = b.caption
        portIcon.set(if (b.charging && b.port == BarText.Port.PLUGGED) PortIcon.CHARGING else b.port.ordinal)
        batteryIcon.set(b.percent.toIntOrNull())
        portIcon.visibility = if (b.showPort) View.VISIBLE else View.GONE
        tripIcon.visibility = if (b.showPort) View.GONE else View.VISIBLE
    }

    // ---- building blocks ----

    private fun withUnit(v: String, u: String, whiteUnit: Boolean = true) = SpannableStringBuilder(v).apply {
        if (v != "—" && u.isNotEmpty()) {
            val s = length; append(" $u")
            setSpan(AbsoluteSizeSpan(unit.roundToInt()), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (whiteUnit) setSpan(ForegroundColorSpan(WHITE), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun tone(t: BarText.Tone) = when (t) { BarText.Tone.GOOD -> GREEN; BarText.Tone.BAD -> RED; else -> WHITE }

    private fun text(px: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, px); setTextColor(color); maxLines = 1; includeFontPadding = false
        typeface = Fonts.of(context, if (bold) Fonts.MEDIUM else Fonts.REGULAR)  // GM's font, like the rest of AutoBridge
    }


    private fun spread(l: View, c: View, r: View) = LinearLayout(context).apply {
        gravity = Gravity.BOTTOM
        addView(l, LinearLayout.LayoutParams(0, -2, 1f))
        addView(c, if (c is TextView) LinearLayout.LayoutParams(-2, -2) else LinearLayout.LayoutParams(0, 0))  // a bare View would take the whole row
        addView(r, LinearLayout.LayoutParams(0, -2, 1f))
        (r as? TextView)?.gravity = Gravity.END
    }

    private fun LinearLayout.gap() = addView(View(context), LinearLayout.LayoutParams(pad * 3, 1))

    /**
     * Charging: a track with a fill between [from] and [to] (0..1) and a white marker at [mark].
     * Driving ([gm]): a row of bars lit from zero to the power now ([from]..[to]).
     */
    private class Meter(c: Context) : View(c) {
        var from = 0f; var to = 0f; var mark = -1f; var fill = GREEN; var gm = false
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            if (gm) return drawGm(c)
            // The row is sized for GM's icons; the charging track keeps its old thickness, centred in it.
            val h = height * 0.6f; val w = width.toFloat(); val r = h / 2
            c.save(); c.translate(0f, (height - h) / 2)
            p.color = 0xFF3C4043.toInt(); c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
            if (to > from) { p.color = fill; c.drawRoundRect(RectF(from * w, 0f, to * w, h), r, r, p) }
            if (mark >= 0f) { p.color = WHITE; c.drawRoundRect(RectF(mark * w - h * 0.1f, -h * 0.25f, mark * w + h * 0.1f, h * 1.25f), 2f, 2f, p) }
            c.restore()
        }

        /** Driving: a row of short bars lit from zero (a quarter in) to the power now: red to the right for power, green to the left for regen. */
        private fun drawGm(c: Canvas) {
            val h = height.toFloat(); val step = width.toFloat() / BARS; val bar = step * 0.55f
            p.style = Paint.Style.FILL
            val zero = (BarText.METER_ZERO * BARS).roundToInt()
            for (i in 0 until BARS) {
                val mid = (i + 0.5f) / BARS
                // The crossover from regen to power: always white and taller, so zero is easy to find.
                if (i == zero) { p.color = WHITE; c.drawRect(i * step + (step - bar * 1.3f) / 2, h * 0.12f, i * step + (step + bar * 1.3f) / 2, h * 0.92f, p); continue }
                p.color = if (to > from && mid in from..to) fill else 0xFF2A2D31.toInt()
                c.drawRect(i * step + (step - bar) / 2, h * 0.3f, i * step + (step + bar) / 2, h * 0.8f, p)
            }
        }

        companion object { const val BARS = 40 }  // 10 on the regen side, 30 on the power side
    }

    /**
     * GM's regen icon: a battery turned round (its nub on the left) with a bolt bigger than it, sticking out above and
     * below, and a plus beside it; the bolt turns green while regen fills the battery.
     */
    private class RegenIcon(c: Context) : View(c) {
        private var on = false
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun set(regen: Boolean) { if (regen != on) { on = regen; invalidate() } }
        override fun onDraw(c: Canvas) {
            val h = height.toFloat(); val w = width.toFloat(); val line = h / 11
            val nub = line * 1.4f
            val body = RectF(nub + line / 2, h * 0.24f, w * 0.68f, h * 0.76f)
            p.style = Paint.Style.STROKE; p.strokeWidth = line; p.color = WHITE; p.strokeCap = Paint.Cap.ROUND
            c.drawRoundRect(body, line, line, p)
            p.style = Paint.Style.FILL
            c.drawRect(0f, h * 0.4f, nub, h * 0.6f, p)  // terminal nub, on the left like GM's
            // The bolt runs past the battery's top and bottom; a black edge keeps it apart from the outline.
            val b = bolt(body.centerX(), h / 2, h * 1.02f)
            p.style = Paint.Style.STROKE; p.color = BLACK; p.strokeWidth = line * 1.6f; c.drawPath(b, p)
            p.style = Paint.Style.FILL; p.color = if (on) GREEN else WHITE
            c.drawPath(b, p)
            p.style = Paint.Style.STROKE; p.color = WHITE; p.strokeWidth = line
            val px = w * 0.88f; val arm = h * 0.13f
            c.drawLine(px - arm, h / 2, px + arm, h / 2, p); c.drawLine(px, h / 2 - arm, px, h / 2 + arm, p)
        }
    }

    /** GM's power icon: a red bolt with a minus beside it. */
    private class PowerIcon(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val h = height.toFloat(); val w = width.toFloat(); val line = h / 11
            p.style = Paint.Style.FILL; p.color = RED
            c.drawPath(bolt(w * 0.38f, h / 2, h * 0.9f), p)
            p.style = Paint.Style.STROKE; p.strokeWidth = line; p.strokeCap = Paint.Cap.ROUND
            c.drawLine(w * 0.72f, h / 2, w * 0.95f, h / 2, p)
        }
    }

    /** Icons drawn on a 320-unit square, like the SVG designs they come from. */
    private abstract class Icon(c: Context) : View(c) {
        protected val p = Paint(Paint.ANTI_ALIAS_FLAG)
        abstract fun draw320(c: Canvas)
        override fun onDraw(c: Canvas) { c.save(); c.scale(width / 320f, height / 320f); draw320(c); c.restore() }
        protected fun fill(color: Int) = p.apply { style = Paint.Style.FILL; this.color = color; shader = null }
        protected fun line(color: Int, w: Float) = p.apply { style = Paint.Style.STROKE; this.color = color; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; shader = null }
        protected fun word(c: Canvas, text: String, y: Float, size: Float, color: Int, bold: Boolean = false) {
            fill(color).apply { textSize = size; textAlign = Paint.Align.CENTER; typeface = Fonts.of(context, if (bold) Fonts.BOLD else Fonts.REGULAR) }
            c.drawText(text, 160f, y, p)
        }
        /** The black GM tile: gray outline, top-right corner cut. */
        protected fun tile(c: Canvas) {
            c.drawPath(TILE, fill(BLACK)); c.drawPath(TILE, line(OUTLINE, 3f))
        }
        /**
         * The gauge style shared by range and trip: a 270-degree ring filled to [f] (0..1) in [color], an inner circle
         * with ticks, and a white needle across both at [f].
         */
        protected fun gauge(c: Canvas, f: Float?, color: Int) {
            val ring = RectF(30f, 30f, 290f, 290f)
            c.drawArc(ring, 135f, 270f, false, line(0x1FF4F7FA, 11f))
            val v = f?.coerceIn(0f, 1f)
            if (v != null && v > 0f) c.drawArc(ring, 135f, 270f * v, false, line(color, 11f))
            c.drawCircle(160f, 160f, 100f, line(0x2EF4F7FA, 2f))
            for (i in 0..8) {
                val a = Math.toRadians(135.0 + 270.0 * i / 8); val l = if (i % 2 == 0) 16f else 9f
                c.drawLine(160f + 100f * kotlin.math.cos(a).toFloat(), 160f + 100f * kotlin.math.sin(a).toFloat(),
                    160f + (100f - l) * kotlin.math.cos(a).toFloat(), 160f + (100f - l) * kotlin.math.sin(a).toFloat(), line(MUTED, if (i % 2 == 0) 4f else 2.5f))
            }
            val a = Math.toRadians(135.0 + 270.0 * (v ?: 0f))
            c.drawLine(160f + 90f * kotlin.math.cos(a).toFloat(), 160f + 90f * kotlin.math.sin(a).toFloat(),
                160f + 142f * kotlin.math.cos(a).toFloat(), 160f + 142f * kotlin.math.sin(a).toFloat(), line(WHITE, 9f))
        }
        private val box = RectF()  // reused: the charge door redraws ~16 times a second for hours
        protected fun rr(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, paint: Paint) { box.set(l, t, r, b); c.drawRoundRect(box, rad, rad, paint) }
    }

    /** Big gear letter with a P R N D L ring; red brackets close around it while the parking brake is on. */
    /**
     * The gear ring (P R N D L, the gear lit), no border and no word under it. Parked it shows the gear letter;
     * out of Park, the speed in its middle instead (the ring still says which gear).
     */
    private class GearIcon(c: Context) : Icon(c) {
        private var gear = "—"; private var gearWord = ""; private var brake = false; private var speed: String? = null
        fun set(g: String, w: String, b: Boolean, v: String?) {
            if (g == gear && w == gearWord && b == brake && v == speed) return
            gear = g; gearWord = w; brake = b; speed = v
            contentDescription = "$w${v?.let { ", $it" } ?: ""}${if (b) ", parking brake on" else ""}"; invalidate()
        }
        private var held = 0f
        private var holding: android.animation.ValueAnimator? = null

        /** Press and hold in Park: a white ring fills around the gear, then [done]. Anything but P ignores the touch. */
        fun hold(e: android.view.MotionEvent, done: () -> Unit): Boolean = when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> (gear == "P").also { park ->
                if (park) holding = android.animation.ValueAnimator.ofFloat(0f, 1f).setDuration(800).apply {
                    addUpdateListener { a ->
                        held = a.animatedValue as Float; invalidate()
                        if (held >= 1f && holding === a) { holding = null; held = 0f; invalidate(); if (gear == "P") done() }  // shifted during the hold: nothing
                    }
                    start()
                }
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { holding?.cancel(); holding = null; held = 0f; invalidate(); true }
            else -> true
        }

        override fun draw320(c: Canvas) {
            if (held > 0f) c.drawArc(RectF(12f, 12f, 308f, 308f), -90f, 360f * held, false, line(WHITE, 7f))
            val color = when (gear) { "—" -> MUTED; "R" -> AMBER; else -> BLUE }
            val ring = RectF(30f, 30f, 290f, 290f)
            listOf("P", "R", "N", "D", "L").forEachIndexed { i, g ->
                c.drawArc(ring, 135f + i * 54f + 4f, 46f, false, line(if (g == gear) color else 0x1FF4F7FA, 9f))
            }
            if (brake) {
                val o = RectF(78f, 83f, 242f, 247f)
                c.drawArc(o, 140f, 80f, false, line(BRAKE, 9f)); c.drawArc(o, -40f, 80f, false, line(BRAKE, 9f))
            }
            val v = speed
            if (v == null) word(c, gear, 214f, 140f, color, bold = true)
            else {
                word(c, v, 204f, if (v.length > 2) 104f else 128f, WHITE, bold = true)  // three digits still fit the ring
                word(c, gear, 282f, 52f, color, bold = true)  // the gear stays readable under the speed, in the ring's gap
            }
        }
    }

    /** The Sierra EV charge door, drawn from the real one: shut, open with the socket, plugged in, or charging. */
    private class PortIcon(c: Context) : Icon(c) {
        private var glow: android.graphics.Shader? = null
        private var glowColor = 0
        private var state = -1
        private val tick = Runnable { invalidate() }
        fun set(s: Int) {
            if (s == state) return
            state = s; contentDescription = "Charge port ${WORDS[s].lowercase()}. Opens AutoBridge settings"; invalidate()
        }
        override fun draw320(c: Canvas) {
            tile(c)
            val shut = state == BarText.Port.CLOSED.ordinal || state == BarText.Port.HIDDEN.ordinal
            val plugged = state == BarText.Port.PLUGGED.ordinal || state == CHARGING
            val color = COLORS[state]
            if (!shut) {
                var a = 0.22f
                if (state == CHARGING) {  // the glow breathes while charging
                    a = 0.11f + 0.11f * kotlin.math.sin(android.os.SystemClock.uptimeMillis() / 1800f * 2 * Math.PI.toFloat())
                    removeCallbacks(tick); postDelayed(tick, 125)  // 8 a second is smooth enough for an 1.8 s breath; one pending redraw: any other redraw would start another chain
                }
                // Built once per colour, faded with the paint's alpha (it scales the whole gradient): this redraws
                // 8 times a second for hours while charging, so no new gradient per frame.
                if (glow == null || glowColor != color) {
                    glow = android.graphics.RadialGradient(176f, 132f, 112f, color or 0xFF000000.toInt(), color and 0xFFFFFF, android.graphics.Shader.TileMode.CLAMP)
                    glowColor = color
                }
                fill(BLACK); p.shader = glow; p.alpha = (a * 255).toInt()
                c.drawCircle(176f, 132f, 112f, p); p.shader = null; p.alpha = 255
            }
            rr(c, 66f, 40f, 286f, 224f, 40f, fill(0xFF0A0A0A.toInt())); rr(c, 66f, 40f, 286f, 224f, 40f, line(OUTLINE, 4f))
            if (shut) {
                rr(c, 72f, 46f, 280f, 218f, 35f, fill(0xFF1C1D1F.toInt())); rr(c, 72f, 46f, 280f, 218f, 35f, line((color and 0xFFFFFF) or 0x73000000, 2f))
                c.drawLine(266f, 118f, 266f, 146f, line(DIM, 5f))
                c.save(); c.translate(176f, 132f); c.scale(1.4f, 1.4f); fill(DIM)
                rr(c, -11f, -6f, 11f, 8f, 4f, p); c.drawRect(-7f, -14f, -4f, -6f, p); c.drawRect(4f, -14f, 7f, -6f, p); c.drawRect(-1.5f, 8f, 1.5f, 17f, p)
                c.restore()
            } else {
                val door = DOOR
                c.drawPath(door, fill(0xFF1C1D1F.toInt())); c.drawPath(door, line(OUTLINE, 3f))
                rr(c, 80f, 54f, 272f, 210f, 26f, fill(0xFF161718.toInt()))
                rr(c, 236f, 106f, 258f, 150f, 6f, fill(0xFF0D0D0D.toInt())); rr(c, 236f, 106f, 258f, 150f, 6f, line(EDGE, 2f))
                c.drawLine(247f, 126f, 253f, 144f, line(DIM, 5f))
                rr(c, 132f, 56f, 220f, 208f, 44f, fill(0xFF0A0A0A.toInt()))
                rr(c, 141f, 64f, 211f, 200f, 35f, line(color, 5f))
                if (!plugged) {
                    c.drawPath(SOCKET_TOP, fill(0xFF26272A.toInt()))
                    c.drawCircle(176f, 112f, 22f, fill(0xFF101010.toInt())); c.drawCircle(176f, 112f, 22f, line(DIM, 2.5f))
                    fill(EDGE); c.drawCircle(168f, 105f, 4.5f, p); c.drawCircle(184f, 105f, 4.5f, p); c.drawCircle(176f, 122f, 4.5f, p); c.drawCircle(167f, 118f, 2.2f, p); c.drawCircle(185f, 118f, 2.2f, p)
                    rr(c, 152f, 144f, 200f, 186f, 10f, fill(0xFF1C1D1F.toInt())); rr(c, 152f, 144f, 200f, 186f, 10f, line(EDGE, 2f))
                    rr(c, 163f, 160f, 189f, 169f, 3f, fill(0xFF0A0A0A.toInt()))
                } else {
                    val cable = CABLE
                    c.drawPath(cable, line(0xFF2A2B2E.toInt(), 16f)); c.drawPath(cable, line((color and 0xFFFFFF) or 0x99000000.toInt(), 3f))
                    rr(c, 148f, 76f, 204f, 200f, 28f, fill(0xFF26272A.toInt())); rr(c, 148f, 76f, 204f, 200f, 28f, line(color, 3f))
                    rr(c, 162f, 88f, 190f, 96f, 4f, fill((color and 0xFFFFFF) or 0x59000000))
                    if (state == CHARGING) c.drawPath(BOLT, fill(color))
                }
            }
            word(c, WORDS[state], 296f, 44f, WHITE)
        }
        companion object {
            const val CHARGING = 4  // after BarText.Port's HIDDEN, CLOSED, PLUGGED, OPEN
            private val WORDS = listOf("Port", "Closed", "Plugged", "Open", "Charging")
            private val COLORS = listOf(MUTED, MUTED, BLUE, AMBER, MINT)
        }
    }

    /** The white Sierra in a 270° ring that fills with the charge; amber at 30% or less, red at 15% or less. */
    /** Range in a ring filled to the battery's charge (no % here: the battery ring has it), the battery's kWh under it. */
    private class RangeIcon(c: Context) : Icon(c) {
        private var range = ""; private var unit = ""; private var kwh = ""; private var pct: Int? = null
        fun set(r: String, u: String, e: String, p: Int?) {
            if (r == range && u == unit && e == kwh && p == pct) return
            range = r; unit = u; kwh = e; pct = p; contentDescription = "Range $r $u, battery $e. Shows the driver map"; invalidate()
        }
        override fun draw320(c: Canvas) {
            val v = pct
            gauge(c, v?.div(100f), if (v != null && v <= 15) LOW else if (v != null && v <= 30) AMBER else MINT)
            word(c, range, 180f, if (range.length > 3) 82f else 96f, WHITE, bold = true)
            word(c, unit, 228f, 44f, MUTED)
            word(c, kwh, 306f, 44f, WHITE)
        }
    }

    /** This trip (Trip): mi/kWh in a ring (0 to 4), kWh used under it, the trip's distance below. In the charge door's place. */
    private class TripIcon(c: Context) : Icon(c) {
        private var per: Float? = null; private var dist = ""; private var wh = 0f; private var miles = true
        fun set(p: Float?, d: String, w: Float, m: Boolean) {
            if (p == per && d == dist && (w / 100).toInt() == (wh / 100).toInt() && m == miles) return
            per = p; dist = d; wh = w; miles = m; contentDescription = "Trip $d, ${"%.1f".format(p ?: 0f)} ${if (m) "miles" else "kilometres"} per kilowatt hour. Opens AutoBridge settings"; invalidate()
        }
        override fun draw320(c: Canvas) {
            gauge(c, per?.div(SCALE), MINT)
            word(c, String.format(java.util.Locale.US, "%.1f", per ?: 0f), 170f, 92f, WHITE, bold = true)
            // Readable at a glance (44/320 at least); the kWh used line made room for that.
            word(c, if (miles) "mi/kWh" else "km/kWh", 222f, 44f, MUTED)
            word(c, dist, 306f, 44f, WHITE, bold = true)
        }
        companion object { const val SCALE = 4f }  // the ring's top: 4 mi/kWh (the Sierra does about 2)
    }

    private class BatteryIcon(c: Context) : Icon(c) {
        private var pct: Int? = -1
        private val truck = if (Settings.sierra(c)) android.graphics.BitmapFactory.decodeResource(c.resources, R.drawable.sierra_truck) else null  // no other car's picture yet
        fun set(v: Int?) {
            if (v == pct) return
            pct = v; contentDescription = v?.let { "Battery $it percent" } ?: "Battery unknown"; invalidate()
        }
        override fun draw320(c: Canvas) {
            val ring = RectF(30f, 30f, 290f, 290f)
            c.drawArc(ring, 135f, 270f, false, line(0x1FF4F7FA, 11f))
            val v = pct
            if (v != null && v > 0) c.drawArc(ring, 135f, 270f * v.coerceAtMost(100) / 100f, false, line(if (v <= 15) LOW else if (v <= 30) AMBER else MINT, 11f))
            truck?.let { c.drawBitmap(it, null, RectF(38f, 74f, 282f, 211f), p.apply { shader = null; isFilterBitmap = true }) }
            word(c, v?.let { "$it%" } ?: "—", 298f, 64f, WHITE, bold = true)
        }
    }

    companion object {
        // The icons' fixed shapes, on their 320-unit square: built once, not on every frame.
        private val TILE = android.graphics.Path().apply { moveTo(3f, 3f); lineTo(281f, 3f); lineTo(317f, 39f); lineTo(317f, 317f); lineTo(3f, 317f); close() }
        private val DOOR = android.graphics.Path().apply { moveTo(68f, 58f); lineTo(26f, 76f); quadTo(18f, 79f, 18f, 88f); lineTo(18f, 176f); quadTo(18f, 185f, 26f, 188f); lineTo(68f, 206f); close() }
        private val SOCKET_TOP = android.graphics.Path().apply { moveTo(166f, 80f); lineTo(186f, 80f); lineTo(182f, 92f); lineTo(170f, 92f); close() }
        private val CABLE = android.graphics.Path().apply { moveTo(190f, 196f); cubicTo(214f, 214f, 236f, 226f, 252f, 248f) }
        private val BOLT = android.graphics.Path().apply { moveTo(182f, 112f); lineTo(160f, 146f); lineTo(176f, 146f); lineTo(170f, 174f); lineTo(194f, 136f); lineTo(178f, 136f); close() }
        /** A lightning bolt [size] tall, centred on [cx], [cy]. */
        private fun bolt(cx: Float, cy: Float, size: Float) = android.graphics.Path().apply {
            val u = size / 10
            moveTo(cx + u * 1.2f, cy - u * 5); lineTo(cx - u * 2.6f, cy + u * 0.8f); lineTo(cx - u * 0.1f, cy + u * 0.8f)
            lineTo(cx - u * 1.2f, cy + u * 5); lineTo(cx + u * 2.6f, cy - u * 0.8f); lineTo(cx + u * 0.1f, cy - u * 0.8f); close()
        }

        /** The truck's button shape, for other screens (SettingsPanel). */
        fun chamfer(fill: Int, stroke: Int, cut: Float): android.graphics.drawable.Drawable = Chamfer(fill, stroke, cut)
        /** The bar's colours under a light black film (the owner's call), so they sit with the truck's own screens. */
        private fun film(c: Int): Int {
            fun d(v: Int) = (v * 0.8f).roundToInt()
            return (c and 0xFF000000.toInt()) or (d(c shr 16 and 0xFF) shl 16) or (d(c shr 8 and 0xFF) shl 8) or d(c and 0xFF)
        }
        private val GREEN = film(dev.autobridge.GREEN)
        private val RED = film(LampDrawable.LAMP_ON)  // the buttons' lit red, under the film
        private val BLUE = film(dev.autobridge.BLUE)
        private val AMBER = film(dev.autobridge.AMBER)
        private val MINT = GREEN  // one green everywhere (was a separate mint that clashed)
        private val LOW = RED
        private val BRAKE = RED
        private const val DIM = 0xFF5F6368.toInt()
        private const val EDGE = 0xFF3C4043.toInt()
    }
}
