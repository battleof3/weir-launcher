package dev.cleanroom.launcher.motion

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/** Task 031 B, C: how Home follows the swipe that opens search, and what lifting the finger does. Pure Kotlin, distances in dp, speeds in dp per second. */
object HomePull {
    /** The shift approaches but never reaches this. */
    const val LIMIT = 72f
    /** The finger's way at which the shift is half of [LIMIT]. */
    const val HALF_AT = 144f
    /** Closer to the start than this nothing opens, however fast the finger is. */
    const val LEAST = 16f
    /** From this speed on the way forward is a flick, and the way back a change of mind. */
    const val FLICK = 300f
    /** The share of the farthest way that takes the swipe back when the finger has returned by more. */
    const val BACK_SHARE = 0.25f

    /** B: how far Home is drawn from its place for a finger [d] into the pull (sign kept). */
    fun shift(d: Float): Float = sign(d) * LIMIT * abs(d) / (abs(d) + HALF_AT)

    /** The finger's way that gives the shift [s]: a swipe that takes over while Home springs back. */
    fun finger(s: Float): Float { val a = min(abs(s), LIMIT * 0.999f); return sign(s) * HALF_AT * a / (LIMIT - a) }

    /**
     * C: whether search opens as the finger lifts. [way]: from the start, along the swipe's direction; [farthest]: the largest it was;
     * [speed]: along that direction, negative on the way back; [far]: the distance that opens without a flick. The first line that fits counts.
     */
    fun opens(way: Float, farthest: Float, speed: Float, far: Float): Boolean = when {
        way < LEAST -> false
        speed >= FLICK -> true
        speed <= -FLICK -> false
        farthest - way > farthest * BACK_SHARE -> false
        else -> way >= far
    }
}

/**
 * The finger's speed as it lifts, from the times and places the touch itself carries: the same however late or in however few steps the
 * system delivers it. Places in px, times in ms.
 */
class TouchSpeed {
    private var times = LongArray(256)
    private var places = FloatArray(256)
    private var n = 0

    fun clear() { n = 0 }

    fun add(time: Long, place: Float) {
        if (n > 0 && times[n - 1] >= time) { if (times[n - 1] == time) places[n - 1] = place; return }
        if (n == times.size) { val k = n / 2; times.copyInto(times, 0, k, n); places.copyInto(places, 0, k, n); n -= k }
        times[n] = time; places[n++] = place
    }

    /** px per second over the last [WINDOW] ms of the touch, or all of a shorter one. */
    fun now(): Float {
        var last = n - 1
        if (last < 1) return 0f
        // The lift repeats the last place a sampling step later; that isn't a finger standing still.
        if (last >= 2 && places[last] == places[last - 1] && times[last] - times[last - 1] <= SAMPLE) last--
        val since = max(times[0], times[last] - WINDOW)
        var i = last
        while (i > 0 && times[i - 1] >= since) i--
        val at = if (i == 0 || times[i] == since) places[i]
            else places[i - 1] + (places[i] - places[i - 1]) * (since - times[i - 1]) / (times[i] - times[i - 1])
        return (places[last] - at) * 1000f / (times[last] - since)
    }

    private companion object {
        const val WINDOW = 50L
        const val SAMPLE = 20L
    }
}
