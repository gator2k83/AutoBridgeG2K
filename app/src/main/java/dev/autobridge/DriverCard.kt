package dev.autobridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.car.app.model.Distance
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The card's words, worked out without any views (unit-tested). */
object CardText {
    /** "Arrive 6:12 PM · 4.2 mi", or null when Android Auto hasn't said when. */
    fun arrival(destSec: Int, destMeters: Int, destE3: Int, destUnit: Int, now: LocalTime, h24: Boolean, miles: Boolean): String? {
        if (destSec < 0) return null
        val at = now.plusSeconds(destSec.toLong()).format(DateTimeFormatter.ofPattern(if (h24) "H:mm" else "h:mm a", Locale.US))
        val away = distance(destMeters, destE3, destUnit, miles)
        return "Arrive $at" + (away?.let { " · $it" } ?: "")
    }

    /** Android Auto's own display distance when it gives one, else metres in the truck's units. */
    fun distance(meters: Int, e3: Int, unit: Int, miles: Boolean): String? {
        val d = ClusterNav.distanceOf(meters, e3, unit) ?: return null
        val (value, label) = when (d.displayUnit) {
            Distance.UNIT_METERS -> if (miles) d.displayDistance / 1609.344 to "mi" else d.displayDistance / 1000 to "km"
            Distance.UNIT_KILOMETERS, Distance.UNIT_KILOMETERS_P1 -> d.displayDistance to "km"
            Distance.UNIT_MILES, Distance.UNIT_MILES_P1 -> d.displayDistance to "mi"
            Distance.UNIT_FEET -> d.displayDistance to "ft"
            Distance.UNIT_YARDS -> d.displayDistance to "yd"
            else -> return null
        }
        val number = if (value >= 10 || value == Math.floor(value)) "${value.roundToInt()}" else String.format(Locale.US, "%.1f", value)
        return "$number $label"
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
 * then the arrival time on a route, and the app playing along the bottom edge. Updated once a second.
 */
class DriverCard(c: Context) : LinearLayout(c) {
    private val battery = label(Fonts.MEDIUM, WHITE)
    private val batteryIcon = BatteryIcon()
    private val clock = label(Fonts.MEDIUM, WHITE).apply { gravity = Gravity.END }
    private val art = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val song = label(Fonts.BOLD, WHITE, lines = 2)
    private val artist = label(Fonts.REGULAR, MUTED)
    private val progress = Progress(c)
    private val words = LinearLayout(c).apply { orientation = VERTICAL; addView(song); addView(artist); addView(progress) }
    private val mediaRow = LinearLayout(c).apply { gravity = Gravity.TOP; addView(art); addView(words, LayoutParams(0, -2, 1f)) }
    private val arrival = label(Fonts.MEDIUM, WHITE)
    private val app = label(Fonts.MEDIUM, MUTED).apply { letterSpacing = 0.14f }
    private val gap = View(c)  // keeps the song just below GM's N, drawn over this column's top
    private val media = MediaController(c, NowPlaying.session(c).sessionToken)
    private val tick = object : Runnable {
        override fun run() { refresh(); postDelayed(this, 1000) }
    }

    init {
        orientation = VERTICAL
        // Battery on the left (left of GM's N, where there's less room), the time on the right.
        addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; addView(battery, LayoutParams(0, -2, 1f)); addView(clock, LayoutParams(0, -2, 1f)) })
        addView(gap)
        addView(mediaRow)
        addView(arrival)
        addView(app)
        addView(View(c), LayoutParams(1, 0, 1f))  // spare height at the bottom, above GM's speed block
    }

    private fun label(weight: Int, color: Int, lines: Int = 1) = TextView(context).apply {
        typeface = Fonts.of(context, weight); setTextColor(color); maxLines = lines; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false
    }

