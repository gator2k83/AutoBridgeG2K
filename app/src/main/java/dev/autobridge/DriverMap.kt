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
    /** Where GM's speed block starts, from the top (it's drawn over anything of ours below): the card ends right on it. */
    private const val CARD_BOTTOM = 0.50f
    /** The card ends this many px short of the map, flush with GM's speed block below it instead of past it. */
    private const val CARD_TRIM = 10

    /**
     * Where GM still draws over the map, as parts of the whole display (top, right, bottom): the outside temperature
     * at the top, its frame on the right, and the strip along the bottom (PARK, odometer, PRND), which covers about
     * the bottom sixth. Android Auto keeps its car, route, turn card and speed limit clear of them.
     */
    private val GM_COVERS = floatArrayOf(0.10f, 0.06f, 0.17f)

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

    /** The driver display as AutoBridge draws it (map and card; not GM's gauges, drawn over it by GM), or null when it isn't up. Main thread. */
    fun shot(done: (android.graphics.Bitmap?) -> Unit) = (screen?.get() as? DriverScreen)?.shot(done) ?: done(null)

    private fun surfaceIs(s: Surface?) { surface = s; onSurface?.invoke() }

    /** GM's map page's surface, as the Templates Host last gave it: its size and the part GM keeps clear of its gauges. */
    @Volatile var clusterSize: android.graphics.Point? = null
        private set
    @Volatile var clusterStable: android.graphics.Rect? = null
        private set

    /**
     * Android Auto's driver map drawn into GM's own map page (ClusterNavService's cluster session). GM shows and hides
     * the page itself, so the map is there again whenever the driver switches back to it.
     */
    val clusterSurface = object : androidx.car.app.SurfaceCallback {
        override fun onSurfaceAvailable(c: androidx.car.app.SurfaceContainer) {
            Log.i(TAG, "driver map: GM's map page surface ${c.width}x${c.height} at ${c.dpi} dpi")
            clusterSize = android.graphics.Point(c.width, c.height)
            surfaceIs(c.surface)
        }
        override fun onSurfaceDestroyed(c: androidx.car.app.SurfaceContainer) { Log.i(TAG, "driver map: GM's map page surface gone"); surfaceIs(null) }
        override fun onVisibleAreaChanged(r: android.graphics.Rect) { Log.i(TAG, "driver map: GM's map page visible area $r") }
        override fun onStableAreaChanged(r: android.graphics.Rect) { Log.i(TAG, "driver map: GM's map page stable area $r"); clusterStable = r }
    }

    /** The video for GM's map page: its size, with the insets GM's stable area leaves (left, top, right, bottom) in video pixels. */
    fun offerCluster(size: android.graphics.Point, stable: android.graphics.Rect?): IntArray {
        val v = config(size.x, size.y)
        val r = stable ?: android.graphics.Rect(0, 0, size.x, size.y)
        fun sx(px: Int) = (px.toFloat() * v.contentW / size.x).toInt()
        fun sy(px: Int) = (px.toFloat() * v.contentH / size.y).toInt()
        return v.toArray() + intArrayOf(sx(r.left), sy(r.top), sx(size.x - r.right), sy(size.y - r.bottom))
    }

    /** GM's turn arrows (ClusterNavService) on or off; off while the map has the driver display. */
    fun setTurnArrows(context: Context, on: Boolean) {
        context.packageManager.setComponentEnabledSetting(ComponentName(context, ClusterNavService::class.java),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP)
        Log.i(TAG, "driver map: GM turn arrows ${if (on) "on" else "off"}")
    }

    /** Full-screen, untouchable driver display: the map right of GM's speed block, our card ([DriverCard]) above it. */
    class DriverScreen : Activity(), SurfaceHolder.Callback {
        private lateinit var root: FrameLayout
        private lateinit var mapBox: FrameLayout
        private lateinit var view: SurfaceView
        private lateinit var card: DriverCard

        override fun onCreate(state: Bundle?) {
            super.onCreate(state)
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            screen = WeakReference(this)
            view = SurfaceView(this).apply { holder.addCallback(this@DriverScreen) }
            // The map in its own box right of GM's speed block; the box crops the video's margins off its edges.
            mapBox = FrameLayout(this).apply { clipChildren = true; addView(view, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)) }
            card = DriverCard(this)
            root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()); addView(mapBox); addView(card) }
            setContentView(root)
            root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fit() }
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
            // The whole column above GM's speed block, flush with its right edge and its top.
            val cw = root.width - mw - CARD_TRIM; val ch = (root.height * CARD_BOTTOM).toInt()
            if (card.layoutParams.width != cw || card.layoutParams.height != ch) { card.layoutParams = FrameLayout.LayoutParams(cw, ch); card.size(cw, ch) }
        }

        /**
         * Like the main screen's own screenshot: the card drawn from its views, the map copied from its video layer
         * (which View.draw can't see) and laid in underneath, inside the map's box.
         */
        fun shot(done: (android.graphics.Bitmap?) -> Unit) {
            if (root.width == 0) return done(null)
            val b = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            val bg = root.background
            root.background = null  // the black behind would hide the map laid in underneath
            try { root.draw(c) } finally { root.background = bg }
            fun finish(video: android.graphics.Bitmap?) {
                video?.let {
                    c.save(); c.clipRect(mapBox.left, mapBox.top, mapBox.right, mapBox.bottom)
                    val under = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OVER) }
                    c.drawBitmap(it, (mapBox.left + view.left).toFloat(), (mapBox.top + view.top).toFloat(), under)
                    c.restore()
                }
                c.drawColor(android.graphics.Color.BLACK, android.graphics.PorterDuff.Mode.DST_OVER)
                done(b)
            }
            if (!view.holder.surface.isValid || view.width == 0) return finish(null)
            val v = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            android.view.PixelCopy.request(view, v, { r -> finish(v.takeIf { r == android.view.PixelCopy.SUCCESS }) },
                android.os.Handler(android.os.Looper.getMainLooper()))
        }

        override fun surfaceCreated(holder: SurfaceHolder) = surfaceIs(holder.surface)
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
        override fun surfaceDestroyed(holder: SurfaceHolder) = surfaceIs(null)

        // Logged so a sent log shows what GM does to this screen when the driver switches its pages.
        override fun onStart() { super.onStart(); Log.i(TAG, "driver map: screen shown") }
        override fun onStop() { Log.i(TAG, "driver map: screen hidden"); super.onStop() }

        override fun onDestroy() {
            Log.i(TAG, "driver map: screen closed")
            if (screen?.get() === this) screen = null
            super.onDestroy()
        }
    }
}
