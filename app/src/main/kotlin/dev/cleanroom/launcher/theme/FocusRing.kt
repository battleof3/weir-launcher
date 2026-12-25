package dev.cleanroom.launcher.theme

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * The keyboard focus mark (016 E, QA r26): a line around the focused control in the theme's text color with a thinner one in its
 * background color inside it, so one of the two has 3:1 on any ground. Nothing is drawn unless the view has the focus.
 * [place] sets the outline's box for a view of the given size and returns its corner radius.
 */
class FocusRing(private val d: Float, private val place: (RectF, Float, Float) -> Float) : Drawable() {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val box = RectF()
    private var on = false

    override fun isStateful() = true
    override fun onStateChange(state: IntArray): Boolean {
        val now = state.contains(android.R.attr.state_focused) && state.contains(android.R.attr.state_window_focused)
        if (now == on) return false
        on = now
        invalidateSelf()
        return true
    }

    override fun draw(c: Canvas) {
        if (!on) return
        val t = ThemeManager.current
        val radius = place(box, bounds.width().toFloat(), bounds.height().toFloat())
        box.offset(bounds.left.toFloat(), bounds.top.toFloat())
        ring(c, d, 2f * d, radius, t.colors.textPrimary)
        ring(c, 2.5f * d, d, radius, t.colors.background)
    }

    private fun ring(c: Canvas, inset: Float, width: Float, radius: Float, color: Int) {
        line.color = Contrast.withAlpha(color, 0xFF); line.strokeWidth = width
        val r = maxOf(0f, radius - inset)
        c.drawRoundRect(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset, r, r, line)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
