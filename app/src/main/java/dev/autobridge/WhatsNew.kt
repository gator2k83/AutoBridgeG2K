package dev.autobridge

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import kotlin.math.roundToInt

/**
 * What changed, once after each update, in the truck's own look (mock: promo/v0.8/whats-new.html). Shown whenever the
 * truck is parked after an update, over Android Auto too (the phone reconnects within a second of an update, so the
 * start screen alone was almost never seen); hidden while driving, back at the next stop. Shows the last two updates
 * the driver hasn't seen. Add a [Release] on top with every version.
 */
object WhatsNew {
    private enum class Truck { SIERRA, SILVERADO, VISTIQ }
    private class Item(val icon: Gm.Icon, val title: String, val body: String, val trucks: Set<Truck>)
    private class Release(val code: Long, val name: String, val items: List<Item>)

    private val ALL = Truck.values().toSet()
    private val GM = setOf(Truck.SILVERADO, Truck.VISTIQ)

    /** Newest first. */
    private val releases = listOf(
        Release(76, "0.8.26", listOf(
            Item(Gm.Icon.STATUS, "Versions in Settings",
                "Settings now shows the truck app and the phone app versions, with their release dates.", ALL),
            Item(Gm.Icon.PENCIL, "New pairing code",
                "If a phone that knew your code is lost or sold, tap New code under the code in Park. Then type the new code into AutoBridge Phone.", ALL),
            Item(Gm.Icon.EQ, "Only the EQ while driving",
                "While the truck is moving, the floating button opens just the equalizer presets. Settings opens in Park.", GM),
            Item(Gm.Icon.POWER, "Force Close asks first",
                "One stray tap no longer closes Android Auto mid-drive.", setOf(Truck.SIERRA)),
        )),
        Release(75, "0.8.25", listOf(
            Item(Gm.Icon.EDGE, "Android Auto uses the whole screen",
                "The curved strip on the right used to stay black. Android Auto now reaches all the way to the edge.", setOf(Truck.SILVERADO)),
            Item(Gm.Icon.PHONE_LOG, "Your drive log reaches the phone",
                "When you turn the truck off, the log of that drive now waits and goes to your phone the next time it connects.", ALL),
        )),
    )

    private var shown: Dialog? = null

    /** Shows it if there's news for this truck nobody has tapped Got it on yet, and the truck is parked. */
    fun maybeShow(c: Context) {
        if (shown != null) return
        val bridge = BridgeService.instance ?: return
        if (bridge.moving) return
        val p = c.getSharedPreferences("whatsNew", Context.MODE_PRIVATE)
        val info = c.packageManager.getPackageInfo(c.packageName, 0)
        val version = info.longVersionCode
        val seenUpTo = p.getLong("seen", 0)
        if (seenUpTo >= version) return
        val seen = { p.edit().putLong("seen", version).apply() }
        if (info.firstInstallTime == info.lastUpdateTime) return seen()  // a new install: nothing "changed"
        val make = Settings.make()
        val truck = when {
            Settings.cadillac(make) -> Truck.VISTIQ
            Settings.silverado(c) -> Truck.SILVERADO
            else -> Truck.SIERRA
        }
        val news = releases.filter { it.code in (seenUpTo + 1)..version }
            .map { r -> r.name to r.items.filter { truck in it.trucks } }.filter { it.second.isNotEmpty() }.take(2)
        if (news.isEmpty()) return seen()
        android.util.Log.i(TAG, "What's New shown: ${news.joinToString { it.first }}")
        shown = build(c, truck != Truck.SIERRA, news) { seen(); hide() }
    }

    /** Driving: put it away, it comes back at the next stop. */
    fun hide() { shown?.dismiss(); shown = null }

    private fun build(c: Context, gm: Boolean, news: List<Pair<String, List<Item>>>, onOk: () -> Unit): Dialog {
        val k = TruckDialog.dialogScale(c)
        fun px(v: Int) = (v * k).roundToInt()
        val white = if (gm) Gm.WHITE else WHITE
        val dim = if (gm) Gm.DIM else MUTED
        fun text(size: Float, color: Int) = TruckDialog.text(c, k, size, color)
        val d = Dialog(c)
        val panel = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(80), px(60), px(80), px(50))
            background = if (gm) GradientDrawable().apply { setColor(0xF0081428.toInt()); cornerRadius = px(26).toFloat(); setStroke(px(2), Gm.RULE) }
                else TruckBar.chamfer(BLACK, OUTLINE, px(40).toFloat())
            addView(text(28f, dim).apply { text = "WHAT'S NEW · ${news.first().first}"; letterSpacing = 0.2f })
            // Got it beside the title: with two updates the list scrolls, and the way out must never be below the fold.
            addView(LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(text(70f, white).apply { text = "Here's what changed" }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(if (gm) Gm.item(c, k, null, "Got it", 40f) { onOk() }.apply { lit = true }
                    else Lamp.button(c, k, "Got it", 40f, bold = true) { onOk() }, LinearLayout.LayoutParams(-2, if (gm) -2 else px(120)))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(6) })
            for ((i, release) in news.withIndex()) {
            // A second, older update the driver also missed: its own small heading.
            if (i > 0) addView(text(28f, dim).apply { text = "EARLIER · ${release.first}"; letterSpacing = 0.2f }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(64) })
            for (item in release.second) addView(LinearLayout(c).apply {
                addView(Gm.IconView(c, item.icon, white), LinearLayout.LayoutParams(px(120), px(120)).apply { marginEnd = px(40) })
                addView(LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(46f, white).apply { text = item.title })
                    addView(text(34f, dim).apply { text = item.body }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(56) })
            }
            addView(text(28f, dim).apply { text = "Shown once after each update" }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(60) })
        }
        d.setContentView(android.widget.ScrollView(c).apply { addView(panel) })
        d.setCancelable(false)  // only Got it marks it read
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            setLayout(px(1900).coerceAtMost(c.resources.displayMetrics.widthPixels), ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.6f)
        }
        d.show()
        return d
    }
}
