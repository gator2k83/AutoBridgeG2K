package dev.autobridge

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import java.lang.ref.WeakReference

/**
 * Android Auto's map on the driver display (settings page, off by default).
 *
 * Android Auto sends a second, separate map video when the car offers a second video channel for another
 * display (bridge.cpp, DriverVideo). We show it full screen on the truck's driver display with an ordinary
 * screen started there ([DriverScreen]). GM's own turn arrows come from the Templates Host binding our
 * ClusterNavService, and GM gives the driver display to one or the other, so this turns that service off.
 */
object DriverMap {
    private const val TAG = "AutoBridge"
    /** Android Auto streams other displays at 1280x720 H.264 (VideoCodecResolutionType 2). */
    private const val RES_720P = 2
    /** Android Auto's density for the driver display: small enough that its map shows more road than buttons. */
    const val DPI = 150
    // Names that aren't a real screen: the Templates Host's own virtual displays.
    private val NOT_A_SCREEN = listOf("AppHost", "CarAppService")
    // Names that say "the driver's display" outright, preferred over just the biggest screen.
    private val DRIVER_NAMES = listOf("cluster", "instrument", "driver", "ipc")

    /** One display as the system reports it; [canStart] = an app screen may open there. */
    data class Screen(val id: Int, val name: String, val w: Int, val h: Int, val on: Boolean, val private: Boolean, val canStart: Boolean)

    /** The display to put the map on: not the main screen, switched on, open to apps. Null = none here. */
    fun choose(screens: List<Screen>): Screen? = screens
        .filter { it.id != android.view.Display.DEFAULT_DISPLAY && it.on && !it.private && it.canStart && it.w > 0 && it.h > 0 }
        .filter { s -> NOT_A_SCREEN.none { s.name.contains(it, ignoreCase = true) } }
        .maxWithOrNull(compareBy<Screen>({ s -> DRIVER_NAMES.any { s.name.contains(it, ignoreCase = true) } }, { it.w * it.h }))

    /** The video Android Auto is asked for: 720p with margins in the display's shape (cropped off-screen like the main picture). */
    fun config(w: Int, h: Int) = Display.sized(RES_720P, 1280, 720, w, h, DPI).copy(dpi = DPI)

    /**
     * GM's speed and range block fills the bottom of the display's left column, up to this part of its width.
     * The map starts at its right edge; the column above the block is ours (the now-playing card).
     * shortcut: measured from photos of a 2025 Sierra EV; make it adjustable if another truck's gauges differ.
     */
    private const val MAP_LEFT = 0.30f
    /** Where GM's speed block starts, from the top: the card ends a little above it. */
    private const val CARD_BOTTOM = 0.57f

    /**
     * Where GM still draws over the map, as parts of the whole display (top, right, bottom): the outside temperature
     * at the top, the seatbelt/doors icons on the right. Android Auto keeps its car, route, turn card and speed limit clear of them.
     */
    private val GM_COVERS = floatArrayOf(0.08f, 0.06f, 0.04f)

    /** The map's own area: the display right of GM's speed block. */
    fun mapWidth(w: Int) = (w * (1 - MAP_LEFT)).toInt()

    /** The video for the map's area plus the clear part's insets (left, top, right, bottom) in visible video pixels, for bridge.cpp. */
    fun offer(w: Int, h: Int): IntArray {
        val v = config(mapWidth(w), h)
        val (t, r, b) = GM_COVERS.toList()
        return v.toArray() + intArrayOf(0, (v.contentH * t).toInt(), (v.contentW * r / (1 - MAP_LEFT)).toInt(), (v.contentH * b).toInt())
    }

    /** Every display, logged so a sent log shows what this truck has even when none qualifies. */
    fun screens(context: Context): List<Screen> {
        val probe = Intent(context, DriverScreen::class.java)
        return context.getSystemService(DisplayManager::class.java).displays.map { d ->
            val size = android.graphics.Point().also { @Suppress("DEPRECATION") d.getRealSize(it) }
            val canStart = runCatching {
                context.getSystemService(ActivityManager::class.java).isActivityStartAllowedOnDisplay(context, d.displayId, probe)
            }.getOrDefault(false)
            Screen(d.displayId, d.name ?: "", size.x, size.y, d.state == android.view.Display.STATE_ON,
                d.flags and android.view.Display.FLAG_PRIVATE != 0, canStart)
        }.also { all -> all.forEach { Log.i(TAG, "driver map: display $it") } }
    }

    fun find(context: Context): Screen? = choose(screens(context)).also {
        Log.i(TAG, if (it == null) "driver map: no driver display open to apps on this truck" else "driver map: using display ${it.id} (${it.name}, ${it.w}x${it.h})")
    }

    // ---- the screen on the driver display ----

    @Volatile var surface: Surface? = null
        private set
    /** Set by BridgeService for the session; called on main when the driver display's surface comes or goes. */
    var onSurface: (() -> Unit)? = null
    private var screen: WeakReference<Activity>? = null

