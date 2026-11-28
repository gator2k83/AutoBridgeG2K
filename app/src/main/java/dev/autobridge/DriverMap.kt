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
     * Where GM draws over the map, as parts of the display (left, top, right, bottom): its speed and range block
     * on the left, the seatbelt/doors icons on the right, N and the outside temperature at the top corners.
     * Android Auto keeps its car, route, turn card and speed limit inside the rest.
     * shortcut: measured from one photo of a 2025 Sierra EV; make it adjustable if another truck's gauges differ.
     */
    private val GM_COVERS = floatArrayOf(0.30f, 0.08f, 0.06f, 0.04f)

    /** [config] plus the clear area's insets in video pixels of the visible part, for bridge.cpp. */
    fun offer(w: Int, h: Int): IntArray {
        val v = config(w, h)
        val (l, t, r, b) = GM_COVERS.toList()
        return v.toArray() + intArrayOf((v.contentW * l).toInt(), (v.contentH * t).toInt(), (v.contentW * r).toInt(), (v.contentH * b).toInt())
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
        private lateinit var view: SurfaceView

        override fun onCreate(state: Bundle?) {
            super.onCreate(state)
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            screen = WeakReference(this)
            view = SurfaceView(this).apply { holder.addCallback(this@DriverScreen) }
            root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()); clipChildren = true; addView(view, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)) }
            setContentView(root)
            root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fit() }
            Log.i(TAG, "driver map: screen open on display ${display?.displayId}")
        }

        private fun fit() {
            if (root.width == 0) return
            val v = config(root.width, root.height)
            val w = root.width * v.codecW / v.contentW
            val h = root.height * v.codecH / v.contentH
            if (view.layoutParams.width != w || view.layoutParams.height != h) view.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
        }

        override fun surfaceCreated(holder: SurfaceHolder) = surfaceIs(holder.surface)
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
        override fun surfaceDestroyed(holder: SurfaceHolder) = surfaceIs(null)

        override fun onDestroy() {
            if (screen?.get() === this) screen = null
            super.onDestroy()
        }
    }
}
