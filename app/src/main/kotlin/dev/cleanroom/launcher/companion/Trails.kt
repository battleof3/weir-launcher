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
        val weight = FloatArray(N)
        var head = 0; var n = 0; var length = 0f
        fun i(k: Int) = (head + k) % N
        fun clear() { head = 0; n = 0; length = 0f }
        fun add(px: Float, py: Float, now: Long, gap: Boolean) {
            if (n > 0 && !gap) length += hypot(px - x[i(n - 1)], py - y[i(n - 1)])
            if (n == N) drop()
            val k = i(n); x[k] = px; y[k] = py; at[k] = now; cut[k] = gap || n == 0; n++
        }
        /** Takes the newest point away again. */
        fun pop() {
            if (n > 1 && !cut[i(n - 1)]) length -= hypot(x[i(n - 1)] - x[i(n - 2)], y[i(n - 1)] - y[i(n - 2)])
            n--
            if (n <= 1) length = 0f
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

    /**
     * The tip is at (x, y) now. The line through the tip's places is a smooth curve, not straight from one frame's place to the next:
     * a slow frame would leave a ruler's stroke (QA r27 p3 F2). It is laid down in short pieces that waver on their way, each with its
     * own time, so that it fades evenly too. The last half piece, whose bend isn't known yet, is laid down again with the next place.
     */
    fun scribbleTo(x: Float, y: Float, at: Long, color: Int, gap: Boolean) {
        scribbleColor = color
        val l = scribble
        now = at; invalidate()
        if (gap || l.n == 0) {
            l.add(x, y, at, true); solid = l.n
            tipX = x; tipY = y; tipAt = at; midX = x; midY = y; midAt = at; way = 0f; solidWay = 0f
            return
        }
        if (hypot(x - tipX, y - tipY) < 2f * dp) return
        while (l.n > solid.coerceAtLeast(0)) l.pop()
        way = solidWay
        val mx = (tipX + x) / 2f; val my = (tipY + y) / 2f; val mt = (tipAt + at) / 2
        curve(midX, midY, midAt, tipX, tipY, mx, my, mt)
        solid = l.n; solidWay = way
        midX = mx; midY = my; midAt = mt; tipX = x; tipY = y; tipAt = at
        curve(mx, my, mt, (mx + x) / 2f, (my + y) / 2f, x, y, at)
        while (l.length > LONGEST * dp && l.n > 1) { l.drop(); solid-- }
    }

    /** From (x0, y0) at [t0] to (x1, y1) at [t1], bent toward (cx, cy), in pieces of about 4 dp. */
    private fun curve(x0: Float, y0: Float, t0: Long, cx: Float, cy: Float, x1: Float, y1: Float, t1: Long) {
        val about = (hypot(cx - x0, cy - y0) + hypot(x1 - cx, y1 - cy) + hypot(x1 - x0, y1 - y0)) / 2f
        val pieces = (about / (PIECE * dp)).toInt().coerceIn(1, 60)
        var px = x0; var py = y0
        for (i in 1..pieces) {
            val t = i / pieces.toFloat(); val r = 1f - t
            val x = r * r * x0 + 2 * r * t * cx + t * t * x1; val y = r * r * y0 + 2 * r * t * cy + t * t * y1
            val dx = r * (cx - x0) + t * (x1 - cx); val dy = r * (cy - y0) + t * (y1 - cy); val d = max(0.01f, hypot(dx, dy))
            way += hypot(x - px, y - py); px = x; py = y
            val w = Hand.waver(way / dp) * dp
            val n = scribble.n
            scribble.add(x - dy / d * w, y + dx / d * w, t0 + ((t1 - t0) * t).toLong(), false)
            if (scribble.n == n) solid-- // the ring was full: its oldest point went
            scribble.weight[scribble.i(scribble.n - 1)] = Hand.weight(way / dp)
        }
    }
    private var solid = 0
    private var way = 0f
    private var solidWay = 0f
    private var tipX = 0f; private var tipY = 0f; private var tipAt = 0L
    private var midX = 0f; private var midY = 0f; private var midAt = 0L

    /** The needle's long thread is there. */
    val threading get() = thread.n > 1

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
            val weight = min(WEIGHTS - 1, (s.weight[b] * WEIGHTS).toInt())
            val g = shade * WEIGHTS + weight
            val into = groups[g]; var n = counts[g]
            into[n++] = s.x[a]; into[n++] = s.y[a]; into[n++] = s.x[b]; into[n++] = s.y[b]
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

    companion object {
        const val STAYS = 400L
        const val FADES = 800L
        const val PRINT_MS = 800L
        const val BUBBLE_MS = 550L
        const val LONGEST = 320f
        private const val PIECE = 4f
        private const val SHADES = 5
        private const val WEIGHTS = 3
    }
}

/** F1: how a hand strays from its way and presses, [way] dp along the line. */
internal object Hand {
    /** To the side, in dp: 1.5 at the most, over two uneven waves so that it doesn't repeat. */
    fun waver(way: Float) = 0.95f * sin(way * 0.21f) + 0.55f * sin(way * 0.47f + 1.3f)
    /** 0 to 1: light to heavy. */
    fun weight(way: Float) = ((sin(way * 0.13f + 0.6f) + 0.7f * sin(way * 0.31f)) / 1.7f + 1f) / 2f
}
