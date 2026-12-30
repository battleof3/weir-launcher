package dev.cleanroom.launcher.ui

import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import dev.cleanroom.launcher.motion.HomePull
import dev.cleanroom.launcher.motion.TouchSpeed
import kotlin.math.abs
import kotlin.math.sign

/**
 * Task 031 B, C: the swipe on Home that opens search. It sees every touch before Home's views do. Once the touch counts as that swipe, and the
 * favorites have nothing left to scroll that way, Home follows the finger; nothing is decided before it lifts. The first finger leads, others are ignored.
 */
class HomeSwipe(view: View, private val host: Host) {
    interface Host {
        /** Whether a touch that begins like this may become a swipe on Home. */
        fun mayBegin(ev: MotionEvent): Boolean
        /** Nothing but Home is in front. */
        fun plain(): Boolean
        /** The direction that opens search for a swipe that begins at [x]: 1 down, -1 up, 0 none. */
        fun direction(x: Float): Int
        /** Whether the favorites can still scroll for a finger moving in [dir]. */
        fun canScroll(dir: Int): Boolean
        /** What they have scrolled by so far, px. */
        fun scrolled(): Int
        /** They are being dragged by this touch. */
        fun dragged(): Boolean
        /** How far Home is drawn from its place, px. */
        val shift: Float
        /** A finger is on Home: it stays where it is for now. */
        fun hold()
        fun pullBegins()
        fun pull(px: Float)
        /** The pull is over: Home springs back, or search opens. */
        fun release(open: Boolean)
    }

    private enum class State { IDLE, WATCHING, PULLING, /** The rest of the touch does nothing. */ SPENT }
    private var state = State.IDLE
    private val slop = ViewConfiguration.get(view.context).scaledTouchSlop * 2
    private val density = view.resources.displayMetrics.density
    private val height = { view.height }
    private val speed = TouchSpeed()

    private var lead = 0
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    /** The direction of this touch that opens search. */
    private var dir = 0
    /** The direction in which it first counted as a swipe up or down; 0: not yet. */
    private var counted = 0
    private var listMoved = false
    private var listAt = 0
    /** Where the pull begins (B), and where C counts from. */
    private var origin = 0f
    private var start = 0f
    /** The finger's way that belongs to the shift Home had as the pull began, px. */
    private var before = 0f
    private var farthest = 0f
    /** The favorites wait where the pull began and go on from there. */
    private var listWaits = false
    /** The last place the views were told, and what their events are moved by since a pull. */
    private var told = 0f
    private var moved = 0f

    val pulling get() = state == State.PULLING
    /** A finger is still down whose pull is over. */
    val spent get() = state == State.SPENT
    var gaveUpAt = 0L
        private set

    /** The touch has another use from now on: a long press has acted, or a view keeps its movement. */
    fun forget() { if (state == State.WATCHING) state = State.IDLE }

    /** Back, Home, another window: Home springs back, and the rest of the touch does nothing. Returns whether there was a pull. */
    fun giveUp(): Boolean {
        if (state != State.PULLING) return false
        state = State.SPENT; gaveUpAt = android.os.SystemClock.uptimeMillis()
        host.release(false)
        return true
    }

