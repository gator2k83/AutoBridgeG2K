package dev.autobridge

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The screen while Android Auto comes up: the phone and the truck on a dotted line, one step card rolling
 * in a box on that line (Bluetooth → Wi-Fi → Phone app → Android Auto → Picture), and the last few status
 * lines rolling underneath. A failed step turns red and shows what to do, with Retry and Send log.
 * Drawn in the 2048-wide design of the mock (promo/v0.8/startup.html) and scaled to fit. The Silverado EV gets
 * its own layout for its wide, short screen in GM's Chevrolet look (promo/v0.8/startup-silverado.html, 2629 x 847).
 */
@SuppressLint("ViewConstructor")
class StartScreen(c: Context, onSettings: () -> Unit, private val onLog: () -> Unit, private val onRetry: () -> Unit) : FrameLayout(c) {
    data class State(val step: Int, val failed: String?)

    /** A log row. A line that repeats shows once with "×N"; its drawn text and time are made once, not every frame. */
    private class Entry(val text: String, at: Float?, val kind: Console.Kind) {
        var times = 1
            set(v) { field = v; drawn = null }
        val atText = at?.let { "+%.2f s".format(it) }
        var drawn: String? = null
    }

    private var lines = emptyList<String>()
    private val log = ArrayList<Entry>()
    private var base = 0L
    private var state = State(0, null)
    private var ready = false
    private var readyAt = 0L
    private var roll = 0f; private var rollFrom = 0f; private var rollTo = 0f; private var rollAt = 0L
    private var logAt = 0L

    // Width-scaled like the mockup; a shorter screen than the Sierra's (wide, short) is held to its height so the buttons fit.
    // A wide screen (Silverado EV) stays width-scaled. Screen shape decides, not the make.
    private val k0 = resources.displayMetrics.let { if (Settings.wide(c)) it.widthPixels / 2012f else minOf(it.widthPixels / 2012f, it.heightPixels / 1650f) }
    /** Silverado EV: its own layout and GM's Chevrolet look. The Sierra's stays as it was. */
    private val silverado = Settings.silverado(c)
    private val ks = resources.displayMetrics.widthPixels / 2629f
    private val scene = Scene()
    private val gear: View = if (silverado) Gm.item(c, ks, Gm.Icon.GEAR, "Settings", 26f, 58) { onSettings() }
        else IconButton(true).apply { contentDescription = "Settings"; setOnClickListener { onSettings() } }
    private val logBtn: View = if (silverado) Gm.item(c, ks, Gm.Icon.LOG, "Log", 26f, 58) { onLog() }.apply { contentDescription = "Send the log to the phone" }
        else IconButton(false).apply { contentDescription = "Send the log to the phone"; setOnClickListener { onLog() } }
    private val retry: View = if (silverado) Gm.item(c, ks, null, "Retry", 36f) { onRetry() }.apply { lit = true } else Lamp.button(c, k0, "Retry", 36f) { onRetry() }
    private val send: View = if (silverado) Gm.item(c, ks, null, "Send log", 36f) { onLog() }.apply { lit = true } else Lamp.button(c, k0, "Send log", 36f) { onLog() }
    init { if (!silverado) { Lamp.film(retry); Lamp.film(send) } }  // the Sierra's black-film look

    init {
        if (silverado) background = Gm.Glass() else setBackgroundColor(BLACK)
        addView(scene, LayoutParams(-1, -1))
        scene.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        scene.accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        for (v in listOf(logBtn, gear, retry, send)) addView(v, LayoutParams(0, 0))
        showButtons()
    }

    /** The service's last few status lines (newest last). */
    fun status(all: String) {
        val now = System.currentTimeMillis()
        val next = all.lines().filter { it.isNotBlank() }
        var k = min(lines.size, next.size)  // the service keeps the last 6: find where the old list continues
        while (k > 0 && lines.takeLast(k) != next.take(k)) k--
        val added = next.drop(k)
        lines = next
        // Lines that arrive together (opening the screen) have no timing to show.
        added.forEach { add(it, if (added.size == 1) now else null) }
        update()
    }

