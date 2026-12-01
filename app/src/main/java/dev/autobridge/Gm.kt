package dev.autobridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.PathParser
import kotlin.math.roundToInt

/**
 * The Silverado EV's look (GM's own design language there): bare navy glass, thin white line icons with the
 * label underneath and no box, a short blue dash under whatever is on, small grey group labels.
 * The Sierra keeps the black, boxy, red-lamp look.
 */
object Gm {
    const val BLUE = 0xFF3D8BFF.toInt()  // GM's lit dash and AUTO ring
    const val DIM = 0xFF8E9BB0.toInt()   // small grey labels
    const val RULE = 0x1FFFFFFF
    const val WHITE = 0xFFF1F3F4.toInt()  // the Silverado keeps the brighter white; the Sierra's [dev.autobridge.WHITE] is dimmer

    /** The screen behind everything: near-black at the top, navy, and a soft blue light low down. */
    class Glass : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var forW = 0; private var forH = 0
        private lateinit var base: Shader; private lateinit var glow: Shader
        override fun draw(c: Canvas) {
            val w = bounds.width(); val h = bounds.height()
            if (w != forW || h != forH) {
                forW = w; forH = h
                base = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF03060C.toInt(), 0xFF071327.toInt(), 0xFF0A1C3A.toInt(), 0xFF08152B.toInt()),
                    floatArrayOf(0f, 0.45f, 0.8f, 1f), Shader.TileMode.CLAMP)
                glow = RadialGradient(w / 2f, h * 0.95f, w * 0.6f, intArrayOf(0x8C1F5AA8.toInt(), 0x001F5AA8), null, Shader.TileMode.CLAMP)
            }
            p.shader = base; c.drawRect(bounds, p)
            c.save(); c.scale(1f, 0.5f, w / 2f, h * 0.95f)  // a wide, low glow
            p.shader = glow; c.drawRect(bounds.left.toFloat(), bounds.top - h.toFloat(), bounds.right.toFloat(), bounds.bottom + h.toFloat(), p)
            c.restore()
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
        @Deprecated("Drawable API") override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
    }

    /** Line icons on a 24 x 24 grid, the same shapes as the approved mock-up. */
    enum class Icon(val d: String) {
        AA("M12 4L4 20h4.5L12 12l3.5 8H20z"),
        EQ("M6 4v16M12 4v16M18 4v16M5 13h2M11 7h2M17 11h2"),
        MIC("M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1 -6 0zM5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M9 21h6"),
        LOG("M6 3h8l4 4v14H6zM14 3v4h4M9 12h6M9 15.5h6"),
        POWER("M12 3v8M6.8 6.5a7.5 7.5 0 1 0 10.4 0"),
        STATUS("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V6a2 2 0 0 1 2 -2zM3 8.5h18M6 6.3h2M15 6.3h3"),
        HD("M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V7a2 2 0 0 1 2 -2zM7 9v6M7 12h3.5M10.5 9v6M13.5 9v6h1.8a3 3 0 0 0 0 -6z"),
        CLOCK("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M12 7.5V12l3 2"),
        SIGNAL("M4 19v-2M9 19v-5M14 19v-8M19 19V6"),
        BATTERY("M4.5 7.5h13a1.5 1.5 0 0 1 1.5 1.5v6a1.5 1.5 0 0 1 -1.5 1.5h-13a1.5 1.5 0 0 1 -1.5 -1.5V9a1.5 1.5 0 0 1 1.5 -1.5zM21 10.5v3M5.5 10h7v4h-7z"),
        MINUS("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M8 12h8"),
        PLUS("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M8 12h8M12 8v8"),
        WIFI_CHECK("M2.5 9a13.5 13.5 0 0 1 19 0M5.5 12.2a9.2 9.2 0 0 1 13 0M8.6 15.3a4.8 4.8 0 0 1 6 0M11.6 18.6h0.01M15.5 19.5l2.2 2.2l4 -4.4"),
        PENCIL("M4 20h4L19 9l-4-4L4 16zM13 7l4 4"),
        TRASH("M5 7h14M9.5 7V4.5h5V7M7 7l1 13h8l1-13"),
        GEAR("M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M5.5 12a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.3 5.3l2.1 2.1M16.6 16.6l2.1 2.1M5.3 18.7l2.1 -2.1M16.6 7.4l2.1 -2.1"),
        EDGE("M2.5 5h13v14h-13zM15.5 5h2a3.5 3.5 0 0 1 3.5 3.5v7a3.5 3.5 0 0 1 -3.5 3.5h-2M10 12h8.5M16 9.5l2.5 2.5l-2.5 2.5"),
        PHONE_LOG("M3 3h7l3 3v14H3zM10 3v3h3M5.5 10h5M5.5 13h5M5.5 16h3M16 7h5v12h-5zM13.5 13h1.5");

        val path: Path by lazy { PathParser.createPathFromPathData(d) }
    }

    class IconView(c: Context, var icon: Icon, tint: Int = WHITE) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = tint
        }
        override fun onDraw(c: Canvas) {
            val s = minOf(width, height) / 24f
            c.save(); c.translate((width - 24 * s) / 2, (height - 24 * s) / 2); c.scale(s, s)
            p.strokeWidth = 1.3f; c.drawPath(icon.path, p)
            c.restore()
        }
    }

    /**
     * A GM launcher item: an icon over its label (or just the label), a second grey line if given, and the blue dash
     * under it while [lit]. Pressing shows a faint highlight, like the truck's own buttons.
     */
    class Item(c: Context, k: Float, icon: Icon?, label: String, size: Float = 30f, iconSize: Int = 70) : LinearLayout(c) {
        val label = text(c, k, size).apply { text = label; gravity = Gravity.CENTER; maxLines = 1 }
        val sub = text(c, k, size * 0.62f, DIM).apply { gravity = Gravity.CENTER; maxLines = 1; visibility = GONE }
        private val dash = View(c)
        var lit = false
            set(v) { field = v; dash.setBackgroundColor(if (v) BLUE else 0) }
        init {
            orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            val px = { v: Int -> (v * k).roundToInt() }
            setPadding(px(8), px(12), px(8), px(10))
            if (icon != null) addView(IconView(c, icon), LayoutParams(px(iconSize), px(iconSize)).apply { bottomMargin = px(12) })
            addView(this.label, LayoutParams(-2, -2))
            addView(sub, LayoutParams(-2, -2))
            addView(dash, LayoutParams(px(46), px(6)).apply { topMargin = px(10) })
            background = android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), android.graphics.drawable.GradientDrawable().apply { setColor(0x14FFFFFF); cornerRadius = 16 * k })
            }
            isClickable = true; isFocusable = true
        }
    }

    fun item(c: Context, k: Float, icon: Icon?, label: String, size: Float = 30f, iconSize: Int = 70, onClick: () -> Unit) =
        Item(c, k, icon, label, size, iconSize).apply { setOnClickListener { onClick() } }

    fun text(c: Context, k: Float, size: Float, color: Int = WHITE, weight: Int = Fonts.REGULAR) = TextView(c).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k); setTextColor(color); typeface = Fonts.of(c, weight)
    }
}
