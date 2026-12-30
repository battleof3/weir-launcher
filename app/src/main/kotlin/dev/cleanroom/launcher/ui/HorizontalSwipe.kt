package dev.cleanroom.launcher.ui

import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.animation.ValueAnimator
import android.view.ViewGroup
import kotlin.math.abs

/**
 * Sideways swipe-to-dismiss for one view (spec 06 §8): clearly horizontal movement only, dismisses past about a third
 * of the width or on a sideways fling, otherwise springs back. Vertical scrolling is never touched: the parent is only
 * told to stay out once the movement is clearly horizontal.
 */
class HorizontalSwipe(
    private val view: View,
    /** Whether this view reacts to sideways swipes at all right now. */
    private val enabled: () -> Boolean,
    /** Whether a completed swipe dismisses; if not, the view moves with resistance and springs back. */
    private val dismissable: () -> Boolean,
    private val onDismiss: () -> Unit,
    /** Called once when the swipe starts, so the host can cancel its own press/long-press handling. */
    private val onStart: () -> Unit = {},
    /**
     * Task 003 B06.1: when true, the two directions differ. A swipe to the right (screen direction, whatever the layout
     * direction) past the commit rule calls [onOpen] and the view returns to rest; a swipe to the left dismisses.
     */
    private val split: () -> Boolean = { false },
    private val onOpen: () -> Unit = {},
    /**
     * Task 004 D1: called on every change of the row's sideways offset (drag and animation) with whether releasing now
     * would act (past the commit point), so the host can draw the indicator in the space the moving row uncovers.
     */
    private val onProgress: (dx: Float, committed: Boolean) -> Unit = { _, _ -> },
    /** The swipe has decided to dismiss; [onDismiss] follows when the view has left. */
    private val onCommit: () -> Unit = {},
) {
    private val cfg = ViewConfiguration.get(view.context)
    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var armed = false
    var dragging = false
        private set
    private var anim: ValueAnimator? = null
    private var clipWas: Boolean? = null

    companion object {
        /** Views with a swipe under way: their lists stay unclipped until it has ended. */
        private val held = java.util.Collections.newSetFromMap(java.util.WeakHashMap<View, Boolean>())
        fun holds(list: ViewGroup) = held.any { it.parent === list }
    }

    private fun commitPoint() = view.width / 3f

    /** The single place the offset changes: moves the view and tells the host. */
    private fun setOffset(x: Float) {
        view.translationX = x
        onProgress(x, abs(x) > commitPoint() && (dismissable() || (split() && x > 0)))
    }

    /** The uncovered space beside the moving row must not be clipped by the list while a swipe is under way. */
    private fun unclip() {
        val g = view.parent as? ViewGroup ?: return
        if (clipWas == null) clipWas = g.clipChildren
        held.add(view)
        g.clipChildren = false
    }

    private fun reclip() {
        held.remove(view)
        val was = clipWas ?: return
        (view.parent as? ViewGroup)?.clipChildren = was
        clipWas = null
    }

    private fun animateOffset(to: Float, durationMs: Long, interp: android.animation.TimeInterpolator, alphaTo: Float?, end: () -> Unit) {
        anim?.cancel()
        if (!Motion.enabled(view.context)) { setOffset(to); if (alphaTo != null) view.alpha = alphaTo; end(); return }
        val from = view.translationX
        val a0 = view.alpha
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs; interpolator = interp
            addUpdateListener {
                val t = it.animatedFraction
                setOffset(from + (to - from) * it.animatedValue as Float)
                if (alphaTo != null) view.alpha = a0 + (alphaTo - a0) * t
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var canceled = false
                override fun onAnimationCancel(a: android.animation.Animator) { canceled = true }
                override fun onAnimationEnd(a: android.animation.Animator) { if (!canceled) { anim = null; end() } }
            })
            start()
        }
    }

    /** The speed on the screen: the event's own place is relative to the view, which moves with the finger, and would give a speed near zero or backward. */
    private fun track(ev: MotionEvent) {
        val e = MotionEvent.obtain(ev)
        e.setLocation(ev.rawX, ev.rawY)
        tracker?.addMovement(e)
        e.recycle()
    }

    /** Feed every touch event first; returns true while the swipe owns the gesture. */
    fun handle(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracker?.recycle(); tracker = VelocityTracker.obtain(); track(ev)
                downX = ev.rawX; downY = ev.rawY
                armed = enabled()
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                track(ev)
                if (!armed) return false
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (!dragging) {
                    if (abs(dx) > cfg.scaledTouchSlop * 1.5f && abs(dx) > abs(dy) * 2f) {
                        dragging = true
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        view.animate().cancel(); anim?.cancel(); anim = null
                        unclip()
                        onStart()
                    } else return false
                }
                setOffset(if (dismissable() || (split() && dx > 0)) dx else dx * 0.25f)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val up = ev.actionMasked == MotionEvent.ACTION_UP
                var was = dragging
                // The gesture is judged from where the finger ended, not from the last MOVE this view happened to see: a busy
                // main thread (first touch after a start) can deliver DOWN, an early MOVE and then an UP far away (round 12).
                val fdx = ev.rawX - downX
                val fdy = ev.rawY - downY
                if (up && armed) track(ev)
                if (up && armed && !was && SwipeRule.isSwipe(fdx, fdy, cfg.scaledTouchSlop.toFloat())) {
                    was = true // no qualifying MOVE arrived, but the gesture clearly is a sideways swipe
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    view.animate().cancel(); anim?.cancel(); anim = null
                    unclip()
                    onStart()
                }
                dragging = false; armed = false
                if (was) {
                    tracker?.computeCurrentVelocity(1000)
                    var vx = tracker?.xVelocity ?: 0f
                    val dt = (ev.eventTime - ev.downTime).coerceAtLeast(1L)
                    val avg = fdx * 1000f / dt
                    vx = SwipeRule.speed(vx, avg)
                    val dx = if (up) fdx else view.translationX
                    val canAct = dismissable() || (split() && dx > 0)
                    val committed = up && canAct && SwipeRule.commits(dx, vx, view.width.toFloat(), cfg.scaledMinimumFlingVelocity * 4f)
                    if (up && canAct) setOffset(dx) // the animation below starts where the finger left the row
                    if (committed && split() && dx > 0) {
                        springBack(); onOpen()
                    } else if (committed && dismissable()) {
                        onCommit()
                        val sign = if (dx > 0) 1f else -1f
                        // Far enough that the row's last element (the time, at its end edge) is off the screen too, not left at the edge while it fades (round 12).
                        animateOffset(sign * view.width * 1.25f, Motion.EXIT, Motion.decel, 0f) { reclip(); onDismiss() }
                    } else springBack()
                }
                tracker?.recycle(); tracker = null
                return was
            }
        }
        return dragging
    }

    /** True when [ev] (an UP) ends a clearly sideways gesture although no MOVE qualified: the owner must not make a tap-cancel of it. */
    fun claimsUp(ev: MotionEvent): Boolean =
        armed && !dragging && SwipeRule.isSwipe(ev.rawX - downX, ev.rawY - downY, cfg.scaledTouchSlop.toFloat())

    /** A long press has taken this gesture (its menu is open): the finger moves nothing any more (QA r30 p1b). */
    fun giveUp() { if (!dragging) armed = false }

    /** Back to rest with a small overshoot; the indicator, drawn from the offset, goes with it. */
    fun springBack() {
        animateOffset(0f, Motion.ENTER, Motion.spring, 1f) { reclip() }
    }

    /** Restores the resting state (after the dismissal was applied, or when the view is rebound). */
    fun reset() {
        view.animate().cancel(); anim?.cancel(); anim = null
        setOffset(0f)
        view.alpha = 1f
        dragging = false
        reclip()
    }
}

/** The pure parts of the sideways-swipe judgment (spec 06 §8 item 1, 003 B06.1). */
object SwipeRule {
    /** Clearly horizontal movement: beyond 1.5 slops and at least twice as far sideways as vertically. */
    fun isSwipe(dx: Float, dy: Float, slop: Float) = abs(dx) > slop * 1.5f && abs(dx) > abs(dy) * 2f

    /**
     * The speed at the end: [tracked], or [average] over the whole gesture where that is faster in the same direction. A stalled
     * thread leaves the tracker with a stale, slow estimate, or with 0 when the last events are more than 40 ms apart.
     */
    fun speed(tracked: Float, average: Float) = if (tracked * average >= 0f && abs(average) > abs(tracked)) average else tracked

    /** Commit: more than a third of the width, or a sideways fling in the direction of the movement. */
    fun commits(dx: Float, vx: Float, width: Float, minFling: Float) =
        abs(dx) > width / 3f || (abs(vx) > minFling && vx * dx > 0f)
}
