package dev.cleanroom.launcher.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Task 026 C: where every letter of the strip is while a finger is on it: place, size and angle. One calculation for all that asks
 * (the letters, the panel under them, the companion, the settings' previews). Free of Android, so it can be tested without a screen;
 * lengths are pixels, "u" is measured from the strip's edge toward the screen's center. All numbers are in [StripTuning].
 *
 * The view fills in the fields, calls [set] for a finger and reads the arrays. They are kept, so drawing allocates nothing.
 */
class StripBulge {
    // ---- what the strip is, set by the view
    var dp = 1f
    var shape = StripGeometry.COMPACT
    var width = 0f
    /** The band at rest: its upper end, the pitch, the letters' size. */
    var top = 0f
    var slot = 1f
    var letter = 1f
    var left = false
    /** The three settings: percent of the width, dp, degrees; no tilt with animations off. */
    var travel = StripTuning.TRAVEL_DEFAULT
    var distance = StripTuning.DISTANCE_DEFAULT
    var tilt = StripTuning.TILT_DEFAULT
    /** The entries: size against a letter's, and half the drawn width in text sizes. */
    var n = 0; private set
    var size = FloatArray(0); private set
    var half = FloatArray(0); private set
    /** C2: each entry's own share r of the tilt in the pass it is in, and whether it is in one. */
    var own = FloatArray(0); private set
    private var inside = BooleanArray(0)
    /** The angles drawn when the finger came down, and how far the letters have turned from them to their new ones, 0 to 1. */
    private var from = FloatArray(0)
    var turned = 1f
    /** How much of the tilt is left while the letters relax. */
    var kept = 1f

    fun count(entries: Int) {
        n = entries
        inside.fill(false); from.fill(0f)
        if (own.size >= n) return
        own = FloatArray(n); size = FloatArray(n); half = FloatArray(n); inside = BooleanArray(n); from = FloatArray(n)
        u = FloatArray(n); y = FloatArray(n); scale = FloatArray(n); angle = FloatArray(n)
    }

    // ---- the result for a finger
    var u = FloatArray(0); private set
    var y = FloatArray(0); private set
    var scale = FloatArray(0); private set
    /** Degrees, clockwise positive as on a Canvas. */
    var angle = FloatArray(0); private set
    /** The finger's distance from the resting line; the selected letter's offset P; how many letters bend on each side, B. */
    var d = 0f; private set
    var p = 0f; private set
    var reach = 0f; private set
    val spread = StripGeometry.Spread()
    val line get() = shape.line * dp
    /** D, the offset with the finger on the line and the least there is. */
    val least get() = distance * dp
    private var fingerY = 0f
    private var grown = 0f

    /** The largest offset: the setting's, less where the indicator beside the letter wouldn't fit on the screen, and never below D. */
    fun capNow(): Float {
        val indicator = StripGeometry.indicatorU(0f, letter * StripGeometry.PEAK / 2f + dp, 6f * dp, INDICATOR * dp) + (INDICATOR + StripTuning.INDICATOR_FREE) * dp
        return max(least, min(width * travel / 100f, width - indicator) - line)
    }

    /** The finger's distance at which the letters stop. */
    fun fullAt(): Float = (capNow() - least) / StripTuning.LEAD

    /** The finger is [fingerU] from the edge at the height [fingerY]; [grown]: how far the bulge has come in since the touch, 0 to 1. */
    fun set(fingerU: Float, fingerY: Float, grown: Float) {
        // Past the first or last letter the bulge stays at it, and that letter stays the large one.
        this.fingerY = if (n == 0) fingerY else fingerY.coerceIn(top + 0.5f * slot, top + (n - 0.5f) * slot); this.grown = grown
        d = max(0f, fingerU - line)
        p = min(capNow(), least + StripTuning.LEAD * d)
        reach = StripTuning.REACH + (p - least) / (StripTuning.REACH_PER * dp)
        spread.set(slot, StripGeometry.CAP_HEIGHT * letter, 1.5f * dp, 14f * letter / 11f)
        for (i in 0 until n) {
            val t = slots(i)
            y[i] = yAt(t); u[i] = uAt(t); scale[i] = scaleAt(t); angle[i] = 0f
        }
        if (tilt > 0 && grown > 0f) turn(fingerU)
    }

    /** Item [i]'s place at rest, in slots below the finger (negative: above). */
    fun slots(i: Int): Float = (top + (i + 0.5f) * slot - fingerY) / slot
    /** The height at which something [t] slots from the finger at rest is drawn: there, but for the room that magnified letters need. */
    fun yAt(t: Float): Float = fingerY + t * slot + spread.at(t) * grown
    fun uAt(t: Float): Float = line + StripGeometry.offset(t, p, reach) * grown
    fun scaleAt(t: Float): Float = 1f + (StripGeometry.scale(t, spread.peak) - 1f) * grown
    /** The place at rest, in slots from the finger, of what is drawn at the height [at] near the band. */
    fun slotsAt(at: Float): Float {
        var lo = slots(0) - 1f; var hi = slots(n - 1) + 1f
        repeat(14) { val m = (lo + hi) / 2f; if (yAt(m) < at) lo = m else hi = m }
        return (lo + hi) / 2f
    }

    // ---- C2: tilt

    /** The finger has come down, on a strip at rest or on one still relaxing ([again]): every letter's pass begins anew, from the angle it has now. */
    fun begin(again: Boolean) {
        for (i in 0 until n) { from[i] = if (again) angle[i] else 0f; inside[i] = false }
        turned = 0f; kept = 1f
    }

    /** After [set]: each entry that the bulge has reached since the last call takes a new share from [draw]; one that it has left is out again. */
    fun passes(draw: (Int) -> Float) {
        for (i in 0 until n) {
            val now = abs(slots(i)) < reach
            if (now && !inside[i]) own[i] = draw(i)
            inside[i] = now
        }
    }

    /** Every letter leans its upright axis toward the aim point, plus its own share; less where two would touch. */
    private fun turn(fingerU: Float) {
        val aim = max(fingerU, line + p + StripTuning.AIM_BEYOND * dp)
        for (i in 0 until n) {
            val t = slots(i)
            val k = gate(t, reach)
            val full = if (k == 0f) 0f else lean(aim - u[i], fingerY - y[i], own[i]) * tilt * k * if (left) -1f else 1f
            angle[i] = (from[i] + (full - from[i]) * turned) * kept
        }
        // Twice, because giving way to one neighbor can bring a letter nearer to the other.
        for (pass in 0..1) for (i in 0 until n - 1) keepApart(i, i + 1)
        for (i in 0 until n) angle[i] = if (limited(i)) angle[i].toInt().toFloat() else Math.round(angle[i]).toFloat()
    }

    /** Letters near enough to their neighbors that rounding an angle up could make them touch. */
    private fun limited(i: Int) = (i > 0 && near(i - 1, i)) || (i < n - 1 && near(i, i + 1))
    private fun wide(i: Int) = half[i] * letter * size[i] * scale[i]
    private fun high(i: Int) = StripGeometry.CAP_HEIGHT / 2f * letter * size[i] * scale[i]
    private fun near(i: Int, j: Int) = hypot(u[i] - u[j], y[i] - y[j]) < hypot(wide(i), high(i)) + hypot(wide(j), high(j)) + StripTuning.TURNED_GAP * dp

    /** Turns two near letters by as large a share of their angles as leaves a gap between them. */
    private fun keepApart(i: Int, j: Int) {
        if ((angle[i] == 0f && angle[j] == 0f) || !near(i, j) || clear(i, j, 1f)) return
        var lo = 0f; var hi = 1f
        repeat(6) { val m = (lo + hi) / 2f; if (clear(i, j, m)) lo = m else hi = m }
        angle[i] *= lo; angle[j] *= lo
    }

    /** Whether the boxes of two letters, turned by the share [f] of their angles, have a gap between them. */
    private fun clear(i: Int, j: Int, f: Float): Boolean {
        val a = Math.toRadians((angle[i] * f).toDouble()).toFloat(); val b = Math.toRadians((angle[j] * f).toDouble()).toFloat()
        return gap(i, j, a, b, a) || gap(i, j, a, b, a + QUARTER) || gap(i, j, a, b, b) || gap(i, j, a, b, b + QUARTER)
    }

    /** Whether a line at right angles to [axis] parts them. On the screen u runs the other way on the right edge. */
    private fun gap(i: Int, j: Int, a: Float, b: Float, axis: Float): Boolean {
        val x = (u[j] - u[i]) * if (left) 1f else -1f
        return abs(x * cos(axis) + (y[j] - y[i]) * sin(axis)) > radius(i, a - axis) + radius(j, b - axis) + StripTuning.TURNED_GAP * dp
    }
    private fun radius(i: Int, by: Float) = abs(cos(by)) * wide(i) + abs(sin(by)) * high(i)

    companion object {
        /** The separate indicator's radius (dp). */
        const val INDICATOR = 28f
        private const val QUARTER = 1.5707964f
        fun smooth(x: Float): Float { val v = x.coerceIn(0f, 1f); return v * v * (3f - 2f * v) }

        /** 0 at the finger's letter and at the bulge's edge, 1 between, for a letter [t] slots from the finger. */
        fun gate(t: Float, reach: Float): Float =
            smooth((abs(t) - StripTuning.TILT_NONE) / (StripTuning.TILT_FULL - StripTuning.TILT_NONE)) * smooth((reach - abs(t)) / StripTuning.TILT_EDGE)

        /**
         * The share of the largest angle for a letter that sees the aim point [across] farther out and [down] below it, with the own share
         * [r]: positive is clockwise on the right edge. Never beyond -1 or 1.
         */
        fun lean(across: Float, down: Float, r: Float): Float {
            val toward = StripTuning.AIM_SHARE * across / max(0.001f, hypot(across, down)) + r
            return toward.coerceIn(-1f, 1f) * if (down >= 0f) 1f else -1f
        }
    }
}
