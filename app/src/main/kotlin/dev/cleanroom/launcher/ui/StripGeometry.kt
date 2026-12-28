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
    /** The selected letter's center never stands farther from the strip's own edge than this share of the width (task 020 C4). */
    const val CAP_SHARE = 0.37f
    /** The reach of the magnification and of the room between letters (02 §3, answer 015), in slots, with both strip sizes. */
    const val NEAR = 3.5f
    /** The largest angle's default and the slider's end, in degrees (task 020 C7). */
    const val LEAN_DEFAULT = 12
    const val LEAN_TOP = 24

    /**
     * What a strip size makes of the bulge, in dp (tasks 013 B1 and 020 C): the letters' center line from the edge, P0, and where the
     * fall-off reaches zero at P0 and at the cap, in slots from the finger (half a slot past the last letter that moves).
     */
    class Shape(val line: Float, val p0: Float, val reachMin: Float, val reachMax: Float)
    /** 3 letters on each side at P0, 7 at the cap; P0 is 2.4 letters of 11. */
    val COMPACT = Shape(18f, 26.4f, 3.5f, 7.5f)
    /** 10 letters on each side at P0, 14 at the cap. */
    val LARGER = Shape(28f, 72f, 10.5f, 14.5f)

    /** The finger's distance from the letters' center line toward the screen's center; 0 on the line or beyond it. */
    fun distance(fingerU: Float, lineU: Float): Float = max(0f, fingerU - lineU)

    /** The largest peak offset on a screen [width] wide, the line being [lineU] from the strip's edge (never below [p0]). */
    fun cap(width: Float, lineU: Float, p0: Float): Float = max(p0, width * CAP_SHARE - lineU)

    fun peakOffset(d: Float, p0: Float, cap: Float): Float = min(cap, p0 + FACTOR * max(0f, d))

    /** The fall-off's reach in slots for the peak offset [p], in proportion between P0 and the cap. */
    fun reach(p: Float, p0: Float, cap: Float, shape: Shape): Float =
        if (cap <= p0) shape.reachMin else shape.reachMin + (shape.reachMax - shape.reachMin) * ((p - p0) / (cap - p0)).coerceIn(0f, 1f)

    /** The band of the larger strip: its upper end, the entries' pitch and the letters' size, in one unit of length. */
    class Band { var top = 0f; var pitch = 0f; var letter = 0f }

    /**
     * Task 020 C3, for [n] entries above [bottom] on a screen [height] high. [pitch] and [letter] are the size step's, [dp] the unit's
     * length of 1 dp. [bar]: the status bar's lower edge; [content]: the lower edge of the top area's content where it reaches into the
     * strip's column, or 0; [companion]: one is on. Only the upper end ever moves; no entry is left out.
     */
    fun band(out: Band, n: Int, bottom: Float, height: Float, pitch: Float, letter: Float, dp: Float, bar: Float, content: Float, companion: Boolean) {
        val floor = min(PITCH_FLOOR * dp, pitch)
        val near = max(bar, content) + 8f * dp
        val roomy = if (companion && content > 0f) max(near, content + 44f * dp) else near
        val count = max(1, n)
        val line = max(TOP_SHARE * height, roomy)
        var p = min(pitch, (bottom - line) / count)
        if (p < floor) p = floor // past the 30% line
        if (count * p > bottom - roomy) p = min(floor, (bottom - near) / count)
        out.pitch = max(p, 1f)
        out.top = bottom - count * out.pitch
        out.letter = if (out.pitch < 13f * dp) 11f * dp else min(letter, out.pitch - 2f * dp)
    }
    private const val PITCH_FLOOR = 15f
    private const val TOP_SHARE = 0.3f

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
    fun scale(slots: Float, peak: Float): Float = 1f + (peak - 1f) * fall(slots, NEAR)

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
            tight = if (grow <= -short) 0f else NEAR / PI.toFloat() * acos((-2f * short / grow - 1f).coerceIn(-1f, 1f))
            most = sum(tight)
            fade = if (short < 0f) max(FADE_SLOTS, PI.toFloat() / 2f * most / (0.6f * -short)) else Float.MAX_VALUE
        }

        private fun sum(t: Float) = short * t + grow * 0.5f * (t + NEAR / PI.toFloat() * sin(PI.toFloat() * t / NEAR))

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
     * the outline's slope at that height, scaled so the steepest point of the bulge at the cap gets [most], and never more than that
     * (a narrow screen's larger strip is a little steeper near the edge). On the right edge letters above the peak turn clockwise;
     * mirrored on the left.
     */
    fun lean(slots: Float, p: Float, p0: Float, cap: Float, shape: Shape, left: Boolean, most: Float): Float {
        val steepest = cap * PI.toFloat() / (2f * reach(cap, p0, cap, shape))
        if (steepest <= 0f || slots == 0f) return 0f
        val a = min(most, most * slope(slots, p, reach(p, p0, cap, shape)) / steepest)
        return if ((slots < 0f) != left) a else -a
    }

    /**
     * [lean] as it is drawn: in whole degrees, at most 13 of them to each side. The platform keeps every letter for each angle it was
     * drawn at, for as long as the process lives; with an angle of its own for every letter and frame that grew by about a megabyte in
     * half an hour of use (task 011 T5).
     */
    fun drawnLean(slots: Float, p: Float, p0: Float, cap: Float, shape: Shape, left: Boolean, most: Float, grown: Float): Float {
        val step = max(1f, kotlin.math.ceil(most / LEAN_DEFAULT))
        return Math.round(lean(slots, p, p0, cap, shape, left, most) * grown / step) * step
    }

    /** Where the separate letter indicator goes: [u] from the strip's edge, [y] its center. Reused, so drawing allocates nothing. */
    class Spot { var u = 0f; var y = 0f }

    /** The indicator's center from the strip's edge: beside the selected letter on the screen-center side, whatever the finger does. */
    fun indicatorU(peakU: Float, letterHalf: Float, gap: Float, r: Float): Float = peakU + letterHalf + gap + r

    /**
     * Task 020 C4: how far the indicator (at [u], level with the finger at [fingerY]) moves out of the finger's way: 0 while the finger
     * is [clear] or more from its rim, else up by that much, or down where there is no room below [top]. [was]: where it goes now, so
     * that a finger at the border doesn't make it go to and fro.
     */
    fun indicatorLift(was: Float, u: Float, fingerU: Float, fingerY: Float, r: Float, clear: Float, top: Float): Float {
        val near = abs(u - fingerU) < r + clear + if (was != 0f) clear / 6f else 0f
        if (!near) return 0f
        val away = r + clear
        val room = fingerY - away - r - top
        return if (room >= 0f && (was <= 0f || room >= clear / 2f)) -away else away
    }
}
