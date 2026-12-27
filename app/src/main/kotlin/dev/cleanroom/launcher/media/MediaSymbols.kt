package dev.cleanroom.launcher.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import dev.cleanroom.launcher.ui.Shade
import kotlin.math.ceil
import kotlin.math.max

/** Task 019 A3: the four symbols, drawn by the launcher with slightly rounded corners. */
internal enum class Symbol { PREV, PLAY, PAUSE, NEXT;
    /** The shape with the longer side [size], centered on 0,0. */
    fun path(size: Float): Path {
        val p = Path()
        fun box(l: Float, t: Float, r: Float, b: Float) = p.addRect(l, t, r, b, Path.Direction.CW)
        fun triangle(x0: Float, x1: Float, half: Float) { p.moveTo(x0, -half); p.lineTo(x1, 0f); p.lineTo(x0, half); p.close() }
        when (this) {
            PLAY -> triangle(0f, 88f, 50f)
            PAUSE -> { box(0f, -50f, 27f, 50f); box(49f, -50f, 76f, 50f) }
            NEXT -> { triangle(0f, 74f, 50f); box(80f, -50f, 100f, 50f) }
            PREV -> { triangle(100f, 26f, 50f); box(0f, -50f, 20f, 50f) }
        }
        // Rounding takes a little off the tips, so the size counts afterwards.
        val round = Path()
        Paint(Paint.ANTI_ALIAS_FLAG).apply { pathEffect = CornerPathEffect(12f) }.getFillPath(p, round)
        val b = RectF(); round.computeBounds(b, true)
        val m = Matrix(); val s = size / max(b.width(), b.height())
        m.postTranslate(-b.centerX(), -b.centerY()); m.postScale(s, s)
        // A triangle looks centered a little to its flat side's other way.
        if (this == PLAY) m.postTranslate(size * 0.04f, 0f)
        round.transform(m)
        return round
    }
}

/**
 * One control: nothing but the symbol and the theme's shadow under it. The shadow is a picture made once for each symbol and theme,
 * because the platform draws shadows of shapes only from Android 9 on, and only with a program of its own.
 */
internal class SymbolButton(context: Context, private val size: Float) : View(context) {
    /** Its color tells the contrast helper (task 019 C) which piece this is. */
    val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shades: List<Shade> = emptyList()
    private var path = Path()
    private var under: Bitmap? = null
    var symbol = Symbol.PLAY
        set(v) { if (field != v || path.isEmpty) { field = v; path = v.path(size); under = null; invalidate() } }

    init { isClickable = true; isFocusable = true; defaultFocusHighlightEnabled = false }

    fun style(color: Int, shades: List<Shade>) { ink.color = color; this.shades = shades; under = null; invalidate() }

    private fun shadow(): Bitmap? {
        under?.let { return it }
        val reach = shades.maxOfOrNull { it.reach } ?: return null
        val side = 2 * ceil(size * 0.55f + reach).toInt()
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.translate(side / 2f, side / 2f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Only the shadows: the shape itself is drawn far outside, its shadow falls here.
        val far = Path(path); far.offset(FAR, 0f)
        for (s in shades) { p.setShadowLayer(s.radius, -FAR, s.down, s.color); c.drawPath(far, p) }
        under = b
        return b
    }

    override fun onDraw(c: Canvas) {
        shadow()?.let { c.drawBitmap(it, (width - it.width) / 2f, (height - it.height) / 2f, null) }
        c.save(); c.translate(width / 2f, height / 2f); c.drawPath(path, ink); c.restore()
    }

    override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info); info.className = "android.widget.ImageButton"
    }

    private companion object { const val FAR = 4000f }
}
