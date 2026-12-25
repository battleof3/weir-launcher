package dev.cleanroom.launcher.motion

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sign

/** Task 017 B2, B3: the pull past a list's end and the spring back. Pure Kotlin, distances in dp, times in seconds. */
object Pull {
    /** s approaches but never reaches this. */
    const val LIMIT = 48f
    /** The finger distance at which s is half of [LIMIT]. */
    const val HALF_AT = 96f
    /** B3: the spring's natural frequency, radians per second. */
    const val OMEGA = 20f
    /** B3: the fastest a fling into an end starts the spring, dp per second. */
    const val MAX_SPEED = 1300f
    /** Under this the spring ends at exactly 0, dp. */
    const val REST = 0.5f

    /** B2: how far the content is drawn from its end for a finger [d] past it (sign kept). */
    fun stretch(d: Float): Float = sign(d) * LIMIT * abs(d) / (abs(d) + HALF_AT)

    /** The finger distance that gives the stretch [s]; for a touch that takes over during the spring. */
    fun finger(s: Float): Float {
        val a = min(abs(s), LIMIT * 0.999f)
        return sign(s) * HALF_AT * a / (LIMIT - a)
    }

    /**
     * B3: a critically damped spring from the stretch [s0] with the speed [v0] (dp per second), [t] seconds after its start.
     * Returns exactly 0 once it has come to rest, and never crosses to the other side of 0.
     */
    fun spring(s0: Float, v0: Float, t: Float): Float {
        val speed = v0.coerceIn(-MAX_SPEED, MAX_SPEED)
        val s = (s0 + (speed + OMEGA * s0) * t) * exp(-OMEGA * t)
        val side = if (s0 != 0f) sign(s0) else sign(speed)
        if (s * side <= 0f) return if (t > 0f) 0f else s
        // Past its farthest point (a fling starts at 0 and first moves outward) and closer than [REST]: at rest.
        val coming = speed + OMEGA * s0
        val peaked = coming == 0f || t >= speed / (OMEGA * coming)
        return if (peaked && abs(s) < REST) 0f else s
    }
}
