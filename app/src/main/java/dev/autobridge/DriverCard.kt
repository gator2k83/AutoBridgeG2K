package dev.autobridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The card's words, worked out without any views (unit-tested). */
object CardText {
    /** Which of the truck's apps is the phone app playing: same name, ignoring case, spaces and marks, or one name inside the other. */
    fun sameApp(phoneApp: String, labels: List<String>): Int {
        fun plain(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        val want = plain(phoneApp).ifEmpty { return -1 }
        return labels.map(::plain).let { l -> l.indexOfFirst { it == want }.takeIf { it >= 0 } ?: l.indexOfFirst { minOf(it.length, want.length) >= 3 && (want in it || it in want) } }
    }

    /** "Trip 12.4 mi": one decimal under 100, whole after. */
    fun trip(meters: Float, miles: Boolean): String {
        val v = if (miles) meters / 1609.344f else meters / 1000f
        val n = if (v < 100) String.format(Locale.US, "%.1f", v.coerceAtLeast(0f)) else "${v.toInt()}"
        return "Trip $n ${if (miles) "mi" else "km"}"
    }

    /**
     * The battery % left on arriving: today's % less the share of the truck's own range the rest of the route uses
     * (the truck's range already reflects how it's being driven). Null without a route distance.
     */
    fun arriveBattery(percent: Int?, rangeM: Float?, destMeters: Int): Int? {
        if (percent == null || rangeM == null || rangeM <= 0f || destMeters < 0) return null
        return (percent * (1 - destMeters / rangeM)).roundToInt().coerceAtLeast(0)
    }

    /** While charging: "Charging · 11 kW" over "80% in 1 h 20 m". */
    fun charging(t: Truck, now: LocalTime): Pair<String, String> {
        val i = BatteryInfo.of(t, Truck.localeMiles(), now)
        val top = "Charging" + (i.power.takeIf { it != BatteryInfo.NONE }?.let { " · $it" } ?: "")
        val limit = t.chargeLimit?.roundToInt()
        val bottom = when {
            i.timeLeft == BatteryInfo.NONE -> limit?.let { "To $it%" } ?: ""
            limit != null -> "$limit% in ${i.timeLeft}"
            else -> "${i.timeLeft} left"
        }
        return top to bottom
    }
}

/**
 * The driver display's left column above GM's speed block, in GM's font: the battery (icon and %) and the time on top, then
 * now playing (cover, song, artist, how far in) or, while charging, the charging power and time to the limit,
 * with the app playing as an icon before the song's name (the truck's own copy of the app). Updated once a second.
 * No arrival time: with the map beside GM's block, Android Auto shows its own at the bottom of the map.
 */
class DriverCard(c: Context) : LinearLayout(c) {
    private val battery = label(Fonts.MEDIUM, WHITE)
    private val batteryIcon = BatteryIcon()
    private val clock = label(Fonts.MEDIUM, WHITE).apply { gravity = Gravity.END }
    private val art = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val song = label(Fonts.BOLD, WHITE)  // one line, "…" when long: a two-line title pushed the artist and bar down
    private val artist = label(Fonts.REGULAR, MUTED)
    private val progress = Progress(c)
    private val appIcon = ImageView(c)
    // The playing app's icon right before the song's name.
    private val titleRow = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; addView(appIcon); addView(song, LayoutParams(0, -2, 1f)) }
    private val words = LinearLayout(c).apply { orientation = VERTICAL; addView(titleRow); addView(artist); addView(progress) }
    private val mediaRow = LinearLayout(c).apply { gravity = Gravity.TOP; addView(art); addView(words, LayoutParams(0, -2, 1f)) }
    private val silverado = Settings.silverado(c.applicationContext)  // the main screen's shape, not the driver display's
    // While nothing is playing (no call, not charging): the next 5 hours' weather in the same place, over a faint sky.
    private val hourNames = List(5) { label(Fonts.MEDIUM, if (it == 0 && !silverado) WHITE else MUTED).apply { gravity = Gravity.CENTER } }
    private val hourIcons = List(5) { label(Fonts.REGULAR, WHITE).apply { gravity = Gravity.CENTER } }
    private val hourTemps = List(5) { label(Fonts.MEDIUM, WHITE).apply { gravity = Gravity.CENTER } }
    private val hourRain = List(5) { label(Fonts.MEDIUM, BLUE).apply { gravity = Gravity.CENTER } }
    private val forecast = LinearLayout(c).apply {
        for (i in 0 until 5) addView(LinearLayout(c).apply {
            orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            addView(hourNames[i]); addView(hourIcons[i]); addView(hourTemps[i]); addView(hourRain[i])
        }, LayoutParams(0, -2, 1f))
        visibility = GONE
    }
    private val sky = Sky()
    private val gap = View(c)  // keeps the song clear below GM's N, drawn over this column's top
    private val trip = label(Fonts.MEDIUM, WHITE)
    private val efficiency = label(Fonts.MEDIUM, WHITE)  // this trip's mi/kWh, on its own line above the trip
    private val arrive = label(Fonts.MEDIUM, WHITE).apply { gravity = Gravity.END }
    private val topRow = LinearLayout(c)
    private val tick = object : Runnable {
        override fun run() { refresh(); postDelayed(this, 1000) }
    }

