package dev.cleanroom.launcher.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import dev.cleanroom.launcher.theme.Palette
import kotlin.math.abs

/**
 * Task 004 D1: in the space beside a [view] moved sideways, the symbol for what releasing would do: a cross for dismissing, a
 * panel for opening the notification panel. Past the commit point it gets a filled disc in the accent color and grows; it
 * grows with the revealed width first. Drawn from the view's own offset, so it follows the view back when it springs.
 */
class SwipeSign(private val view: View) {
    var dx = 0f
        private set
    /** Side (screen direction) the view was last moved to; the spring back overshoots through zero and must not draw the other side's symbol (QA r10 visual 3). */
    private var side = 0f
    private var committed = false
    /** 0..1, once past the commit point. */
    private var emphasis = 0f
    private var anim: ValueAnimator? = null
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()

    fun move(dx: Float, committed: Boolean) {
        this.dx = dx
        commit(committed)
        if (abs(dx) > view.sdp(8f)) side = if (dx > 0) 1f else -1f else if (dx == 0f) side = 0f
        view.invalidate()
    }

    private fun commit(c: Boolean) {
        if (c == committed) return
        committed = c
        anim?.cancel()
        if (!Motion.enabled(view.context)) { emphasis = if (c) 1f else 0f; return }
        anim = ValueAnimator.ofFloat(emphasis, if (c) 1f else 0f).apply {
            duration = Motion.FAST; interpolator = if (c) Motion.spring else Motion.decel
            addUpdateListener { emphasis = it.animatedValue as Float; view.invalidate() }
            start()
        }
    }

    /** Whether there is a sign to draw. */
    val shown get() = abs(dx) >= 1f && (side == 0f || (dx > 0) == (side > 0f))

    fun draw(c: Canvas, h: Float, colors: Palette, opens: Boolean) {
        if (!shown) return
        val a = abs(dx); val width = view.width
        val reveal = (a / view.sdp(56f)).coerceIn(0f, 1f)
        val rect = if (dx > 0) RectF(-dx, 0f, 0f, h) else RectF(width.toFloat(), 0f, width + a, h)
        val half = minOf(a / 2f, view.sdp(44f))
        val cx = if (dx > 0) -dx + half else width + a - half
        val cy = h / 2f
        // The emphasis animation overshoots (spring interpolator, up to about 1.04): colors and alphas use the clamped value,
        // only the size keeps the overshoot (round 12: an unclamped blend wrapped the alpha byte and the disc and symbol vanished).
        val em = emphasis.coerceIn(0f, 1f)
        val r = view.sdp(15f) * (0.5f + 0.5f * reveal) * (1f + 0.3f * emphasis.coerceAtLeast(0f))
        c.save()
        c.clipRect(rect)
        // Reads on light and dark wallpapers (QA r8): a dark translucent disc with a thin light ring and a white symbol
        // before the commit point; the filled accent disc with a dark symbol after it (unchanged).
        fill.color = blend(colors.indicatorFill, colors.homeAccent, em)
        fill.alpha = (fill.alpha * reveal).toInt()
        c.drawCircle(cx, cy, r, fill)
        ring.color = colors.indicatorRing
        ring.alpha = (ring.alpha * reveal * (1f - em)).toInt()
        ring.strokeWidth = view.dp(1.4f)
        c.drawCircle(cx, cy, r, ring)
        stroke.color = blend(colors.indicatorStroke, colors.onAccent, em)
        stroke.alpha = (stroke.alpha * reveal).toInt()
        stroke.strokeWidth = view.dp(2.2f) * (1f + 0.25f * em)
        val u = r * 0.42f
        path.reset()
        if (opens) { // a small panel: a rounded card with two text lines
            path.addRoundRect(cx - u * 1.3f, cy - u * 1.1f, cx + u * 1.3f, cy + u * 1.1f, u * 0.4f, u * 0.4f, Path.Direction.CW)
            path.moveTo(cx - u * 0.7f, cy - u * 0.3f); path.lineTo(cx + u * 0.7f, cy - u * 0.3f)
            path.moveTo(cx - u * 0.7f, cy + u * 0.4f); path.lineTo(cx + u * 0.2f, cy + u * 0.4f)
        } else { // a cross
            path.moveTo(cx - u, cy - u); path.lineTo(cx + u, cy + u)
            path.moveTo(cx + u, cy - u); path.lineTo(cx - u, cy + u)
        }
        c.drawPath(path, stroke)
        c.restore()
    }

    private fun blend(from: Int, to: Int, t: Float): Int {
        fun ch(sh: Int) = ((from shr sh and 255) + ((to shr sh and 255) - (from shr sh and 255)) * t.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
