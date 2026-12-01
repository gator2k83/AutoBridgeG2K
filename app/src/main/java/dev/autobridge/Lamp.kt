package dev.autobridge

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** The truck's colours, shared by every AutoBridge screen. */
internal const val BLACK = 0xFF000000.toInt()
internal const val WHITE = 0xFFD2D5D8.toInt()  // owner: full white (F1F3F4) glowed and spilled over on the truck's screen
internal const val LIGHT = 0xFFBDC1C6.toInt()
internal const val MUTED = 0xFF9AA0A6.toInt()
internal const val OUTLINE = 0xFF8E939B.toInt()  // the truck's button outline grey
internal const val OUTLINE_DULL = 0xFF404245.toInt()  // the same under black film, like the EQ's top lights (Custom 1–3, the EQ's frame)
internal const val GREEN = 0xFF81C995.toInt()  // charging, good
internal const val AMBER = 0xFFF2BD64.toInt()  // warnings, reverse
internal const val BLUE = 0xFF8AB4F8.toInt()   // gear, rain

/** GM's button shape: square, top-right corner cut on a diagonal, thin outline. */
internal class Chamfer(private val fill: Int, var stroke: Int, private val cut: Float) : android.graphics.drawable.Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val b = bounds; val w = 2f; val h = w / 2
        val path = android.graphics.Path().apply {
            moveTo(b.left + h, b.top + h); lineTo(b.right - cut, b.top + h); lineTo(b.right - h, b.top + cut)
            lineTo(b.right - h, b.bottom - h); lineTo(b.left + h, b.bottom - h); close()
        }
        p.style = Paint.Style.FILL; p.color = fill; c.drawPath(path, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = w; p.color = stroke; c.drawPath(path, p)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Deprecated("Drawable API") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}

/**
 * The 0.8 button: black, white text, the truck's chamfered outline, and a red lamp strip a few pixels
 * inside the bottom edge. The lamp is lit while a switch or choice is on; for an action it lights while
 * pressed. Every button springs when pressed.
 */
