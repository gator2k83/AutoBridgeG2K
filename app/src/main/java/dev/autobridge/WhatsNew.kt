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
 * What changed, once after each update, in the truck's own look (mock: promo/v0.8/whats-new.html). Only in Park and
 * only on the start screen; a truck with nothing new in this version sees nothing. Update [FOR_VERSION] and [items]
 * with every release, or nothing shows.
 */
object WhatsNew {
    private const val FOR_VERSION = 104L  // 0.8.54-dev
    private const val NAME = "0.8.54-dev"
    /** The phone app this update needs, or null when the one already on the phone still works. It then comes first. */
    private val PHONE: String? = "0.8.54-dev"
    private const val PHONE_WHY = "Logs and screenshots now go only encrypted, so type this truck's pairing code into it too."

    /** [gm]: null for every car, true for the GM look (Silverado) only, false for the Sierra look only. */
    private class Item(val icon: Gm.Icon, val title: String, val body: String, val gm: Boolean? = null)

    private val items = listOfNotNull(
        PHONE?.let { Item(Gm.Icon.PHONE_UPDATE, "Update the phone app", "Install Dev AutoBridge Phone $it on your phone. $PHONE_WHY") },
        Item(Gm.Icon.GEAR, "Settings only while parked",
            "On every truck: while driving, the gear opens just the equalizer's presets."),
        Item(Gm.Icon.STATUS, "Clearer lamps and messages",
            "A lamp that's off now shows no bar at all. Messages from Settings pop up, and Driver map's step stays until you tap Got it.", gm = false),
        Item(Gm.Icon.WIFI_CHECK, "Hotspot details stay put",
            "Until the pairing code is typed on the phone, Test no longer changes saved hotspot details. Edit them by hand."),
    )

    private var shown: Dialog? = null

    /** Shows it if this version has news for this truck, nobody has tapped Got it yet, and the truck is parked. */
    fun maybeShow(c: Context) {
        if (shown != null) return
        val bridge = BridgeService.instance ?: return
        if (bridge.moving || bridge.video != null) return
        val p = c.getSharedPreferences("whatsNew", Context.MODE_PRIVATE)
        val version = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode
        if (p.getLong("seen", 0) >= version) return
        val gm = Settings.silverado(c)
        val mine = if (version == FOR_VERSION) items.filter { it.gm == null || it.gm == gm } else emptyList()
        val seen = { p.edit().putLong("seen", version).apply() }
        if (mine.isEmpty()) return seen()
        shown = build(c, gm, mine) { seen(); hide() }
    }

    /** Driving or Android Auto's picture: put it away, it comes back at the next stop. */
    fun hide() { shown?.dismiss(); shown = null }

    private fun build(c: Context, gm: Boolean, list: List<Item>, onOk: () -> Unit): Dialog {
        val k = TruckDialog.scale(c)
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
            addView(text(28f, dim).apply { text = "WHAT'S NEW · $NAME"; letterSpacing = 0.2f })
            addView(text(70f, white).apply { text = "Here's what changed" }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6) })
            for (item in list) addView(LinearLayout(c).apply {
                addView(Gm.IconView(c, item.icon), LinearLayout.LayoutParams(px(120), px(120)).apply { marginEnd = px(40) })
                addView(LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(46f, white).apply { text = item.title })
                    addView(text(34f, dim).apply { text = item.body }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(56) })
            addView(LinearLayout(c).apply {
                gravity = Gravity.BOTTOM
                addView(text(28f, dim).apply { text = "Shown once after each update" }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(if (gm) Gm.item(c, k, null, "Got it", 40f) { onOk() }.apply { lit = true }
                    else Lamp.button(c, k, "Got it", 40f, bold = true) { onOk() }, LinearLayout.LayoutParams(-2, if (gm) -2 else px(120)))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(60) })
        }
        if (!gm) Lamp.film(panel)  // Dev's Sierra look: dulled 40% lamp, dulled outline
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
