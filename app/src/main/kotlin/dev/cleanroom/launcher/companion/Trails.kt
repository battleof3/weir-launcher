package dev.cleanroom.launcher.companion

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Task 018 F: what a moving companion leaves behind: the pencil's scribble, the needle's thread, the paw's prints, the bubble's
 * little bubbles and the sun's flare. In the window only while something of it can be seen. Fixed buffers, so a frame allocates
 * nothing. Times are in ms on the owner's clock.
 */
internal class Trails(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density

    /** A line's points, oldest first, in a ring. */
    private class Line {
        val x = FloatArray(N); val y = FloatArray(N); val at = LongArray(N)
        /** Whether a gap lies before the point. */
        val cut = BooleanArray(N)
        var head = 0; var n = 0; var length = 0f
        fun i(k: Int) = (head + k) % N
        fun clear() { head = 0; n = 0; length = 0f }
        fun add(px: Float, py: Float, now: Long, gap: Boolean) {
            if (n > 0 && !gap) length += hypot(px - x[i(n - 1)], py - y[i(n - 1)])
            if (n == N) drop()
            val k = i(n); x[k] = px; y[k] = py; at[k] = now; cut[k] = gap || n == 0; n++
        }
        fun drop() {
            if (n > 1 && !cut[i(1)]) length -= hypot(x[i(1)] - x[i(0)], y[i(1)] - y[i(0)])
            head = (head + 1) % N; n--
            if (n <= 1) length = 0f
        }
        companion object { const val N = 256 }
    }

    private val scribble = Line()
    private val thread = Line()
    private var threadMoved = 0L
    private var pull = 0f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val dashed = Paint(line).apply { strokeWidth = 2f * dp; pathEffect = DashPathEffect(floatArrayOf(5f * dp, 5f * dp), 0f) }
    private val path = Path()
    private val groups by lazy { Array(SHADES * WEIGHTS) { FloatArray(Line.N * 4) } }
    private val counts = IntArray(SHADES * WEIGHTS)
    private var scribbleColor = 0
    private var threadColor = 0

    private class Mark(var x: Float = 0f, var y: Float = 0f, var at: Long = -100_000)
    private val prints = Array(8) { Mark() }
    private val bubbles = Array(2) { Mark() }
    private var nextPrint = 0
    private var print: android.graphics.Bitmap? = null
    private var printSize = 1f
    private val printPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bubbleColor = 0

    // The flare.
    private var flare = 0f
    private var sunX = 0f; private var sunY = 0f; private var letterX = 0f; private var letterY = 0f
    private var bright = -100_000L
    private var rays: IntArray? = null

    private var now = 0L

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }

    fun scribbleTo(x: Float, y: Float, at: Long, color: Int, gap: Boolean) {
        scribbleColor = color
        val l = scribble
        if (!gap && l.n > 0 && hypot(x - l.x[l.i(l.n - 1)], y - l.y[l.i(l.n - 1)]) < 2f * dp) return
        l.add(x, y, at, gap)
        while (l.length > LONGEST * dp && l.n > 1) l.drop()
        now = at; invalidate()
    }

    fun threadTo(x: Float, y: Float, at: Long, color: Int) {
        threadColor = color
        val l = thread
        if (l.n > 0 && hypot(x - l.x[l.i(l.n - 1)], y - l.y[l.i(l.n - 1)]) < 3f * dp) return
        l.add(x, y, at, l.n == 0)
        while (l.length > LONGEST * dp && l.n > 1) l.drop()
        threadMoved = at; pull = 0f; now = at; invalidate()
    }

    fun print(x: Float, y: Float, at: Long, picture: android.graphics.Bitmap, scale: Float) {
        print = picture; printSize = scale
        prints[nextPrint].apply { this.x = x; this.y = y; this.at = at }
        nextPrint = (nextPrint + 1) % prints.size
        now = at; invalidate()
    }

    /** At most two little bubbles stay behind at a time. */
    fun bubble(x: Float, y: Float, at: Long, color: Int): Boolean {
        val free = bubbles.firstOrNull { at - it.at >= BUBBLE_MS } ?: return false
        if (bubbles.any { at - it.at < 250 }) return false
        bubbleColor = color; free.x = x; free.y = y; free.at = at
        now = at; invalidate()
        return true
    }

    /** [strength] 0..1 follows the bulge; 0 ends it. */
    fun flare(strength: Float, x: Float, y: Float, toX: Float, toY: Float, colors: IntArray, at: Long) {
        if (strength <= 0.01f && flare <= 0.01f) return
        flare = strength; sunX = x; sunY = y; letterX = toX; letterY = toY; rays = colors; now = at; invalidate()
    }

    fun brighten(at: Long) { bright = at; now = at; invalidate() }

    /** Ages what is there; true while something still changes by itself. */
    fun step(at: Long, dt: Float): Boolean {
        now = at
        var alive = false
        while (scribble.n > 0 && at - scribble.at[scribble.i(0)] >= STAYS + FADES) scribble.drop()
        if (scribble.n > 0) alive = true
        if (thread.n > 0 && at - threadMoved > 60) {
            // Drawn in from its far end within 0.6 s of stopping.
            if (pull == 0f) pull = max(thread.length, dp) / 0.45f
            var left = pull * dt
            while (thread.n > 1 && left > 0f) {
                val a = thread.i(0); val b = thread.i(1)
                val piece = hypot(thread.x[b] - thread.x[a], thread.y[b] - thread.y[a])
                if (piece <= left) { left -= piece; thread.drop() } else {
                    val f = left / piece
                    thread.x[a] += (thread.x[b] - thread.x[a]) * f; thread.y[a] += (thread.y[b] - thread.y[a]) * f
                    thread.length -= left; left = 0f
                }
            }
            if (thread.n <= 1) thread.clear()
        }
        if (thread.n > 0) alive = true
        if (prints.any { at - it.at < PRINT_MS }) alive = true
        if (bubbles.any { at - it.at < BUBBLE_MS }) alive = true
        if (at - bright < 250) alive = true
        invalidate()
        return alive
    }

    val empty get() = scribble.n == 0 && thread.n == 0 && flare <= 0.01f && prints.none { now - it.at < PRINT_MS } && bubbles.none { now - it.at < BUBBLE_MS }

    fun clear() { scribble.clear(); thread.clear(); flare = 0f; prints.forEach { it.at = -100_000 }; bubbles.forEach { it.at = -100_000 }; invalidate() }

    override fun onDraw(c: Canvas) {
        val colors = rays
        if (flare > 0.01f && colors != null) {
            val dx = letterX - sunX; val dy = letterY - sunY
            val d = hypot(dx, dy)
            if (d > 1f) {
                // Three rays, about 12 degrees apart from edge to edge, ending behind the letter at 40%.
                val spread = tan(Math.toRadians(6.0)).toFloat() * d
                val glow = max(0f, 1f - (now - bright) / 200f)
                line.strokeWidth = 2f * dp
                for (i in 0 until 3) {
                    line.color = colors[i]; line.alpha = (255f * flare * (0.4f + 0.45f * glow * 0.6f)).toInt()
                    val off = (i - 1) * spread
                    val ex = letterX - dy / d * off; val ey = letterY + dx / d * off
                    c.drawLine(sunX + dx / d * 12f * dp, sunY + dy / d * 12f * dp, ex, ey, line)
                }
            }
        }
        drawScribble(c)
        val t = thread
        if (t.n > 1) {
            path.rewind()
            path.moveTo(t.x[t.i(t.n - 1)], t.y[t.i(t.n - 1)]) // from the needle's eye, so the dashes stay put there
            for (k in t.n - 2 downTo 0) path.lineTo(t.x[t.i(k)], t.y[t.i(k)])
            dashed.color = threadColor; dashed.alpha = 204
            c.drawPath(path, dashed)
        }
        print?.let { b ->
            for (m in prints) {
                val age = now - m.at
                if (age >= PRINT_MS || age < 0) continue
                printPaint.alpha = (255 * 0.3f * (1f - age / PRINT_MS.toFloat())).toInt()
                c.save(); c.translate(m.x, m.y); c.scale(printSize, printSize); c.drawBitmap(b, -b.width / 2f, -b.height / 2f, printPaint); c.restore()
            }
        }
        for (m in bubbles) {
            val age = now - m.at
            if (age >= BUBBLE_MS || age < 0) continue
            val p = age / BUBBLE_MS.toFloat()
            line.color = bubbleColor; line.strokeWidth = 1.4f * dp
            if (p < 0.75f) c.drawCircle(m.x, m.y - 6f * dp * p, 3.5f * dp, line)
            else { line.alpha = (255 * (1f - p) * 4f).toInt(); c.drawCircle(m.x, m.y - 6f * dp * p, 3.5f * dp * (1f + 2f * (p - 0.75f)), line) }
        }
    }

    /**
     * The scribble's segments, gathered by paleness and weight and drawn a group at a time: one call for each segment costs a
     * scrub several milliseconds a frame.
     */
    private fun drawScribble(c: Canvas) {
        val s = scribble
        if (s.n < 2) return
        counts.fill(0)
        for (k in 1 until s.n) {
            val a = s.i(k - 1); val b = s.i(k)
            if (s.cut[b]) continue
            val age = now - s.at[b]
            val left = if (age <= STAYS) 1f else 1f - min(1f, (age - STAYS) / FADES.toFloat())
            if (left <= 0f) continue
            val shade = min(SHADES - 1, (left * SHADES).toInt())
            // Wavering up to 1.5 dp to each side, with an uneven weight, like soft graphite.
            val weight = min(WEIGHTS - 1, ((sin(b * 1.7f) + 1f) / 2f * WEIGHTS).toInt())
            val g = shade * WEIGHTS + weight
            val wa = waver(a); val wb = waver(b)
            val dx = s.x[b] - s.x[a]; val dy = s.y[b] - s.y[a]; val d = max(1f, hypot(dx, dy))
            val into = groups[g]; var n = counts[g]
            into[n++] = s.x[a] - dy / d * wa; into[n++] = s.y[a] + dx / d * wa
            into[n++] = s.x[b] - dy / d * wb; into[n++] = s.y[b] + dx / d * wb
            counts[g] = n
        }
        line.strokeCap = Paint.Cap.BUTT
        for (g in groups.indices) {
            if (counts[g] == 0) continue
            val left = (g / WEIGHTS + 1f) / SHADES
            line.color = scribbleColor; line.alpha = (255 * 0.45f * left).toInt()
            line.strokeWidth = 2f * dp * (0.85f + 0.25f * ((g % WEIGHTS) * 2f / (WEIGHTS - 1) - 1f)) * (0.4f + 0.6f * left)
            c.drawLines(groups[g], 0, counts[g], line)
        }
        line.strokeCap = Paint.Cap.ROUND
    }

    private fun waver(i: Int) = 1.5f * dp * sin(i * 0.9f) * sin(i * 0.37f + 1f)

    companion object {
        const val STAYS = 400L
        const val FADES = 800L
        const val PRINT_MS = 800L
        const val BUBBLE_MS = 550L
        const val LONGEST = 320f
        private const val SHADES = 5
        private const val WEIGHTS = 3
    }
}
