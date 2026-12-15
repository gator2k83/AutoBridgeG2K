package dev.autobridge

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.Html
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

    /** [gm]: null for every car, true for the GM look (Silverado) only, false for the Sierra look only.
     *  [loud]: a warning in big bold letters; its body may use <b>. */
    private class Item(val icon: Gm.Icon, val title: String, val body: String, val gm: Boolean? = null, val loud: Boolean = false)

    private class Release(val code: Long, val name: String, val items: List<Item>)

    /** Newest first; add each release at the top. Only the first two are shown, so older ones can go. */
    private val releases = listOf(
        Release(85, "0.8.35", listOf(
            Item(Gm.Icon.AA, "GM's shortcut icons work with the driver map",
                "With Driver map on, the shortcut icons at the top of the screen (the camera, for one) open their apps again. " +
                    "The map now needs \"Display over other apps\". If your truck hasn't allowed it, turning Driver map on opens that page.",
                gm = false),
        )),
        Release(84, "0.8.34", listOf(
            Item(Gm.Icon.STATUS, "ENERGY, REGEN AND EFFICIENCY DO NOT MATCH GM'S NUMBERS RIGHT NOW",
                "<b>I'm testing how to close the gap. Until then, use GM's screen as the official number.</b><br><br>" +
                    "<b>GM:</b> the truck's own average for your current trip.<br><br>" +
                    "<b>AutoBridge:</b> adds up the battery power the truck shares with apps. It comes in whole kW, so small amounts get missed.",
                gm = false, loud = true),
        )),
        Release(83, "0.8.33", listOf(
            Item(Gm.Icon.STATUS, "Dog mode sign",
                "In Park, hold the P tile for a message to people walking by. It's only a sign: it can't run or check the climate, and the truck may shut off. Tap Close to end it.", gm = false),
            Item(Gm.Icon.BATTERY, "Efficiency tab",
                "The report now shows mi/kWh for each drive, your trend and average, and how outside temperature changes it.", gm = false),
            Item(Gm.Icon.CLOCK, "Live drive",
                "While driving, tap the middle of the truck bar for this drive's power graph. Shift to Park and it becomes the drive's report.", gm = false),
            Item(Gm.Icon.AA, "Cards open above the truck bar",
                "Tap the same tile again to close a card. With a card open, the EQ tile goes back to Android Auto; hold it for the EQ.", gm = false),
            Item(Gm.Icon.POWER, "Charge port left open",
                "The truck bar tells you when the charge port is open with no cable in.", gm = false),
            Item(Gm.Icon.GEAR, "Right size after a restart",
                "If the screen size changes, AutoBridge redraws itself, so nothing stays thin or stretched."),
        )),
        Release(82, "0.8.32", listOf(
            Item(Gm.Icon.BATTERY, "Speed gets its own graph",
                "In the drive report, speed now sits in its own graph under power and regen, with the average speed as a dashed line.", gm = false),
            Item(Gm.Icon.EQ, "EQ at low speed",
                "The EQ unlocks once you stop and stays unlocked up to 35 mph. Presets work any time."),
            Item(Gm.Icon.POWER, "Force Close in one tap",
                "Force Close shuts AutoBridge and Android Auto right away, no extra question."),
            Item(Gm.Icon.CLOCK, "New weather look",
                "Days along the bottom, bigger details and radar, and a smooth hourly temperature curve."),
            Item(Gm.Icon.WIFI_CHECK, "Wi-Fi Test with the phone app closed",
                "AutoBridge Phone remembers each truck's own hotspot, so Test passes even when the phone app is in the background."),
        )),
        Release(81, "0.8.31", listOf(
            Item(Gm.Icon.PENCIL, "New code, only when you choose",
                "In Park, New code asks before replacing this truck's code and ending its connection. Enter the new code in each phone for this truck. Cancel keeps the current code; hotspot details and other trucks stay saved."),
            Item(Gm.Icon.BATTERY, "Drive and charging reports",
                "In Park, tap the middle of the truck bar for your last drive or charge: power, regen and speed on one graph. Pinch to zoom.", gm = false),
            Item(Gm.Icon.BATTERY, "Range follows the battery",
                "Between the truck's own range updates, the range goes down as the battery does, instead of staying too high."),
            Item(Gm.Icon.PENCIL, "Pairing code: tap to show",
                "In Park, tap the code to show it for 3 minutes. Hidden, only the last four characters stay visible."),
            Item(Gm.Icon.LOG, "Answers you can read",
                "Wi-Fi Test and Send log answer in a box with OK, not a quick note that disappears."),
        )),
        Release(80, "0.8.30", listOf(
            Item(Gm.Icon.WIFI_CHECK, "One phone, several trucks",
                "AutoBridge Phone keeps the last 4 trucks' pairing codes, so the same phone connects to each of your trucks without typing a code again."),
        )),
        Release(79, "0.8.29", listOf(
            Item(Gm.Icon.STATUS, "Welcome and Read me",
                "A first screen explains setup and each feature, with the driver's agreement. Settings' Read me opens it again."),
        )),
        Release(78, "0.8.28", listOf(
            Item(Gm.Icon.AA, "Music comes back on its own",
                "If the truck doesn't hand Android Auto the speakers at first, it asks again every 2 seconds while music plays."),
            Item(Gm.Icon.LOG, "Send log tells you how it went",
                "From Settings, Send log says why when it can't send, and when the log is saved on the phone."),
            Item(Gm.Icon.WIFI_CHECK, "Steadier Wi-Fi check",
                "Before the pairing code is typed on the phone, Test asks for it. A device on the hotspot that doesn't answer properly can't pass for your phone."),
            Item(Gm.Icon.STATUS, "Switches look like switches",
                "An off switch keeps a faint grey bar. The Driver map reminder waits while you drive and comes back when you stop, until Got it.", gm = false),
        )),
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
        val sections = if (version == releases.first().code && mine(releases.first().items).isNotEmpty()) releases.take(2).map { it.name to mine(it.items) }.filter { it.second.isNotEmpty() } else emptyList()
        val seen = { p.edit().putLong("seen", version).apply() }
        if (sections.isEmpty()) return seen()
        android.util.Log.i("AutoBridge", "What's new ${releases.first().name} shown (${sections.joinToString { it.first }})")
        // Only while the truck hasn't seen the right phone app (an unknown one counts as not right).
        val phone = phoneItem?.takeUnless { Wireless.rightPair(Settings(c).phoneVersion.substringBefore(' ')) }
        shown = build(c, gm, listOfNotNull(phone), sections) { seen(); hide() }
    }

    /** The welcome guide was just agreed to: it already covered this version, so no second screen follows it. */
    fun markSeen(c: Context) = c.getSharedPreferences("whatsNew", Context.MODE_PRIVATE).edit()
        .putLong("seen", c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode).apply()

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
                    addView(text(if (item.loud) 64f else 46f, if (item.loud) AMBER else white).apply { text = item.title; if (item.loud) typeface = Fonts.of(c, Fonts.BOLD) })
                    addView(text(if (item.loud) 38f else 34f, if (item.loud) white else dim).apply { text = if (item.loud) Html.fromHtml(item.body, Html.FROM_HTML_MODE_LEGACY) else item.body }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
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