class LampDrawable(private val cut: Float, private val k: Float) : Drawable() {
    var on = false
        set(v) { if (field != v) { field = v; invalidateSelf() } }
    /** A row of small lights centred along the top, left to right, each its colour; null none (the EQ page runs them with the music). */
    /** Also told every touch on the button (after its spring), for a press-and-hold that shows progress. */
    var touch: ((MotionEvent) -> Unit)? = null
    /** False: no red lamp strip at all (Sierra EQ presets and Custom, shown by their top lights instead). */
    /** The lamp's lit colour; [LAMP_DULL] (no glow) for the Sierra EQ's top row, under black film like its other lights. */
    var onColor = LAMP_ON
        set(v) { if (field != v) { field = v; invalidateSelf() } }
    /** The lamp's width as a share of the button's, centred; 0 the full width less the side margins (Sierra EQ top row: 0.4). */
    var lampShare = 0f
        set(v) { if (field != v) { field = v; invalidateSelf() } }
    var strip = true
        set(v) { if (field != v) { field = v; invalidateSelf() } }
    var top: IntArray? = null
        set(v) { if (!(field contentEquals v)) { field = v; invalidateSelf() } }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(10f, BlurMaskFilter.Blur.NORMAL) }
    private val lamp = RectF()

    private val shape = Chamfer(BLACK, OUTLINE, cut)
    /** The outline's colour. */
    var outline: Int
        get() = shape.stroke
        set(v) { shape.stroke = v; invalidateSelf() }

    override fun draw(c: Canvas) {
        val b = bounds
        shape.bounds = b; shape.draw(c)
        // Under the black film (dulled) an off lamp draws nothing: "bar or no bar" reads at a glance, dull red on dark didn't.
        if (strip && (on || onColor == LAMP_ON)) {
            val inset = if (lampShare > 0f) b.width() * (1 - lampShare) / 2 else 12 * k
            lamp.set(b.left + inset, b.bottom - 16 * k, b.right - inset, b.bottom - 11 * k)
            if (on && onColor == LAMP_ON) { glow.color = 0x66FF2A45; c.drawRoundRect(lamp, 2.5f * k, 2.5f * k, glow) }
            val color = if (on) onColor else LAMP_OFF
            if (color != shaded) {  // a real lamp dims where its curved lens turns away at each end
                val dim = (color and 0xFFFFFF) or 0x55000000
                p.shader = LinearGradient(0f, 0f, 1f, 0f, intArrayOf(dim, color, color, dim), floatArrayOf(0f, 0.2f, 0.8f, 1f), Shader.TileMode.CLAMP)
                shaded = color
            }
            p.shader?.setLocalMatrix(android.graphics.Matrix().apply { setScale(lamp.width(), 1f); postTranslate(lamp.left, 0f) })
            p.style = Paint.Style.FILL; c.drawRoundRect(lamp, 2.5f * k, 2.5f * k, p)
        }
        top?.let { row ->
            val gap = 22 * k; val w = 14 * k; val x0 = b.exactCenterX() - ((row.size - 1) * gap + w) / 2
            for ((i, color) in row.withIndex()) {
                dot.color = color; dotR.set(x0 + i * gap, b.top + 14 * k, x0 + i * gap + w, b.top + 19 * k)
                c.drawRoundRect(dotR, 2.5f * k, 2.5f * k, dot)
            }
        }
    }
    private val dotR = RectF()
    private var shaded = 0

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Deprecated("Drawable API") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT

    companion object {
        const val LAMP_OFF = 0xFF2B0A0F.toInt()
        const val LAMP_ON = 0xFFE8243C.toInt()  // a tad below full red
        const val LAMP_DULL = 0xFF74121E.toInt()  // LAMP_ON at half
        const val TOP_OFF = 0xFF2A2D31.toInt()  // an unlit top light, as on the EQ's step buttons
    }
}

object Lamp {
    /**
     * Gives [v] the lamp background and the spring. A [momentary] button (an action) lights only while held;
     * otherwise set [lit] from the setting it shows.
     */
    @SuppressLint("ClickableViewAccessibility")  // the listener only animates; clicks still go through
    fun style(v: View, k: Float, cut: Float, momentary: Boolean = true): LampDrawable {
        val d = LampDrawable(cut, k)
        v.background = d
        val off = Runnable { d.on = false }
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.animate().cancel(); view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).setInterpolator(null).start()
                    if (momentary) { view.removeCallbacks(off); d.on = true }  // a quick second press keeps it lit
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(OvershootInterpolator(5f)).start()
                    if (momentary) view.postDelayed(off, 120)
                }
            }
            d.touch?.invoke(e)
            false
        }
        return d
    }

    /**
     * Sierra's black-film look for a whole page: every lamp under [root] dulled (half bright, no glow) and 40% of its
     * button's width, and every outline (buttons and cards) dulled. Run once after the page is built.
     */
    fun film(root: View) {
        when (val bg = root.background) {
            is LampDrawable -> { bg.onColor = LampDrawable.LAMP_DULL; bg.lampShare = 0.4f; bg.outline = OUTLINE_DULL }
            is Chamfer -> { bg.stroke = OUTLINE_DULL; bg.invalidateSelf() }
        }
        if (root is ViewGroup) for (i in 0 until root.childCount) film(root.getChildAt(i))
    }

    /** Shows a switch's state on its lamp, and tells TalkBack. */
    fun lit(v: View, on: Boolean, lamp: Boolean = true) {
        if (lamp) (v.background as? LampDrawable)?.on = on  // false: a Sierra preset, shown by its top lights instead
        (v as? Gm.Item)?.lit = on  // the Silverado look: a blue dash instead of a red lamp
        v.isSelected = on  // TalkBack says "selected" on every version
        if (android.os.Build.VERSION.SDK_INT >= 30) v.stateDescription = if (on) "On" else "Off"  // Android 11+ also says on/off
    }

    /** A text button in the 0.8 style. */
    fun button(c: Context, k: Float, label: String, size: Float = 30f, cut: Float = 20f, bold: Boolean = false, momentary: Boolean = true, onClick: () -> Unit) =
        TextView(c).apply {
            text = label; gravity = Gravity.CENTER; maxLines = 1; letterSpacing = 0.02f
            setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k); setTextColor(WHITE)
            typeface = Fonts.of(c, if (bold) Fonts.MEDIUM else Fonts.REGULAR)
            minWidth = (200 * k).roundToInt(); setPadding((34 * k).roundToInt(), 0, (34 * k).roundToInt(), (6 * k).roundToInt())
            style(this, k, cut * k, momentary)
            setOnClickListener { onClick() }
        }
}

