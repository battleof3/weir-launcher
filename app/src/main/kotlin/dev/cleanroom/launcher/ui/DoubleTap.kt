package dev.cleanroom.launcher.ui

import kotlin.math.hypot

/**
 * Task 024 B3: tells a double tap that locks the screen from every other touch. It only watches: a single tap is never held back.
 * Pure (unit-tested); times in ms, places in px.
 */
class DoubleTap(private val slop: Float, private val near: Float, private val betweenMs: Long, private val longPressMs: Long) {
    enum class Area { EMPTY, STRIP, EDGE }

    private class Tap(val area: Area, val x: Float, val y: Float, val downAt: Long, val upAt: Long, val key: Any?)

    private var last: Tap? = null
    private var area: Area? = null
    private var x = 0f
    private var y = 0f
    private var downAt = 0L
    private var second = false

    /** Where the finger is down, while it may still be a tap. */
    val on get() = area

    /** Whether the finger now down began a pair (it isn't the second tap of one). */
    val first get() = area != null && !second

    /**
     * A finger goes down in [at]; null: where a double tap doesn't count. [still]: no list is moving. [homeSince]: when Home came up, 0
     * where that doesn't matter (in the app list).
     */
    fun down(px: Float, py: Float, t: Long, at: Area?, still: Boolean, homeSince: Long) {
        val p = last
        x = px; y = py; downAt = t; area = at; second = false
        if (at == null) { last = null; return }
        if (p != null && p.area == at && t - p.upAt <= betweenMs && hypot(px - p.x, py - p.y) <= near &&
            (at == Area.STRIP || still && homeSince <= p.downAt)) { second = true; return } // on the strip the first tap itself moves the list, or brings Home up
        last = null
        if (!still || homeSince != 0L && t - homeSince < SETTLE_MS) area = null
    }

    fun move(px: Float, py: Float) { if (area != null && hypot(px - x, py - y) > slop) other() }

    /** A second finger, or the touch was taken away. */
    fun other() { area = null; last = null }

    /** The finger lifts; [key]: the strip's entry it selected. Returns the area of a completed pair. */
    fun up(t: Long, key: Any? = null): Area? {
        val a = area ?: return null
        val p = last
        area = null
        if (t - downAt >= longPressMs) { last = null; return null }
        if (second && p?.key == key) { last = null; return a }
        last = Tap(a, x, y, downAt, t, key)
        return null
    }

    companion object { const val SETTLE_MS = 300L }
}
