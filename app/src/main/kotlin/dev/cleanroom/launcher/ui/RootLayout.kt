package dev.cleanroom.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Root of the home screen. Recognises a vertical swipe anywhere on Home (except in the letter-strip touch area):
 * a drag of more than 1/8 of the screen height or a fling faster than the platform minimum (spec 04 §1).
 */
class RootLayout(context: Context) : FrameLayout(context) {
    /** Whether swipes count right now (plain Home only). */
    var enabled: () -> Boolean = { false }
    var inStrip: (Float, Float) -> Boolean = { _, _ -> false }
    /** dir: +1 downward, -1 upward. Returns whether the content underneath allows the swipe to count. */
    var allowed: (Int) -> Boolean = { false }
    var onSwipe: (Int) -> Unit = {}
    /** Task 018 C: asked when a finger goes down; true = the whole touch is the companion's, and goes to [claimed]. */
    var claim: ((MotionEvent) -> Boolean)? = null
    var claimed: ((MotionEvent) -> Unit)? = null
    private var owned = false

    private val cfg = ViewConfiguration.get(context)
    private var tracker: VelocityTracker? = null
    private var tracking = false
    private var downX = 0f
    private var downY = 0f

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            owned = claim?.invoke(e) == true
            if (owned) { tracking = false; return true }
        }
        return if (owned) true else track(e)
    }

    /** Ends the current gesture for swipe purposes (a long press already acted on it, spec 03 §6). */
    fun cancelGesture() { tracking = false }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (owned) { claimed?.invoke(e); return true }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { track(e); return enabled() }
        track(e)
        return true
    }

    private fun track(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracker?.recycle()
                tracker = VelocityTracker.obtain().also { it.addMovement(e) }
                downX = e.x; downY = e.y
                tracking = enabled() && !inStrip(e.x, e.y)
            }
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(e)
                if (!tracking) return false
                val dy = e.y - downY
                val dx = e.x - downX
                if (abs(dy) < cfg.scaledTouchSlop * 2 || abs(dy) < abs(dx) * 1.2f) return false
                val dir = if (dy > 0) 1 else -1
                tracker?.computeCurrentVelocity(1000)
                val vy = (tracker?.yVelocity ?: 0f) * dir
                val far = abs(dy) > height / 8f
                val fling = vy > cfg.scaledMinimumFlingVelocity
                if ((far || fling) && allowed(dir)) {
                    tracking = false
                    onSwipe(dir)
                    return true // children get a cancel; the gesture is ours
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // A busy main thread can hand over DOWN and UP with no MOVE between: the travel decides (round 8).
                if (tracking && e.actionMasked == MotionEvent.ACTION_UP) {
                    val dy = e.y - downY; val dx = e.x - downX
                    val dir = if (dy > 0) 1 else -1
                    if (abs(dy) > height / 8f && abs(dy) >= abs(dx) * 1.2f && allowed(dir)) {
                        tracking = false; tracker?.recycle(); tracker = null
                        onSwipe(dir)
                        return true
                    }
                }
                tracking = false
                tracker?.recycle(); tracker = null
            }
        }
        return false
    }
}
