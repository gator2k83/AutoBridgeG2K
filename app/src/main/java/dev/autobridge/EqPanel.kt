package dev.autobridge

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** The music equalizer page, opened from settings: presets, an on/off switch and 10 draggable bands. */
/** [toAndroidAuto] closes the EQ and the settings page under it, straight back to Android Auto. */
/** [gm]: the Silverado EV's look ([Gm]); otherwise the Sierra's black, red-lamp one. */
class EqPanel(context: Context, private val k: Float, private val gm: Boolean, private val toAndroidAuto: () -> Unit) : FrameLayout(context) {
    private val s = Settings(context)
    private val eq = Equalizer.music
    private val bands = EqView(context, k, gm) { g -> eq.gains = g; save(CUSTOM) }
    private val presetViews = mutableMapOf<String, View>()
    private val powerClick = { eq.enabled = !eq.enabled; s.eqEnabled = eq.enabled; refresh() }
    private val adjustClick = { if (!driving()) { s.eqAdjust = !s.eqAdjust; refresh() } }
    private val power: View = if (gm) Gm.item(context, k, Gm.Icon.POWER, "EQ On", 40f, 92, powerClick) else icon(SettingsPanel.Glyph.EQ, onClick = powerClick)
    private val adjust: View = if (gm) Gm.item(context, k, Gm.Icon.PENCIL, "Adjust", 40f, 92, adjustClick) else icon(SettingsPanel.Glyph.EDIT, onClick = adjustClick)
    // Sierra: the lights' colours, one tap to the next (Classic, Rainbow, Red, Ice); a white light on top shows which.
    private val colors = StepButton(context, k, COLORS.size).apply {
        Lamp.style(this, k, 18 * k)
        setOnClickListener { if (!driving()) { s.eqColors = (s.eqColors + 1) % COLORS.size; bands.colors = s.eqColors; refresh() } }
    }
    // Sierra: the crossover. Each tap cuts the bass below the next step (Equalizer.CUTS), then off; its red lamp is on while it cuts.
    private val crossover = StepButton(context, k, Equalizer.CUTS.size - 1).apply {
        Lamp.style(this, k, 18 * k, momentary = false)
        setOnClickListener {
            s.eqCut = Equalizer.CUTS[(Equalizer.CUTS.indexOf(eq.cutHz) + 1) % Equalizer.CUTS.size]; eq.cutHz = s.eqCut; hear()
        }
        // Press and hold: straight to off.
        setOnLongClickListener { s.eqCut = 0; eq.cutHz = 0; performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); refresh(); true }
    }
    // Sierra: mono bass on/off.
    private val mono = StepButton(context, k, 0).apply {
        label = "Mono"; sub = "bass"
        Lamp.style(this, k, 18 * k, momentary = false)
        setOnClickListener { s.eqMono = !eq.monoBass; eq.monoBass = s.eqMono; hear() }
    }
    // Sierra: Even volume on/off. Works with the EQ on or off, so it doesn't switch the EQ on.
    private val even = StepButton(context, k, 0).apply {
        label = "Even"; sub = "volume"
        Lamp.style(this, k, 18 * k, momentary = false)
        setOnClickListener { s.eqLevel = !eq.level; eq.level = s.eqLevel; refresh() }
    }
    private val aa: View = if (gm) Gm.item(context, k, Gm.Icon.AA, "Android Auto", 40f, 92) { toAndroidAuto() } else icon(SettingsPanel.Glyph.AA) { toAndroidAuto() }  // Sierra: its red lamp is on while Android Auto is connected
    private val hint = text(26f, MUTED)
    private val back = GearView(context).apply {
        contentDescription = "Settings"; setPadding(px(37), px(22), px(37), px(30))
        Lamp.style(this, k, px(20).toFloat()); setOnClickListener { close() }
    }
    private val slots: List<View> = (1..SLOTS).map { n ->
        (if (gm) Gm.item(context, k, null, "Custom $n", 44f) { load(n) }
        else Lamp.button(context, k, "Custom $n", 27f, 18f, momentary = false) { load(n) }.apply { minWidth = 0; setPadding(0, 0, 0, px(6)); (background as LampDrawable).strip = false })
            .apply {
                // Silverado: press and hold saves. Sierra: hold [HOLD_MS] while the top lights fill left to right (below);
                // a long click still saves for TalkBack. Driving: load only, no saving.
                setOnLongClickListener { if (!gm && (driving() || !talkBack())) false else { store(n, this); true } }
                (background as? LampDrawable)?.touch = { e -> holdTouch(n, this, e) }
            }
    }
    /** Sierra: the Custom being held to save (0 none) and when the hold began; while set, [pulse] leaves its lights alone. */
    private var holding = 0
    private var holdFrom = 0L
    /** The top lights all lit, in the visualizer's colours, from the last [pulse]: what a hold fills and a save blinks. */
    private var fullRow = IntArray(LIGHTS) { LampDrawable.TOP_OFF }
    private val offRow = IntArray(LIGHTS) { LampDrawable.TOP_OFF }

    private fun talkBack() = (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager).isTouchExplorationEnabled

    private fun holdTouch(n: Int, button: View, e: MotionEvent) {
        val d = button.background as LampDrawable
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (!driving() && !talkBack()) {
                holding = n; holdFrom = android.os.SystemClock.uptimeMillis()
                val fill = object : Runnable {
                    override fun run() {
                        if (holding != n) return
                        val f = (android.os.SystemClock.uptimeMillis() - holdFrom) / HOLD_MS.toFloat()
                        val count = (f * LIGHTS).toInt()
                        d.top = IntArray(LIGHTS) { j -> if (j < count) fullRow[j] else LampDrawable.TOP_OFF }
                        if (f >= 1f) store(n, button) else button.postDelayed(this, 40)
                    }
                }
                d.top = offRow; button.postDelayed(fill, 40)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (holding == n && android.os.SystemClock.uptimeMillis() - holdFrom < HOLD_MS) holding = 0  // let go early: no save
        }
    }

    init {
        setBackgroundColor(BLACK)
        isClickable = true
        visibility = GONE
        bands.colors = if (gm) 0 else s.eqColors
        if (gm) buildGm() else buildSierra()
        bands.onPulse = ::pulse
    }

    /**
     * Sierra: a row of top lights on the chosen preset or Custom: the 500 Hz
     * column laid on its side, filling left to right in that column's colours, dulled as if under black film. The first
     * light stays on so you can see which is on with no music. Called each time the meter draws.
     */
    private fun pulse(level: Float, colorAt: (Int) -> Int) {
        val per = SEGMENTS / LIGHTS
        val litSeg = (level.coerceIn(0f, 1f) * SEGMENTS).roundToInt()
        val film = if (eq.enabled) 0.45f else 0.25f
        fun dull(c: Int) = android.graphics.Color.rgb(((c shr 16 and 0xFF) * film).toInt(), ((c shr 8 and 0xFF) * film).toInt(), ((c and 0xFF) * film).toInt())
        val lit = IntArray(LIGHTS) { j -> if (j == 0 || litSeg > j * per) dull(colorAt(j * per + per - 1)) else LampDrawable.TOP_OFF }
        val off = IntArray(LIGHTS) { LampDrawable.TOP_OFF }
        val current = s.eqPreset
        // The chosen one also keeps its outline bright: under the black film the top lights alone were hard to see at a glance.
        fun top(v: View, on: Boolean) { (v.background as? LampDrawable)?.apply { top = if (on) lit else off; (if (on) OUTLINE else OUTLINE_DULL).let { if (outline != it) outline = it } } }
        presetViews.forEach { (name, v) -> top(v, name == current) }
        fullRow = IntArray(LIGHTS) { j -> dull(colorAt(j * per + per - 1)) }
        slots.forEachIndexed { i, v -> if (holding != i + 1) top(v, current == "Custom ${i + 1}") }
        (aa.background as? LampDrawable)?.on = BridgeService.instance?.video != null  // checked each frame: connects and drops show at once
    }

    /** The Silverado's equalizer: GM launcher items on top, presets as words with the blue dash, glowing bands. */
    private fun buildGm() {
        background = Gm.Glass()
        hint.setTextColor(Gm.DIM); hint.setTextSize(TypedValue.COMPLEX_UNIT_PX, 32f * k)
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(70), px(36), px(70), px(30))
            addView(LinearLayout(context).apply {
                gravity = Gravity.BOTTOM
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Gm.text(context, k, 34f, Gm.DIM).apply { text = "SOUND"; letterSpacing = 0.2f })
                    addView(Gm.text(context, k, 92f, weight = Fonts.LIGHT).apply { text = "Equalizer" })
                }, LinearLayout.LayoutParams(0, -2, 1f))
                for (v in listOf(power, adjust, aa, Gm.item(context, k, Gm.Icon.GEAR, "Settings", 40f, 92) { close() }))
                    addView(v, LinearLayout.LayoutParams(px(320), -2))
            })
            addView(LinearLayout(context).apply {
                gravity = Gravity.TOP  // preset and Custom names on one line; Custom's Saved/Empty hangs below
                Equalizer.PRESETS.forEach { (name, gains) ->
                    val b = Gm.item(context, k, null, name, 44f) { eq.gains = gains; bands.gains = gains.copyOf(); save(name) }
                    presetViews[name] = b
                    addView(b, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = px(40) })
                }
                addView(View(context).apply { setBackgroundColor(Gm.RULE) }, LinearLayout.LayoutParams(px(2), px(70)).apply { topMargin = px(20); marginEnd = px(54) })
                slots.forEach { addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = px(40) }) }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14) })
            addView(View(context).apply { setBackgroundColor(Gm.RULE) }, LinearLayout.LayoutParams(-1, px(2)))
            addView(bands, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(10) })
            addView(hint, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
        }
        addView(page, LayoutParams(-1, -1))
    }

    private fun buildSierra() {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(64), px(90), px(64), px(40))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(26f, MUTED).apply { text = "SOUND"; letterSpacing = 0.25f })
                    addView(text(64f, light = true).apply { text = "Equalizer" })
                }, LinearLayout.LayoutParams(0, -2, 1f))
                // Android Auto (nearest the driver), EQ on/off, the pencil (shows or hides the fader caps in Park; while
                // driving they're always hidden), light colours, the crossover, mono bass, even volume, then the gear back to settings.
                addView(aa, LinearLayout.LayoutParams(px(150), px(110)).apply { marginEnd = px(22) })
                addView(power, LinearLayout.LayoutParams(px(150), px(110)))
                addView(adjust, LinearLayout.LayoutParams(px(150), px(110)).apply { marginStart = px(22) })
                addView(colors, LinearLayout.LayoutParams(px(190), px(110)).apply { marginStart = px(22) })
                addView(crossover, LinearLayout.LayoutParams(px(190), px(110)).apply { marginStart = px(22) })
                addView(mono, LinearLayout.LayoutParams(px(150), px(110)).apply { marginStart = px(22) })
                addView(even, LinearLayout.LayoutParams(px(150), px(110)).apply { marginStart = px(22) })
                // Back to settings: a gear, last in the row.
                addView(back, LinearLayout.LayoutParams(px(150), px(110)).apply { marginStart = px(22) })
            })
            addView(text(26f, MUTED).apply { text = "PRESETS"; letterSpacing = 0.22f }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(48); bottomMargin = px(18) })
            addView(LinearLayout(context).apply {
                // The owner's saved curves first (nearest the driver), like the truck's radio favorites: tap to load, press and hold to save.
                slots.forEach { addView(it, LinearLayout.LayoutParams(0, px(100), 1f).apply { marginEnd = px(16) }) }
                // A dragged band is "Custom": no preset stays lit.
                Equalizer.PRESETS.forEachIndexed { i, (name, gains) ->
                    val b = Lamp.button(context, k, name, 27f, 18f, momentary = false) { eq.gains = gains; bands.gains = gains.copyOf(); save(name) }.apply { minWidth = 0; setPadding(0, 0, 0, px(6)) }
                    presetViews[name] = b; (b.background as LampDrawable).strip = false
                    addView(b, LinearLayout.LayoutParams(0, px(100), 1f).apply { if (i > 0) marginStart = px(16) })
                }
            })
            addView(bands.apply { background = TruckBar.chamfer(BLACK, OUTLINE_DULL, px(40).toFloat()) },
                LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(40) })
            addView(hint, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(24) })
        }
        addView(page, LayoutParams(-1, -1))
        Lamp.film(page)  // dulled lamps and outlines, the EQ frame included
    }

    /** The app left the screen or came back: meter only while the page can be seen (it costs the audio thread). */
    fun shown(visible: Boolean) { eq.metering = visible && visibility == VISIBLE; if (eq.metering) bands.invalidate() }

    fun open() { eq.metering = true; bands.gains = eq.gains.copyOf(); refresh(); visibility = VISIBLE; bands.invalidate() }

    /** Called after the page closes, so settings can update its Equalizer light. */
    var onClosed: (() -> Unit)? = null

    /** True if the page was open. */
    fun close(): Boolean = (visibility == VISIBLE).also { if (it) { visibility = GONE; eq.metering = false; onClosed?.invoke() } }

    private fun save(preset: String) {
        s.eqGains = Equalizer.encode(eq.gains); s.eqPreset = preset
        if (!eq.enabled) { eq.enabled = true; s.eqEnabled = true }  // touching the EQ means you want to hear it
        refresh()
    }

    /** The crossover or mono bass changed: like [save], touching it means you want to hear the EQ. */
    private fun hear() {
        if (!eq.enabled) { eq.enabled = true; s.eqEnabled = true }
        refresh()
    }

    /** An empty slot is Flat until something is saved into it. */
    private fun load(n: Int) {
        val g = s.eqSlot(n)?.let(Equalizer::decode) ?: FloatArray(Equalizer.BANDS.size)
        eq.gains = g; bands.gains = g.copyOf(); save("Custom $n")
    }

    /** Press and hold: saves the curve you hear now, and says so with a buzz, a chime and the slot's light blinking. */
    private fun store(n: Int, button: View) {
        s.setEqSlot(n, Equalizer.encode(eq.gains)); save("Custom $n")
        button.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        runCatching {  // a short two-note "done"; a busy audio stream just means no chime
            val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 70)
            tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 220)
            postDelayed({ tone.release() }, 400)
        }
        val d = button.background as? LampDrawable
        if (d == null) { for (i in 1..4) postDelayed({ Lamp.lit(button, i % 2 == 0) }, i * 120L); return }  // Silverado: blink the dash
        holding = n  // Sierra: blink all the top lights (off, on, ...), then the music runs them again
        for (i in 1..6) postDelayed({ d.top = if (i % 2 == 0) fullRow else offRow; if (i == 6) holding = 0 }, i * 150L)
    }

    private fun driving() = BridgeService.instance?.moving != false  // unknown counts as driving

    /** Also called when the truck starts or stops moving. */
    fun refresh() {
        val current = s.eqPreset
        presetViews.forEach { (name, v) -> Lamp.lit(v, name == current, lamp = false) }
        slots.forEachIndexed { i, b ->
            val n = i + 1; val empty = s.eqSlot(n) == null
            Lamp.lit(b, current == "Custom $n", lamp = false)
            if (b is Gm.Item) { b.sub.text = if (empty) "Empty" else "Saved"; b.sub.visibility = VISIBLE }
            else (b as TextView).setTextColor(if (empty) MUTED else WHITE)
            b.contentDescription = "Custom $n, " + if (empty) "empty (flat). Press and hold to save the current curve here." else "saved. Press and hold to save the current curve here instead."
        }
        colors.lit = s.eqColors % COLORS.size; colors.label = COLORS[colors.lit]; colors.contentDescription = "Light colours: ${colors.label}. Tap for the next."
        val cut = eq.cutHz
        crossover.sign = cut == 0; crossover.label = "$cut Hz"; crossover.lit = Equalizer.CUTS.indexOf(cut) - 1; Lamp.lit(crossover, cut > 0)
        crossover.contentDescription = "Crossover, " + (if (cut > 0) "cutting the bass below $cut hertz" else "off") + ". Tap for the next, press and hold for off."
        Lamp.lit(even, eq.level); even.contentDescription = "Even volume, ${if (eq.level) "on" else "off"}"
        Lamp.lit(mono, eq.monoBass); mono.contentDescription = "Mono bass, ${if (eq.monoBass) "on" else "off"}"
        bands.cutHz = cut; bands.mono = eq.monoBass
        Lamp.lit(power, eq.enabled); power.contentDescription = "Equalizer ${if (eq.enabled) "on" else "off"}"
        val running = BridgeService.instance?.video != null  // Android Auto's badge: blue while it runs, grey when not
        ((aa as? FrameLayout)?.getChildAt(0) as? SettingsPanel.GlyphView)?.running = running
        if (!gm) Lamp.lit(aa, running)
        aa.contentDescription = "Android Auto, ${if (running) "running" else "not connected"}"
        val shown = s.eqAdjust && !driving()
        Lamp.lit(adjust, shown); adjust.alpha = if (driving()) 0.4f else 1f
        adjust.isEnabled = !driving()  // while driving: no press spring, no click sound, nothing happens (a disabled view gets no touches)
        adjust.contentDescription = if (driving()) "Edit bands, parked only" else "Edit bands, ${if (shown) "shown" else "hidden"}"
        // Sierra while driving: only the presets, Custom 1–3 (load, not save) and Android Auto answer a tap.
        val lock = !gm && driving()
        listOf(colors, power, crossover, mono, even, back).forEach { it.isEnabled = !lock; it.alpha = if (lock) 0.4f else 1f }
        hint.text = when {
            lock -> "Driving: presets and Custom only. Park the truck for the rest."
            driving() -> "Park the truck to adjust the bands."
            !shown -> "Tap the pencil to show the bands."
            else -> "Drag a band up or down. Changes music only; for the cleanest sound, keep the truck's own Bass, Mid and Treble centered."
        }
        bands.adjust = shown; bands.dim = !eq.enabled; bands.invalidate()
    }

    /** A lamp button with just a picture, like the gear. */
    private fun icon(glyph: SettingsPanel.Glyph, momentary: Boolean = false, onClick: () -> Unit) = FrameLayout(context).apply {
        addView(SettingsPanel.GlyphView(context, glyph), LayoutParams(px(60), px(60), Gravity.CENTER).apply { bottomMargin = px(6) })
        Lamp.style(this, k, px(20).toFloat(), momentary); setOnClickListener { onClick() }
    }

    private fun px(v: Int) = (v * k).roundToInt()

    private fun text(size: Float, color: Int = WHITE, light: Boolean = false) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k); setTextColor(color)
        typeface = Fonts.of(context, if (light) Fonts.LIGHT else Fonts.REGULAR)
    }

    /**
     * A Sierra top-row button: a word (or the crossover sign) in the middle, [count] small white lights along
     * the top with the [lit] one on, and the lamp background given by [Lamp.style].
     */
    private class StepButton(c: Context, private val k: Float, private val count: Int) : View(c) {
        var label = ""; set(v) { field = v; invalidate() }
        /** A smaller second line under [label]. */
        var sub = ""; set(v) { field = v; invalidate() }
        var lit = -1; set(v) { field = v; invalidate() }
        /** The crossover sign (a falling and a rising line crossing) instead of [label]. */
        var sign = false; set(v) { field = v; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.of(c); textAlign = Paint.Align.CENTER }
        private val r = RectF()
        private val curve = Path()

        override fun onDraw(c: Canvas) {
            val cx = width / 2f
            p.style = Paint.Style.FILL
            val gap = 22 * k; val w = 14 * k
            for (i in 0 until count) {
                val x = cx - ((count - 1) * gap + w) / 2 + i * gap
                if (i == lit) { p.color = 0x40FFFFFF; r.set(x - 3 * k, 11 * k, x + w + 3 * k, 22 * k); c.drawRoundRect(r, 5 * k, 5 * k, p) }  // soft glow
                p.color = if (i == lit) WHITE else 0xFF2A2D31.toInt()
                r.set(x, 14 * k, x + w, 19 * k); c.drawRoundRect(r, 2.5f * k, 2.5f * k, p)
            }
            p.color = WHITE
            if (sign) {
                val u = 1.35f * k; val x0 = cx - 24 * u; val y0 = 27 * k
                curve.reset()
                curve.moveTo(x0 + 2 * u, y0 + 12 * u); curve.lineTo(x0 + 16 * u, y0 + 12 * u)
                curve.cubicTo(x0 + 24 * u, y0 + 12 * u, x0 + 28 * u, y0 + 28 * u, x0 + 38 * u, y0 + 40 * u)
                curve.moveTo(x0 + 10 * u, y0 + 40 * u)
                curve.cubicTo(x0 + 20 * u, y0 + 28 * u, x0 + 24 * u, y0 + 12 * u, x0 + 32 * u, y0 + 12 * u); curve.lineTo(x0 + 46 * u, y0 + 12 * u)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.6f * u; p.strokeCap = Paint.Cap.ROUND
                c.drawPath(curve, p)
            } else if (sub.isEmpty()) {
                p.textSize = 25 * k; c.drawText(label, cx, 68 * k, p)
            } else {
                p.textSize = 25 * k; c.drawText(label, cx, 58 * k, p)
                p.color = MUTED; p.textSize = 19 * k; c.drawText(sub, cx, 82 * k, p)
            }
        }
    }

    /** A settings gear, white: eight teeth around a ring. */
    class GearView(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val tooth = RectF()
        override fun onDraw(c: Canvas) {
            val w = width - paddingLeft - paddingRight; val h = height - paddingTop - paddingBottom
            val r = minOf(w, h) / 2f; val cx = paddingLeft + w / 2f; val cy = paddingTop + h / 2f
            p.style = Paint.Style.FILL; p.color = WHITE
            tooth.set(cx - r * 0.17f, cy - r, cx + r * 0.17f, cy - r * 0.5f)
            for (i in 0 until 8) { c.save(); c.rotate(i * 45f, cx, cy); c.drawRoundRect(tooth, r * 0.06f, r * 0.06f, p); c.restore() }
            c.drawCircle(cx, cy, r * 0.74f, p)
            p.color = BLACK; c.drawCircle(cx, cy, r * 0.32f, p)
        }
    }

    /** All 10 bands in one view: grid, LED lights, a fader cap per band and dB values; drag to set. */
    private class EqView(c: Context, private val k: Float, private val gm: Boolean, private val onChange: (FloatArray) -> Unit) : View(c) {
        var gains = FloatArray(Equalizer.BANDS.size)
            set(v) { field = v; invalidate() }
        var dim = false
        /** Sierra: the crossover point (0 off) and mono bass, marked on the bands. */
        var cutHz = 0
        var mono = false
        private val dash by lazy { android.graphics.DashPathEffect(floatArrayOf(14 * k, 10 * k), 0f) }
        /** False: only the lights, no fader caps or values, and dragging does nothing. */
        var adjust = true
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val top get() = 110f * k
        private val bottom get() = height - 110f * k
        private val left get() = 150f * k
        private val right get() = width - 60f * k
        private fun x(i: Int) = left + (right - left) * (i + 0.5f) / gains.size
        /** Where [hz] falls between the band columns (log scale), for the crossover marks. */
        private fun xAt(hz: Double): Float {
            val b = Equalizer.BANDS; var i = 0
            while (i < b.size - 2 && hz > b[i + 1]) i++
            val f = i + kotlin.math.ln(hz / b[i]) / kotlin.math.ln(b[i + 1] / b[i])
            return left + (right - left) * (f.toFloat() + 0.5f) / gains.size
        }
        private fun y(db: Float) = top + (bottom - top) * (Equalizer.MAX_DB - db) / (2 * Equalizer.MAX_DB)

        override fun onDraw(c: Canvas) {
            p.typeface = face
            if (gm) return drawGm(c)
            // grid: +12, +6, 0, -6, -12 dB
            for ((n, db) in GRID.withIndex()) {
                p.style = Paint.Style.STROKE; p.strokeWidth = if (db == 0f) 2.5f * k else 1.5f * k
                p.color = if (db == 0f) 0xFF5F6368.toInt() else 0xFF2A2D31.toInt()
                c.drawLine(left, y(db), right, y(db), p)
                p.style = Paint.Style.FILL; p.color = MUTED; p.textSize = 24f * k; p.textAlign = Paint.Align.RIGHT
                c.drawText(GRID_TEXT[n], left - 24f * k, y(db) + 8f * k, p)
            }
            val cutX = if (cutHz > 0) xAt(cutHz.toDouble()) else left
            val monoX = xAt(Equalizer.MONO_HZ)
            p.style = Paint.Style.FILL
            if (mono) { p.color = 0x14FFFFFF; c.drawRect(cutX, top, monoX, bottom, p) }  // the part left and right share
            if (cutHz > 0) { p.color = 0x22FF2B3C; c.drawRect(left, top, cutX, bottom, p) }  // the part that is cut
            meter(c)
            p.textSize = 24f * k
            if (mono) { p.color = MUTED; p.textAlign = Paint.Align.CENTER; c.drawText("L+R", (cutX + monoX) / 2, top - 8f * k, p) }
            if (cutHz > 0) {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3f * k; p.color = LED_RED; p.pathEffect = dash
                c.drawLine(cutX, top, cutX, bottom, p)
                p.pathEffect = null; p.style = Paint.Style.FILL; p.textAlign = Paint.Align.LEFT
                c.drawText("$cutHz Hz", cutX + 10f * k, top + 28f * k, p)
            }
            p.style = Paint.Style.FILL; p.color = MUTED; p.textSize = 28f * k; p.textAlign = Paint.Align.CENTER
            for (i in gains.indices) c.drawText(Equalizer.LABELS[i], x(i), bottom + 64f * k, p)
            p.textSize = 22f * k; p.textAlign = Paint.Align.RIGHT; c.drawText("Hz", right, bottom + 100f * k, p)
            if (!adjust) return
            // knobs, values, labels
            for (i in gains.indices) {
                cap(c, x(i), y(gains[i]))
                p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER
                p.color = WHITE; p.textSize = 30f * k
                val g = gains[i]
                if (valueOf[i] != g) { valueOf[i] = g; valueText[i] = if (g > 0) "+${fmt(g)}" else fmt(g) }
                c.drawText(valueText[i], x(i), top - 44f * k, p)
            }
        }

        /** Silverado: a faint zero line, thin white rails, the music as a soft blue glow, white knobs ringed in blue. */
        private fun drawGm(c: Canvas) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * k; p.color = 0x24FFFFFF
            c.drawLine(left, y(0f), right, y(0f), p)
            p.style = Paint.Style.FILL; p.color = Gm.DIM; p.textSize = 26f * k; p.textAlign = Paint.Align.RIGHT
            for (n in GM_SCALE.indices) c.drawText(GM_SCALE[n], left - 24f * k, y(GM_SCALE_DB[n]) + 9f * k, p)
            for (i in gains.indices) { p.color = 0x38FFFFFF; c.drawRect(x(i) - 1f * k, top, x(i) + 1f * k, bottom, p) }
            val heard = levels()
            val half = 36f * k
            val shader = if (dim) glowDim else glowOn
            for (i in gains.indices) {
                val h = (bottom - top) * shown[i]
                if (h < 1f) continue
                glowAt.setScale(1f, -h); glowAt.postTranslate(0f, bottom); shader.setLocalMatrix(glowAt)  // 0..1 stretched over this bar
                p.shader = shader
                c.drawRoundRect(x(i) - half, bottom - h, x(i) + half, bottom, 8f * k, 8f * k, p)
                p.shader = null
            }
            p.color = Gm.DIM; p.textSize = 32f * k; p.textAlign = Paint.Align.CENTER
            for (i in gains.indices) c.drawText(Equalizer.LABELS[i], x(i), bottom + 64f * k, p)
            schedule(heard)
            if (!adjust) return
            for (i in gains.indices) {
                val cx = x(i); val cy = y(gains[i]); val r = 34f * k
                p.color = Gm.BLUE; c.drawCircle(cx, cy, r + 6f * k, p)
                p.color = 0xFF0A1830.toInt(); c.drawCircle(cx, cy, r + 2f * k, p)
                p.color = if (dim) 0xFFB8C2D0.toInt() else Gm.WHITE; c.drawCircle(cx, cy, r - 2f * k, p)
                val g = gains[i]
                if (valueOf[i] != g) { valueOf[i] = g; valueText[i] = if (g > 0) "+${fmt(g)}" else fmt(g) }
                p.color = Gm.WHITE; p.textSize = 34f * k; c.drawText(valueText[i], cx, top - 40f * k, p)
            }
        }

        // Made once, not per bar per frame: a 0..1 gradient, moved and stretched over each bar.
        private fun glow(a: Float) = android.graphics.LinearGradient(0f, 0f, 0f, 1f,
            intArrayOf(0x003D8BFF, ((0x55 * a).toInt() shl 24) or 0x3D8BFF, ((0x88 * a).toInt() shl 24) or 0x8FC0FF), floatArrayOf(0f, 0.4f, 1f), android.graphics.Shader.TileMode.CLAMP)
        private val glowOn = glow(1f); private val glowDim = glow(0.45f)
        private val glowAt = android.graphics.Matrix()

        /** Updates [shown] from what the speakers play: jumps up with the music, falls back slowly. Null: nothing playing. */
        private fun levels(): FloatArray? {
            val eq = Equalizer.music
            val heard = if (eq.metering) eq.levelsHeard(System.nanoTime()) else null
            for (i in gains.indices) { val t = heard?.get(i) ?: 0f; shown[i] = if (t > shown[i]) t else shown[i] * 0.88f }
            return heard
        }

        private fun schedule(heard: FloatArray?) {
            removeCallbacks(tick)
            val idle = heard == null && shown.all { it < 0.01f }
            if (Equalizer.music.metering) postDelayed(tick, if (idle) 250L else 33L)
        }

        /** What each column shows; jumps up with the music and falls back slowly, like a stereo's lights. */
        private val shown = FloatArray(Equalizer.BANDS.size)
        /** Sierra: each column's peak line, held [PEAK_HOLD_MS] at the loudest point, then drifting down; and when it was set. */
        private val peak = FloatArray(Equalizer.BANDS.size)
        private val peakAt = LongArray(Equalizer.BANDS.size)
        private var lastDraw = 0L
        /** Sierra: told the 500 Hz column's level (0..1) and its light colours (by light, 0 at the bottom), each time the meter draws. */
        var onPulse: ((Float, (Int) -> Int) -> Unit)? = null
        /** The lights' colours ([COLORS]); always Classic on the Silverado. */
        var colors = 0
            set(v) { field = v; invalidate() }
        private val seg = RectF(); private val halo = RectF()
        private val tick = Runnable { invalidate() }
        // Made once, not 30 times a second: the meter redraws the whole view.
        private val face = Fonts.of(context)
        private val valueText = Array(Equalizer.BANDS.size) { "" }
        private val valueOf = FloatArray(Equalizer.BANDS.size) { Float.NaN }

        /** Each band's track is a column of LED lights: green, then yellow, then red at the top. */
        private fun meter(c: Canvas) {
            val eq = Equalizer.music
            val heard = if (eq.metering) eq.levelsHeard(System.nanoTime()) else null  // null: music stopped, let them fall
            val segH = (bottom - top) / SEGMENTS
            val half = (right - left) / gains.size * 0.165f  // 0.8: half as wide as 0.7
            p.style = Paint.Style.FILL
            val now = android.os.SystemClock.uptimeMillis()
            val dt = now - lastDraw; lastDraw = now
            if (dt > 1000) peak.fill(0f)  // the page was closed: no peak lines left over from last time
            val fall = PEAK_FALL_PER_S * dt.coerceAtMost(250) / 1000f  // by time, not frames, so it falls the same at any frame rate
            for (i in gains.indices) {
                val target = heard?.get(i) ?: 0f
                shown[i] = if (target > shown[i]) target else shown[i] * 0.88f
                val lit = (shown[i] * SEGMENTS).roundToInt()
                if (shown[i] >= peak[i]) { peak[i] = shown[i]; peakAt[i] = now }
                else if (now - peakAt[i] > PEAK_HOLD_MS) peak[i] = maxOf(shown[i], peak[i] - fall)
                for (n in 0 until SEGMENTS) {
                    seg.set(x(i) - half, bottom - (n + 1) * segH + 4 * k, x(i) + half, bottom - n * segH - 4 * k)
                    if (n >= lit) { p.color = LED_OFF; c.drawRoundRect(seg, 3 * k, 3 * k, p); continue }
                    val led = color(i, n)
                    val a = if (dim) 0x33 else 0x66  // the owner's level: softer than full; EQ off dims them further
                    halo.set(seg.left - 5 * k, seg.top - 5 * k, seg.right + 5 * k, seg.bottom + 5 * k)
                    p.color = (led and 0xFFFFFF) or ((a / 5) shl 24); c.drawRoundRect(halo, 8 * k, 8 * k, p)  // soft glow
                    p.color = (led and 0xFFFFFF) or (a shl 24); c.drawRoundRect(seg, 3 * k, 3 * k, p)
                }
                // Sierra: a thin line at the column's peak, in the colour of the light it sits on.
                val pk = (peak[i] * SEGMENTS).roundToInt()
                if (pk > 0) {
                    val y = bottom - pk * segH + 4 * k
                    seg.set(x(i) - half, y - 3 * k, x(i) + half, y + 1 * k)
                    p.color = (color(i, pk - 1) and 0xFFFFFF) or ((if (dim) 0x66 else 0xDD) shl 24); c.drawRect(seg, p)
                }
            }
            val mid = Equalizer.LABELS.indexOf("500")
            onPulse?.invoke(shown[mid]) { n -> color(mid, n) }
            removeCallbacks(tick)
            // ~30 fps while lights move; 4 a second when no music plays and all are dark (just watching for music to start).
            val idle = heard == null && shown.all { it < 0.01f } && peak.all { it < 0.01f }  // peak lines still falling: keep 30 fps
            if (eq.metering) postDelayed(tick, if (idle) 250L else 33L)  // only while the EQ page is open; one pending redraw, never a pile-up
        }

        /** Light [n] (0 at the bottom) of column [i] in the chosen colours. */
        private fun color(i: Int, n: Int): Int = when (colors) {
            1 -> android.graphics.Color.HSVToColor(floatArrayOf(270f * i / (gains.size - 1), 0.85f, 1f))  // bass red to treble violet
            2 -> LED_RED
            3 -> LED_ICE
            // 10 green, 5 yellow, 3 red (the owner's split). Sierra only: the Silverado draws its own glow (drawGm).
            else -> when { n >= SEGMENTS - 3 -> LED_RED; n >= SEGMENTS - 8 -> LED_YELLOW; else -> LED_GREEN }
        }

        // The knob (design C, "Ribbed"): a black fader cap with fine vertical ribs that catch the light only at their
        // tops, so it reads as black metal rather than grey, and a short dull red slit in the middle. No line joins the bands.
        private val capBody = Path(); private var capFor = 0
        private fun cap(c: Canvas, cx: Float, cy: Float) {
            val w = 119f * k; val h = 34f * k; val u = w / 64  // the design is drawn on a 64-wide cap
            if (capFor != width) {  // the outline in the cap's own coordinates, made once per size
                capFor = width
                val cut = h * 0.16f
                capBody.reset(); capBody.moveTo(-w / 2 + cut, -h / 2); capBody.lineTo(w / 2 - cut, -h / 2); capBody.lineTo(w / 2, -h / 2 + cut)
                capBody.lineTo(w / 2, h / 2 - cut); capBody.lineTo(w / 2 - cut, h / 2); capBody.lineTo(-w / 2 + cut, h / 2)
                capBody.lineTo(-w / 2, h / 2 - cut); capBody.lineTo(-w / 2, -h / 2 + cut); capBody.close()
            }
            c.save(); c.translate(cx, cy)
            p.style = Paint.Style.FILL; p.color = BLACK; c.drawPath(capBody, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1f * u; p.color = 0xFF262626.toInt(); c.drawPath(capBody, p)
            p.strokeWidth = 1.2f * u
            for (i in -7..7) {
                if (kotlin.math.abs(i) < 3) continue  // room for the slit
                val rx = i * w / 16
                p.color = 0xFF1C1C1C.toInt(); c.drawLine(rx, -h * 0.34f, rx, h * 0.34f, p)
                p.color = 0xFF3C3C3C.toInt(); c.drawLine(rx, -h * 0.34f, rx, -h * 0.22f, p)  // only the rib's top catches the light
            }
            p.style = Paint.Style.FILL
            p.color = 0xFF050000.toInt(); c.drawRoundRect(-w * 0.14f, -h * 0.1f, w * 0.14f, h * 0.1f, h * 0.1f, h * 0.1f, p)
            p.color = if (dim) 0x666E1A13 else 0xFF6E1A13.toInt()  // dull red; dimmer still while the EQ is off
            c.drawRoundRect(-w * 0.12f, -h * 0.06f, w * 0.12f, h * 0.06f, h * 0.06f, h * 0.06f, p)
            c.restore()
        }

        private fun fmt(g: Float) = if (g == g.roundToInt().toFloat()) "${g.roundToInt()}" else "%.1f".format(g)

        @SuppressLint("ClickableViewAccessibility")  // a drag surface; each band is also described for TalkBack
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (!adjust) return false
            if (e.actionMasked !in setOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) return true
            val i = (((e.x - left) / (right - left)) * gains.size).toInt().coerceIn(0, gains.size - 1)
            val db = (Equalizer.MAX_DB - (e.y - top) / (bottom - top) * 2 * Equalizer.MAX_DB).coerceIn(-Equalizer.MAX_DB, Equalizer.MAX_DB)
            val snapped = (db * 2).roundToInt() / 2f  // half-dB steps
            if (snapped != gains[i]) {
                gains = gains.copyOf().also { it[i] = snapped }
                contentDescription = "Equalizer: " + gains.indices.joinToString { "${Equalizer.LABELS[it]} hertz ${fmt(gains[it])} dB" }
                onChange(gains)
            }
            parent.requestDisallowInterceptTouchEvent(true)
            return true
        }
    }

    private companion object {
        const val CUSTOM = "Custom"
        const val SLOTS = 3  // saved curves, after the presets
        // A stereo level meter's lights.
        const val SEGMENTS = 18
        const val HOLD_MS = 1200L  // Sierra: how long to hold a Custom to save into it
        const val LIGHTS = 6  // the top lights: 3 green, 2 yellow, 1 red on Classic
        const val LED_GREEN = 0xFF3CF05A.toInt()
        const val LED_YELLOW = 0xFFFFD21A.toInt()
        const val LED_RED = 0xFFFF2B3C.toInt()
        const val LED_OFF = 0xFF151816.toInt()
        const val LED_ICE = 0xFF7FD8FF.toInt()
        val COLORS = arrayOf("Classic", "Rainbow", "Red", "Ice")
        const val PEAK_HOLD_MS = 1500L
        const val PEAK_FALL_PER_S = 0.36f  // the 0.39-dev look: 0.012 a frame at 30 fps, top to bottom in about 3 s
        private val GRID = floatArrayOf(12f, 6f, 0f, -6f, -12f)  // dB lines
        private val GRID_TEXT = arrayOf("+12", "+6", "0", "-6", "-12")
        private val GM_SCALE = arrayOf("+12", "0", "−12")
        private val GM_SCALE_DB = floatArrayOf(12f, 0f, -12f)
    }
}