    init {
        orientation = VERTICAL
        // Battery on the left (left of GM's N, where there's less room), the time on the right.
        addView(topRow.apply { gravity = Gravity.CENTER_VERTICAL; addView(battery, LayoutParams(0, -2, 1f)); addView(clock, LayoutParams(0, -2, 1f)) })
        addView(gap)
        addView(mediaRow)
        addView(forecast)
        addView(View(c), LayoutParams(1, 0, 1f))  // spare height
        // Along the bottom, just above GM's speed block: this trip's mi/kWh, then its miles and, on a route, the battery left on arriving.
        addView(efficiency)
        addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; addView(trip, LayoutParams(0, -2, 1f)); addView(arrive, LayoutParams(0, -2, 1f)) })
    }

    private fun label(weight: Int, color: Int, lines: Int = 1) = TextView(context).apply {
        typeface = Fonts.of(context, weight); setTextColor(color); maxLines = lines; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false
    }

    /** Everything sized from the card's height, so it scales with any driver display. */
    fun size(width: Int, height: Int) {
        val pad = height / 18
        // Half the usual margin on the right: the progress bar ends level with GM's block below. The top line keeps its place.
        setPadding(pad, pad / 2, pad / 2, pad / 2)
        topRow.layoutParams = LayoutParams(-1, -2).apply { marginEnd = pad / 2 }
        background = sky  // black, with a faint sky behind the weather
        fun px(v: TextView, f: Float) = v.setTextSize(TypedValue.COMPLEX_UNIT_PX, height * f)
        px(battery, 0.09f); px(clock, 0.10f)  // the battery a touch smaller, tucked into the corner
        hourNames.forEach { px(it, 0.07f) }; hourIcons.forEach { px(it, 0.11f) }; hourTemps.forEach { px(it, if (silverado) 0.07f else 0.08f) }; hourRain.forEach { px(it, 0.06f) }
        px(song, 0.12f); px(artist, 0.095f); px(trip, 0.085f); px(arrive, 0.085f); px(efficiency, 0.085f)
        val iconH = (height * 0.072f).toInt()
        batteryIcon.setBounds(0, 0, (iconH * 1.9f).toInt(), iconH)  // GM's proportions
        battery.setCompoundDrawables(batteryIcon, null, null, null); battery.compoundDrawablePadding = pad / 2
        gap.layoutParams = LayoutParams(1, (height * 0.11f).toInt() + 10)  // +10 px: now playing a little lower
        val appSide = (height * 0.12f).toInt()  // the height of the song's letters
        appIcon.layoutParams = LayoutParams(appSide, appSide).apply { marginEnd = pad / 2 }
        val side = (height * 0.36f).toInt()
        art.layoutParams = LayoutParams(side, side).apply { marginEnd = pad }
        progress.line = (height * 0.022f).coerceAtLeast(3f)
        progress.layoutParams = LayoutParams(-1, (height * 0.075f).toInt()).apply { topMargin = pad / 3 }  // room for the wave
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); tick.run() }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    private fun refresh() {
        val now = LocalTime.now()
        val h24 = android.text.format.DateFormat.is24HourFormat(context)
        val t = BridgeService.latestTruck
        clock.text = now.format(DateTimeFormatter.ofPattern(if (h24) "H:mm" else "h:mm a", Locale.US))
        battery.text = t.batteryPercent?.let { "$it%" } ?: ""
        battery.visibility = if (t.batteryPercent == null) INVISIBLE else VISIBLE
        val call = Call.now
        val showing = when {
            call != null -> { showCall(call); true }
            // While charging, music that plays wins the card; paused or no song shows the charging.
            t.charging && NowPlaying.latestState?.state != PlaybackState.STATE_PLAYING -> { showCharging(t, now); true }
            showSong() -> true
            t.charging -> { showCharging(t, now); true }
            else -> false
        }
        if (!showing) showWeather(t.miles ?: Truck.localeMiles())
        forecast.visibility = if (showing) GONE else VISIBLE
        sky.kind = if (showing || silverado) "" else Weather.sky(Weather.forecast)
        val miles = t.miles ?: Truck.localeMiles()
        // The odometer when the truck shares it, else the distance added up from the speed.
        val tr = Trip.now; val meters = tr.meters(t.odometerKm)
        trip.text = CardText.trip(meters, miles)
        efficiency.text = Trip.efficiency(tr.wh, meters, miles) ?: ""
        val r = ClusterNav.route
        val left = if (r.active) CardText.arriveBattery(t.batteryPercent, t.rangeM, r.destMeters) else null
        arrive.text = left?.let { "Arrive $it%" } ?: ""
    }

    /** The app playing, as the truck's own copy's icon; nothing when the truck doesn't have that app. */
    private fun showApp(name: String?) {
        val icon = name?.let { AppIcons.of(context, it) }
        appIcon.setImageDrawable(icon); appIcon.visibility = if (icon == null) GONE else VISIBLE
    }

    private fun showCharging(t: Truck, now: LocalTime) {
        val (top, bottom) = CardText.charging(t, now)
        art.visibility = GONE
        song.text = top; artist.text = bottom
        progress.set(t.batteryPercent?.div(100f) ?: 0f, t.chargeLimit?.div(100f), wavy = false, moving = false)
        progress.visibility = VISIBLE
        mediaRow.visibility = VISIBLE; mediaRow.alpha = 1f
        showApp(null)
    }

    /** On a call, in place of the music: the caller's photo (when the phone sends one), name, and how long or "Incoming call". */
    private fun showCall(call: Call.Now) {
        art.setImageBitmap(call.photo); art.visibility = if (call.photo == null) GONE else VISIBLE
        song.text = call.name
        artist.text = Call.line(call.state, (SystemClock.elapsedRealtime() - call.since) / 1000)
        progress.visibility = INVISIBLE
        mediaRow.visibility = VISIBLE; mediaRow.alpha = 1f
        showApp(null)
    }

    /** Nothing playing (Sierra; Silverado: nothing played yet): the next 5 hours, fetched now and then (Weather). Blank until the first forecast arrives. */
    private fun showWeather(fahrenheit: Boolean) {
        mediaRow.visibility = GONE
        Weather.refresh(context)
        if (silverado) {  // the Silverado keeps its 5 days
            val days = Weather.days(fahrenheit)
            for (i in 0 until 5) {
                val d = days.getOrNull(i)
                hourNames[i].text = d?.name ?: ""; hourIcons[i].text = d?.icon ?: ""
                hourTemps[i].text = d?.let { "${it.high}° ${it.low}°" } ?: "—"  // no forecast yet: dashes, not an empty card; hourRain[i].text = ""
            }
            return
        }
        val hours = Weather.hours(fahrenheit, android.text.format.DateFormat.is24HourFormat(context))
        for (i in 0 until 5) {
            val h = hours.getOrNull(i)
            hourNames[i].text = h?.name ?: ""; hourIcons[i].text = h?.icon ?: ""
            hourTemps[i].text = h?.let { "${it.temp}°" } ?: "—"
            hourRain[i].text = h?.let { "💧${it.pop}%" } ?: ""
        }
    }

    /**
     * The weather right now, faint over black so the words stay easy to read: a warm glow for sun, a cool one with rain
     * streaks for rain, grey patches for clouds, a dim glow with a few stars at night. Fades out above the trip lines.
     */
    private class Sky : Drawable() {
        var kind = ""
            set(v) { if (field != v) { field = v; invalidateSelf() } }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun draw(c: Canvas) {
            c.drawColor(BLACK)
            val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
            fun glow(x: Float, y: Float, r: Float, color: Int) {
                p.shader = android.graphics.RadialGradient(x, y, r, color, 0, android.graphics.Shader.TileMode.CLAMP)
                c.drawCircle(x, y, r, p); p.shader = null
            }
            when (kind) {
                "sun", "partly" -> glow(w * 0.88f, 0f, w * 0.8f, 0x38FFD68C)
                "cloud" -> { glow(w * 0.3f, h * 0.1f, w * 0.4f, 0x1FDCE1E8); glow(w * 0.75f, h * 0.18f, w * 0.45f, 0x1ADCE1E8) }
                "rain", "snow" -> {
                    glow(w * 0.7f, 0f, w * 0.9f, if (kind == "rain") 0x33A0B4CD else 0x33DCE6F0)
                    // Slanted streaks (rain) or dots (snow), strongest at the top and gone by mid-card.
                    p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h * 0.5f, 0x14FFFFFF, 0, android.graphics.Shader.TileMode.CLAMP)
                    p.strokeWidth = w / 300f
                    val step = w / 15f
                    var x = -h * 0.15f
                    while (x < w) {
                        if (kind == "rain") c.drawLine(x, 0f, x + h * 0.15f, h * 0.5f, p)
                        else for (y in 0..5) c.drawCircle(x + y * step / 3f, y * h * 0.08f + (x % 23f), w / 220f, p)
                        x += step
                    }
                    p.shader = null
                }
                "night" -> {
                    glow(w * 0.85f, 0f, w * 0.65f, 0x2696A5DC)
                    p.color = 0x66FFFFFF
                    for ((fx, fy) in STARS) c.drawCircle(w * fx, h * fy, w / 300f, p)
                }
            }
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE

        companion object { val STARS = listOf(0.2f to 0.06f, 0.62f to 0.04f, 0.82f to 0.13f, 0.42f to 0.16f, 0.1f to 0.22f, 0.93f to 0.05f) }
    }

    /** The phone's song, from AutoBridge's own media session (the one GM's dashboard reads). False: show the weather instead. */
    private fun showSong(): Boolean {
        val m = NowPlaying.latest
        val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
        // "Android Auto" is the placeholder title set on connecting, before the phone says what's playing.
        if (m == null || title.isNullOrBlank() || title == "Android Auto") { showApp(null); return false }
        song.text = title
        artist.text = m.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val cover = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        // Same cover object each second: set it again only when the song's cover changes.
        if ((art.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap !== cover) art.setImageBitmap(cover)
        art.visibility = if (cover == null) GONE else VISIBLE
        val state = NowPlaying.latestState
        // Sierra: paused or stopped hands the column back to the weather; the song returns when it plays again.
        if (!silverado && state?.state != PlaybackState.STATE_PLAYING) { showApp(null); return false }
        val length = m.getLong(MediaMetadata.METADATA_KEY_DURATION)
        val at = state?.let { it.position + if (it.state == PlaybackState.STATE_PLAYING) SystemClock.elapsedRealtime() - it.lastPositionUpdateTime else 0 } ?: 0
        progress.visibility = if (length > 0) VISIBLE else INVISIBLE
        // The wave rolls only while parked (every car): a moving line beside the speed pulls the eye while driving.
        val rolling = state?.state == PlaybackState.STATE_PLAYING && BridgeService.instance?.moving == false
        if (length > 0) progress.set((at.toFloat() / length).coerceIn(0f, 1f), null, wavy = true, moving = rolling)
        mediaRow.visibility = VISIBLE
        mediaRow.alpha = if (state?.state == PlaybackState.STATE_PLAYING) 1f else 0.6f  // paused (Silverado): dimmed
        showApp(NowPlaying.source)
        return true
    }

    /**
     * How far into the song, like Google's music player: the played part a wavy line that rolls while playing
     * (flat while paused), a small upright thumb, then a straight line for the rest.
     * While charging ([wavy] false) a straight bar: the battery, with a tick at the charge limit.
     */
    private class Progress(c: Context) : View(c) {
        var line = 4f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val wave = Path()
        private var fill = 0f
        private var mark: Float? = null
        private var wavy = false
        private var moving = false
        private val tick = Runnable { invalidate() }

        fun set(f: Float, limit: Float?, wavy: Boolean, moving: Boolean) {
            if (f == fill && limit == mark && wavy == this.wavy && moving == this.moving) return
            fill = f; mark = limit; this.wavy = wavy; this.moving = moving; invalidate()
        }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val mid = height / 2f; val x = w * fill
            p.strokeWidth = line
            if (!wavy) {
                p.color = 0xFF3C4043.toInt(); c.drawLine(line / 2, mid, w - line / 2, mid, p)
                p.color = WHITE; if (x > line) c.drawLine(line / 2, mid, x - line / 2, mid, p)
                mark?.let { p.color = MUTED; val m = w * it; c.drawLine(m, mid - line * 1.5f, m, mid + line * 1.5f, p) }
                return
            }
            val gap = line * 1.6f
            // The rest of the song: straight.
            p.color = 0xFF5F6368.toInt()
            if (x + gap < w - line / 2) c.drawLine(x + gap, mid, w - line / 2, mid, p)
            // Played: a wave, rolling while it plays.
            p.color = WHITE
            val amp = if (moving) height * 0.5f - line else 0f
            if (x - gap > line / 2) {
                if (amp <= 0f) c.drawLine(line / 2, mid, x - gap, mid, p)
                else {
                    val length = height * 2.4f
                    val phase = (android.os.SystemClock.uptimeMillis() % 2000L) / 2000f * 2 * Math.PI.toFloat()
                    wave.reset()
                    var px = line / 2
                    wave.moveTo(px, mid)
                    while (px < x - gap) {
                        px = minOf(px + 2f, x - gap)
                        wave.lineTo(px, mid + amp * kotlin.math.sin(px / length * 2 * Math.PI.toFloat() - phase))
                    }
                    c.drawPath(wave, p)
                }
            }
            // The thumb: a short upright line where the song is.
            c.drawLine(x, mid - height * 0.45f, x, mid + height * 0.45f, p)
            // 30 a second is smooth for a 2 s wave (it ran at the screen's full rate the whole time music played); one pending redraw.
            if (moving && amp > 0f) { removeCallbacks(tick); postDelayed(tick, 33) }
        }
    }
}

