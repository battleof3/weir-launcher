package dev.cleanroom.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeManager

/**
 * Stand-in for the app list while the entries are still being read (strip touched right after a start): rows made of an
 * icon disc and a label bar, drawn in the list's own geometry and mirrored with the layout direction, with a slow pulse.
 * Not part of the accessibility tree except for its description ("Loading apps").
 */
class ListSkeleton(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val rowH = HomeRows.px(context, HomeRows.LIST_PITCH).toFloat()
    private val icon = sdp(CompactRows.ICON)
    /** As the rows' (020 A2). */
    var startInset = HomeRows.startInset(context, false)
        set(v) { if (field != v) { field = v; invalidate() } }
    private var pulse = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 900; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { pulse = it.animatedValue as Float; invalidate() }
    }
    /** Width of the label bar of row i as a fraction of the available width: fixed pseudo-random pattern. */
    private val widths = floatArrayOf(0.34f, 0.5f, 0.28f, 0.44f, 0.38f, 0.56f, 0.3f, 0.47f, 0.36f)

    private var tint = ThemeManager.current.colors.textPrimary and 0xFFFFFF
    private var barR = dpi(ThemeManager.current.shapes.barDp).toFloat()

    fun applyTheme(t: Theme) { tint = t.colors.textPrimary and 0xFFFFFF; barR = dpi(t.shapes.barDp).toFloat(); invalidate() }

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); animator.start() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && isAttachedToWindow) { if (!animator.isStarted) animator.start() } else animator.cancel()
    }

    override fun onDraw(c: Canvas) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val start = startInset + (HomeRows.px(context, HomeRows.ICON) - icon) / 2f
        val gap = HomeRows.listGap(context).toFloat()
        val top = paddingTop; val bottom = height - paddingBottom
        val availW = width - paddingLeft - paddingRight - start - icon - gap - dpi(40f)
        paint.color = ((0x22 + (0x1C * pulse).toInt()) shl 24) or tint
        var y = top.toFloat(); var i = 0
        while (y + rowH <= bottom) {
            val cy = y + rowH / 2
            val x0 = (if (rtl) width - paddingRight - start - icon else paddingLeft + start)
            c.drawCircle(x0 + icon / 2, cy, icon * 0.42f, paint)
            val bw = availW * widths[i % widths.size]
            val bx = if (rtl) width - paddingRight - start - icon - gap - bw else paddingLeft + start + icon + gap
            rect.set(bx, cy - dpi(6f), bx + bw, cy + dpi(6f))
            c.drawRoundRect(rect, barR, barR, paint) // theme-ok: radius is the theme's barDp
            y += rowH; i++
        }
    }
}
