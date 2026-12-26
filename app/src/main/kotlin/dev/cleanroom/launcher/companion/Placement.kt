package dev.cleanroom.launcher.companion

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Task 018 B: where the companion goes, free of Android. Sideways values are "u", the distance from the strip's edge toward the
 * screen's center, so both edges share the numbers; y is down the screen. All lengths are in one unit (the views use pixels).
 */
object Placement {
    /** The drawn bounds around a companion's center: [edge] toward the strip's edge, [center] toward the screen's center. */
    class Ext(var edge: Float = 0f, var center: Float = 0f, var top: Float = 0f, var bottom: Float = 0f) {
        val width get() = edge + center
        val height get() = top + bottom
        fun set(e: Float, c: Float, t: Float, b: Float) { edge = e; center = c; top = t; bottom = b }
    }

    /** A place for the center. Reused, so nothing is allocated while moving. */
    class Spot(var u: Float = 0f, var y: Float = 0f) { fun set(u: Float, y: Float) { this.u = u; this.y = y } }

    /** What an attached companion must stay clear of: rectangles (u0, y0, u1, y1), the strip's letters and the indicator. */
    class Obstacles(capacity: Int = 64) {
        val v = FloatArray(capacity * 4)
        var n = 0
        fun clear() { n = 0 }
        fun top(): Float { var y = Float.MAX_VALUE; for (i in 0 until n) y = min(y, v[i * 4 + 1]); return y }
        fun bottom(): Float { var y = -Float.MAX_VALUE; for (i in 0 until n) y = max(y, v[i * 4 + 3]); return y }
        fun add(u0: Float, y0: Float, u1: Float, y1: Float) {
            if (n * 4 >= v.size) return
            v[n * 4] = u0; v[n * 4 + 1] = y0; v[n * 4 + 2] = u1; v[n * 4 + 3] = y1; n++
        }
    }

    /** Where the obstacle that reaches farthest from the edge begins; [least] without any. */
    private fun peak(o: Obstacles, least: Float): Float {
        var far = 0f; var u = least
        for (i in 0 until o.n) if (o.v[i * 4 + 2] > far) { far = o.v[i * 4 + 2]; u = max(least, o.v[i * 4]) }
        return u
    }

    /** The screen's part a companion may be in: u from 0 to [maxU], y from [minY] to [maxY]. */
    class Bounds(var maxU: Float = 0f, var minY: Float = 0f, var maxY: Float = 0f) { fun set(u: Float, a: Float, b: Float) { maxU = u; minY = a; maxY = b } }

    /** The smallest u at which a companion at height [y] is [gap] beyond every obstacle beside it; [floor] when none is. */
    fun clearU(o: Obstacles, y: Float, e: Ext, gap: Float, floor: Float): Float {
        var u = floor
        val top = y - e.top; val bottom = y + e.bottom
        for (i in 0 until o.n) {
            if (o.v[i * 4 + 3] <= top || o.v[i * 4 + 1] >= bottom) continue
            u = max(u, o.v[i * 4 + 2] + gap + e.edge)
        }
        return u
    }

    /** The distance from the point (fu, fy) to the drawn bounds of a companion at (u, y). */
    fun distance(u: Float, y: Float, e: Ext, fu: Float, fy: Float): Float =
        hypot(max(0f, max(u - e.edge - fu, fu - (u + e.center))), max(0f, max(y - e.top - fy, fy - (y + e.bottom))))

    /** The u beyond the finger at which a companion at [y] is [clear] from it (a circle around the finger, so it goes round smoothly). */
    fun beyondFinger(y: Float, e: Ext, fu: Float, fy: Float, clear: Float): Float {
        val dy = max(0f, max(y - e.top - fy, fy - (y + e.bottom)))
        if (dy >= clear) return Float.NEGATIVE_INFINITY
        return fu + sqrt(clear * clear - dy * dy) + e.edge
    }

    private fun fitsAt(out: Spot, o: Obstacles, y: Float, e: Ext, b: Bounds, gap: Float, floor: Float, fu: Float, fy: Float, clear: Float): Boolean {
        var u = clearU(o, y, e, gap, floor)
        if (clear > 0f && distance(u, y, e, fu, fy) < clear) u = max(u, beyondFinger(y, e, fu, fy, clear))
        out.set(u, y)
        return u + e.center <= b.maxU && y - e.top >= b.minY && y + e.bottom <= b.maxY
    }

    /**
     * B2: the place beside the strip level with [wantY], [gap] beyond the letters and the indicator and at least [clear] from the
     * finger (0: the finger doesn't count). Without room it moves up along the bulge's outline, else down. False: no place fits.
     * Beyond the outline's end (the first or the last item is selected) it stays at the bulge's peak instead of going back to the edge.
     */
    fun beside(out: Spot, o: Obstacles, wantY: Float, e: Ext, b: Bounds, gap: Float, floor: Float, fu: Float, fy: Float, clear: Float, step: Float): Boolean {
        val y0 = wantY.coerceIn(b.minY + e.top, max(b.minY + e.top, b.maxY - e.bottom))
        if (fitsAt(out, o, y0, e, b, gap, floor, fu, fy, clear)) return true
        val peak = min(peak(o, floor), b.maxU - e.center)
        var y = y0 - step
        while (y - e.top >= b.minY) { if (fitsAt(out, o, y, e, b, gap, if (y + e.bottom <= o.top()) peak else floor, fu, fy, clear)) return true; y -= step }
        y = y0 + step
        while (y + e.bottom <= b.maxY) { if (fitsAt(out, o, y, e, b, gap, if (y - e.top >= o.bottom()) peak else floor, fu, fy, clear)) return true; y += step }
        return false
    }

