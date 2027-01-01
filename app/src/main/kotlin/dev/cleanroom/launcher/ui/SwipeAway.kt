package dev.cleanroom.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import kotlin.math.abs

/** A short message that a finger can move away (task 024 F2): a touch on it never reaches what is behind it. */
interface MessageSurface

/** The pure parts of swiping a message away. */
object SwipeAwayRule {
    enum class Way { NONE, SIDE, DOWN }

    /** Which way a finger that went [dx], [dy] takes the message: sideways or down, never up; NONE within the slop. */
    fun way(dx: Float, dy: Float, slop: Float): Way = when {
        abs(dx) > slop && abs(dx) >= abs(dy) -> Way.SIDE
        dy > slop && dy > abs(dx) -> Way.DOWN
        else -> Way.NONE
    }

    /** Let go: past a third of the message's width or height, or flung the way it was moved. */
    fun goes(way: Way, dx: Float, dy: Float, vx: Float, vy: Float, width: Float, height: Float, minFling: Float) = when (way) {
        Way.SIDE -> abs(dx) > width / 3f || (abs(vx) > minFling && vx * dx > 0f)
        Way.DOWN -> dy > height / 3f || (vy > minFling && dy > 0f)
        Way.NONE -> false
    }
}

/** How long a message still stays; the time doesn't run while a finger is on it. */
class Countdown {
    private var left = -1L
    private var until = 0L
    var held = false
        private set

    /** A message is shown for [ms]; returns how long to wait, null while a finger is on it. */
    fun start(now: Long, ms: Long): Long? { left = ms; until = now + ms; return if (held) null else ms }
    fun hold(now: Long) { if (!held && left >= 0) left = (until - now).coerceAtLeast(0); held = true }
    /** The finger has gone; returns what was left, null when no time was running. */
    fun release(now: Long): Long? {
        if (!held) return null
        held = false
        if (left < 0) return null
        until = now + left
        return left
    }
    fun stop() { left = -1; held = false }
}

/**
 * The finger's part of a message: it follows sideways or down, goes past a third or when flung, else springs back. It also keeps the
 * message's time. [expire] runs when the time is over, [swiped] when a finger (or a screen reader) has taken the message away;
 * [place] puts the message [x], [y] from where it rests. A view that uses it calls [intercept] and [touch] from its own.
 */
