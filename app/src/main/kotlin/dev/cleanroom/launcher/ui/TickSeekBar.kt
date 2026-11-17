package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.SeekBar

/** A slider that draws a small mark at [tickAt] (a progress value; -1 for none): the snap point of the top area height. */
class TickSeekBar(context: Context) : SeekBar(context) {
    var tickAt = -1
        set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8A8A8A.toInt() }
    override fun onDraw(c: Canvas) {
        if (tickAt in 0..max && max > 0) {
            val w = width - paddingLeft - paddingRight
            val frac = tickAt.toFloat() / max
            val x = paddingLeft + (if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - frac else frac) * w
            val d = resources.displayMetrics.density
            c.drawRoundRect(x - 1.5f * d, height / 2f - 14f * d, x + 1.5f * d, height / 2f + 14f * d, 1.5f * d, 1.5f * d, paint)
        }
        super.onDraw(c)
    }
}