    /** Everything sized from the card's height, so it scales with any driver display. */
    fun size(width: Int, height: Int) {
        val pad = height / 18
        setPadding(pad, pad / 2, pad, 0)
        background = GmEdge(width * 0.06f, height / 160f + 1f)
        fun px(v: TextView, f: Float) = v.setTextSize(TypedValue.COMPLEX_UNIT_PX, height * f)
        px(battery, 0.10f); px(clock, 0.10f)
        px(song, 0.12f); px(artist, 0.095f); px(arrival, 0.10f); px(app, 0.075f)
        val iconH = (height * 0.075f).toInt()
        batteryIcon.setBounds(0, 0, (iconH * 2.1f).toInt(), iconH)
        battery.setCompoundDrawables(batteryIcon, null, null, null); battery.compoundDrawablePadding = pad / 2
        gap.layoutParams = LayoutParams(1, (height * 0.05f).toInt())
        val side = (height * 0.36f).toInt()
        art.layoutParams = LayoutParams(side, side).apply { marginEnd = pad }
        progress.layoutParams = LayoutParams(-1, (height * 0.022f).toInt().coerceAtLeast(3)).apply { topMargin = pad / 2 }
        (arrival.layoutParams as LayoutParams).topMargin = pad / 2
        (app.layoutParams as LayoutParams).topMargin = pad / 3
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); tick.run() }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    private fun refresh() {
        val now = LocalTime.now()
        val h24 = android.text.format.DateFormat.is24HourFormat(context)
        val t = BridgeService.latestTruck
        clock.text = now.format(DateTimeFormatter.ofPattern(if (h24) "H:mm" else "h:mm a", Locale.US))
        battery.text = t.batteryPercent?.let { "$it%" } ?: ""
        batteryIcon.show(t.batteryPercent, t.charging); battery.visibility = if (t.batteryPercent == null) INVISIBLE else VISIBLE
        if (t.charging) showCharging(t, now) else showSong()
        val r = ClusterNav.route
        val miles = t.miles ?: Truck.localeMiles()
        val arrive = if (r.active) CardText.arrival(r.destSec, r.destMeters, r.destE3, r.destUnit, now, h24, miles) else null
        arrival.text = arrive; arrival.visibility = if (arrive == null) GONE else VISIBLE
    }

    private fun showCharging(t: Truck, now: LocalTime) {
        val (top, bottom) = CardText.charging(t, now)
        art.visibility = GONE
        song.text = top; artist.text = bottom
        progress.set(t.batteryPercent?.div(100f) ?: 0f, t.chargeLimit?.div(100f))
        mediaRow.visibility = VISIBLE; mediaRow.alpha = 1f
        app.text = ""
    }

    /** The phone's song, from AutoBridge's own media session (the one GM's dashboard reads). */
    private fun showSong() {
        val m = media.metadata
        val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
        // "Android Auto" is the placeholder title set on connecting, before the phone says what's playing.
        if (m == null || title.isNullOrBlank() || title == "Android Auto") { mediaRow.visibility = INVISIBLE; app.text = ""; return }
        song.text = title
        artist.text = m.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val cover = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        art.setImageBitmap(cover); art.visibility = if (cover == null) GONE else VISIBLE
        val state = media.playbackState
        val length = m.getLong(MediaMetadata.METADATA_KEY_DURATION)
        val at = state?.let { it.position + if (it.state == PlaybackState.STATE_PLAYING) SystemClock.elapsedRealtime() - it.lastPositionUpdateTime else 0 } ?: 0
        progress.visibility = if (length > 0) VISIBLE else INVISIBLE
        if (length > 0) progress.set((at.toFloat() / length).coerceIn(0f, 1f), null)
        mediaRow.visibility = VISIBLE
        mediaRow.alpha = if (state?.state == PlaybackState.STATE_PLAYING) 1f else 0.6f  // paused: dimmed
        app.text = NowPlaying.source?.uppercase(Locale.getDefault()).orEmpty()
    }

    /** A thin bar: how far into the song, or the battery while charging (with a tick at the charge limit). */
    private class Progress(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var fill = 0f
        private var mark: Float? = null
        fun set(f: Float, limit: Float?) { if (f != fill || limit != mark) { fill = f; mark = limit; invalidate() } }
        override fun onDraw(c: Canvas) {
            val h = height.toFloat(); val r = h / 2
            p.color = 0xFF3C4043.toInt(); c.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, p)
            p.color = WHITE; c.drawRoundRect(0f, 0f, width * fill, h, r, r, p)
            mark?.let { p.color = MUTED; val x = width * it; c.drawRect(x - r / 2, -h, x + r / 2, h * 2, p) }
        }
    }
}

/** A small battery like GM's: outline, nub, and a fill for the charge (green while charging). */
class BatteryIcon : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var level = 0f
    private var charging = false

    fun show(percent: Int?, charging: Boolean) {
        val l = (percent ?: 0) / 100f
        if (l != level || charging != this.charging) { level = l; this.charging = charging; invalidateSelf() }
    }

    override fun draw(c: Canvas) {
        val b = bounds; val h = b.height().toFloat(); val line = h / 9
        val nub = h * 0.18f
        val body = android.graphics.RectF(b.left + line / 2, b.top + line / 2, b.right - nub - line / 2, b.bottom - line / 2)
        p.style = Paint.Style.STROKE; p.strokeWidth = line; p.color = WHITE
        c.drawRoundRect(body, line * 1.5f, line * 1.5f, p)
        p.style = Paint.Style.FILL
        c.drawRect(body.right + line / 2, b.top + h * 0.3f, b.right.toFloat(), b.bottom - h * 0.3f, p)
        val inner = android.graphics.RectF(body.left + line * 1.5f, body.top + line * 1.5f, body.right - line * 1.5f, body.bottom - line * 1.5f)
        p.color = if (charging) 0xFF81C995.toInt() else WHITE
        c.drawRect(inner.left, inner.top, inner.left + inner.width() * level, inner.bottom, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * GM's own panel edge: black, with the top-right corner cut at an angle and a thin light line along the top,
 * the cut and down the right side, fading out at both ends, like the speed block underneath it.
 */
class GmEdge(private val cut: Float, private val line: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLACK }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = line; strokeJoin = Paint.Join.ROUND }
    private val shape = Path()
    private val top = Path()
    private val side = Path()

    override fun onBoundsChange(b: android.graphics.Rect) {
        val w = b.width().toFloat(); val h = b.height().toFloat(); val i = line / 2
        shape.reset(); shape.moveTo(0f, 0f); shape.lineTo(w - cut, 0f); shape.lineTo(w, cut); shape.lineTo(w, h); shape.lineTo(0f, h); shape.close()
        top.reset(); top.moveTo(0f, i); top.lineTo(w - cut, i); top.lineTo(w - i, cut)
        side.reset(); side.moveTo(w - i, cut); side.lineTo(w - i, h)
    }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
        c.drawPath(shape, fill)
        // Along the top: faint at the left, full at the corner. Down the side: full at the corner, gone by the bottom.
        edge.shader = LinearGradient(0f, 0f, w, 0f, 0x00000000, OUTLINE, Shader.TileMode.CLAMP)
        c.drawPath(top, edge)
        edge.shader = LinearGradient(0f, cut, 0f, h * 0.9f, OUTLINE, 0x00000000, Shader.TileMode.CLAMP)
        c.drawPath(side, edge)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