    /** B4's snap hysteresis: whether a dragged companion is attached, [d] being the finger's distance from the letters' line. */
    fun attached(was: Boolean, d: Float, snap: Float, leave: Float): Boolean = if (was) d <= leave else d < snap

    /** B4: whether a snapped companion belongs above the finger: unless its center would pass the strip's first item, [back] farther once it was below. */
    fun above(was: Boolean, fy: Float, e: Ext, firstY: Float, lift: Float, back: Float): Boolean = fy - lift - e.bottom >= firstY + if (was) 0f else back

    /**
     * B4: snapped to the strip at [u], its lower edge [lift] above the finger ([side] 1) or its upper edge as far below it (0). Between
     * the two it goes round the finger: aside to [round], past the finger, and back to [u].
     */
    fun snapped(out: Spot, u: Float, round: Float, fy: Float, e: Ext, b: Bounds, lift: Float, side: Float) {
        val aside = smooth(min(side, 1f - side) / 0.32f)
        val along = smooth((side - 0.22f) / 0.56f)
        val under = fy + lift + e.top; val over = fy - lift - e.bottom
        out.set(min(u + (round - u) * aside, b.maxU - e.center), (under + (over - under) * along).coerceIn(b.minY + e.top, max(b.minY + e.top, b.maxY - e.bottom)))
    }

    private fun smooth(v: Float): Float { val t = v.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    /** B4: a detached drag: [dx] to the side of the finger, away from the strip's edge, and [dy] above; else the other side or below. */
    fun dragged(out: Spot, fu: Float, fy: Float, e: Ext, b: Bounds, dx: Float, dy: Float) {
        var u = fu + dx
        if (u + e.center > b.maxU) u = fu - dx
        var y = fy - dy
        if (y - e.top < b.minY) y = fy + dy
        out.set(u, y)
        clamp(out, e, b)
    }

    /** The shortest way back fully on screen. */
    fun clamp(p: Spot, e: Ext, b: Bounds) {
        p.u = p.u.coerceIn(e.edge, max(e.edge, b.maxU - e.center))
        p.y = p.y.coerceIn(b.minY + e.top, max(b.minY + e.top, b.maxY - e.bottom))
    }

    fun overlaps(p: Spot, e: Ext, u0: Float, y0: Float, u1: Float, y1: Float): Boolean =
        p.u + e.center > u0 && p.u - e.edge < u1 && p.y + e.bottom > y0 && p.y - e.top < y1

    /** B6: never at rest over the button's touch area (u0..u1, y0..y1): the shortest way out, above it or beside it. */
    fun clearOfButton(p: Spot, e: Ext, b: Bounds, u0: Float, y0: Float, u1: Float, y1: Float) {
        if (!overlaps(p, e, u0, y0, u1, y1)) return
        val up = y0 - (p.y + e.bottom)
        val toCenter = u1 + e.edge - p.u
        val toEdge = u0 - e.center - p.u
        var best = if (y0 - e.height >= b.minY) abs(up) else Float.MAX_VALUE
        var u = p.u; var y = p.y + up
        if (u1 + e.width <= b.maxU && abs(toCenter) < best) { best = abs(toCenter); u = p.u + toCenter; y = p.y }
        if (u0 - e.width >= 0f && abs(toEdge) < best) { u = p.u + toEdge; y = p.y }
        p.set(u, y)
    }

    /**
     * B3: the size (as a share of [e], the bounds at the resting size) that fits into [room] above the marker, down to [least];
     * 0 when not even that fits.
     */
    fun restScale(e: Ext, room: Float, least: Float): Float {
        if (e.height <= room) return 1f
        val s = room / e.height
        return if (s >= least) s else 0f
    }

    /** The u that centers the drawn bounds on the line. */
    fun onLine(e: Ext, lineU: Float): Float = lineU + (e.edge - e.center) / 2f
}

/** D1: the easing of everything but the cat: in each [TAU] it covers about 63% of what is left, whatever the frame rate. */
object Follow {
    const val TAU = 0.075f
    fun share(dt: Float, tau: Float = TAU): Float = 1f - kotlin.math.exp(-dt / tau)
}

/** D3: gravity. Positions downward, in px; [dp] px per dp. */
class Fall(private val dp: Float) {
    var speed = 0f
    var time = 0f
        private set
    fun reset() { speed = 0f; time = 0f }

    /** The Pencil: falls to [floor], bounces with a third of its speed, lies still below 120 dp/s. Returns (new y, still). */
    fun drop(y: Float, floor: Float, dt: Float): Pair<Float, Boolean> {
        time += dt
        speed += 2500f * dp * dt
        var n = y + speed * dt
        if (n >= floor) {
            n = floor
            if (speed < 120f * dp) { speed = 0f; return n to true }
            speed = -speed / 3f
        }
        return n to false
    }

    /** The Bubble: up to a steady 96 dp/s within about 1.5 s, until [ceiling]. Returns (new y, arrived). */
    fun rise(y: Float, ceiling: Float, dt: Float): Pair<Float, Boolean> {
        time += dt
        speed = min(96f * dp, speed + 64f * dp * dt)
        val n = y - speed * dt
        return if (n <= ceiling) ceiling to true else n to false
    }
}
