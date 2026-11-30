package dev.autobridge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * The weather, full screen over everything (the truck bar too), opened by holding P on the truck bar while parked
 * and closed with its Close button or by shifting out of Park. Seven days along the top; tapping one shows that day's
 * hours, details and rain or snow, over a radar map. Laid out on the 1006 x 986 mockup and scaled to the screen.
 */
class WeatherCard(c: Context) : FrameLayout(c) {
    private val s = resources.displayMetrics.let { minOf(it.heightPixels / 986f, it.widthPixels / 1006f) }  // fits a portrait screen too; the Sierra's height decides
    private fun px(v: Number) = (v.toFloat() * s).roundToInt()
    private var sel = 0
    private var fahrenheit: Boolean? = null  // the truck's units until the driver picks
    private val f get() = fahrenheit ?: true

    private fun text(size: Number, color: Int, weight: Int = Fonts.REGULAR) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size).toFloat()); setTextColor(color); typeface = Fonts.of(context, weight)
        includeFontPadding = false; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
    }
    private fun box(fill: Int, r: Number, stroke: Int = 0) = GradientDrawable().apply {
        setColor(fill); cornerRadius = px(r).toFloat(); if (stroke != 0) setStroke(maxOf(1, px(1)), stroke)
    }
    private fun lp(w: Int, h: Int) = LinearLayout.LayoutParams(if (w < 0) w else px(w), if (h < 0) h else px(h))
    private fun weight(gapStart: Int = 0, vertical: Boolean = false) =
        (if (vertical) LinearLayout.LayoutParams(-1, 0, 1f) else LinearLayout.LayoutParams(0, -1, 1f)).apply {
            if (vertical) topMargin = px(gapStart) else marginStart = px(gapStart)
        }

    private val celsius = unit("°C", false)
    private val fahr = unit("°F", true)
    private val place = text(18, WHITE)

    private inner class Tab {
        val name = text(18, WHITE, Fonts.MEDIUM); val temp = text(18, WHITE); val icon = text(22, WHITE)
        val view = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            addView(name); addView(temp, lp(-2, -2).apply { marginStart = px(6) }); addView(icon, lp(-2, -2).apply { marginStart = px(6) })
        }
    }
    private val tabs = List(7) { Tab() }

    private val alertTitle = text(16, AMBER, Fonts.MEDIUM)
    private val alertText = text(15, WHITE)
    private val alertUntil = text(13, MUTED)
    private val alert = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(px(16), 0, px(16), 0); background = box(0x14F2BD64, 12, AMBER)
        addView(text(20, AMBER).apply { text = "⚠" })
        addView(alertTitle, lp(-2, -2).apply { marginStart = px(10) })
        addView(alertText, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = px(12) })
        addView(alertUntil, lp(-2, -2).apply { marginStart = px(12) })
    }

    private val sky = GradientDrawable().apply { orientation = GradientDrawable.Orientation.TL_BR; cornerRadius = px(14).toFloat() }
    private val heroIcon = text(44, WHITE)  // the dimmed white everywhere: full white glows on the truck's screen
    private val heroWhen = text(16, BRIGHT)
    private val heroBig = text(76, WHITE, Fonts.LIGHT)
    private val heroCond = text(20, WHITE).apply { gravity = Gravity.END }
    private val heroSub = text(15, SOFT).apply { gravity = Gravity.END }
    private val tileLabels = List(6) { text(13, MUTED) }
    private val tileValues = List(6) { text(17, BRIGHT, Fonts.MEDIUM) }

    private inner class Hour {
        val label = text(14, SOFT); val icon = text(24, WHITE); val pop = text(14, BLUE); val temp = text(22, WHITE)
        val view = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = box(TILE, 12)
            listOf(label, icon, pop, temp).forEachIndexed { i, v -> addView(v, lp(-2, -2).apply { if (i > 0) topMargin = px(8) }) }
        }
    }
    private val hourTitle = text(20, BRIGHT, Fonts.MEDIUM)
    private val chart = HourChart()
    private val hourCols = List(9) { Hour() }

    private inner class Part {
        val head = text(11, MUTED); val label = text(15, BRIGHT); val amt = text(12, BLUE)
        val view = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; background = box(TILE, 10); setPadding(px(4), px(8), px(4), px(8))
            addView(head); addView(label, lp(-2, -2).apply { topMargin = px(4) }); addView(amt, lp(-2, -2).apply { topMargin = px(4) })
        }
    }
    private val partsTitle = text(18, BRIGHT, Fonts.MEDIUM)
    private val parts = List(5) { Part() }
    private val ticks = Ticks()
    private val legend = List(4) { text(13, WHITE) }
    private val map = RadarMap()

    init {
        visibility = GONE
        isClickable = true  // nothing reaches Android Auto underneath
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF1A1D22.toInt(), 0xFF0B0C0E.toInt(), BLACK))
        val p = px(14)
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(p, p, p, p)
            addView(header(), lp(-1, 48))
            addView(LinearLayout(context).apply {
                tabs.forEachIndexed { i, t -> addView(t.view.apply { setOnClickListener { sel = i; show() } }, weight(if (i > 0) 8 else 0)) }
            }, lp(-1, 58).apply { topMargin = px(12) })
            addView(alert, lp(-1, 44).apply { topMargin = px(12) })
            addView(LinearLayout(context).apply {
                addView(left(), lp(330, -1))
                addView(right(), weight(12))
            }, lp(-1, 396).apply { topMargin = px(12) })
            addView(mapBox(), weight(12, vertical = true))
        }, LayoutParams(-1, -1))
    }

    private fun unit(label: String, fahrenheit: Boolean) = text(16, MUTED).apply {
        text = label; gravity = Gravity.CENTER; contentDescription = if (fahrenheit) "Fahrenheit" else "Celsius"
        setOnClickListener { this@WeatherCard.fahrenheit = fahrenheit; show() }
    }

    private fun header() = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(text(26, BRIGHT, Fonts.BOLD).apply { text = "Weather forecast" })
        addView(LinearLayout(context).apply {
            background = box(TILE, 24, EDGE2); val q = px(3); setPadding(q, q, q, q)
            addView(celsius, lp(52, 38)); addView(fahr, lp(52, 38))
        }, lp(-2, -2).apply { marginStart = px(16) })
        addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        addView(place, lp(-2, -2).apply { marginEnd = px(16) })
        addView(text(17, WHITE, Fonts.MEDIUM).apply {
            text = "✕  Close"; gravity = Gravity.CENTER; setPadding(px(18), 0, px(18), 0); background = box(0x26C62828, 23, RED)
            setOnClickListener { close() }
        }, lp(-2, 46))
    }

    private fun left() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; background = box(CARD, 18, EDGE); val p = px(12); setPadding(p, p, p, p)
        addView(FrameLayout(context).apply {
            background = sky
            addView(heroIcon, LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(px(16), px(14), 0, 0) })
            addView(heroWhen, LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(0, px(16), px(16), 0) })
            addView(heroBig, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { setMargins(px(16), 0, 0, px(10)) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.END
                addView(heroCond); addView(heroSub, lp(-2, -2).apply { topMargin = px(4) })
            }, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, px(16), px(16)) })
        }, lp(-1, 190))
        for (row in 0..1) addView(LinearLayout(context).apply {
            for (k in 0..2) addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = box(TILE, 12)
                addView(tileLabels[row * 3 + k]); addView(tileValues[row * 3 + k], lp(-2, -2).apply { topMargin = px(6) })
            }, weight(if (k > 0) 8 else 0))
        }, weight(if (row == 0) 10 else 8, vertical = true))
    }

    private fun right() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; background = box(CARD, 18, EDGE); val p = px(14); setPadding(p, p, p, p)
        addView(hourTitle)
        addView(chart.apply { background = box(0, 12, EDGE) }, lp(-1, 160).apply { topMargin = px(10) })
        addView(LinearLayout(context).apply {
            hourCols.forEachIndexed { i, h -> addView(h.view, weight(if (i > 0) 6 else 0)) }
        }, weight(10, vertical = true))
    }

    private fun mapBox() = FrameLayout(context).apply {
        background = box(0xFF121417.toInt(), 18, EDGE); clipToOutline = true
        addView(map, LayoutParams(-1, -1))
        addView(text(11, MUTED).apply { text = "© OpenStreetMap contributors · Radar: RainViewer" },
            LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, px(12), px(8)) })
        addView(LinearLayout(context).apply {
            background = box(0xEE0E1012.toInt(), 14, EDGE2); setPadding(px(16), px(14), px(16), px(14))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(partsTitle)
                addView(LinearLayout(context).apply {
                    parts.forEachIndexed { i, pt -> addView(pt.view, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = px(6) }) }
                }, lp(-1, -2).apply { topMargin = px(12) })
                addView(ticks, lp(-1, 22).apply { topMargin = px(12) })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
                legend.forEachIndexed { i, t ->
                    addView(LinearLayout(context).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        addView(View(context).apply { background = box(LEGEND[i], 5) }, lp(22, 22))
                        addView(t, lp(-2, -2).apply { marginStart = px(10) })
                    }, lp(-2, -2).apply { if (i > 0) topMargin = px(8) })
                }
            }, lp(-2, -1).apply { marginStart = px(18) })
        }, LayoutParams(px(640), -2, Gravity.BOTTOM or Gravity.START).apply { setMargins(px(12), 0, 0, px(12)) })
    }

    /** Opens over everything. Main thread. */
    fun open(t: Truck) {
        if (fahrenheit == null) fahrenheit = t.miles ?: Truck.localeMiles()
        sel = 0; visibility = VISIBLE; bringToFront()
        Weather.onUpdate = { show() }
        Weather.refresh(context, 10 * 60_000L)  // the minute forecast goes stale fast
        map.refresh()
        show()
    }

    /** True if it was open. */
    fun close(): Boolean = (visibility == VISIBLE).also {
        visibility = GONE; Weather.onUpdate = null
        synchronized(tiles) { tiles.clear() }  // ~15 MB of map not kept for the rest of the drive
    }

    /** Out of Park: Android Auto's map comes back. */
    fun truck(t: Truck) { if (visibility == VISIBLE && t.gear?.let(Truck::gearName) != "P") close() }

    private fun deg(c: Double) = if (c.isNaN()) "—" else "${Weather.temp(c, f)}°"
    private fun amount(mm: Double) = when {
        mm < 0.005 -> if (f) "0 in" else "0 mm"; f -> "%.2f in".format(Locale.US, mm / 25.4); else -> "%.1f mm".format(Locale.US, mm)
    }
    private fun fmt(p: String) = DateTimeFormatter.ofPattern(p, Locale.US)

    private fun show() {
        listOf(celsius to !f, fahr to f).forEach { (v, on) -> v.background = if (on) box(WHITE, 20) else null; v.setTextColor(if (on) BLACK else MUTED) }
        legend.forEachIndexed { i, t -> t.text = (if (f) LEGEND_IN else LEGEND_MM)[i] }
        val w = Weather.forecast
        if (w == null) { heroCond.text = Weather.problem.ifEmpty { "Getting the weather…" }; alert.visibility = GONE; return }
        place.text = if (w.place.isEmpty()) "" else "📍 ${w.place}"
        val days = Weather.upcoming(w).take(7).ifEmpty { return }
        sel = sel.coerceIn(0, days.lastIndex)
        tabs.forEachIndexed { i, t ->
            val d = days.getOrNull(i)
            t.view.visibility = if (d == null) INVISIBLE else VISIBLE
            if (d == null) return@forEachIndexed
            val on = i == sel
            t.name.text = if (d.date == LocalDate.now()) "Today" else d.date.format(fmt("EEE")); t.temp.text = deg(d.high); t.icon.text = Weather.icon(d.code)
            t.view.background = box(if (on) RED else 0xCC0E1012.toInt(), 12, if (on) RED else EDGE2)
            listOf(t.name, t.temp).forEach { it.setTextColor(WHITE) }
        }
        val a = w.alerts.firstOrNull()
        alert.visibility = if (a == null) GONE else VISIBLE
        if (a != null) {
            alertTitle.text = a.title + if (w.alerts.size > 1) "  +${w.alerts.size - 1} more" else ""
            alertText.text = a.text
            alertUntil.text = a.ends?.let { "Until " + it.withZoneSameInstant(ZoneId.systemDefault()).format(fmt("EEE h:mm a")) } ?: ""
        }

        val d = days[sel]; val today = d.date == LocalDate.now()
        // Kept from over an hour ago (no signal): this hour's forecast stands in for "now", marked with when it was fetched.
        val old = w.now.time.isBefore(LocalDateTime.now().minusHours(1))
        val current = if (!old) w.now else w.hours.lastOrNull { !it.time.isAfter(LocalDateTime.now()) } ?: w.now
        val code = if (today) current.code else d.code
        sky.colors = SKY[kind(code)]
        heroIcon.text = Weather.icon(code)
        heroWhen.text = if (!today) d.date.format(fmt("EEE, MMM d")) else if (old) "Updated " + w.now.time.format(fmt("EEE h:mm a")) else w.now.time.format(fmt("h:mm a"))
        heroBig.text = deg(if (today) current.temp else d.high)
        heroCond.text = Weather.words(code)
        heroSub.text = if (today) "Feels like ${deg(current.feels)} · H ${deg(d.high)} L ${deg(d.low)}" else "High ${deg(d.high)} · Low ${deg(d.low)}"
        // Today's details as they are now; another day's at noon.
        val x = if (today) current else w.hours.firstOrNull { it.time.toLocalDate() == d.date && it.time.hour == 12 } ?: current
        val details = listOf(
            "Wind" to if (x.wind.isNaN()) "—" else "${(if (f) x.wind * 0.621371 else x.wind).roundToInt()} ${if (f) "mph" else "km/h"} ${COMPASS[((x.windDir + 22.5) / 45).toInt().mod(8)]}",
            "Humidity" to "${x.humidity}%",
            "Visibility" to when {
                x.visibility.isNaN() -> "—"
                f -> (x.visibility / 1609.34).let { if (it >= 10) "10+ mi" else "${it.roundToInt()} mi" }
                else -> (x.visibility / 1000).let { if (it >= 16) "16+ km" else "${it.roundToInt()} km" }
            },
            "Pressure" to if (x.pressure.isNaN()) "—" else if (f) "%.2f inHg".format(Locale.US, x.pressure * 0.02953) else "${x.pressure.roundToInt()} hPa",
            "UV index" to if (d.uv.isNaN()) "—" else "${d.uv.roundToInt()}",
            "Dew point" to deg(x.dew),
        )
        details.forEachIndexed { i, (l, v) -> tileLabels[i].text = l; tileValues[i].text = v }

        val now = LocalDateTime.now()
        val hours = if (today) w.hours.filter { !it.time.isBefore(now.withMinute(0).withSecond(0).withNano(0)) }.take(9)
            else w.hours.filter { it.time.toLocalDate() == d.date && it.time.hour in 6..22 && it.time.hour % 2 == 0 }
        hourTitle.text = "Hourly forecast · " + if (today) "Today" else d.date.format(fmt("EEE, MMM d"))
        chart.set(hours.map { it.temp }, hours.map { it.rain })
        hourCols.forEachIndexed { i, h ->
            val y = hours.getOrNull(i)
            h.view.visibility = if (y == null) INVISIBLE else VISIBLE
            if (y == null) return@forEachIndexed
            h.label.text = y.time.format(fmt("h a")); h.icon.text = Weather.icon(y.code); h.pop.text = "${y.pop}%"; h.temp.text = deg(y.temp)
        }

        if (today) {
            // Open-Meteo's 15-minute amounts, as an hourly rate.
            val q = w.quarters.filter { it.first.isAfter(now.minusMinutes(15)) }.take(5)
            partsTitle.text = "Minute forecast · rain and snow"
            parts.forEachIndexed { i, p ->
                val v = q.getOrNull(i)
                p.head.text = if (i == 0) "Now" else "${i * 15} min"
                p.label.text = v?.first?.format(fmt("h:mm a")) ?: "—"
                p.amt.text = v?.let { amount(it.second * 4) + "/h" } ?: ""
            }
            ticks.set(q.map { it.second * 4 })
        } else {
            val dayHours = w.hours.filter { it.time.toLocalDate() == d.date }
            partsTitle.text = "Rain and snow · " + d.date.format(fmt("EEE, MMM d"))
            PARTS.forEachIndexed { i, (name, r) ->
                val hs = dayHours.filter { it.time.hour in r }
                parts[i].head.text = name; parts[i].label.text = "${hs.maxOfOrNull { it.pop } ?: 0}%"; parts[i].amt.text = amount(hs.sumOf { it.rain })
            }
            ticks.set(dayHours.map { it.rain })
        }
        map.show(w.lat, w.lon, w.place.substringBefore(","))
    }

    /** Rain or snow bars and the temperature line, in the same 9 columns as the hour tiles under it. */
    private inner class HourChart : View(context) {
        private var temps = emptyList<Double>()
        private var rain = emptyList<Double>()
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; strokeJoin = Paint.Join.ROUND }
        fun set(t: List<Double>, r: List<Double>) { temps = t; rain = r; invalidate() }
        override fun onDraw(c: Canvas) {
            val gap = px(6).toFloat(); val cw = (width - gap * 8) / 9; val h = height.toFloat()
            val most = maxOf(1.2, rain.maxOrNull() ?: 0.0)  // 1.2 mm in an hour fills the bars' 62%
            p.typeface = Fonts.of(context); p.textSize = px(11).toFloat(); p.style = Paint.Style.FILL
            rain.forEachIndexed { i, r ->
                if (r < 0.005) return@forEachIndexed
                val x = i * (cw + gap); val top = h - (r / most * 0.62 * h).toFloat()
                p.color = BAR; c.drawRoundRect(x, top, x + cw, h, px(8).toFloat(), px(8).toFloat(), p)
                p.color = BLUE; c.drawText(amount(r), x + cw / 2, top - px(4), p)
            }
            val ok = temps.filterNot { it.isNaN() }
            if (ok.size < 2) return
            val lo = ok.min(); val span = (ok.max() - lo).takeIf { it > 0 } ?: 1.0
            val line = Path()
            temps.forEachIndexed { i, t ->
                if (t.isNaN()) return@forEachIndexed
                val x = i * (cw + gap) + cw / 2; val y = h * (0.14f + (1 - ((t - lo) / span).toFloat()) * 0.40f)
                if (line.isEmpty) line.moveTo(x, y) else line.lineTo(x, y)
            }
            p.style = Paint.Style.STROKE; p.strokeWidth = px(2.5).toFloat(); p.color = LINE_RED
            c.drawPath(line, p)
        }
    }

    /** 49 ticks across the hour (today) or the day, coloured by how hard it comes down (mm an hour). */
    private inner class Ticks : View(context) {
        private var v = emptyList<Double>()
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun set(x: List<Double>) { v = x; invalidate() }
        override fun onDraw(c: Canvas) {
            val n = 49; val w = px(3).toFloat(); val step = (width - w) / (n - 1); val h = height.toFloat()
            for (k in 0 until n) {
                val r = if (v.isEmpty()) 0.0 else {
                    val x = k.toDouble() / (n - 1) * v.lastIndex; val a = x.toInt(); val b = minOf(a + 1, v.lastIndex)
                    v[a] + (v[b] - v[a]) * (x - a)
                }
                p.color = rate(r)
                val th = if (k % 12 == 0) h else h * 0.55f
                c.drawRoundRect(k * step, h - th, k * step + w, h, w / 2, w / 2, p)
            }
        }
    }

    /**
     * OpenStreetMap's street map, turned dark, with RainViewer's latest radar over it and the truck's spot marked.
     * Neither needs an account or key. Zoom 7 for the radar: its free tier goes no closer. Tiles stay in memory.
     */
    private inner class RadarMap : View(context) {
        private var lat = Double.NaN; private var lon = Double.NaN; private var label = ""
        @Volatile private var radar: String? = null
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val dst = RectF()
        // Inverted, hue turned back (water stays blue, land goes near black), dimmed to 80%.
        private val dark = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            val k = 0.8f; val h = floatArrayOf(-0.574f, 1.43f, 0.144f, 0.426f, 0.43f, 0.144f, 0.426f, 1.43f, -0.856f)
            colorFilter = ColorMatrixColorFilter(FloatArray(20).also { m ->
                for (i in 0..2) { for (j in 0..2) m[i * 5 + j] = -k * h[i * 3 + j]; m[i * 5 + 4] = 255 * k }
                m[18] = 1f
            })
        }

        fun show(lat: Double, lon: Double, label: String) {
            if (lat == this.lat && lon == this.lon && label == this.label) return
            this.lat = lat; this.lon = lon; this.label = label; invalidate()
        }

        /** The latest radar picture's address. */
        fun refresh() = pool.execute {
            runCatching {
                val o = JSONObject(Weather.get("https://api.rainviewer.com/public/weather-maps.json"))
                val past = o.getJSONObject("radar").getJSONArray("past")
                radar = o.getString("host") + past.getJSONObject(past.length() - 1).getString("path")
                postInvalidate()
            }.onFailure { Log.w("AutoBridge", "weather: no radar: $it") }
        }

        override fun onDraw(c: Canvas) {
            if (lat.isNaN() || (lat == 0.0 && lon == 0.0)) return
            // One world in screen pixels: zoom 8 at 256 px a tile (the street map, sharp) = zoom 7 at 512 (the radar).
            val world = 256.0 * (1 shl 8)
            val r = Math.toRadians(lat)
            val wx = (lon + 180) / 360 * world; val wy = (1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * world
            val pinX = width * 0.72f; val pinY = height * 0.42f
            val ox = wx - pinX; val oy = wy - pinY
            fun grid(zoom: Int, url: (Int, Int) -> String, config: Bitmap.Config, paint: Paint) {
                val n = 1 shl zoom; val t = world / n
                for (ty in floor(oy / t).toInt()..floor((oy + height) / t).toInt()) {
                    if (ty !in 0 until n) continue
                    for (tx in floor(ox / t).toInt()..floor((ox + width) / t).toInt()) {
                        val b = tile(url(tx.mod(n), ty), config) ?: continue
                        dst.set((tx * t - ox).toFloat(), (ty * t - oy).toFloat(), (tx * t - ox + t).toFloat(), (ty * t - oy + t).toFloat())
                        c.drawBitmap(b, null, dst, paint)
                    }
                }
            }
            // OpenStreetMap's own tiles (no key), turned dark here.
            grid(8, { x, y -> "https://tile.openstreetmap.org/8/$x/$y.png" }, Bitmap.Config.RGB_565, dark)
            val rad = radar
            if (rad != null) grid(7, { x, y -> "$rad/256/7/$x/$y/2/1_1.png" }, Bitmap.Config.ARGB_8888, p.apply { alpha = 200 })
            p.alpha = 255
            p.style = Paint.Style.STROKE; p.strokeWidth = px(5).toFloat(); p.color = LINE_RED
            c.drawCircle(pinX, pinY, px(13).toFloat(), p)
            p.style = Paint.Style.FILL; c.drawCircle(pinX, pinY, px(4).toFloat(), p)
            if (label.isEmpty()) return
            p.typeface = Fonts.of(context); p.textSize = px(15).toFloat(); p.textAlign = Paint.Align.CENTER
            val half = p.measureText(label) / 2 + px(12); val top = pinY - px(50); val bottom = pinY - px(20)
            p.color = CARD; c.drawRoundRect(pinX - half, top, pinX + half, bottom, px(8).toFloat(), px(8).toFloat(), p)
            p.color = BRIGHT; c.drawText(label, pinX, bottom - px(9), p)
        }

        /** A cached tile, or null while it downloads (the map redraws when it lands). */
        private fun tile(url: String, config: Bitmap.Config): Bitmap? {
            synchronized(tiles) { tiles[url]?.let { return it } }
            if (!pending.add(url)) return null
            pool.execute {
                val b = runCatching {
                    (URL(url).openConnection() as HttpURLConnection).run {
                        connectTimeout = 10_000; readTimeout = 10_000; setRequestProperty("User-Agent", "AutoBridge/1.0 (Android Automotive car app)")
                        inputStream.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = config }) }
                    }
                }.getOrNull()
                pending.remove(url)  // a failed tile is tried again at the next draw
                if (b != null) { synchronized(tiles) { tiles[url] = b }; main.post { invalidate() } }
            }
            return null
        }
    }

    private companion object {
        const val CARD = 0xFF0E1012.toInt()
        const val TILE = 0xFF17191C.toInt()
        const val EDGE = 0xFF23262A.toInt()
        const val EDGE2 = 0xFF2A2E33.toInt()
        const val RED = 0xFFC62828.toInt()  // GM's red: the picked day and Close
        const val LINE_RED = 0xFFE53935.toInt()
        const val BAR = 0xFF1E3A5F.toInt()
        const val BRIGHT = WHITE
        const val SOFT = 0xFFC4C8CC.toInt()
        val COMPASS = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val PARTS = listOf("Morning" to 6..10, "Midday" to 11..13, "Afternoon" to 14..17, "Evening" to 18..22, "All day" to 0..23)
        val LEGEND = intArrayOf(0xFF2ECC71.toInt(), 0xFF178A4A.toInt(), 0xFFF2C94C.toInt(), 0xFFE0252F.toInt())
        val LEGEND_MM = listOf("0 to 0.5 mm/h", "0.5 to 2.5 mm/h", "2.5 to 7.5 mm/h", "7.5+ mm/h")
        val LEGEND_IN = listOf("up to 0.02 in/h", "0.02 to 0.1 in/h", "0.1 to 0.3 in/h", "0.3+ in/h")
        val SKY = mapOf(
            "snow" to intArrayOf(0xFF2A3646.toInt(), 0xFF121820.toInt(), 0xFF07090C.toInt()),
            "cloud" to intArrayOf(0xFF30353C.toInt(), 0xFF15181C.toInt(), 0xFF08090A.toInt()),
            "sun" to intArrayOf(0xFF21507F.toInt(), 0xFF14304D.toInt(), 0xFF0A1422.toInt()),
            "partly" to intArrayOf(0xFF2B4A6B.toInt(), 0xFF182838.toInt(), 0xFF0A0F15.toInt()),
            "rain" to intArrayOf(0xFF1E2C3D.toInt(), 0xFF10161E.toInt(), 0xFF06080B.toInt()),
        )
        fun kind(code: Int) = when (code) {
            0 -> "sun"; 1, 2 -> "partly"; in 71..77, 85, 86 -> "snow"; in 51..67, in 80..82, in 95..99 -> "rain"; else -> "cloud"
        }
        fun rate(mmH: Double) = when {
            mmH <= 0.01 -> 0xFF3C4043.toInt(); mmH < 0.5 -> LEGEND[0]; mmH < 2.5 -> LEGEND[1]; mmH < 7.5 -> LEGEND[2]; else -> LEGEND[3]
        }
        val main = Handler(Looper.getMainLooper())
        val pool = Executors.newFixedThreadPool(3)
        val pending: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
        // Up to ~60 tiles fill the map (45 street at zoom 8, 15 radar). Fewer kept than shown made them evict each other
        // and blink black while refetching. 120 holds a full map plus a newer radar frame (~15 MB).
        val tiles = object : LinkedHashMap<String, Bitmap>(48, 0.75f, true) {
            override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>) = size > 120
        }
    }
}
