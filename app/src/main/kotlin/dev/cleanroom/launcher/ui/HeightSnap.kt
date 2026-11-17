package dev.cleanroom.launcher.ui

import kotlin.math.abs

/**
 * Answer 007 §2: the gentle snap of the top area height at the height the content needs to show in full (the clock's).
 * Heights within [RANGE_DP] of the point settle on it; anything outside is kept as it is.
 */
object HeightSnap {
    /** Half-width of the snap range in dp: 8 dp each side (16 dp of the slider's 1 dp steps in all). */
    const val RANGE_DP = 8

    /** [raw] dp after the snap: the point itself when [raw] is within the range, else [raw]. */
    fun apply(raw: Int, point: Int?): Int = if (point != null && abs(raw - point) <= RANGE_DP) point else raw

    /**
     * The height to use when the control moved from [prev] to [raw]. A drag ([touching]) just snaps. A step by key or screen
     * reader (one dp at a time) that leaves the point jumps past the range so that the user is never stuck on it.
     */
    fun step(prev: Int, raw: Int, point: Int?, touching: Boolean): Int {
        if (point == null) return raw
        if (!touching && prev == point && raw != point && abs(raw - point) <= RANGE_DP)
            return if (raw > point) point + RANGE_DP + 1 else point - RANGE_DP - 1
        return apply(raw, point)
    }
}
