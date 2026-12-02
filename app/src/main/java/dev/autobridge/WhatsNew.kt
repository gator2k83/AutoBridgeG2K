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
 * What changed, once after each update, in the truck's own look (mock: promo/v0.8/whats-new.html). Only in Park
 * (over Android Auto too); a truck with nothing new in this version sees nothing. Add a [Release] at the top of [releases]
 * with every release, or nothing shows. It always lists the last two updates, newest first.
 */
object WhatsNew {
    /** The phone app this update needs, or null when the one already on the phone still works. It then comes first. */
    private val PHONE: String? = Wireless.PHONE_NEEDED
    private const val PHONE_WHY = "It tells the truck its version, so Settings can show both and whether they're the right pair."

    /** [gm]: null for every car, true for the GM look (Silverado) only, false for the Sierra look only. */
    private class Item(val icon: Gm.Icon, val title: String, val body: String, val gm: Boolean? = null)

    private class Release(val code: Long, val name: String, val items: List<Item>)

    /** Newest first; add each release at the top. Only the first two are shown, so older ones can go. */
    private val releases = listOf(
        Release(77, "0.8.27", listOf(
            Item(Gm.Icon.AA, "One music at a time",
                "When the truck's own music or radio takes over, Android Auto goes quiet and the phone's song pauses. A truck chime only quiets it for a moment."),
            Item(Gm.Icon.STATUS, "Weather, 5 hours ahead",
                "The weather card shows the next 5 hours with the sky, on a map around you. On the Sierra, hold P in Park to open it.", gm = false),
            Item(Gm.Icon.BATTERY, "Trip from the battery",
                "Trip efficiency now comes from the battery the truck really used, like GM's Current Trip."),
            Item(Gm.Icon.WIFI_CHECK, "Hotspot details stay put",
                "Until the pairing code is typed on the phone, Test no longer changes saved hotspot details. Edit them by hand."),
            Item(Gm.Icon.STATUS, "Clearer lamps",
                "A lamp that's off shows no bar at all, and music wins over charging on the driver card.", gm = false),
        )),
        Release(76, "0.8.26", listOf(
            Item(Gm.Icon.STATUS, "Versions in Settings",
                "Settings shows the truck app and the phone app with their release dates, and whether they're the right pair."),
            Item(Gm.Icon.PENCIL, "New pairing code",
                "If a phone that knew your code is lost or sold, tap New code under the code in Park. Then type the new code into AutoBridge Phone."),
            Item(Gm.Icon.EQ, "Only the EQ while driving",
                "While the truck is moving, the floating button opens just the equalizer presets. Settings opens in Park.", gm = true),
            Item(Gm.Icon.POWER, "Force Close asks first",
                "One stray tap no longer closes Android Auto mid-drive.", gm = false),
        )),
    )
    private val phoneItem = PHONE?.let { Item(Gm.Icon.PHONE_UPDATE, "Update the phone app", "Install AutoBridge Phone $it on your phone (same link as before). $PHONE_WHY") }

    private var shown: Dialog? = null

    /** Shows it if this version has news for this truck, nobody has tapped Got it yet, and the truck is parked. Over
     *  Android Auto too: it's on screen nearly all the time, so waiting for the start screen meant never showing. */
    fun maybeShow(c: Context) {
        if (shown != null) return
        val bridge = BridgeService.instance ?: return
        if (bridge.moving) return
        val p = c.getSharedPreferences("whatsNew", Context.MODE_PRIVATE)
        val version = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode
        if (p.getLong("seen", 0) >= version) return
        val gm = Settings.silverado(c)
        fun mine(list: List<Item>) = list.filter { it.gm == null || it.gm == gm }
        val sections = if (version == releases.first().code) releases.take(2).map { it.name to mine(it.items) }.filter { it.second.isNotEmpty() } else emptyList()
        val seen = { p.edit().putLong("seen", version).apply() }
        if (sections.isEmpty()) return seen()
        android.util.Log.i("AutoBridge", "What's new ${releases.first().name} shown (${sections.joinToString { it.first }})")
        shown = build(c, gm, listOfNotNull(phoneItem), sections) { seen(); hide() }
    }

    /** Driving or Android Auto's picture: put it away, it comes back at the next stop. */
    fun hide() { shown?.dismiss(); shown = null }

    private fun build(c: Context, gm: Boolean, first: List<Item>, sections: List<Pair<String, List<Item>>>, onOk: () -> Unit): Dialog {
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
            addView(text(28f, dim).apply { text = "WHAT'S NEW · ${sections.first().first}"; letterSpacing = 0.2f })
            addView(text(70f, white).apply { text = "Here's what changed" }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6) })
            fun row(item: Item) = addView(LinearLayout(c).apply {
                addView(Gm.IconView(c, item.icon), LinearLayout.LayoutParams(px(120), px(120)).apply { marginEnd = px(40) })
                addView(LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(46f, white).apply { text = item.title })
                    addView(text(34f, dim).apply { text = item.body }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(56) })
            first.forEach(::row)
            for ((i, sec) in sections.withIndex()) {
                addView(text(30f, dim).apply { text = "${sec.first} · ${if (i == 0) "THIS UPDATE" else "THE ONE BEFORE"}"; letterSpacing = 0.15f },
                    LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(64) })
                sec.second.forEach(::row)
            }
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
