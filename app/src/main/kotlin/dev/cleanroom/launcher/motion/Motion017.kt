package dev.cleanroom.launcher.motion

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/* Task 017 A1, C2: the numbers behind the parallax. Pure Kotlin. */

/**
 * A value that follows its target (A1 "no jump"): [value] is the target plus a rest that shrinks with a time constant of
 * [TAU]. Movement by hand moves the target alone, so it is in the value at once.
 */
class Eased(initial: Float = 0f) {
    var target = initial
        private set
    var rest = 0f
        private set
    val value get() = target + rest

    /** A new target that the value eases to from where it is. */
    fun aim(t: Float) { if (t != target) { rest = value - t; target = t } }
    /** The target moved under the finger: the same amount at once; what is left of earlier changes keeps shrinking. */
    fun follow(t: Float) { target = t }
    /** At [v] at once. */
    fun jump(v: Float) { target = v; rest = 0f }
    /** [dt] seconds pass; true while there is still a rest of more than [enough]. */
    fun step(dt: Float, enough: Float): Boolean {
        rest *= exp(-dt / TAU)
        if (abs(rest) <= enough) rest = 0f
        return rest != 0f
    }

    companion object { const val TAU = 0.060f }
}

object Position {
    /** A1: p for the strip item [index] of [size] (0 is the favorites marker, which is not counted). */
    fun strip(index: Int, size: Int): Float {
        val n = size - 1
        return if (index <= 0 || n <= 1) 0f else ((index - 1).toFloat() / (n - 1)).coerceIn(0f, 1f)
    }

    /** A1: p for a list scrolled [offset] of [max] pixels. */
    fun list(offset: Float, max: Float, canUp: Boolean, canDown: Boolean): Float = when {
        max <= 0f || !canUp -> 0f
        !canDown -> 1f
        else -> (offset / max).coerceIn(0f, 1f)
    }

    /** A1 "short lists". */
    fun k(max: Float, area: Float): Float = if (area <= 0f) 0f else (max / area).coerceIn(0f, 1f)

    /** B4: the content drawn [sDp] from its end, positive downward (stretched at the top). */
    fun stretched(p: Float, sDp: Float): Float = p - STRETCH_SHARE * sDp / Pull.LIMIT

    const val STRETCH_SHARE = 0.35f
}

/** A critically damped follower: continuous speed, 90% of a sudden change after about 3.9 / omega seconds (C2). */
class Smooth(var value: Float = 0f) {
    private var speed = 0f
    fun jump(v: Float) { value = v; speed = 0f }
    fun step(target: Float, omega: Float, dt: Float) {
        val x = value - target
        val c = speed + omega * x
        val e = exp(-omega * dt)
        value = target + (x + c * dt) * e
        speed = (speed - omega * c * dt) * e
    }
    fun settled(target: Float, enough: Float) = abs(value - target) <= enough && abs(speed) <= enough * 4f
}

/** C2: how far the phone is turned from its neutral pose. Rotation matrices are row-major 3 x 3, device to world. */
object Tilt {
    /** Full scale, degrees. */
    const val FULL_DEGREES = 20f
    /** C4 "lying still": the pose stayed within this many degrees for this many seconds. */
    const val STILL_DEGREES = 1.5f
    const val STILL_SECONDS = 3f

    /**
     * The quaternion (x, y, z, w) of a rotation-vector reading, or null when the sensor sends nothing usable (too few values,
     * not a number, infinite or far from a unit length): such a reading is dropped and the effect stays as it is.
     */
    fun quaternion(v: FloatArray): FloatArray? {
        if (v.size < 3) return null
        val x = v[0]; val y = v[1]; val z = v[2]
        val rest = 1f - x * x - y * y - z * z
        val w = if (v.size > 3) v[3] else sqrt(maxOf(0f, rest))
        val n = x * x + y * y + z * z + w * w
        // NaN and the infinities fail the range.
        return if (n in 0.5f..1.5f) floatArrayOf(x, y, z, w) else null
    }

    /** The turn from [from] to [to] as one rotation in [from]'s device axes: axis times angle, radians. */
    fun turn(from: FloatArray, to: FloatArray): FloatArray {
        // m = transpose(from) * to
        val m = FloatArray(9)
        for (i in 0..2) for (j in 0..2) m[i * 3 + j] = from[i] * to[j] + from[3 + i] * to[3 + j] + from[6 + i] * to[6 + j]
        val x = m[7] - m[5]; val y = m[2] - m[6]; val z = m[3] - m[1]
        val s = sqrt(x * x + y * y + z * z) // 2 sin(angle)
        val c = m[0] + m[4] + m[8] - 1f // 2 cos(angle)
        val angle = atan2(s, c)
        if (s < 1e-6f) return floatArrayOf(0f, 0f, 0f) // no turn (a half turn can't be told apart and doesn't happen at a glance)
        return floatArrayOf(x / s * angle, y / s * angle, z / s * angle)
    }

    fun degrees(a: FloatArray) = Math.toDegrees(sqrt((a[0] * a[0] + a[1] * a[1] + a[2] * a[2]).toDouble())).toFloat()

    /**
     * r and q from a [turn] in the device's natural axes, for a screen turned [rotation] quarter turns (Surface.ROTATION_*).
     * r: about the screen's vertical axis, positive when the right edge moves away; q: about its horizontal axis, positive
     * when the top edge moves away.
     */
    fun rollPitch(turn: FloatArray, rotation: Int = 0): Pair<Float, Float> {
        val (x, y) = when (rotation) {
            1 -> -turn[1] to turn[0]
            2 -> -turn[0] to -turn[1]
            3 -> turn[1] to -turn[0]
            else -> turn[0] to turn[1]
        }
        val full = Math.toRadians(FULL_DEGREES.toDouble()).toFloat()
        return (y / full).coerceIn(-1f, 1f) to (-x / full).coerceIn(-1f, 1f)
    }

    /** The rotation matrix of a unit quaternion (x, y, z, w), as the platform's rotation vector sensors give it. */
    fun matrix(x: Float, y: Float, z: Float, w: Float) = floatArrayOf(
        1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w),
        2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w),
        2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y))

    fun multiply(a: FloatArray, b: FloatArray) = FloatArray(9) { n ->
        val i = n / 3; val j = n % 3
        a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j]
    }

    /** Whether the pose has moved; keeps the pose it compares with and since when. */
    class Stillness {
        private var at: FloatArray? = null
        private var since = 0f
        /** A reading at [time] seconds; true once the phone has lain still long enough. */
        fun still(pose: FloatArray, time: Float): Boolean {
            val a = at
            if (a == null || degrees(turn(a, pose)) > STILL_DEGREES) { at = pose.copyOf(); since = time; return false }
            return time - since >= STILL_SECONDS
        }
        fun reset() { at = null }
    }
}
