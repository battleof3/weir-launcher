package dev.cleanroom.launcher.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The shape of the letter strip's bulge (spec 02 §3, task 013 B), free of Android so it can be unit tested. Sideways values are
 * measured from the strip's edge toward the screen's center ("u"), so both edges share one set of numbers and only [lean] has
 * to know which edge it is. Lengths are in any one unit (the view uses pixels); distances along the strip are in slots.
 */
object StripGeometry {
    /** P = P0 + [FACTOR] * d (task 013 B1; allowed 1.1 to 1.3). */
    const val FACTOR = 1.15f
    /** P0, 02 §3's peak offset, in rest letter sizes (two letter widths or so). */
    const val P0_REST_SIZES = 2.4f
    /** The selected letter's center stays this share of the width away from the opposite edge. */
    const val CAP_SHARE = 0.25f
    /** Where the fall-off reaches zero, in slots from the finger: 3 letters each side at P0, 7 at the cap. */
    const val REACH_MIN = 3.5f
    const val REACH_MAX = 7.5f
    /** The lean of the steepest point of the largest bulge, in degrees. */
    const val MAX_LEAN = 12f

    /** The finger's distance from the letters' center line toward the screen's center; 0 on the line or beyond it. */
    fun distance(fingerU: Float, lineU: Float): Float = max(0f, fingerU - lineU)

    /** The largest peak offset on a screen [width] wide, the line being [lineU] from the strip's edge (never below [p0]). */
    fun cap(width: Float, lineU: Float, p0: Float): Float = max(p0, width * (1f - CAP_SHARE) - lineU)

    fun peakOffset(d: Float, p0: Float, cap: Float): Float = min(cap, p0 + FACTOR * max(0f, d))

    /** The fall-off's reach in slots for the peak offset [p], in proportion between P0 and the cap. */
    fun reach(p: Float, p0: Float, cap: Float): Float =
        if (cap <= p0) REACH_MIN else REACH_MIN + (REACH_MAX - REACH_MIN) * ((p - p0) / (cap - p0)).coerceIn(0f, 1f)

    /** The cosine bell: 1 at the finger, 0 from [reach] slots on. */
    fun fall(slots: Float, reach: Float): Float {
        val u = abs(slots) / reach
        return if (u >= 1f) 0f else 0.5f * (1f + cos(PI.toFloat() * u))
    }

    /** The bulge's sideways offset [slots] away from the finger. */
    fun offset(slots: Float, p: Float, reach: Float): Float = p * fall(slots, reach)

    /** The outline's slope (offset per slot of height, without its sign) [slots] away from the finger. */
    fun slope(slots: Float, p: Float, reach: Float): Float {
        val u = abs(slots) / reach
        return if (u >= 1f) 0f else p * PI.toFloat() / (2f * reach) * sin(PI.toFloat() * u)
    }

    /**
     * A letter's rotation in degrees, clockwise positive as on a Canvas, [slots] below the finger (negative: above). It is
     * the outline's slope at that height, scaled so the steepest point of the largest bulge gets [MAX_LEAN]. On the right
     * edge letters above the peak turn clockwise; mirrored on the left.
     */
    fun lean(slots: Float, p: Float, p0: Float, cap: Float, left: Boolean): Float {
        val largest = if (cap <= p0) REACH_MIN else REACH_MAX
        val steepest = cap * PI.toFloat() / (2f * largest)
        if (steepest <= 0f || slots == 0f) return 0f
        val a = MAX_LEAN * slope(slots, p, reach(p, p0, cap)) / steepest
        return if ((slots < 0f) != left) a else -a
    }

    /** Where the separate letter indicator goes: [u] from the strip's edge, [y] its center. Reused, so drawing allocates nothing. */
    class Spot { var u = 0f; var y = 0f }

    /**
     * Places the indicator (02 §5, task 013 B1). Normally it is beside the selected letter, on the screen-center side, level
     * with the finger. Past the cap the finger can get there: then it moves on beyond the finger, and without room there it
     * goes above the finger (below it near the top), still outside the bulge's letters.
     *
     * [peakU] the peak letter's center, [fingerU]/[fingerY] the finger, [r] the indicator's radius, [letterHalf] half of the
     * widest magnified letter, [clear] the free space kept around the finger, [top]/[bottom] the part of the screen it may use,
     * [lineU] the line, [p] the current peak offset, [reachHeight] the fall-off's reach in the unit of length.
     */
    fun indicator(
        out: Spot, peakU: Float, fingerU: Float, fingerY: Float, width: Float, r: Float, margin: Float, letterHalf: Float,
        gap: Float, clear: Float, top: Float, bottom: Float, lineU: Float, p: Float, reachHeight: Float,
    ) {
        val maxU = width - margin - r
        val beside = peakU + letterHalf + gap + r
        out.y = fingerY.coerceIn(top + r, max(top + r, bottom - r))
        if (beside <= maxU && abs(beside - fingerU) >= r + clear) { out.u = beside; return }
        val beyond = max(beside, fingerU + r + clear)
        if (beyond <= maxU) { out.u = beyond; return }
        val away = 2f * clear // from the finger to the indicator's near rim
        val above = fingerY - r - away
        out.y = if (above - r >= top) above else fingerY + r + away
        // The letters nearest to the indicator's rim are the farthest out: stay beyond them.
        val letters = lineU + offset(away / reachHeight, p, 1f) + letterHalf + gap + r
        out.u = fingerU.coerceIn(min(letters, maxU), maxU)
    }
}