class SwipeAway(
    private val view: View,
    private val expire: () -> Unit,
    private val swiped: () -> Unit,
    private val place: (Float, Float) -> Unit = { x, y -> view.translationX = x; view.translationY = y },
) {
    var offsetX = 0f
        private set
    var offsetY = 0f
        private set
    private val cfg = ViewConfiguration.get(view.context)
    private val time = Countdown()
    private val runOut = Runnable { time.stop(); expire() }
    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var way = SwipeAwayRule.Way.NONE
    private var anim: ValueAnimator? = null

    private fun now() = SystemClock.uptimeMillis()

    /** A message is shown: at rest, and for [ms]. */
    fun stay(ms: Long) {
        view.removeCallbacks(runOut)
        rest()
        time.start(now(), ms)?.let { view.postDelayed(runOut, it) }
    }

    /** The message was taken down by other means. */
    fun stop() { view.removeCallbacks(runOut); time.stop(); rest() }

    private fun rest() {
        anim?.cancel(); anim = null
        way = SwipeAwayRule.Way.NONE
        move(0f, 0f)
        view.alpha = 1f
    }

    private fun move(x: Float, y: Float) { offsetX = x; offsetY = y; place(x, y) }

    /** A screen reader's "dismiss". */
    fun dismiss() { stop(); swiped() }

    /** Gives [views] (the message and, in a group, its text) the action a screen reader calls "dismiss". */
    fun dismissAction(vararg views: View) {
        for (v in views) ViewCompat.setAccessibilityDelegate(v, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.isDismissable = true
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_DISMISS)
            }
            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean =
                if (action == AccessibilityNodeInfoCompat.ACTION_DISMISS) { dismiss(); true } else super.performAccessibilityAction(host, action, args)
        })
    }

    private fun down(e: MotionEvent) {
        anim?.cancel(); anim = null
        downX = e.rawX - offsetX; downY = e.rawY - offsetY
        way = SwipeAwayRule.Way.NONE
        tracker?.recycle(); tracker = VelocityTracker.obtain()
        track(e)
        view.removeCallbacks(runOut); time.hold(now())
        view.parent?.requestDisallowInterceptTouchEvent(true)
    }

    /** In screen coordinates: the message moves under the finger. */
    private fun track(e: MotionEvent) {
        val c = MotionEvent.obtain(e); c.offsetLocation(e.rawX - e.x, e.rawY - e.y)
        tracker?.addMovement(c); c.recycle()
    }

    private fun follow(e: MotionEvent): Boolean {
        track(e)
        val dx = e.rawX - downX; val dy = e.rawY - downY
        if (way == SwipeAwayRule.Way.NONE) way = SwipeAwayRule.way(dx, dy, cfg.scaledTouchSlop.toFloat())
        when (way) {
            SwipeAwayRule.Way.SIDE -> move(dx, 0f)
            SwipeAwayRule.Way.DOWN -> move(0f, dy.coerceAtLeast(0f))
            SwipeAwayRule.Way.NONE -> return false
        }
        return true
    }

    /** From onInterceptTouchEvent of a message with controls: a moved finger is no longer theirs. */
    fun intercept(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(e)
            MotionEvent.ACTION_MOVE -> return follow(e)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> letGo(e) // a tap on a control of the message
        }
        return false
    }

    /** From onTouchEvent; the message takes every touch that reaches it. */
    fun touch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(e)
            MotionEvent.ACTION_MOVE -> follow(e)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> letGo(e)
        }
        return true
    }

    private fun letGo(e: MotionEvent) {
        val t = tracker ?: return
        if (e.actionMasked == MotionEvent.ACTION_UP) follow(e) // DOWN and UP may be all a busy thread delivers
        t.computeCurrentVelocity(1000)
        val gone = e.actionMasked == MotionEvent.ACTION_UP && SwipeAwayRule.goes(way, offsetX, offsetY, t.xVelocity, t.yVelocity,
            view.width.toFloat(), view.height.toFloat(), cfg.scaledMinimumFlingVelocity * 4f)
        t.recycle(); tracker = null
        if (gone) {
            time.stop()
            val x = if (way == SwipeAwayRule.Way.SIDE) view.width * 1.25f * Math.signum(offsetX) else 0f
            val y = if (way == SwipeAwayRule.Way.DOWN) view.height * 1.5f else 0f
            slide(x, y, 0f, Motion.EXIT, Motion.decel) { rest(); swiped() }
        } else {
            time.release(now())?.let { view.postDelayed(runOut, it) }
            if (offsetX != 0f || offsetY != 0f) slide(0f, 0f, 1f, Motion.ENTER, Motion.spring) {}
        }
    }

    private fun slide(x: Float, y: Float, alpha: Float, ms: Long, curve: android.animation.TimeInterpolator, end: () -> Unit) {
        anim?.cancel(); anim = null
        if (!Motion.enabled(view.context)) { move(x, y); view.alpha = alpha; end(); return }
        val x0 = offsetX; val y0 = offsetY; val a0 = view.alpha
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms; interpolator = curve
            addUpdateListener {
                val p = it.animatedValue as Float
                move(x0 + (x - x0) * p, y0 + (y - y0) * p)
                view.alpha = a0 + (alpha - a0) * it.animatedFraction
            }
            addListener(object : AnimatorListenerAdapter() {
                private var canceled = false
                override fun onAnimationCancel(a: Animator) { canceled = true }
                override fun onAnimationEnd(a: Animator) { if (!canceled) { anim = null; end() } }
            })
            start()
        }
    }
}

/** The message bar of the settings screens: one line of text that goes by itself or by a swipe. */
class MessageText(context: Context) : TextView(context), MessageSurface {
    /** The message has gone, by itself or by a swipe. */
    var onGone: () -> Unit = {}
    private val gone = { visibility = View.GONE; onGone() }
    private val swipe = SwipeAway(this, expire = gone, swiped = gone)

    init { swipe.dismissAction(this) }

    fun show(message: CharSequence, ms: Long) {
        text = message
        visibility = View.VISIBLE
        swipe.stay(ms)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = swipe.touch(event)
}

/**
 * Task 024 F2: while [message] shows at the bottom of a page, [content], the page inside its scroll view, is longer by what the
 * message covers, so the last row can be scrolled clear of it.
 */
fun roomForMessage(content: ViewGroup, message: () -> View?) {
    var extra = 0
    content.viewTreeObserver.addOnGlobalLayoutListener {
        val m = message()
        val scroll = content.parent as? View
        val want = if (m == null || scroll == null || m.visibility != View.VISIBLE || m.height == 0) 0
        else (scroll.bottom - m.top + content.dpi(8f)).coerceAtLeast(0)
        if (want != extra) {
            val base = content.paddingBottom - extra
            extra = want
            content.setPadding(content.paddingLeft, content.paddingTop, content.paddingRight, base + want)
        }
    }
}

/** A message with a control beside its text (the Icons screen). */
class MessageBox(context: Context) : android.widget.LinearLayout(context), MessageSurface {
    /** It has gone, by itself or by a swipe. */
    var onGone: () -> Unit = {}
    private val gone = { visibility = View.GONE; onGone() }
    private val swipe = SwipeAway(this, expire = gone, swiped = gone)

    /** Shows the message for [ms]; [parts] are its text and control, which a screen reader may dismiss it from. */
    fun stay(ms: Long, vararg parts: View) {
        swipe.dismissAction(this, *parts)
        visibility = View.VISIBLE
        swipe.stay(ms)
    }

    /** Taken down at once: its control was used. */
    fun hideNow() { swipe.stop(); visibility = View.GONE }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = swipe.intercept(ev)
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = swipe.touch(event)
}
