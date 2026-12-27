package dev.cleanroom.launcher.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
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

    /** The selected letter's size with the finger at its center, in rest sizes (answer 015; allowed 1.9 to 2.1). */
    const val PEAK = 2f
    /** Cap height in text sizes, with the overshoot of round letters. */
    const val CAP_HEIGHT = 0.74f
    /** The displacement fades out over at least this many slots. */
    private const val FADE_SLOTS = 4f

    /** A letter's size [slots] away from the finger, counted from its rest place (02 §3's fall-off and reach). */
    fun scale(slots: Float, peak: Float): Float = 1f + (peak - 1f) * fall(slots, REACH_MIN)

    /**
     * Answer 015 §2: how the letters move apart. The space between two letters is their heights' mean plus a gap wherever that is
     * more than a slot; the displacement is that extra space added up from the finger outward, and beyond the last tight place it
     * fades out, never closer than the letters allow. It depends only on a letter's rest place and the finger, and is zero at
     * the finger. Kept by the view and refilled per edge, so drawing allocates nothing.
     */
    class Spread {
        var peak = PEAK; private set
        private var short = 0f   // rest height + gap - slot, never above 0
        private var grow = 0f    // the peak letter's extra height
        private var tight = 0f   // slots from the finger where the letters have room again
        private var most = 0f    // the displacement there
        private var fade = FADE_SLOTS

        /** [slot], [restCap] (a letter's height at rest), [gap] and [room] (the free space beyond the band's ends) in one unit of length. */
        fun set(slot: Float, restCap: Float, gap: Float, room: Float) {
            short = min(0f, restCap + gap - slot)
            peak = PEAK; fit(restCap)
            // So short a screen that the letters would leave the band's surroundings: the largest size that fits.
            while (most > room && peak > 1.05f) { peak -= 0.05f; fit(restCap) }
        }

        private fun fit(restCap: Float) {
            grow = restCap * (peak - 1f)
            tight = if (grow <= -short) 0f else REACH_MIN / PI.toFloat() * acos((-2f * short / grow - 1f).coerceIn(-1f, 1f))
            most = sum(tight)
            fade = if (short < 0f) max(FADE_SLOTS, PI.toFloat() / 2f * most / (0.6f * -short)) else Float.MAX_VALUE
        }

        private fun sum(t: Float) = short * t + grow * 0.5f * (t + REACH_MIN / PI.toFloat() * sin(PI.toFloat() * t / REACH_MIN))

        /** How far the letter [slots] below the finger (negative: above) moves, in the same direction. */
        fun at(slots: Float): Float {
            val t = abs(slots)
            val d = when {
                t <= tight -> sum(t)
                t >= tight + fade -> 0f
                else -> most * 0.5f * (1f + cos(PI.toFloat() * (t - tight) / fade))
            }
            return if (slots < 0f) -d else d
        }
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

    /**
     * [lean] as it is drawn: in whole degrees. The platform keeps every letter for each angle it was drawn at, for as long as the process
     * lives; with an angle of its own for every letter and frame that grew by about a megabyte in half an hour of use (task 011 T5).
     */
    fun drawnLean(slots: Float, p: Float, p0: Float, cap: Float, left: Boolean, grown: Float): Float = Math.round(lean(slots, p, p0, cap, left) * grown).toFloat()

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
