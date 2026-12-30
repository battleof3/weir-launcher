package dev.cleanroom.launcher.settings

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import dev.cleanroom.launcher.ui.Motion

/**
 * Task 012 C: the part of a settings row that expands in place. Holds one body and shows its top [shown] pixels; opening and
 * closing animate that height, so the rows below move with it (about 200 ms; at once with animations off).
 */
class ExpandBox(c: Context) : ViewGroup(c) {
    private var full = 0
    /** 0 = closed, 1 = open. */
    var progress = 0f
        private set
    private var anim: ValueAnimator? = null
    var closing = false
        private set

    val body: View? get() = getChildAt(0)

    init { clipChildren = true; visibility = View.GONE }

    fun setBody(v: View) { removeAllViews(); addView(v, LayoutParams(-1, -2)) }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        val b = body
        full = if (b == null) 0 else {
            b.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)); b.measuredHeight
        }
        setMeasuredDimension(width, (full * progress).toInt())
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { body?.layout(0, 0, r - l, full) }

    /** Opens from the height shown now. [animate] false: at once. */
    fun open(animate: Boolean, done: () -> Unit = {}) = run(1f, animate, done)

    /** Closes; [done] runs when nothing is shown any more (the body is gone then). */
    fun close(animate: Boolean, done: () -> Unit = {}) = run(0f, animate) { removeAllViews(); visibility = View.GONE; done() }

    /** Shows [p] of the height at once (a screen rebuilt while a section was moving goes on from there). */
    fun jumpTo(p: Float) { anim?.cancel(); anim = null; progress = p; visibility = View.VISIBLE; requestLayout() }

    private fun run(to: Float, animate: Boolean, done: () -> Unit) {
        anim?.cancel(); anim = null
        closing = to == 0f
        visibility = View.VISIBLE
        val from = progress
        if (!animate || from == to || !Motion.enabled(context)) { progress = to; requestLayout(); done(); return }
        anim = ValueAnimator.ofFloat(from, to).apply {
            duration = (Motion.ROW * kotlin.math.abs(to - from)).toLong().coerceAtLeast(1)
            interpolator = Motion.decel
            addUpdateListener { progress = it.animatedValue as Float; requestLayout() }
            addListener(object : AnimatorListenerAdapter() {
                private var canceled = false
                override fun onAnimationCancel(a: Animator) { canceled = true }
                override fun onAnimationEnd(a: Animator) { if (!canceled) { anim = null; progress = to; requestLayout(); done() } }
            })
            start()
        }
    }

    override fun generateDefaultLayoutParams(): LayoutParams = LayoutParams(-1, -2)
}

/** The settings screens' scroller: [follow] runs after every layout pass, so a section that grows stays in view while it opens. */
class SettingsScroll(c: Context) : dev.cleanroom.launcher.ui.SpringyScrollView(c) {
    var follow: (() -> Unit)? = null
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(changed, l, t, r, b); follow?.invoke() }

    /** Where [v]'s top is in what scrolls. */
    fun topOf(v: View): Int { var y = 0; var x: View? = v; while (x != null && x !== this) { y += x.top; x = x.parent as? View }; return y }

    /** Scrolls so that [row] with the section below it, [box], is on screen; a section taller than the screen starts at its row. */
    fun keepVisible(row: View, box: View) {
        val rowTop = topOf(row); val bottom = topOf(box) + box.height
        val room = height - paddingTop - paddingBottom
        var y = scrollY
        if (bottom > y + room) y = bottom - room
        if (rowTop < y) y = rowTop
        if (y != scrollY) scrollTo(0, y)
    }
}
