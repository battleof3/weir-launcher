package dev.cleanroom.launcher.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Task 023: where every letter of the strip is while a finger is on it: place, size, angle and opacity. One calculation for all that asks
 * (the letters, the panel under them, the companion, the settings' previews). Free of Android, so it can be tested without a screen;
 * lengths are pixels, "u" is measured from the strip's edge toward the screen's center. All numbers are in [StripTuning].
 *
 * The view fills in the fields, calls [set] for a finger and reads the arrays. They are kept, so drawing allocates nothing.
 */
class StripBulge {
    // ---- what the strip is, set by the view
    var dp = 1f
    var shape = StripGeometry.LARGER
    var width = 0f
    var height = 0f
    /** The band at rest: its upper end, the pitch, the letters' size. */
    var top = 0f
    var slot = 1f
    var letter = 1f
    /** The size setting against its default: the distances between letters go with it. */
    var step = 1f
    /** Where letters must have ended: the lower edge of the status bar and cutout, the upper edge of the navigation bar. */
    var ceiling = 0f
    var ground = 0f
    /** The upper edge of the dot button's touch area where it is on this edge; else no smaller than [ground]. */
    var button = 0f
    var left = false
    /** The three settings: percent, percent, degrees; no tilt with animations off. */
    var travel = StripTuning.TRAVEL_DEFAULT
    var apart = StripTuning.SPREAD_DEFAULT
    var tilt = StripTuning.TILT_DEFAULT
    /** The entries: own share of the tilt, size against a letter's, and half the drawn width in text sizes. */
    var n = 0; private set
    var own = FloatArray(0); private set
    var size = FloatArray(0); private set
    var half = FloatArray(0); private set

    fun count(entries: Int) {
        n = entries
        if (own.size >= n) return
        own = FloatArray(n); size = FloatArray(n); half = FloatArray(n)
        u = FloatArray(n); y = FloatArray(n); scale = FloatArray(n); angle = FloatArray(n); alpha = FloatArray(n)
    }

    // ---- the result for a finger
    var u = FloatArray(0); private set
    var y = FloatArray(0); private set
    var scale = FloatArray(0); private set
    /** Degrees, clockwise positive as on a Canvas. */
    var angle = FloatArray(0); private set
    var alpha = FloatArray(0); private set
    /** The selected letter's offset P with the finger at [d], and its largest; q, how far the bulge has grown toward the cap; the reach in slots. */
    var d = 0f; private set
    var p = 0f; private set
    var cap = 0f; private set
    var q = 0f; private set
    var reach = 0f; private set
    /** The upper end below which letters are whole, and the lower one. */
    var wholeFrom = 0f; private set
    var wholeTo = 0f; private set
    val spread = StripGeometry.Spread()
    val line get() = shape.line * dp
    val p0 get() = shape.p0 * dp
    private var fingerY = 0f
    private var grown = 0f
    private var kUp = 0f
    private var kDown = 0f

    /** The largest offset: the setting's, never below P0, and less where the indicator beside the letter wouldn't fit on the screen. */
    fun capNow(): Float {
        val indicator = StripGeometry.indicatorU(0f, letter * StripGeometry.PEAK / 2f + dp, 6f * dp, INDICATOR * dp) + (INDICATOR + StripTuning.INDICATOR_FREE) * dp
        return max(p0, min(width * travel / 100f, width - indicator) - line)
    }

    /** The finger's distance at which the bulge has grown to its cap. */
    fun fullAt(): Float = max((capNow() - p0) / StripTuning.LEAD, StripTuning.SPREAD_OVER * dp)

    /** The finger is [fingerU] from the edge at the height [fingerY]; [grown]: how far the bulge has come in since the touch, 0 to 1. */
    fun set(fingerU: Float, fingerY: Float, grown: Float) {
        // Past the first or last letter the bulge stays at it, and that letter stays the large one.
        this.fingerY = if (n == 0) fingerY else fingerY.coerceIn(top + 0.5f * slot, top + (n - 0.5f) * slot); this.grown = grown
        d = max(0f, fingerU - line)
        cap = capNow()
        p = min(cap, p0 + StripTuning.LEAD * d)
        // Where the cap comes before SPREAD_OVER the letters still spread over that distance.
        q = smooth(if ((cap - p0) / StripTuning.LEAD < StripTuning.SPREAD_OVER * dp) d / (StripTuning.SPREAD_OVER * dp) else (p - p0) / (cap - p0))
        reach = StripTuning.REACH_AT_REST + (StripTuning.REACH_AT_CAP - StripTuning.REACH_AT_REST) * q
        spread.set(slot, StripGeometry.CAP_HEIGHT * letter, 1.5f * dp, 14f * letter / 11f)
        kUp = 0f; kDown = 0f
        if (n == 0) return
        val first = slots(0); val last = slots(n - 1)
        // Letters fade out over FADE before a bar, or over less where the first or last one stands nearer to it without any spreading.
        wholeFrom = min(ceiling + StripTuning.FADE * dp, yAt(first) - tall(first))
        wholeTo = max(ground - StripTuning.FADE * dp, yAt(last) + tall(last))
        // K gives the selected letter and its neighbor the distance of the setting at the cap.
        val want = min(StripTuning.APART * dp * step * apart / 100f, StripTuning.APART_OF_HEIGHT * height)
        val k = q * max(0f, want - slot - spread.at(1f)) / (slot * pull(1f))
        val far = StripTuning.KEPT + StripTuning.FINGER_OFF
        val up = max(first, -far); val down = min(last, far)
        // The selected letter and two on each side always fit: the last of them, taken by the finger's place alone, limits its side.
        kUp = fit(k, up, yAt(up) - tall(up) - wholeFrom)
        val beside = smooth((uAt(down) - 0.42f * letter * scaleAt(down) - StripTuning.BUTTON_SIDE * dp) / (StripTuning.BUTTON_EASE * dp))
        val above = min(wholeTo, max(button, yAt(last) + tall(last)))
        kDown = fit(k, down, above + (wholeTo - above) * beside - yAt(down) - tall(down))
        for (i in 0 until n) {
            val t = slots(i)
            y[i] = yAt(t); u[i] = uAt(t); scale[i] = scaleAt(t)
            angle[i] = 0f
            alpha[i] = visible(y[i], tall(t))
        }
        if (tilt > 0 && grown > 0f) turn(fingerU)
    }

    /** Item [i]'s place at rest, in slots below the finger (negative: above). */
    fun slots(i: Int): Float = (top + (i + 0.5f) * slot - fingerY) / slot
    private fun pull(t: Float) = StripTuning.SOFTNESS * tanh(t / StripTuning.SOFTNESS)
    private fun fit(k: Float, t: Float, room: Float): Float {
        val gain = slot * abs(pull(t)) * grown
        return if (gain == 0f || k * gain <= room) k else max(0f, room) / gain
    }

    /** The height at which something [t] slots from the finger at rest is drawn. */
    fun yAt(t: Float): Float = fingerY + t * slot + (spread.at(t) + slot * (if (t < 0f) kUp else kDown) * pull(t)) * grown
    fun uAt(t: Float): Float = line + StripGeometry.offset(t, p, reach) * grown
    fun scaleAt(t: Float): Float = 1f + (StripGeometry.scale(t, spread.peak) - 1f) * grown
    /** The place at rest, in slots from the finger, of what is drawn at the height [at] between the first and the last letter. */
    fun slotsAt(at: Float): Float {
        var lo = slots(0); var hi = slots(n - 1)
        repeat(14) { val m = (lo + hi) / 2f; if (yAt(m) < at) lo = m else hi = m }
        return (lo + hi) / 2f
    }
    /** How much of a slot's height the letters have there now, in slots. */
    fun stretch(t: Float): Float { val c = 1f / kotlin.math.cosh(t / StripTuning.SOFTNESS); return 1f + (if (t < 0f) kUp else kDown) * c * c * grown }

    /** Half the height a letter may need there, turned too. */
    private fun tall(t: Float) = HALF * letter * scaleAt(t)

    /** 1 between [wholeFrom] and [wholeTo], 0 before a letter's edge reaches [ceiling] or [ground]. */
    private fun visible(y: Float, tall: Float): Float {
        val a = if (y - tall >= wholeFrom) 1f else (y - tall - ceiling) / max(1f, wholeFrom - ceiling)
        val b = if (y + tall <= wholeTo) 1f else (ground - y - tall) / max(1f, ground - wholeTo)
        return smooth(min(a, b))
    }

    /** D: every letter leans its upright axis toward the aim point, plus its own amount; less where two would touch. */
    private fun turn(fingerU: Float) {
        val aim = max(fingerU, line + p + StripTuning.AIM_BEYOND * dp)
        val most = tilt.toFloat()
        for (i in 0 until n) {
            val t = slots(i)
            val gate = smooth((abs(t) - StripTuning.TILT_NONE) / (StripTuning.TILT_FULL - StripTuning.TILT_NONE))
            if (gate == 0f) continue
            val across = aim - u[i]; val down = fingerY - y[i]
            val toward = StripTuning.AIM_SHARE * across / hypot(across, down) * if (t < 0f) 1f else -1f
            val a = (toward + own[i]).coerceIn(-1f, 1f) * most * gate * grown
            angle[i] = if (left) -a else a
        }
        // Twice, because giving way to one neighbor can bring a letter nearer to the other.
        for (pass in 0..1) for (i in 0 until n - 1) keepApart(i, i + 1)
        for (i in 0 until n) {
            // Letters at rest size are turned as pictures. An enlarged one is drawn anew for each angle, so it gets fewer of them.
            val by = if (scale[i] == 1f) 1f else max(1f, kotlin.math.ceil(most / StripTuning.ANGLES))
            angle[i] = if (limited(i)) (angle[i] / by).toInt() * by else Math.round(angle[i] / by) * by
        }
    }

    /** Letters near enough to their neighbors that rounding an angle up could make them touch. */
    private fun limited(i: Int) = (i > 0 && near(i - 1, i)) || (i < n - 1 && near(i, i + 1))
    private fun wide(i: Int) = half[i] * letter * size[i] * scale[i]
    private fun high(i: Int) = StripGeometry.CAP_HEIGHT / 2f * letter * size[i] * scale[i]
    private fun near(i: Int, j: Int) = hypot(u[i] - u[j], y[i] - y[j]) < hypot(wide(i), high(i)) + hypot(wide(j), high(j)) + StripTuning.TURNED_GAP * dp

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
        private const val HALF = 0.46f
        private const val QUARTER = 1.5707964f
        fun smooth(x: Float): Float { val v = x.coerceIn(0f, 1f); return v * v * (3f - 2f * v) }
    }
}