    fun open(context: Context, s: Screen) {
        runCatching {
            context.startActivity(Intent(context, DriverScreen::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                ActivityOptions.makeBasic().setLaunchDisplayId(s.id).toBundle())
        }.onFailure { Log.w(TAG, "driver map: could not open the screen on display ${s.id}: $it") }
    }

    fun close() { screen?.get()?.finish(); screen = null }

    private fun surfaceIs(s: Surface?) { surface = s; onSurface?.invoke() }

    /** GM's turn arrows (ClusterNavService) on or off; off while the map has the driver display. */
    fun setTurnArrows(context: Context, on: Boolean) {
        context.packageManager.setComponentEnabledSetting(ComponentName(context, ClusterNavService::class.java),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP)
        Log.i(TAG, "driver map: GM turn arrows ${if (on) "on" else "off"}")
    }

    /** Full-screen, untouchable picture on the driver display; the video's margins fall off its edges. */
    class DriverScreen : Activity(), SurfaceHolder.Callback {
        private lateinit var root: FrameLayout
        private lateinit var mapBox: FrameLayout
        private lateinit var view: SurfaceView
        private lateinit var card: LinearLayout
        private lateinit var art: ImageView
        private lateinit var song: TextView
        private lateinit var artist: TextView
        private var media: MediaController? = null
        private val onMedia = object : MediaController.Callback() {
            override fun onMetadataChanged(m: MediaMetadata?) = showSong()
            override fun onPlaybackStateChanged(state: PlaybackState?) = showSong()
        }

        override fun onCreate(state: Bundle?) {
            super.onCreate(state)
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            screen = WeakReference(this)
            view = SurfaceView(this).apply { holder.addCallback(this@DriverScreen) }
            // The map in its own box right of GM's speed block; the box crops the video's margins off its edges.
            mapBox = FrameLayout(this).apply { clipChildren = true; addView(view, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)) }
            root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()); addView(mapBox) }
            art = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            song = label(Fonts.BOLD, WHITE)
            song.maxLines = 3
            artist = label(Fonts.REGULAR, MUTED).apply { maxLines = 1 }
            card = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE
                addView(art)
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(song); addView(artist)
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
            root.addView(card)
            setContentView(root)
            root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fit() }
            media = MediaController(this, NowPlaying.session(this).sessionToken).also { it.registerCallback(onMedia) }
            showSong()
            Log.i(TAG, "driver map: screen open on display ${display?.displayId}")
        }

        private fun fit() {
            if (root.width == 0) return
            val mw = mapWidth(root.width); val mh = root.height
            if (mapBox.layoutParams.width != mw) mapBox.layoutParams = FrameLayout.LayoutParams(mw, mh, Gravity.END)
            val v = config(mw, mh)
            val w = mw * v.codecW / v.contentW
            val h = mh * v.codecH / v.contentH
            if (view.layoutParams.width != w || view.layoutParams.height != h) view.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
            placeCard(root.width - mw, (root.height * CARD_BOTTOM).toInt())
        }

        private fun label(weight: Int, color: Int) = TextView(this).apply {
            typeface = Fonts.of(context, weight); setTextColor(color); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        }

        /** The whole top of the left column, [width] x [height] from the top-left corner, sized from the display. */
        private fun placeCard(width: Int, height: Int) {
            if (card.layoutParams?.width == width && card.layoutParams?.height == height) return
            val pad = height / 12
            card.layoutParams = FrameLayout.LayoutParams(width, height)
            card.setPadding(pad, pad, pad, pad)
            card.background = TruckBar.chamfer(BLACK, OUTLINE, pad.toFloat())
            val side = ((height - 2 * pad) * 0.5f).toInt()  // the cover beside the words, leaving them most of the width
            art.layoutParams = LinearLayout.LayoutParams(side, side).apply { marginEnd = pad }
            song.setTextSize(TypedValue.COMPLEX_UNIT_PX, height * 0.085f)
            artist.setTextSize(TypedValue.COMPLEX_UNIT_PX, height * 0.068f)
        }

        /** The phone's song, from AutoBridge's own media session (the one GM's dashboard reads). Hidden until there is one. */
        private fun showSong() {
            val m = media?.metadata
            val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
            // "Android Auto" is the placeholder title set on connecting, before the phone says what's playing.
            if (title.isNullOrBlank() || title == "Android Auto") { card.visibility = View.GONE; return }
            song.text = title
            artist.text = m.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            val cover: Bitmap? = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            art.setImageBitmap(cover); art.visibility = if (cover == null) View.GONE else View.VISIBLE
            card.alpha = if (media?.playbackState?.state == PlaybackState.STATE_PLAYING) 1f else 0.6f  // paused: dimmed
            card.visibility = View.VISIBLE
        }

        override fun surfaceCreated(holder: SurfaceHolder) = surfaceIs(holder.surface)
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
        override fun surfaceDestroyed(holder: SurfaceHolder) = surfaceIs(null)

        override fun onDestroy() {
            media?.unregisterCallback(onMedia); media = null
            if (screen?.get() === this) screen = null
            super.onDestroy()
        }
    }
}