/** GM's battery glyph, as by its range: an outline with the terminal nub on the left and a minus and a plus inside. */
class BatteryIcon : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE; strokeCap = Paint.Cap.ROUND }

    override fun draw(c: Canvas) {
        val b = bounds; val w = b.width().toFloat(); val h = b.height().toFloat(); val line = h / 8
        val nub = w * 0.08f
        val body = android.graphics.RectF(b.left + nub + line / 2, b.top + line / 2, b.right - line / 2, b.bottom - line / 2)
        p.style = Paint.Style.STROKE; p.strokeWidth = line
        c.drawRoundRect(body, line, line, p)
        p.style = Paint.Style.FILL
        c.drawRect(b.left.toFloat(), b.top + h * 0.32f, b.left + nub, b.bottom - h * 0.32f, p)
        // minus at a third, plus at two thirds, like GM's
        val cy = body.centerY(); val arm = h * 0.17f
        p.style = Paint.Style.STROKE; p.strokeWidth = line * 0.9f
        val mx = body.left + body.width() / 3; val px = body.left + body.width() * 2 / 3
        c.drawLine(mx - arm, cy, mx + arm, cy, p)
        c.drawLine(px - arm, cy, px + arm, cy, p); c.drawLine(px, cy - arm, px, cy + arm, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** The truck's own apps' icons, found by the name Android Auto gives for the phone app playing. */
object AppIcons {
    private val cache = HashMap<String, Drawable?>()

    // Not getOrPut: it keeps no null, so an app the truck doesn't have was looked up again every second.
    fun of(c: Context, name: String): Drawable? = if (name in cache) cache[name] else find(c, name).also { cache[name] = it }

    private fun find(c: Context, name: String): Drawable? {
        val pm = c.packageManager
        // Media apps (the truck's Media sources) and launcher apps, not counting AutoBridge itself.
        val apps = (pm.queryIntentServices(android.content.Intent("android.media.browse.MediaBrowserService"), 0).map { it.serviceInfo.applicationInfo } +
            pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.applicationInfo })
            .distinctBy { it.packageName }.filter { it.packageName != c.packageName }
        val i = CardText.sameApp(name, apps.map { pm.getApplicationLabel(it).toString() })
        return if (i < 0) null else runCatching { pm.getApplicationIcon(apps[i]) }.getOrNull()
    }
}

