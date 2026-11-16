package dev.cleanroom.launcher.ui

import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.OvershootInterpolator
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
) {
    private val cfg = ViewConfiguration.get(view.context)
    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var armed = false
    var dragging = false
        private set

    /** Feed every touch event first; returns true while the swipe owns the gesture. */
    fun handle(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracker?.recycle(); tracker = VelocityTracker.obtain().also { it.addMovement(ev) }
                downX = ev.rawX; downY = ev.rawY
                armed = enabled()
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(ev)
                if (!armed) return false
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (!dragging) {
                    if (abs(dx) > cfg.scaledTouchSlop * 1.5f && abs(dx) > abs(dy) * 2f) {
                        dragging = true
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        view.animate().cancel()
                        onStart()
                    } else return false
                }
                view.translationX = if (dismissable() || (split() && dx > 0)) dx else dx * 0.25f
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val was = dragging
                dragging = false; armed = false
                if (was) {
                    tracker?.computeCurrentVelocity(1000)
                    val vx = tracker?.xVelocity ?: 0f
                    val dx = view.translationX
                    val far = abs(dx) > view.width / 3f
                    val fling = abs(vx) > cfg.scaledMinimumFlingVelocity * 4 && vx * dx > 0
                    val committed = ev.actionMasked == MotionEvent.ACTION_UP && (far || fling)
                    if (committed && split() && dx > 0) {
                        springBack(); onOpen()
                    } else if (committed && dismissable()) {
                        val sign = if (dx > 0) 1f else -1f
                        view.animate().translationX(sign * view.width).alpha(0f).setDuration(120).withEndAction { onDismiss() }.start()
                    } else springBack()
                }
                tracker?.recycle(); tracker = null
                return was
            }
        }
        return dragging
    }

    fun springBack() {
        view.animate().translationX(0f).alpha(1f).setDuration(260).setInterpolator(OvershootInterpolator(2f)).start()
    }

    /** Restores the resting state (after the dismissal was applied, or when the view is rebound). */
    fun reset() {
        view.animate().cancel()
        view.translationX = 0f
        view.alpha = 1f
        dragging = false
    }
}