    /** The truck has no hotspot details (saved or from the phone): checked when the status or the settings change. */
    private val prefs = Settings(c)
    private var noWifi = false

    private fun update() {
        noWifi = prefs.wifi() == null
        state = parse(lines).let { if (noWifi && it.failed == null && it.step <= 1) State(1, NO_WIFI) else it }
        rollTo(state.step.toFloat())
        speak()
        showButtons(); scene.invalidate()
        // The problem is only drawn: TalkBack reads it, and says it once when it appears.
        val why = state.failed.takeIf { failed() }
        if (why != spoken) { spoken = why; scene.contentDescription = why ?: "AutoBridge is connecting"; why?.let { scene.announceForAccessibility(it) } }
    }
    private var spoken: String? = "unset"

    /** The drawing has no text views: tell TalkBack what it shows, and announce changes. */
    private fun speak() {
        scene.contentDescription = when {
            ready -> "Android Auto is ready"
            state.failed != null -> "${scene.title(state.failed!!)}. ${state.failed}"
            else -> DOING[state.step] + "…"
        }
    }

    /** The app came back to the front, or settings closed: the hotspot details may have changed. */
    fun recheck() = update()

    /** A one-off note (from settings): shown in the log only. */
    fun note(text: String) = add(text, null)

    /** The first picture arrived (true), or Android Auto went away (false). */
    fun ready(on: Boolean) {
        if (ready == on) return
        ready = on; readyAt = System.currentTimeMillis()
        if (on) rollTo(4f)
        speak()
        showButtons(); scene.invalidate()
    }

    private fun add(text: String, now: Long?) {
        log.lastOrNull()?.takeIf { it.text == text }?.let { it.times++; scene.invalidate(); return }
        if (now != null && (text.startsWith("Waiting for phone over Bluetooth") || "asking the phone to rejoin" in text)) base = now
        log += Entry(text, now?.let { if (base == 0L) null else (it - base) / 1000f }, Console.kind(text))
        while (log.size > 8) log.removeAt(0)
        logAt = System.currentTimeMillis()
        scene.invalidate()
    }

    private fun rollTo(target: Float) {
        if (target == rollTo) return
        rollFrom = roll; rollTo = target; rollAt = System.currentTimeMillis()
    }

    /** True while the settings page covers this screen: nothing is redrawn under it. */
    var covered = { false }

    /** The settings page closed: start the lamps again. */
    fun uncovered() = update()

    private fun failed() = state.failed != null && !ready

    private fun showButtons() {
        val f = failed()
        retry.visibility = if (f && state.failed != NO_WIFI) VISIBLE else GONE  // Retry can't help until the details are in
        send.visibility = if (f) VISIBLE else GONE
    }

    // ---- layout: the mock's 2048-wide coordinates, content from y = 220 down ----