    fun dispatch(ev: MotionEvent, pass: (MotionEvent) -> Boolean): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> return down(ev, pass)
            MotionEvent.ACTION_MOVE -> {
                val i = ev.findPointerIndex(lead)
                if (i < 0 || state == State.IDLE) return if (state == State.PULLING || state == State.SPENT) true else forward(ev, pass)
                if (state == State.SPENT) return true
                for (h in 0 until ev.historySize) { speed.add(ev.getHistoricalEventTime(h), ev.getHistoricalY(i, h)); if (state == State.PULLING) noteWay(ev.getHistoricalY(i, h)) }
                speed.add(ev.eventTime, ev.getY(i))
                return if (state == State.PULLING) move(ev, ev.getY(i), pass) else watch(ev, ev.getX(i), ev.getY(i), pass)
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (state == State.PULLING || state == State.SPENT) return true
            MotionEvent.ACTION_POINTER_UP -> {
                if (state == State.SPENT) return true
                if (ev.getPointerId(ev.actionIndex) == lead) {
                    if (state == State.PULLING) { val y = ev.getY(ev.actionIndex); lift(ev, y, pass); state = State.SPENT; return true }
                    state = State.IDLE
                } else if (state == State.PULLING) return true
            }
            MotionEvent.ACTION_UP -> {
                val was = state
                state = State.IDLE
                when (was) {
                    State.SPENT -> return true
                    State.PULLING -> { lift(ev, ev.getY(0), pass); return true }
                    State.WATCHING -> if (ev.getPointerId(0) == lead && late(ev, pass)) return true
                    State.IDLE -> Unit
                }
                val r = forward(ev, pass)
                if (host.shift != 0f) host.release(false)
                return r
            }
            MotionEvent.ACTION_CANCEL -> {
                val pulled = state == State.PULLING
                state = State.IDLE
                val r = forward(ev, pass)
                if (pulled || host.shift != 0f) host.release(false)
                return r
            }
        }
        return forward(ev, pass)
    }

    private fun down(ev: MotionEvent, pass: (MotionEvent) -> Boolean): Boolean {
        lead = ev.getPointerId(0)
        downX = ev.x; downY = ev.y; lastY = ev.y
        moved = 0f; counted = 0; listMoved = false; listAt = host.scrolled(); listWaits = false
        speed.clear(); speed.add(ev.eventTime, ev.y)
        state = if (host.mayBegin(ev)) State.WATCHING else State.IDLE
        dir = host.direction(downX)
        if (state == State.WATCHING && host.shift != 0f) host.hold()
        return forward(ev, pass)
    }

    private fun watch(ev: MotionEvent, x: Float, y: Float, pass: (MotionEvent) -> Boolean): Boolean {
        val step = y - lastY; val was = lastY
        lastY = y
        val dx = x - downX; val dy = y - downY
        val fresh = counted == 0 && abs(dy) >= slop && abs(dy) >= abs(dx) * 1.2f
        if (fresh) {
            counted = sign(dy).toInt()
            if (counted != dir && host.shift != 0f) host.release(false)
        }
        if (dir != 0 && counted == dir && !listMoved && dy * dir >= slop && !host.canScroll(dir) && host.plain()) {
            // Beyond the point from which it counts Home follows at once, also when that lies between two events.
            val from = downY + dir * slop
            begin(ev, if (fresh && (was - from) * dir < 0f) from else if (fresh) y else was, downY, host.dragged() && host.canScroll(-dir), pass)
            return move(ev, y, pass)
        }
        val at = host.scrolled()
        val r = forward(ev, pass)
        if (state != State.WATCHING) return r // a view keeps this touch for itself
        val used = abs(host.scrolled() - at)
        if (host.scrolled() != listAt) listMoved = true
        if (dir != 0 && listMoved && counted != 0 && host.dragged() && step * dir > 0f && !host.canScroll(dir) && host.plain()) {
            val end = y - dir * (abs(step) - used).coerceAtLeast(0f)
            begin(ev, end, end, true, pass)
            return move(ev, y, pass)
        }
        return r
    }

    private fun begin(ev: MotionEvent, from: Float, counts: Float, waits: Boolean, pass: (MotionEvent) -> Boolean) {
        state = State.PULLING
        origin = from; start = counts; farthest = 0f; listWaits = waits
        val s = host.shift / density
        before = if (s * dir > 0f) abs(HomePull.finger(s)) * density else 0f
        if (!waits) cancel(ev, pass)
        host.pullBegins()
    }

    private fun noteWay(y: Float) { farthest = maxOf(farthest, (y - start) * dir) }

    private fun move(ev: MotionEvent, y: Float, pass: (MotionEvent) -> Boolean): Boolean {
        lastY = y
        noteWay(y)
        val d = before + (y - origin) * dir
        if (d <= 0f) {
            host.pull(0f)
            if (listWaits) { // the list goes on from where it waited
                state = State.WATCHING; listMoved = true
                moved = told - origin
                host.release(false)
                return forward(ev, pass)
            }
            return true
        }
        host.pull(dir * HomePull.shift(d / density) * density)
        return true
    }

    private fun lift(ev: MotionEvent, y: Float, pass: (MotionEvent) -> Boolean) {
        speed.add(ev.eventTime, y); noteWay(y)
        if (listWaits) cancel(ev, pass)
        host.release(decide(y))
    }

    private fun decide(y: Float) = HomePull.opens((y - start) * dir / density, farthest / density, speed.now() * dir / density, height() / 8f / density)

    /** A busy main thread can hand over the whole swipe with the lift. */
    private fun late(ev: MotionEvent, pass: (MotionEvent) -> Boolean): Boolean {
        val dy = ev.y - downY
        if (dir == 0 || counted != 0 && counted != dir || listMoved || dy * dir < slop || abs(dy) < abs(ev.x - downX) * 1.2f || host.canScroll(dir) || !host.plain()) return false
        speed.add(ev.eventTime, ev.y)
        start = downY; farthest = 0f; noteWay(ev.y)
        cancel(ev, pass)
        host.release(decide(ev.y))
        return true
    }

    private fun forward(ev: MotionEvent, pass: (MotionEvent) -> Boolean): Boolean {
        val i = ev.findPointerIndex(lead)
        if (moved != 0f) ev.offsetLocation(0f, moved)
        if (i >= 0) told = ev.getY(i)
        val r = pass(ev)
        if (moved != 0f) ev.offsetLocation(0f, -moved)
        return r
    }

    /** What was under the finger is no longer pressed, and the touch is no tap and no long press. */
    private fun cancel(ev: MotionEvent, pass: (MotionEvent) -> Boolean) {
        val c = MotionEvent.obtain(ev.downTime, ev.eventTime, MotionEvent.ACTION_CANCEL, downX, told, 0)
        pass(c); c.recycle()
    }
}
