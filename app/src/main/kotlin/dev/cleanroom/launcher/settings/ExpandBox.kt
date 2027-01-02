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

    /** Called at every step of opening and closing, before the layout. */
    var onStep: ((Float) -> Unit)? = null
    /** The height it has when open. */
    val fullHeight get() = full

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
        if (!animate || from == to || !Motion.enabled(context)) { progress = to; onStep?.invoke(to); requestLayout(); done(); return }
        anim = ValueAnimator.ofFloat(from, to).apply {
            duration = (Motion.ROW * kotlin.math.abs(to - from)).toLong().coerceAtLeast(1)
            interpolator = Motion.decel
            addUpdateListener { progress = it.animatedValue as Float; onStep?.invoke(progress); requestLayout() }
            addListener(object : AnimatorListenerAdapter() {
                private var canceled = false
                override fun onAnimationCancel(a: Animator) { canceled = true }
                override fun onAnimationEnd(a: Animator) { if (!canceled) { anim = null; progress = to; onStep?.invoke(to); requestLayout(); done() } }
            })
            start()
        }
    }

    override fun generateDefaultLayoutParams(): LayoutParams = LayoutParams(-1, -2)
}

/** The settings screens' scroller: [follow] runs after every layout pass, so a section that grows stays in view while it opens. */
class SettingsScroll(c: Context) : dev.cleanroom.launcher.ui.SpringyScrollView(c) {
    var follow: (() -> Unit)? = null
    /** Task 025 F1: while only one control of the page can be seen, no finger scrolls it. */
    var locked = false

    /** Room above the first card and below the last one, so that a control can stand lower or higher than the page's own length allows (F5). */
    private var above = 0
    private var below = 0
    private fun room(a: Int, b: Int) {
        if (a == above && b == below) return
        getChildAt(0)?.let { (it as? ViewGroup)?.clipToPadding = false; it.setPadding(it.paddingLeft, it.paddingTop - above + a, it.paddingRight, it.paddingBottom - below + b) }
        above = a; below = b
        settleTitle()
    }
    /** The page's title stands at the top while there is room above the first card, which is then between the two, and scrolls away with the cards (QA r42 part A). */
    private fun settleTitle() { (getChildAt(0) as? ViewGroup)?.getChildAt(0)?.let { val y = minOf(0, place).toFloat(); if (it.translationY != y) it.translationY = y } }
    /** Where the page stands: its scroll position without the room above, so less than 0 where that is in use. */
    val place get() = scrollY - above
    private var wanted = -1
    /** Puts the page at [y] ([place]'s measure) with the next layout; [length]: how long the page itself is then. */
    fun placeAt(y: Int, length: Int) {
        val view = height - paddingTop - paddingBottom
        val a = maxOf(0, -y)
        room(a, maxOf(0, y + view - length))
        wanted = maxOf(0, y)
        requestLayout()
    }
    /** The page's own length, without the rooms. */
    val length get() = (getChildAt(0)?.height ?: 0) - above - below
    fun noRoom() { room(0, 0); wanted = -1 }

    /** What the page has scrolled past of the rooms is given back once it rests; nothing on the screen changes. */
    private val trim = Runnable { trim() }
    private var finger = false
    private fun trim() {
        due = false
        if (above == 0 && below == 0 || height == 0 || locked || finger) return
        val up = minOf(scrollY, above)
        val own = length
        val y = scrollY - up
        val a = above - up
        room(a, minOf(below, maxOf(0, y - a + height - paddingTop - paddingBottom - own)))
        if (up > 0) scrollTo(0, y)
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { finger = true; removeCallbacks(trim) }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { finger = false; if (scrollY != downAt) { due = true; postDelayed(trim, REST_MS) } }
        }
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) downAt = scrollY
        val r = super.dispatchTouchEvent(ev)
        if (locked) stretch.claimed = true
        return r
    }
    private var downAt = 0
    private var due = false
    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        settleTitle()
        if (above + below > 0 && due) { removeCallbacks(trim); postDelayed(trim, REST_MS) } // a fling goes on
    }
    private companion object { const val REST_MS = 200L }
    override fun onInterceptTouchEvent(ev: android.view.MotionEvent) = !locked && super.onInterceptTouchEvent(ev)
    override fun onTouchEvent(ev: android.view.MotionEvent) = !locked && super.onTouchEvent(ev)

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(changed, l, t, r, b); if (wanted >= 0) { scrollTo(0, wanted); wanted = -1 }; follow?.invoke(); settleTitle() }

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