/**
 * The truck-style dialog (black panel, cut corner, big type) used for the hotspot details and for
 * Forget. [onOk] returns true to close it, false to keep it open (for example to show an error).
 */
object TruckDialog {
    fun show(c: Context, title: String, message: String, body: View? = null, ok: String, width: Int = 1560, onOk: () -> Boolean): Dialog {
        val k = dialogScale(c)
        fun px(v: Int) = (v * k).roundToInt()
        val d = Dialog(c)
        // The Silverado and Vistiq get GM's look (navy, rounded, the confirm button's blue dash); the Sierra keeps black and red lamps.
        val gm = Settings.silverado(c)
        val panel = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(80), px(70), px(80), px(56))
            background = if (gm) android.graphics.drawable.GradientDrawable().apply { setColor(0xF0081428.toInt()); cornerRadius = px(26).toFloat(); setStroke(px(2), Gm.RULE) }
                else TruckBar.chamfer(BLACK, OUTLINE, px(40).toFloat())
            addView(text(c, k, 66f, if (gm) Gm.WHITE else WHITE).apply { text = title })
            addView(text(c, k, 36f, if (gm) Gm.DIM else MUTED).apply { text = message }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(18) })
            body?.let { addView(it, LinearLayout.LayoutParams(-1, -2)) }
            addView(LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(if (gm) Gm.item(c, k, null, "Cancel", 40f) { d.dismiss() } else Lamp.button(c, k, "Cancel", 36f) { d.dismiss() },
                    LinearLayout.LayoutParams(-2, if (gm) -2 else px(120)))
                addView(View(c), LinearLayout.LayoutParams(0, 1, 1f))
                addView(if (gm) Gm.item(c, k, null, ok, 40f) { if (onOk()) d.dismiss() }.apply { lit = true } else Lamp.button(c, k, ok, 36f, bold = true) { if (onOk()) d.dismiss() },
                    LinearLayout.LayoutParams(-2, if (gm) -2 else px(120)))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(52) })
        }
        if (!Settings.silverado(c)) Lamp.film(panel)  // the Sierra's black-film look, like Settings
        d.setContentView(android.widget.ScrollView(c).apply { addView(panel) })  // never cut off on a short screen
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            setLayout(px(width).coerceAtMost(c.resources.displayMetrics.widthPixels), ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.8f)
        }
        d.show()
        return d
    }

    /** Sizes come from the 2012 px wide mockup; on a wide, short screen (Silverado EV) the height decides, so things fit. */
    fun scale(c: Context) = c.resources.displayMetrics.let { minOf(it.widthPixels / 2012f, it.heightPixels / 1700f) }

    /** Dialogs scroll, so on a short screen (Silverado EV) they may be taller than it: only half [scale]'s shrink, so buttons stay finger-sized. */
    fun dialogScale(c: Context) = c.resources.displayMetrics.let { minOf(it.widthPixels / 2012f, it.heightPixels / 1100f) }

    fun text(c: Context, k: Float, size: Float, color: Int = WHITE) = TextView(c).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k); setTextColor(color)
        typeface = Fonts.of(c)
    }
}
