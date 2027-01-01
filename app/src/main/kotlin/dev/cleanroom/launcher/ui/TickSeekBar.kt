package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.SeekBar
import dev.cleanroom.launcher.theme.ThemeManager

/** A slider that draws a small mark at [tickAt] (a progress value; -1 for none): the snap point of the top area height. */
class TickSeekBar(context: Context) : SeekBar(context) {
    var tickAt = -1
        set(v) { field = v; invalidate() }
    /** A second mark. */
    var alsoAt = -1
        set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ThemeManager.current.colors.textSecondary; strokeCap = Paint.Cap.ROUND }
    override fun onDraw(c: Canvas) {
        mark(c, tickAt); mark(c, alsoAt)
        super.onDraw(c)
    }
    private fun mark(c: Canvas, at: Int) {
        if (at in 0..max && max > 0) {
            val w = width - paddingLeft - paddingRight
            val frac = at.toFloat() / max
            val x = paddingLeft + (if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - frac else frac) * w
            val d = resources.displayMetrics.density
            paint.strokeWidth = 3f * d
            c.drawLine(x, height / 2f - 12.5f * d, x, height / 2f + 12.5f * d, paint)
        }
    }
}
