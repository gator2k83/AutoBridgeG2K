package dev.autobridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * AutoBridge settings, shown over Android Auto when the owner taps the bar's charge door (or the
 * waiting screen's Settings button). Black and boxy like the truck's own screens: the Sierra on the
 * left with Equalizer / Android Auto and the system details, the battery and settings on the right.
 */
class SettingsPanel(
    context: Context,
    private val editWifi: () -> Unit,
    private val toast: (String) -> Unit,
    private val onShapeChanged: () -> Unit,
    private val onExit: () -> Unit,
) : FrameLayout(context) {
    private val s = Settings(context)
    /** Set when a tile changed Android Auto's shape; applied (with a restart if connected) on close. */
    private var shapeChanged = false
    /** Sizes are taken from the 2012 px wide mockup and scaled to this screen; on a wide, short screen
     *  (Silverado EV) the height decides, so the whole page fits. */
    private val k = TruckDialog.scale(context)
    /** Silverado EV: GM's Chevrolet look and a layout for its wide, short screen. Sierra: unchanged. */
    private val silverado = Settings.silverado(context)

    private val phone = fact()
    private val version = sysValue(); private val phoneApp = sysValue(); private val picture = sysValue(); private val sound = sysValue()
    /** Typed once into AutoBridge Phone: proves to each side it's talking to the other, not someone else on the hotspot. */
    private val pairing = sysValue().apply {
        typeface = Typeface.MONOSPACE; text = masked(s.pairCode)
        contentDescription = "Pairing code, hidden. Tap in Park to show it for 3 minutes"
        // The code proves the truck and phone to each other: hidden in photos and screenshots, shown 3 minutes per tap in Park.
        setOnClickListener {
            when (BridgeService.instance?.moving) {
                false -> { text = s.pairCode; contentDescription = "Pairing code ${s.pairCode.toCharArray().joinToString(" ")}, shown for 3 minutes"; removeCallbacks(hideCode); postDelayed(hideCode, 3 * 60_000L) }
                null -> toast("Open AutoBridge once, then try again")
                true -> toast("Park the truck to see the pairing code")
            }
        }
    }
    private val hideCode: Runnable = Runnable { pairing.text = masked(s.pairCode); pairing.contentDescription = "Pairing code, hidden. Tap in Park to show it for 3 minutes" }
    private lateinit var eqButton: View
    private lateinit var aaGlyph: GlyphView
    private val hotspot = text(30f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
    private val hotspotDetail = text(22f, MUTED, mono = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
    private val voiceDetail = text(26f, MUTED).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
    private val tiles = mutableListOf<() -> Unit>()
    private val iconLamps = mutableListOf<() -> Unit>()
    private val sizeDetail = text(26f, MUTED)
    private val batteryPanel = BatteryPanel(context, k)
    private val settingsPage = LinearLayout(context)
    private val truckPicture = ImageView(context).apply { setImageResource(R.drawable.sierra_truck); adjustViewBounds = true }
    private val truckName = text(76f, light = true).apply { letterSpacing = 0.26f }
    private val gmDot = View(context)
    private val gmSize = Gm.text(context, k, 62f, weight = Fonts.MEDIUM).apply { gravity = Gravity.CENTER }
    private val gmLayout = Gm.text(context, k, 40f, Gm.DIM)
    private val eqPanel: EqPanel = EqPanel(context, k, silverado) { eqPanel.close(); this@SettingsPanel.close() }

    init {
        setBackgroundColor(BLACK)
        isClickable = true  // nothing underneath gets the touches
        visibility = GONE
        if (silverado) buildGm() else buildSierra()
        addView(eqPanel, LayoutParams(-1, -1))  // on top of the settings page when open
        eqPanel.onClosed = {  // the Equalizer light follows the EQ switch
            if (locked()) close() else { settingsPage.visibility = VISIBLE; refresh() }  // driving: no settings page under the EQ
        }
    }

    private fun buildSierra() {
        val hero = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(40), px(56), px(40), px(40))
            background = TruckBar.chamfer(BLACK, OUTLINE, px(44).toFloat())
            addView(text(26f, MUTED).apply { text = "AUTOBRIDGE"; letterSpacing = 0.25f })
            addView(truckPicture, LinearLayout.LayoutParams(px(440), -2).apply { topMargin = px(16) })
            addView(truckName, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(28) })
            addView(text(26f, MUTED).apply { text = "WIRELESS ANDROID AUTO"; letterSpacing = 0.25f }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(10) })
            addView(LinearLayout(context).apply {
                eqButton = bigButton(Glyph.EQ, "Equalizer", momentary = false) { openEqPage() }
                addView(eqButton, LinearLayout.LayoutParams(0, px(250), 1f))
                addView(bigButton(Glyph.AA, "Android Auto") { close() }, LinearLayout.LayoutParams(0, px(250), 1f).apply { marginStart = px(22) })
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(30) })
            addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))
            // Below: the phone, the hotspot it joins (set once, so kept quiet), then system details only needed when something isn't working.
            addView(phone, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(24) })
            addView(text(22f, MUTED).apply { text = "Truck hotspot" }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14) })
            addView(hotspot, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(2) })
            addView(hotspotDetail, LinearLayout.LayoutParams(-1, -2))
            addView(LinearLayout(context).apply {
                addView(small("Test") {
                    val service = BridgeService.instance ?: return@small toast("AutoBridge isn't running")
                    toast("Checking the hotspot details with your phone…")
                    service.testWifi { toast(it); refresh() }
                }, LinearLayout.LayoutParams(-2, px(96)))
                addView(small("Edit") { editWifi() }, LinearLayout.LayoutParams(-2, px(96)).apply { marginStart = px(16) })
                addView(small("Forget") { confirmForget() }, LinearLayout.LayoutParams(-2, px(96)).apply { marginStart = px(16) })
                // Not a hotspot action: set apart, and named for what it does (stops AutoBridge until it's opened again).
                addView(small("Force close") { onExit() }.apply { contentDescription = "Force close AutoBridge and Android Auto until you open it again" },
                    LinearLayout.LayoutParams(-2, px(96)).apply { marginStart = px(40) })
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14) })
            addView(View(context).apply { setBackgroundColor(0xFF2A2D31.toInt()) }, LinearLayout.LayoutParams(-1, px(2)).apply { topMargin = px(18) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                for ((key, value) in listOf("Truck app" to version, "Phone app" to phoneApp, "Picture" to picture, "Sound" to sound, "Pairing code" to pairing)) {
                    addView(LinearLayout(context).apply {
                        addView(text(22f, MUTED).apply { text = if (value === pairing) "Pairing code (tap to show)" else key; gravity = Gravity.CENTER_VERTICAL }, LinearLayout.LayoutParams(px(190), -1))
                        addView(value, LinearLayout.LayoutParams(0, -2, 1f))
                        if (value === pairing) addView(small("New code") { confirmNewCode() }, LinearLayout.LayoutParams(-2, px(96)))
                        if (value === pairing) {
                            value.minHeight = px(96); value.gravity = Gravity.CENTER_VERTICAL  // a finger-tall strip to tap
                        }
                    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14) })
            addView(LinearLayout(context).apply {
                addView(text(22f, MUTED).apply { text = "Built by Vladimyr Merci\nfacebook.com/share/1CDtk9WNpE" }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(small("Read me") { Guide.readMe(context) }, LinearLayout.LayoutParams(-2, px(96)))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(22) })
        }
        val right = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(batteryPanel, LinearLayout.LayoutParams(-1, -2))  // no heading: it's plainly the battery
            addView(text(34f).apply { text = "DISPLAY"; letterSpacing = 0.22f }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(26) })
            addView(text(26f, MUTED).apply { text = "Lit buttons are on. Changes restart Android Auto when you go back to it." },
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(2); bottomMargin = px(16) })
            // No title: on the Sierra the 4 buttons need the whole width (a title was squeezed to "⋯"); DISPLAY above names it.
            addView(row(text(40f).apply { visibility = GONE }, text(26f, MUTED).apply { visibility = GONE },
                toggle("Truck bar", "Battery, range, speed and power under Android Auto", { s.barEnabled }) { s.barEnabled = it },
                toggle("Status bar", "Time, phone and alerts at the top. Off gives Android Auto the space", { s.statusBarShown }) { s.statusBarShown = it },
                toggle("HD picture", "1440p (H.265), drops to 1080p by itself", { s.hevcEnabled }) { s.hevcEnabled = it },
                toggle("Driver map", "Android Auto's map on the driver display, instead of GM's turn arrows", { s.driverMap }) {
                    s.driverMap = it
                    DriverMap.setTurnArrows(context, !it)
                    // GM picks which app owns the driver display when the screen starts up.
                    // Something to do, not just news: a box that stays until it's read.
                    // The map shows as an overlay only with "Display over other apps"; without it GM's shortcut icons stop working.
                    if (it && !DriverMap.askOverlay(context)) toast("This truck can't allow Display over other apps: GM's shortcut icons won't work with the map on")
                    if (it) driverMapBox = TruckDialog.show(context, "Driver map on", "Once, while parked: hold End Call about 30 s to restart the truck's screen.", ok = "Got it", cancel = null) { true }
                        .apply { setOnDismissListener { driverMapBox = null } }  // Got it or Back: read, so it doesn't come back
                    else toast("Driver map off. GM's turn arrows come back after the truck's screen restarts.")
                }))
            // Android Auto's density, kept separately for each truck bar / status bar combination.
            addView(row(text(40f).apply { text = "Android Auto size" }, sizeDetail,
                button("−") { setDpi(Display.dpi(context) - DPI_STEP) },
                button("Auto") { s.aaDpi = 0; shapeChanged = true; refresh() },
                button("+") { setDpi(Display.dpi(context) + DPI_STEP) }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(22) })
            addView(row(text(40f).apply { text = "Android Auto icons" }, text(26f, MUTED).apply { text = "Lit: shown" },
                *listOf(Settings.HIDE_CLOCK to "Clock", Settings.HIDE_SIGNAL to "Signal", Settings.HIDE_BATTERY to "Battery").map { (bit, label) ->
                    Lamp.button(context, k, label, momentary = false) { s.aaHidden = s.aaHidden xor bit; shapeChanged = true; refresh() }.apply {
                        minWidth = px(150); setPadding(px(26), 0, px(26), px(6))
                        iconLamps += { Lamp.lit(this, s.aaHidden and bit == 0) }
                    }
                }.toTypedArray()), LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(22) })
            addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))  // spare height goes here, so Close app ends level with the left card
            header("PHONE")
            addView(LinearLayout(context).apply {
                addView(row(text(40f).apply { text = "Voice" }, voiceDetail, button("Change") {
                    VoiceAssistant.picker(context)?.let { runCatching { context.startActivity(it) } } ?: toast("This truck has no assistant setting")
                }), LinearLayout.LayoutParams(0, -2, 1f))
                addView(row(text(40f).apply { text = "Send log" }, text(26f, MUTED).apply { text = "To the phone" }, button("Send") {
                    sendLog()
                }), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = px(22) })
            })
        }
        addView(settingsPage.apply {
            setPadding(px(64), px(70), px(64), px(40))
            // Scrolls on shorter screens (Silverado EV), so Edit and the pairing code are never cut off.
            addView(ScrollView(context).apply { isFillViewport = true; addView(hero) }, LinearLayout.LayoutParams(px(820), -1))
            addView(ScrollView(context).apply { isFillViewport = true; addView(right) }, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = px(56) })
        }, LayoutParams(-1, -1))
        Lamp.film(settingsPage)
    }

    // ---- the Silverado page: setup on the left, everything else as GM launcher items on the right, no battery card ----

    private fun buildGm() {
        background = Gm.Glass()
        fun TextView.size(u: Float, color: Int = Gm.WHITE) = apply { setTextSize(TypedValue.COMPLEX_UNIT_PX, u * k); setTextColor(color) }
        fun gap(u: Int) = View(context).also { it.layoutParams = LinearLayout.LayoutParams(1, px(u)) }
        fun row(vararg items: View) = LinearLayout(context).apply { items.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) } }
        fun group(title: String, note: TextView?, body: View) = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(context).apply {
                gravity = Gravity.BOTTOM
                addView(Gm.text(context, k, 40f, Gm.DIM).apply { text = title })  // never smaller than its note
                note?.let { addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginStart = px(30) }) }
            })
            addView(body, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(6) })
        }
        fun toggleItem(icon: Gm.Icon, title: String, detail: String, get: () -> Boolean, set: (Boolean) -> Unit) =
            Gm.item(context, k, icon, title, 40f, 92) { set(!get()); shapeChanged = true; refresh() }.apply {
                tiles += { Lamp.lit(this, get()); contentDescription = "$title. $detail" }
            }
        fun iconItem(bit: Int, icon: Gm.Icon, title: String) =
            Gm.item(context, k, icon, title, 40f, 92) { s.aaHidden = s.aaHidden xor bit; shapeChanged = true; refresh() }.apply {
                iconLamps += { Lamp.lit(this, s.aaHidden and bit == 0); contentDescription = "Android Auto's $title icon" }
            }

        val left = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(Gm.text(context, k, 34f, Gm.DIM).apply { text = "AUTOBRIDGE"; letterSpacing = 0.2f })
            addView(Gm.text(context, k, 76f, weight = Fonts.MEDIUM).apply {
                text = if (Settings.cadillac(s.make)) "VISTIQ"
                    else SpannableStringBuilder("SILVERADO EV").apply { setSpan(android.text.style.TypefaceSpan(Fonts.of(context, Fonts.LIGHT)), 10, 12, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
                letterSpacing = 0.06f; maxLines = 1
            })
            addView(Gm.text(context, k, 34f, Gm.DIM).apply { text = "Wireless Android Auto" })
            addView(gap(26))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(gmDot, LinearLayout.LayoutParams(px(26), px(26)).apply { marginEnd = px(20) })
                addView(phone.size(52f))
            })
            addView(gap(22))
            addView(Gm.text(context, k, 34f, Gm.DIM).apply { text = "Truck hotspot" })
            addView(hotspot.size(48f))
            addView(hotspotDetail.size(40f, Gm.DIM).apply { typeface = Fonts.of(context) })
            addView(row(
                Gm.item(context, k, Gm.Icon.WIFI_CHECK, "Check Wi-Fi", 36f, 72) {
                    val service = BridgeService.instance ?: return@item toast("AutoBridge isn't running")
                    toast("Checking the hotspot details with your phone…")
                    service.testWifi { toast(it); refresh() }
                },
                Gm.item(context, k, Gm.Icon.PENCIL, "Edit", 36f, 72) { editWifi() },
                Gm.item(context, k, Gm.Icon.TRASH, "Forget", 36f, 72) { confirmForget() },
            ), LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
            addView(gap(18))
            addView(Gm.text(context, k, 34f, Gm.DIM).apply { text = "Pairing code, for AutoBridge Phone · tap to show" })
            addView(pairing.size(78f).apply { typeface = Fonts.of(context, Fonts.MEDIUM); letterSpacing = 0.14f })
            addView(Gm.item(context, k, Gm.Icon.PENCIL, "New code", 36f, 92) { confirmNewCode() })
            addView(gap(18))
            for ((key, value) in listOf("Truck app" to version, "Phone app" to phoneApp, "Picture" to picture, "Sound" to sound)) {
                addView(LinearLayout(context).apply {
                    addView(Gm.text(context, k, 40f, Gm.DIM).apply { text = key; maxLines = 1 }, LinearLayout.LayoutParams(px(250), -2))
                    addView(value.size(40f), LinearLayout.LayoutParams(0, -2, 1f))
                })
            }
            addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))
            addView(Gm.text(context, k, 30f, 0x55FFFFFF).apply { text = "Built by Vladimyr Merci · facebook.com/share/1CDtk9WNpE"; maxLines = 1 })
        }
        val right = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(group("AutoBridge", null, row(
                Gm.item(context, k, Gm.Icon.AA, "Android Auto", 40f, 92) { close() },
                Gm.item(context, k, Gm.Icon.EQ, "Equalizer", 40f, 92) { openEqPage() }.also { eqButton = it },
                Gm.item(context, k, Gm.Icon.MIC, "Voice", 40f, 92) {
                    VoiceAssistant.picker(context)?.let { runCatching { context.startActivity(it) } } ?: toast("This truck has no assistant setting")
                },
                Gm.item(context, k, Gm.Icon.LOG, "Send Log", 40f, 92) { sendLog() },
                Gm.item(context, k, Gm.Icon.POWER, "Force Close", 40f, 92) { onExit() }.apply {
                    contentDescription = "Force close AutoBridge and Android Auto until you open it again"
                },
            )))
            addView(gap(30))
            // No truck bar here: GM's own bar sits at the bottom of the Silverado's screen.
            addView(group("Screen", Gm.text(context, k, 40f, Gm.DIM).apply { text = "Changes restart Android Auto when you go back to it" }, row(
                toggleItem(Gm.Icon.STATUS, "Status Bar", "Time, phone and alerts at the top. Off gives Android Auto the space", { s.statusBarShown }) { s.statusBarShown = it },
                toggleItem(Gm.Icon.HD, "HD Picture", "1440p (H.265), drops to 1080p by itself", { s.hevcEnabled }) { s.hevcEnabled = it },
                iconItem(Settings.HIDE_CLOCK, Gm.Icon.CLOCK, "Clock"),
                iconItem(Settings.HIDE_SIGNAL, Gm.Icon.SIGNAL, "Signal"),
                iconItem(Settings.HIDE_BATTERY, Gm.Icon.BATTERY, "Battery"),
            )))
            addView(gap(30))
            addView(group("Android Auto Size", gmLayout, LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(Gm.item(context, k, Gm.Icon.MINUS, "Smaller", 40f, 92) { setDpi(Display.dpi(context) - DPI_STEP) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    addView(gmSize)
                    setOnClickListener { s.aaDpi = 0; shapeChanged = true; refresh() }  // back to Auto
                    contentDescription = "Android Auto size. Tap for Auto"
                }, LinearLayout.LayoutParams(0, -2, 1.6f))
                addView(Gm.item(context, k, Gm.Icon.PLUS, "Bigger", 40f, 92) { setDpi(Display.dpi(context) + DPI_STEP) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(View(context), LinearLayout.LayoutParams(0, 1, 2.4f))  // the row of five above sets the column widths
            }))
        }
        addView(settingsPage.apply {
            setPadding(px(70), px(40), px(70), px(30))
            // A short screen still never cuts anything off: each side scrolls only if it must.
            addView(ScrollView(context).apply { isFillViewport = true; addView(left) }, LinearLayout.LayoutParams(0, -1, 26f))
            addView(View(context).apply { setBackgroundColor(Gm.RULE) }, LinearLayout.LayoutParams(px(2), -1).apply { marginStart = px(50); marginEnd = px(50) })
            addView(ScrollView(context).apply { isFillViewport = true; addView(right) }, LinearLayout.LayoutParams(0, -1, 70f))
        }, LayoutParams(-1, -1))
    }

    /** The settings page under the EQ isn't drawn: its charging sweep would otherwise redraw 25 times a second unseen. */
    private fun openEqPage() { eqPanel.open(); settingsPage.visibility = INVISIBLE }

    /** The page closed (the start screen underneath starts drawing again). */
    var onClosed = {}

    /** Other settings require Park; the EQ has its own speed-based editing rule. */
    private fun locked() = BridgeService.instance?.moving != false  // the look (silverado) never decides this

    fun open() {
        if (!shapeChanged) shapeAtOpen = shape()  // a change left by driving off still applies on the next close
        visibility = VISIBLE; refresh(); showTruck(BridgeService.latestTruck)
        if (locked() && eqPanel.visibility != VISIBLE) openEqPage()
    }

    /** Closes the EQ and the settings page under it, straight back to Android Auto. */
    fun closeAll() { eqPanel.close(); close() }
    val eqOpen get() = visibility == VISIBLE && eqPanel.visibility == VISIBLE

    /** Straight to the equalizer from the truck bar; its gear and Android Auto buttons work as usual. */
    fun openEq() { open(); if (eqPanel.visibility != VISIBLE) openEqPage() }

    /** The settings that change Android Auto's shape; a tile tapped on and back off changes nothing. */
    private fun shape() = listOf<Any>(s.barEnabled, s.statusBarShown, s.hevcEnabled, s.aaDpi, s.aaHidden, s.driverMap)
    private var shapeAtOpen = emptyList<Any>()

    private fun setDpi(dpi: Int) { s.aaDpi = dpi.coerceIn(DPI_MIN, DPI_MAX); shapeChanged = true; refresh() }

    /** Live truck data while the page is open. */
    fun showTruck(t: Truck) {
        if (visibility != VISIBLE) return
        batteryPanel.show(t)
        eqPanel.accessChanged()
    }

    /** True if the page was open (so Back closes it instead of leaving AutoBridge). */
    /** The truck's general restrictions changed. Driving off closes Settings; an open EQ keeps its own speed-based access,
     *  without the restart a shape change needs (that waits for the next close, or the next connection). */
    fun movingChanged() {
        if (locked()) dismissNewCode()
        eqPanel.refresh()
        if (locked()) { forgetDialog?.dismiss(); forgetDialog = null }  // driving off closes the Park-only Forget box
        if (locked()) { pairing.removeCallbacks(hideCode); hideCode.run() }  // driving off hides a shown code
        // A parked-only reminder: put away while driving, back at the next stop until Got it.
        driverMapBox?.let { if (locked()) it.hide() else it.show() }
        if (locked() && visibility == VISIBLE && eqPanel.visibility != VISIBLE) { visibility = GONE; onClosed() }  // the EQ keeps its own speed-based access
    }

    /** Driver map's "hold End Call" reminder until Got it, kept so driving off can put it away. */
    private var driverMapBox: android.app.Dialog? = null

    /** Settings covers the start screen's log, so a log that couldn't be sent says why here. */
    private fun sendLog() {
        val b = BridgeService.instance ?: return toast("AutoBridge isn't running yet")
        b.sendLogs("settings")?.let(toast)
    }

    /** See [EqPanel.shown]. */
    fun shown(visible: Boolean) {
        if (!visible || locked()) dismissNewCode()
        if (!visible || locked()) { pairing.removeCallbacks(hideCode); hideCode.run() }
        eqPanel.shown(visible && visibility == VISIBLE)
    }

    fun close(): Boolean = eqPanel.close() || (visibility == VISIBLE).also {
        dismissNewCode()
        visibility = GONE
        pairing.removeCallbacks(hideCode); hideCode.run()  // a shown code doesn't stay up behind a closed page
        onClosed()
        if (shapeChanged && shape() != shapeAtOpen) onShapeChanged()
        shapeChanged = false
    }

    /** Also called when Android Auto starts or stops and after the hotspot details change, while the page is open. */
    fun refresh() {
        // The Sierra picture and name, the Silverado's name (no Silverado picture yet), or any other car's own model name.
        val sierra = Settings.sierra(context)
        val name = when { silverado -> "SILVERADO EV"; sierra -> "SIERRA EV"; else -> s.model.uppercase().ifBlank { s.make.uppercase() } }
        val first = name.substringBefore(' ')
        truckName.text = SpannableStringBuilder(name).apply { setSpan(android.text.style.TypefaceSpan(Fonts.of(context, Fonts.BOLD)), 0, first.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        truckName.setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (name.length > 9) 56f else 76f) * k)  // a longer name on one line
        truckPicture.visibility = if (sierra) VISIBLE else GONE
        if (visibility != VISIBLE) return
        tiles.forEach { it() }
        iconLamps.forEach { it() }
        // What these bars give Android Auto, and the layout it should pick from that (the size is the last measured one).
        val dpi = Display.dpi(context)
        val w = s.viewW.takeIf { it > 0 }; val h = s.viewH.takeIf { it > 0 }
        sizeDetail.text = (if (s.aaDpi > 0) "$dpi" else "Auto $dpi") +
            (if (w != null && h != null) " · ${Display.layout(w, h, dpi)}" else "")
        hotspot.text = s.ssid.ifEmpty { "Not set" }
        hotspotDetail.text = if (s.bssid.isEmpty()) (if (silverado) "Enter it with Edit, then tap Check Wi-Fi" else "Open AutoBridge Phone, or Edit") else "${s.bssid} · password ${if (s.password.isEmpty()) "missing" else "saved"}"
        voiceDetail.text = if (VoiceAssistant.held(context)) "Google, through the phone" else "Truck assistant"  // the whole status didn't fit
        version.text = Wireless.dated(BuildConfig.VERSION_NAME, BuildConfig.RELEASE_DATE)
        // With whether the two are the right pair: the truck names the phone app it needs.
        phoneApp.text = s.phoneVersion.split(' ').let { v ->
            when {
                // Only an answer signed with the pairing code tells the version, so before the code that's what's missing.
                v[0].isEmpty() && !s.pairedByCode -> "Type this truck's pairing code into AutoBridge Phone to check it"
                v[0].isEmpty() -> "Older, or not seen yet: needs ${Wireless.PHONE_NEEDED}"
                Wireless.rightPair(v[0]) -> Wireless.dated(v[0], v.getOrNull(1)) + " · right pair ✓"
                else -> Wireless.dated(v[0], v.getOrNull(1)) + " · update to ${Wireless.PHONE_NEEDED}"
            }
        }
        val service = BridgeService.instance
        val video = service?.video
        phone.text = BridgeService.phoneName ?: "No phone yet"
        picture.text = video?.let { "${it.codecH}p, ${if (service.hevc) "H.265" else "H.264"}" } ?: "Not connected"
        val eqWord = "EQ ${if (Equalizer.music.enabled) "on" else "off"}"
        sound.text = if (video != null) "${AudioOut.MUSIC_HZ / 1000} kHz stereo, $eqWord" else eqWord  // no rate with nothing playing
        Lamp.lit(eqButton, Equalizer.music.enabled)  // lit while the EQ is on
        if (silverado) {
            gmSize.text = if (s.aaDpi > 0) "$dpi" else "Auto $dpi"
            gmLayout.text = if (w != null && h != null) Display.layout(w, h, dpi) else ""
            (gmSize.parent as View).contentDescription = "Android Auto size ${gmSize.text}. Tap for Auto"
            gmDot.background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(if (BridgeService.phoneName == null) 0xFFF3B340.toInt() else Gm.BLUE) }
            return
        }
        aaGlyph.running = video != null  // Android Auto blue while it runs, grey when not
        aaGlyph.invalidate(); (aaGlyph.parent as View).contentDescription = "Android Auto, ${if (video != null) "running" else "not connected"}"
    }

    /** Destructive actions ask first and say what happens next. */
    private var forgetDialog: android.app.Dialog? = null
    private var newCodeDialog: android.app.Dialog? = null

    private fun dismissNewCode() { newCodeDialog?.dismiss(); newCodeDialog = null }

    override fun onDetachedFromWindow() {
        dismissNewCode()
        pairing.removeCallbacks(hideCode); hideCode.run()
        forgetDialog?.dismiss()
        super.onDetachedFromWindow()
    }  // app closing: no leaked window

    private fun confirmNewCode() {
        if (locked()) return toast("Park the truck to make a new pairing code")
        if (newCodeDialog?.isShowing == true) return
        newCodeDialog = TruckDialog.show(context, "Make a new pairing code?",
            "This ends the current Android Auto connection and stops phones using the old code from reconnecting. Enter the new code in every phone you want to use with this truck. Saved hotspot details and other trucks' pairings stay unchanged.",
            ok = "New code", width = 1200) {
            val service = BridgeService.instance
            if (visibility != VISIBLE || newCodeDialog?.isShowing != true || locked() || service == null) {
                toast("Park the truck and open Settings to make a new pairing code")
                true
            } else if (service.newPairCode()) {
                pairing.removeCallbacks(hideCode); hideCode.run()
                refresh()
                toast("New pairing code made. Tap it in Park to see it, then enter it in AutoBridge Phone")
                true
            } else {
                toast("Could not save the new code. Keep AutoBridge open and try New code again")
                true
            }
        }
    }

    private fun confirmForget() {
        val name = s.ssid.ifEmpty { return toast("No hotspot details to forget") }
        forgetDialog = TruckDialog.show(context, "Forget $name?", "Android Auto stops connecting until the phone sends the details again, or you type them in Edit.",
            ok = "Forget", width = 1100) { s.forget(); refresh(); toast("Forgot $name"); true }
    }

    // ---- building blocks, in the truck's boxy style ----

    private fun px(v: Int) = (v * k).roundToInt()

    private fun text(size: Float, color: Int = WHITE, mono: Boolean = false, light: Boolean = false) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k); setTextColor(color)
        typeface = when { mono -> Typeface.MONOSPACE; light -> Fonts.of(context, Fonts.LIGHT); else -> Fonts.of(context) }
    }

    /** One line, cut with "…" so a long phone name can't run into the next column. */
    private fun fact() = text(40f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }

    private fun sysValue() = text(22f, LIGHT).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }

    private fun LinearLayout.header(title: String) =
        addView(text(28f, MUTED).apply { text = title; letterSpacing = 0.22f }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(24); bottomMargin = px(12) })

    private fun row(title: TextView, detail: TextView, vararg actions: View) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(px(36), px(24), px(32), px(24))
        for (t in listOf(title, detail)) { t.maxLines = 1; t.ellipsize = android.text.TextUtils.TruncateAt.END }
        background = TruckBar.chamfer(BLACK, OUTLINE, px(24).toFloat())
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(detail) }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.forEach { addView(it, LinearLayout.LayoutParams(-2, px(96)).apply { marginStart = px(24) }) }
    }

    private fun button(label: String, onClick: () -> Unit) = Lamp.button(context, k, label, onClick = onClick).apply {
        minWidth = px(150); setPadding(px(26), 0, px(26), px(6))
    }

    /** A switch in a row; its lamp is lit while on. Tap to switch. */
    private fun toggle(title: String, detail: String, get: () -> Boolean, set: (Boolean) -> Unit) =
        Lamp.button(context, k, title, momentary = false) { set(!get()); shapeChanged = true; refresh() }.apply {  // the size row follows the bars
            minWidth = px(150); setPadding(px(24), 0, px(24), px(6))
            tiles += { Lamp.lit(this, get()); contentDescription = "$title. $detail" }
        }

    /** A quiet button for set-once things like the hotspot. */
    private fun small(label: String, onClick: () -> Unit) = Lamp.button(context, k, label, size = 24f, cut = 14f, onClick = onClick).apply {
        minWidth = px(120); setPadding(px(22), 0, px(22), px(6))
    }

    /** All but the last 4 characters as dots, dashes kept: enough to match it with the phone, not enough to use. */
    private fun masked(code: String) = code.mapIndexed { i, ch -> if (ch == '-' || i >= code.length - 4) ch else '•' }.joinToString("")

    enum class Glyph { EQ, AA, EDIT }

    private companion object {
        const val DPI_STEP = 10
        const val DPI_MIN = 80
        const val DPI_MAX = 480
    }

    /** A square button: icon over its label, in the truck's boxy style. */
    private fun bigButton(glyph: Glyph, label: String, momentary: Boolean = true, onClick: () -> Unit) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, 0, 0, px(14))
        val g = GlyphView(context, glyph)
        if (glyph == Glyph.AA) aaGlyph = g
        addView(g, LinearLayout.LayoutParams(px(96), px(96)))
        addView(text(32f).apply { text = label }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(22) })
        Lamp.style(this, k, px(26).toFloat(), momentary)
        setOnClickListener { onClick() }
    }

    /** The button pictures: EQ sliders, a pencil, or Android Auto's round badge (blue while it runs, grey when not). */
    class GlyphView(c: Context, private val glyph: Glyph) : View(c) {
        var running = false
            set(v) { if (field != v) { field = v; invalidate() } }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val u = width / 48f
            p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            if (glyph == Glyph.EQ) {  // three tracks, each with a slim fader cap and its small red lamp, at different heights
                for ((x, y) in listOf(10f to 30f, 24f to 15f, 38f to 25f)) {
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * u; p.color = WHITE; c.drawLine(x * u, 5 * u, x * u, 43 * u, p)
                    val cap = android.graphics.Path().apply {  // 12 x 5, corners cut
                        moveTo((x - 5) * u, (y - 2.5f) * u); lineTo((x + 5) * u, (y - 2.5f) * u); lineTo((x + 6) * u, (y - 1.5f) * u)
                        lineTo((x + 6) * u, (y + 1.5f) * u); lineTo((x + 5) * u, (y + 2.5f) * u); lineTo((x - 5) * u, (y + 2.5f) * u)
                        lineTo((x - 6) * u, (y + 1.5f) * u); lineTo((x - 6) * u, (y - 1.5f) * u); close()
                    }
                    p.style = Paint.Style.FILL; p.color = BLACK; c.drawPath(cap, p)
                    p.style = Paint.Style.STROKE; p.color = WHITE; c.drawPath(cap, p)
                    p.strokeWidth = 1.6f * u; p.color = 0xFFE0303A.toInt(); c.drawLine((x - 1.5f) * u, y * u, (x + 1.5f) * u, y * u, p)
                }
                return
            }
            if (glyph == Glyph.EDIT) {  // a pencil, tip at the bottom left
                p.style = Paint.Style.STROKE; p.strokeWidth = 3 * u; p.color = WHITE
                c.save(); c.rotate(-45f, 24 * u, 24 * u)
                c.drawPath(android.graphics.Path().apply {
                    moveTo(4 * u, 24 * u); lineTo(13 * u, 18 * u); lineTo(44 * u, 18 * u); lineTo(44 * u, 30 * u); lineTo(13 * u, 30 * u); close()
                }, p)
                c.drawLine(36 * u, 18 * u, 36 * u, 30 * u, p)  // the eraser band
                c.restore()
                return
            }
            drawAa(c, p, 24 * u, 24 * u, 22 * u, running)
        }
        companion object {
            private const val AA_BLUE = 0xFF1A73E8.toInt(); private const val AA_GREY = 0xFF3C4043.toInt()
            /** The Android Auto button's badge, centered at [cx], [cy]: blue while it runs, grey when not. The truck bar's EQ tile draws the same one. */
            fun drawAa(c: Canvas, p: Paint, cx: Float, cy: Float, radius: Float, running: Boolean) {
                val u = radius / 22
                p.shader = null; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
                p.style = Paint.Style.FILL; p.color = if (running) AA_BLUE else AA_GREY; c.drawCircle(cx, cy, radius, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 5 * u; p.color = if (running) WHITE else 0xFF9AA0A6.toInt()
                c.drawPath(android.graphics.Path().apply { moveTo(cx - 10 * u, cy + 9 * u); lineTo(cx, cy - 11 * u); lineTo(cx + 10 * u, cy + 9 * u) }, p)  // the "A" road arrow
            }
        }
    }

}