    private var k = 1f; private var ox = 0f; private var oy = 0f

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (silverado) {  // the mock's 2629 x 847, from the top: nothing near the bottom edge
            k = min(w / 2629f, h / 847f); ox = (w - 2629 * k) / 2; oy = 0f
            place(logBtn, 1949, 80, 150, 150); place(gear, 2109, 80, 150, 150)
            place(retry, 1739, 440, 200, 120); place(send, 1959, 440, 200, 120)
        } else {
            k = min(w / 2048f, h / 1650f); ox = (w - 2048 * k) / 2; oy = (h - 1650 * k) / 2 - 220 * k
            place(logBtn, 1502, 250, 142, 104); place(gear, 1665, 232, 200, 140)
            place(retry, 1175, 1304, 220, 112); place(send, 1419, 1304, 290, 112)  // wide enough for "Send log"
        }
        post { requestLayout() }
    }

    private fun place(v: View, x: Int, y: Int, w: Int, h: Int) {
        (v.layoutParams as LayoutParams).apply {
            width = (w * k).roundToInt(); height = (h * k).roundToInt()
            leftMargin = (ox + x * k).roundToInt(); topMargin = (oy + y * k).roundToInt()
        }
    }

    /** Log (three lines) or Settings (a gear), on the lamp button. */
    private inner class IconButton(private val isGear: Boolean) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = WHITE; strokeCap = Paint.Cap.ROUND }
        init { Lamp.style(this, k0, 22 * k0) }
        override fun onDraw(c: Canvas) {
            val s = min(width, height) * (if (isGear) 0.54f else 0.52f); val u = s / 54
            c.translate((width - s) / 2, (height - s) / 2 - 6 * u)
            p.strokeWidth = 3.2f * u
            if (!isGear) { for (y in listOf(12, 22, 32)) c.drawLine(10 * u, y * u, 44 * u, y * u, p); c.drawLine(10 * u, 42 * u, 30 * u, 42 * u, p); return }
            c.drawCircle(27 * u, 27 * u, 8 * u, p); c.drawCircle(27 * u, 27 * u, 16 * u, p)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                c.drawLine((27 + 17 * Math.cos(a)).toFloat() * u, (27 + 17 * Math.sin(a)).toFloat() * u, (27 + 23 * Math.cos(a)).toFloat() * u, (27 + 23 * Math.sin(a)).toFloat() * u, p)
            }
        }
    }

    // ---- drawing ----

    private inner class Scene : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
        private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; maskFilter = BlurMaskFilter(10f, BlurMaskFilter.Blur.NORMAL) }
        private val light = Fonts.of(context, Fonts.LIGHT)
        private val regular = Fonts.of(context, Fonts.REGULAR)
        private val ease = OvershootInterpolator(1.4f)
        private var help: StaticLayout? = null; private var helpFor: String? = null
        /** One pending redraw at a time: posting from every onDraw could start a second chain and double the rate. */
        private val tick = Runnable { invalidate() }

        override fun onDraw(c: Canvas) {
            val now = System.currentTimeMillis()
            c.save(); c.translate(ox, oy); c.scale(k, k)
            val f = failed()
            // roll: waits a moment (the lamp lights first), then springs to the next card
            val t = ((now - rollAt - 350) / 500f).coerceIn(0f, 1f)
            roll = rollFrom + (rollTo - rollFrom) * ease.getInterpolation(t)
            val on = if (ready) ((now - readyAt) / 500f).coerceIn(0f, 1f) else 0f
            val pulse = (sin(now / 1000.0 * Math.PI * 2) * 0.5 + 0.5).toFloat()
            if (silverado) chevy(c, now, f, on, pulse) else sierra(c, now, f, on, pulse)
            c.restore()
            // 30 a second while a card rolls, the log slides or the badge turns blue; the slow 1 s lamp pulse needs only 15
            val moving = t < 1f || (ready && on < 1f) || now - logAt < 280
            removeCallbacks(tick)
            if (isShown && !covered()) postDelayed(tick, if (moving) 33L else 66L)  // nothing runs while hidden or covered
        }

        private fun sierra(c: Canvas, now: Long, f: Boolean, on: Float, pulse: Float) {
            words(c, "ANDROID AUTO", 80f, 270f, 26f, LABEL, light, 0.24f)
            words(c, BridgeService.phoneName?.let { "Connecting to $it" } ?: "Waiting for your phone", 80f, 344f, 64f, WHITE, light)
            chamfer(c, 80f, 470f, 1785f, 1090f, 38f, OUTLINE)

            // phone
            stroke(5f, DRAW)
            c.drawRoundRect(338f, 851f, 472f, 1069f, 18f, 18f, p); c.drawLine(390f, 867f, 420f, 867f, p)
            // dotted line, red up to where the connection has got
            val frac = if (ready) 1f else (state.step + if (f) 0f else 0.5f) / 5f
            dashes(c, 500f, 1254f, 958f, DASH)
            dashes(c, 500f, 500f + 754f * frac, 958f, if (f) FAIL else LAMP)
            truck(c, on, 1274f, 875f, 1f)

            // the box on the line, and the card rolling inside it
            chamfer(c, 712f, 778f, 520f, 180f, 26f, BOX)
            c.save(); c.clipRect(742f, 798f, 1202f, 938f)
            for (i in 0 until 5) {
                val y = 798f + (i - roll) * 170f
                if (y > 938f || y + 140f < 798f) continue
                card(c, i, y, f, pulse, on)
            }
            c.restore()
            for (i in 0 until 5) {
                p.style = Paint.Style.FILL
                p.color = when { ready || i < state.step -> LAMP; i == state.step && f -> FAIL; i == state.step -> 0xFF8A8E92.toInt(); else -> 0xFF2C2F31.toInt() }
                val x = 972f - 140f + i * 56f
                c.drawRoundRect(x, 990f, x + 44f, 995f, 2.5f, 2.5f, p)
            }

            if (f) helpCard(c) else words(c, if (ready) "Android Auto is ready" else DOING[state.step] + "…", 972f, 1205f, 50f, WHITE, light, center = true)
            logRows(c, now, 80f, 1865f, 1610f, 1850f, 60f, 34f, 230f, 259f, 288f, 1580f, 5, 7f)
        }

        /** The Silverado's screen (promo/v0.8/startup-silverado.html): one wide box near the top, title and Settings inside it. */
        private fun chevy(c: Canvas, now: Long, f: Boolean, on: Float, pulse: Float) {
            words(c, "ANDROID AUTO", 330f, 44f, 26f, Gm.DIM, light, 0.24f)
            rounded(c, 330f, 56f, 1969f, 560f, 22f, S_RULE, S_FILL)
            words(c, BridgeService.phoneName?.let { "Connecting to $it" } ?: "Waiting for your phone", 380f, 136f, 56f, Gm.WHITE, light)

            stroke(4f, DRAW)  // phone
            c.drawRoundRect(626f, 243f, 734f, 417f, 14f, 14f, p); c.drawLine(668f, 256f, 692f, 256f, p)
            val frac = if (ready) 1f else (state.step + if (f) 0f else 0.5f) / 5f
            dashes(c, 780f, 1660f, 338f, S_DASH)
            dashes(c, 780f, 780f + 880f * frac, 338f, if (f) S_FAIL else Gm.BLUE)  // the same dashes, lit blue
            truck(c, on, 1690f, 262f, 0.94f)

            rounded(c, 1054f, 168f, 520f, 170f, 18f, S_RULE, CARD_FILL)  // the card box rests on the line
            c.save(); c.clipRect(1078f, 182f, 1550f, 322f)
            for (i in 0 until 5) {
                val y = 182f + (i - roll) * 170f
                if (y > 322f || y + 140f < 182f) continue
                chevyCard(c, i, y, f, pulse, on)
            }
            c.restore()
            for (i in 0 until 5) {
                p.style = Paint.Style.FILL
                p.color = when { ready || i < state.step -> Gm.BLUE; i == state.step && f -> S_FAIL; i == state.step -> Gm.DIM; else -> PIP_OFF }
                val x = 1314f - 140f + i * 56f
                c.drawRoundRect(x, 362f, x + 44f, 367f, 2.5f, 2.5f, p)
            }
            // the line under the box follows the card, so the two never show different steps mid-roll
            val shown = roll.roundToInt().coerceIn(0, 4)
            if (f) chevyHelp(c) else words(c, if (ready) "Android Auto is ready" else DOING[shown] + "…", 1314f, 510f, 48f, Gm.WHITE, light, center = true)
            logRows(c, now, 330f, 2299f, 640f, 790f, 50f, 32f, 470f, 498f, 520f, 1760f, 3, 6f)
        }

        private fun chevyCard(c: Canvas, i: Int, y: Float, f: Boolean, pulse: Float, on: Float) {
            val bad = f && i == state.step
            val done = ready || i < state.step
            val dash = when { done -> Gm.BLUE; bad -> mix(0xFF4A0710.toInt(), S_FAIL, pulse); i == state.step -> mix(BLUE_DIM, Gm.BLUE, pulse); else -> BLUE_DIM }
            p.style = Paint.Style.FILL; p.color = dash; c.drawRoundRect(1284f, y + 108f, 1344f, y + 113f, 2.5f, 2.5f, p)
            if (i < 4) { words(c, STEPS[i], 1314f, y + 78f, 48f, if (bad) 0xFFFF8A8A.toInt() else Gm.WHITE, regular, center = true); return }
            val label = "Android Auto"  // the last card: Android Auto's badge, grey until the picture comes, then blue
            text.textSize = 48f; text.typeface = regular
            val w = 72f + 20f + text.measureText(label); val x = 1314f - w / 2; val cy = y + 60f
            p.color = mix(0xFF3A4152.toInt(), AA_BLUE, on); c.drawCircle(x + 36f, cy, 35f, p)
            stroke(8f, mix(MUTED, WHITE, on))
            c.drawLine(x + 22f, cy + 14f, x + 36f, cy - 14f, p); c.drawLine(x + 36f, cy - 14f, x + 50f, cy + 14f, p)
            words(c, label, x + 92f, y + 78f, 48f, mix(Gm.DIM, WHITE, on), regular)
        }

        private fun chevyHelp(c: Canvas) {
            val why = state.failed ?: return
            rounded(c, 430f, 410f, 1769f, 186f, 18f, 0x8CFF5A5A.toInt(), 0x593C0A10)
            words(c, title(why), 466f, 476f, 44f, 0xFFFF8A8A.toInt(), regular)
            if (helpFor != why) {
                text.textSize = 32f; text.typeface = light; text.color = 0xFFD6DBE3.toInt()
                help = StaticLayout.Builder.obtain(why, 0, why.length, TextPaint(text), 1150).setLineSpacing(0f, 1.2f)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
                helpFor = why
            }
            c.save(); c.translate(466f, 496f); help?.draw(c); c.restore()
        }

        fun title(why: String) =
            when { why == NO_WIFI -> "Truck hotspot not set"; why.startsWith("Disconnected") -> "Android Auto disconnected"; else -> FAILED[state.step] }

        private fun rounded(c: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float, edge: Int, fill: Int) {
            p.style = Paint.Style.FILL; p.color = fill; c.drawRoundRect(x, y, x + w, y + h, r, r, p)
            stroke(2f / k, edge); c.drawRoundRect(x + 1, y + 1, x + w - 1, y + h - 1, r, r, p)
        }

        private fun card(c: Canvas, i: Int, y: Float, f: Boolean, pulse: Float, on: Float) {
            val bad = f && i == state.step
            chamfer(c, 742f, y, 460f, 140f, 22f, if (bad) 0xFFB02533.toInt() else OUTLINE)
            val done = ready || i < state.step
            val lamp = when {
                done -> LAMP
                bad -> mix(0xFF4A0710.toInt(), FAIL, pulse)
                i == state.step -> mix(LAMP_OFF, 0xFFA8102A.toInt(), pulse)
                else -> LAMP_OFF
            }
            if (done) c.drawBitmap(cardGlow, 742f, y + 100f, null)
            p.style = Paint.Style.FILL; p.color = lamp; c.drawRoundRect(756f, y + 126f, 1188f, y + 131f, 2.5f, 2.5f, p)
            if (i < 4) { words(c, STEPS[i], 972f, y + 84f, 46f, if (bad) 0xFFFF7F8A.toInt() else WHITE, regular, center = true); return }
            // the last card: Android Auto's badge, grey until the picture comes, then blue
            val label = "Android Auto"
            text.textSize = 46f; text.typeface = regular
            val w = 78f + 22f + text.measureText(label); val x = 972f - w / 2; val cy = y + 64f
            p.style = Paint.Style.FILL; p.color = mix(0xFF4A4D51.toInt(), AA_BLUE, on); c.drawCircle(x + 39f, cy, 38f, p)
            stroke(9f, mix(MUTED, WHITE, on))
            c.drawLine(x + 24f, cy + 15f, x + 39f, cy - 15f, p); c.drawLine(x + 39f, cy - 15f, x + 54f, cy + 15f, p)
            words(c, label, x + 100f, y + 84f, 46f, mix(MUTED, WHITE, on), regular)
        }

        /** A done card's soft red glow, blurred once instead of on every frame (blurs are costly). */
        private val cardGlow by lazy {
            android.graphics.Bitmap.createBitmap(480, 56, android.graphics.Bitmap.Config.ARGB_8888).also {
                glow.strokeWidth = 8f; glow.color = 0x88FF2A45.toInt()
                Canvas(it).drawLine(20f, 28f, 440f, 28f, glow)
            }
        }

        private fun helpCard(c: Canvas) {
            val why = state.failed ?: return
            chamfer(c, 200f, 1200f, 1545f, 320f, 26f, 0xFFA3222F.toInt())
            words(c, title(why), 244f, 1284f, 52f, 0xFFFF7F8A.toInt(), regular)
            if (helpFor != why) {
                text.textSize = 40f; text.typeface = light; text.color = 0xFFD6D8DA.toInt()
                help = StaticLayout.Builder.obtain(why, 0, why.length, TextPaint(text), 900).setLineSpacing(0f, 1.25f)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(4).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
                helpFor = why
            }
            c.save(); c.translate(244f, 1312f); help?.draw(c); c.restore()
        }

        /** The newest lines at the bottom of [top]..[bottom], older ones fading as they rise. */
        private fun logRows(c: Canvas, now: Long, left: Float, right: Float, top: Float, bottom: Float, lh: Float, size: Float,
                            timeRight: Float, dotX: Float, textX: Float, textW: Float, rows: Int, dot: Float) {
            val slide = lh * (1 - ((now - logAt) / 280f).coerceIn(0f, 1f))
            c.save(); c.clipRect(left, top, right, bottom)
            val shown = log.takeLast(rows)
            shown.forEachIndexed { idx, e ->
                val age = shown.size - 1 - idx
                val base = bottom - lh * age + slide - 18f
                val color = if (e.kind == Console.Kind.FAIL) (if (silverado) 0xFFFF8A8A.toInt() else 0xFFFF6B78.toInt())
                    else (if (silverado) S_AGE else AGE)[min(age, 3)]
                e.atText?.let { words(c, it, timeRight, base, size, if (silverado) Gm.DIM else 0xFF6D7277.toInt(), light, right = true) }
                p.style = Paint.Style.FILL
                p.color = when (e.kind) { Console.Kind.OK -> OK; Console.Kind.WAIT -> WAIT; Console.Kind.FAIL -> FAIL; Console.Kind.INFO -> MUTED }
                c.drawCircle(dotX, base - size / 3, dot, p)
                text.textSize = size; text.typeface = light
                val drawn = e.drawn ?: android.text.TextUtils.ellipsize(if (e.times > 1) "${e.text}  ×${e.times}" else e.text, text, textW,
                    android.text.TextUtils.TruncateAt.END).toString().also { e.drawn = it }
                words(c, drawn, textX, base, size, color, light)
            }
            c.restore()
        }

        /** Sierra EV, side view facing right (the mock's drawing); the lamps light once connected. */
        private fun truck(c: Canvas, on: Float, x: Float, y: Float, scale: Float) {
            c.save(); c.translate(x, y); c.scale(scale, scale)
            stroke(5f, DRAW)
            c.drawPath(Path().apply {
                moveTo(14f, 128f); lineTo(14f, 74f); lineTo(124f, 74f); lineTo(152f, 30f); lineTo(236f, 30f); lineTo(278f, 64f); lineTo(316f, 69f)
                quadTo(326f, 71f, 326f, 82f); lineTo(326f, 121f); lineTo(321f, 128f); lineTo(300f, 128f)
                arcTo(RectF(238f, 97f, 300f, 159f), 0f, -180f); lineTo(110f, 128f)
                arcTo(RectF(48f, 97f, 110f, 159f), 0f, -180f); close()
            }, p)
            p.strokeWidth = 3.5f; c.drawPath(Path().apply { moveTo(156f, 38f); lineTo(232f, 38f); lineTo(264f, 66f); lineTo(142f, 66f); close() }, p)
            p.strokeWidth = 3f
            for (l in listOf(floatArrayOf(198f, 38f, 198f, 116f), floatArrayOf(142f, 66f, 142f, 112f), floatArrayOf(264f, 66f, 264f, 112f),
                floatArrayOf(210f, 76f, 222f, 76f), floatArrayOf(154f, 76f, 166f, 76f), floatArrayOf(18f, 86f, 126f, 86f))) c.drawLine(l[0], l[1], l[2], l[3], p)
            p.strokeWidth = 5f; c.drawCircle(79f, 128f, 23f, p); c.drawCircle(269f, 128f, 23f, p)
            p.strokeWidth = 3f; c.drawCircle(79f, 128f, 9f, p); c.drawCircle(269f, 128f, 9f, p)
            val head = mix(0xFF3A3D41.toInt(), WHITE, on); val tail = mix(0xFF3A3D41.toInt(), LAMP, on)
            if (on > 0) {
                glow.strokeWidth = 14f
                glow.color = (head and 0xFFFFFF) or ((0x99 * on).toInt() shl 24); c.drawLine(300f, 72f, 318f, 72f, glow); c.drawLine(321f, 78f, 321f, 104f, glow)
                glow.color = (tail and 0xFFFFFF) or ((0x99 * on).toInt() shl 24); c.drawLine(19f, 78f, 19f, 102f, glow)
            }
            stroke(6f, head); c.drawLine(300f, 72f, 318f, 72f, p); c.drawLine(321f, 78f, 321f, 104f, p)
            stroke(6f, tail); c.drawLine(19f, 78f, 19f, 102f, p)
            c.restore()
        }

        private fun dashes(c: Canvas, from: Float, to: Float, y: Float, color: Int) {
            p.style = Paint.Style.FILL; p.color = color
            var x = from
            while (x < to) { c.drawRect(x, y, min(x + 18f, to), y + 4f, p); x += 34f }
        }

        private fun chamfer(c: Canvas, x: Float, y: Float, w: Float, h: Float, cut: Float, edge: Int) {
            val path = Path().apply { moveTo(x + 1, y + 1); lineTo(x + w - cut, y + 1); lineTo(x + w - 1, y + cut); lineTo(x + w - 1, y + h - 1); lineTo(x + 1, y + h - 1); close() }
            p.style = Paint.Style.FILL; p.color = BLACK; c.drawPath(path, p)
            stroke(2f / k, edge); c.drawPath(path, p)  // a 2-pixel outline at any scale, like the truck's
        }

        private fun stroke(w: Float, color: Int) { p.style = Paint.Style.STROKE; p.strokeWidth = w; p.color = color; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND }

        private fun words(c: Canvas, s: String, x: Float, baseline: Float, size: Float, color: Int, face: android.graphics.Typeface,
                          spacing: Float = 0f, center: Boolean = false, right: Boolean = false) {
            text.textSize = size; text.color = color; text.typeface = face; text.letterSpacing = spacing
            text.textAlign = if (center) Paint.Align.CENTER else if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            c.drawText(s, x, baseline, text)
            text.letterSpacing = 0f; text.textAlign = Paint.Align.LEFT
        }
    }

    companion object {
        private val STEPS = listOf("Bluetooth", "Wi-Fi", "Phone app", "Android Auto", "Picture")
        private val DOING = listOf("Finding your phone over Bluetooth", "Moving your phone to the hotspot", "Looking for AutoBridge Phone",
            "Starting Android Auto", "Waiting for the first picture")
        private val FAILED = listOf("Bluetooth didn't connect", "The phone didn't join the hotspot", "AutoBridge Phone didn't answer",
            "Android Auto didn't start", "No picture from the phone")
        private val AGE = intArrayOf(WHITE, 0xFFB8BCC0.toInt(), 0xFF80858A.toInt(), 0xFF6B7076.toInt())
        private val S_AGE = intArrayOf(WHITE, 0xFFB3BCCB.toInt(), 0xFF7B879B.toInt(), 0xFF5F6B80.toInt())
        private const val LABEL = 0xFFC9CCCF.toInt()
        private const val DRAW = 0xFFE8EAEB.toInt()
        private const val DASH = 0xFF4A4D51.toInt()
        private const val BOX = 0xFF5C6065.toInt()
        private const val LAMP = 0xFFFF2A45.toInt()
        private const val LAMP_OFF = 0xFF33060C.toInt()
        private const val FAIL = 0xFFFF2B3C.toInt()
        private const val OK = 0xFF3CF05A.toInt()
        private const val WAIT = 0xFFFFD21A.toInt()
        private const val AA_BLUE = 0xFF1A73E8.toInt()
        // Silverado (GM's Chevrolet look)
        private const val S_RULE = 0x24FFFFFF
        private const val S_FILL = 0x06FFFFFF
        private const val CARD_FILL = 0xD9081428.toInt()
        private const val BLUE_DIM = 0xFF17345F.toInt()
        private const val S_DASH = 0xFF3B4A63.toInt()
        private const val S_FAIL = 0xFFFF5A5A.toInt()
        private const val PIP_OFF = 0xFF24324A.toInt()

        /** No hotspot details on the truck yet: shown as the Wi-Fi step's problem, with what to do. */
        const val NO_WIFI = "Open AutoBridge Phone on the truck's hotspot and type its password, or tap Settings, then Edit."

        /** Lines that aren't about connecting (screenshots, logs, audio): shown in the log, ignored for the steps. */
        private val ASIDE = listOf("Screenshot", "Log saved", "log to the phone", "logs can't be sent", "took the speakers", "Sharper picture")

        /** Which step the connection is on, and the line that stopped it (null while it's going fine). */
        fun parse(lines: List<String>): State {
            var step = 0; var failed: String? = null
            for (l in lines) {
                if (ASIDE.any { it in l }) continue
                when {
                    l.startsWith("Waiting for phone over Bluetooth") -> { step = 0; failed = null }
                    "asking the phone to rejoin" in l -> { step = 1; failed = null }
                    l.startsWith("Phone ") && l.endsWith("connected over Bluetooth") -> { step = max(step, 1); failed = null }
                    HANDSHAKE.any { l.startsWith(it) } -> { step = max(step, 1); failed = null }
                    l.startsWith("Looking for the AutoBridge Phone app") -> { step = max(step, 2); failed = null }
                    l.startsWith("Found phone at") -> { step = max(step, 3); failed = null }
                    l == "Android Auto connected" -> { step = 4; failed = null }
                    Console.kind(l) == Console.Kind.FAIL -> failed = l
                }
            }
            return State(step, failed)
        }
        private val HANDSHAKE = listOf("Sent version", "Phone version reply", "Sent Wi-Fi", "Phone start response", "Phone Wi-Fi status: 0")

        private fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(s: Int) = (((a shr s) and 0xFF) + ((((b shr s) and 0xFF) - ((a shr s) and 0xFF)) * t)).roundToInt() shl s
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }
    }
}
