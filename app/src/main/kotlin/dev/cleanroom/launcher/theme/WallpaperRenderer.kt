package dev.cleanroom.launcher.theme

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Task 012 A2: draws a [Wallpaper] at any size. Everything is composed per pixel in floating point, row by row, and only the
 * final value is quantized to 8 bits with a fixed 8 x 8 ordered dither of one level, so gradients show no bands; whole colors
 * (flat areas) stay exact. Gaussian blurs are computed here (no RenderEffect on old versions): the shape's coverage on a coarse
 * grid ([CELL] units, small against the standard deviations of 56 units and more), blurred in float, read back bilinearly.
 * Call off the main thread.
 */
object WallpaperRenderer {
    fun render(w: Wallpaper, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val painters = w.layers.map { painter(it) }
        var failure: Throwable? = null
        val workers = (0 until threads).map { n ->
            Thread({
                try {
                    paint(painters, Cover(width, height), width, height * n / threads, height * (n + 1) / threads) { pixels, top, rows ->
                        synchronized(bitmap) { bitmap.setPixels(pixels, 0, width, 0, top, width, rows) }
                    }
                } catch (e: Throwable) { failure = e }
            }, "wallpaper-$n").apply { start() }
        }
        workers.forEach { it.join() }
        failure?.let { bitmap.recycle(); throw it }
        bitmap.setHasAlpha(false)
        return bitmap
    }

    /** The pixels of rows [from] until [to], handed out in bands. Pure, for [render] and the unit tests. */
    internal fun paint(painters: List<Painter>, cover: Cover, width: Int, from: Int, to: Int, out: (IntArray, Int, Int) -> Unit) {
        val row = Row(width, cover)
        val band = IntArray(width * BAND)
        var top = from
        while (top < to) {
            val rows = min(BAND, to - top)
            for (k in 0 until rows) {
                val py = top + k
                row.y = cover.frameY(py + 0.5f)
                for (p in painters) p.paint(row)
                row.quantize(py, band, k * width)
            }
            out(band, top, rows)
            top += rows
        }
    }

    internal fun painters(w: Wallpaper) = w.layers.map { painter(it) }

    /** One pixel row being composed. [x] are the frame coordinates of the pixel centers. */
    internal class Row(val width: Int, val scale: Float, /** Where the frame's origin lies, in pixels: for layers drawn in whole pixels (016 D3). */ val offX: Float, val offY: Float) {
        constructor(width: Int, cover: Cover) : this(width, cover.scale, cover.offX, cover.offY)

        val x = FloatArray(width) { (it + 0.5f - offX) / scale }
        var y = 0f
        /** 017 A3: for a layer on its own, how much of each pixel is covered; [r], [g], [b] are then premultiplied. */
        var cover: FloatArray? = null
        val r = FloatArray(width)
        val g = FloatArray(width)
        val b = FloatArray(width)

        fun over(i: Int, red: Float, green: Float, blue: Float, a: Float) {
            r[i] += (red - r[i]) * a; g[i] += (green - g[i]) * a; b[i] += (blue - b[i]) * a
            cover?.let { it[i] += (1f - it[i]) * a }
        }

        fun clear() { r.fill(0f); g.fill(0f); b.fill(0f); cover?.fill(0f) }
        fun over(i: Int, c: Rgba, coverage: Float = 1f) = over(i, c.r, c.g, c.b, c.a * coverage)

        /** The pixels whose centers lie between the frame coordinates [left] and [right]. */
        fun span(left: Float, right: Float): IntRange {
            val first = x[0]
            val a = floor((left - first) * scale).toInt()
            val z = ceil((right - first) * scale).toInt()
            return max(0, a)..min(width - 1, z)
        }

        /** How much of a pixel lies inside a shape whose signed distance from the pixel center is [d] units (negative inside). */
        fun edge(d: Float): Float = (0.5f - d * scale).coerceIn(0f, 1f)

        fun quantize(py: Int, out: IntArray, at: Int) {
            val line = (py and 7) * 8
            for (i in 0 until width) {
                val t = DITHER[line + (i and 7)]
                val red = (r[i] + t).toInt().coerceIn(0, 255)
                val green = (g[i] + t).toInt().coerceIn(0, 255)
                val blue = (b[i] + t).toInt().coerceIn(0, 255)
                out[at + i] = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
            }
        }
    }

    internal fun interface Painter { fun paint(row: Row) }

    /** Thresholds (0..1) of the 8 x 8 Bayer matrix. */
    private val DITHER = FloatArray(64) { i ->
        val x = i and 7
        val y = i shr 3
        var v = 0
        for (bit in 0..2) v = v or ((((x xor y) shr bit) and 1) shl (5 - 2 * bit)) or (((y shr bit) and 1) shl (4 - 2 * bit))
        (v + 0.5f) / 64f
    }

    private fun painter(layer: Layer): Painter = when (layer) {
        is Layer.Drawn -> layer.painter()
        is Layer.Fill -> Painter { row -> for (i in 0 until row.width) row.over(i, layer.color) }
        is Layer.FrameGradient -> {
            val line = GradientLine(layer.angle, 0f, 0f, FRAME_W, FRAME_H)
            val table = Table(layer.stops)
            Painter { row -> for (i in 0 until row.width) table.over(row, i, line.t(row.x[i], row.y), 1f) }
        }
        is Layer.Shape -> if (layer.sigma > 0f) Blurred(layer) else oval(layer)
        is Layer.Ring -> Painter { row ->
            val dy = row.y - layer.cy
            val reach = layer.outer + 1f / row.scale
            if (dy * dy <= reach * reach) {
                for (i in row.span(layer.cx - reach, layer.cx + reach)) {
                    val dx = row.x[i] - layer.cx
                    val d = sqrt(dx * dx + dy * dy)
                    // The share of the pixel inside the outer circle minus the share inside the inner one: thin lines keep their weight.
                    val cov = row.edge(d - layer.outer) - row.edge(d - layer.inner)
                    if (cov > 0f) row.over(i, layer.color, cov)
                }
            }
        }
        is Layer.LinearDisc -> {
            val c = layer.circle
            val line = GradientLine(layer.angle, c.x, c.y, c.size, c.size)
            val table = Table(layer.stops)
            disc(c) { row, i, cov -> table.over(row, i, line.t(row.x[i], row.y), cov) }
        }
        is Layer.RadialDisc -> {
            val table = Table(layer.stops)
            disc(layer.circle) { row, i, cov ->
                val dx = row.x[i] - layer.gx
                val dy = row.y - layer.gy
                table.over(row, i, sqrt(dx * dx + dy * dy) / layer.radius, cov)
            }
        }
        is Layer.Crescent -> {
            val s = layer.shape
            disc(Circle(s.cx - s.r, s.cy - s.r, 2f * s.r)) { row, i, cov ->
                val dx = row.x[i] - s.cx - s.dx
                val dy = row.y - s.cy - s.dy
                val outside = 1f - row.edge(sqrt(dx * dx + dy * dy) - s.r)
                if (outside > 0f) row.over(i, layer.color, cov * outside)
            }
        }
        is Layer.Vignette -> {
            val table = Table(layer.stops)
            Painter { row ->
                val ny = (row.y - layer.cy) / layer.ry
                for (i in 0 until row.width) {
                    val nx = (row.x[i] - layer.cx) / layer.rx
                    table.over(row, i, sqrt(nx * nx + ny * ny), 1f)
                }
            }
        }
        is Layer.Dots -> Painter { row -> // the grid goes on past the frame's edges (017 A3: a shift brings them in)
            val dy = row.y - (layer.start + Math.round((row.y - layer.start) / layer.step) * layer.step)
            val soft = max(layer.soft, 1f / row.scale)
            val reach = layer.radius + soft / 2f
            if (dy * dy < reach * reach) {
                for (i in 0 until row.width) {
                    val dx = row.x[i] - (layer.start + Math.round((row.x[i] - layer.start) / layer.step) * layer.step)
                    val cov = ((reach - sqrt(dx * dx + dy * dy)) / soft).coerceIn(0f, 1f)
                    if (cov > 0f) row.over(i, layer.color, cov)
                }
            }
        }
    }

    private fun disc(c: Circle, put: (Row, Int, Float) -> Unit) = Painter { row ->
        val dy = row.y - c.cy
        val reach = c.r + 1f / row.scale
        if (dy * dy <= reach * reach) {
            for (i in row.span(c.cx - reach, c.cx + reach)) {
                val dx = row.x[i] - c.cx
                val cov = row.edge(sqrt(dx * dx + dy * dy) - c.r)
                if (cov > 0f) put(row, i, cov)
            }
        }
    }

    /** The signed distance to an ellipse's outline (first order), negative inside. */
    private fun ovalDistance(o: Oval, x: Float, y: Float): Float {
        val dx = x - o.cx
        val dy = y - o.cy
        val ax = dx / o.rx
        val ay = dy / o.ry
        val k0 = sqrt(ax * ax + ay * ay)
        val bx = ax / o.rx
        val by = ay / o.ry
        val k1 = sqrt(bx * bx + by * by)
        return if (k1 <= 0f) -min(o.rx, o.ry) else k0 * (k0 - 1f) / k1
    }

    private fun oval(layer: Layer.Shape) = Painter { row ->
        val o = layer.oval
        val pad = 1f / row.scale
        if (row.y >= o.y - pad && row.y <= o.y + o.h + pad) {
            for (i in row.span(o.x - pad, o.x + o.w + pad)) {
                val cov = row.edge(ovalDistance(o, row.x[i], row.y))
                if (cov > 0f) row.over(i, layer.color, cov)
            }
        }
    }

    /** A gradient's stops as a fine table (premultiplication does not matter here: stops that fade keep one color). */
    internal class Table(stops: List<Stop>) {
        private val r = FloatArray(SIZE + 1)
        private val g = FloatArray(SIZE + 1)
        private val b = FloatArray(SIZE + 1)
        private val a = FloatArray(SIZE + 1)
        init {
            for (i in 0..SIZE) { val c = colorAt(stops, i / SIZE.toFloat()); r[i] = c.r; g[i] = c.g; b[i] = c.b; a[i] = c.a }
        }
        fun over(row: Row, i: Int, t: Float, coverage: Float) {
            val n = (t * SIZE + 0.5f).toInt().coerceIn(0, SIZE)
            val alpha = a[n] * coverage
            if (alpha > 0f) row.over(i, r[n], g[n], b[n], alpha)
        }
        private companion object { const val SIZE = 2048 }
    }

    /** A blurred ellipse: its blurred coverage over the frame, sampled bilinearly. */
    private class Blurred(private val layer: Layer.Shape) : Painter {
        private val margin = 3.5f * layer.sigma
        private val left = -margin
        private val top = -margin
        private val cols = ceil((FRAME_W + 2 * margin) / CELL).toInt()
        private val rows = ceil((FRAME_H + 2 * margin) / CELL).toInt()
        private val cover = blur()

        private fun blur(): FloatArray {
            val source = FloatArray(cols * rows)
            for (j in 0 until rows) {
                val y = top + (j + 0.5f) * CELL
                for (i in 0 until cols) source[j * cols + i] = (0.5f - ovalDistance(layer.oval, left + (i + 0.5f) * CELL, y) / CELL).coerceIn(0f, 1f)
            }
            val kernel = gaussian(layer.sigma / CELL)
            val reach = kernel.size / 2
            val across = FloatArray(cols * rows)
            for (j in 0 until rows) for (i in 0 until cols) {
                var sum = 0f
                for (k in max(-reach, -i)..min(reach, cols - 1 - i)) sum += source[j * cols + i + k] * kernel[k + reach]
                across[j * cols + i] = sum
            }
            val down = FloatArray(cols * rows)
            for (j in 0 until rows) for (k in max(-reach, -j)..min(reach, rows - 1 - j)) {
                val weight = kernel[k + reach]
                for (i in 0 until cols) down[j * cols + i] += across[(j + k) * cols + i] * weight
            }
            return down
        }

        override fun paint(row: Row) {
            val fy = ((row.y - top) / CELL - 0.5f).coerceIn(0f, rows - 1.001f)
            val j = fy.toInt()
            val v = fy - j
            val c = layer.color
            for (i in 0 until row.width) {
                val fx = ((row.x[i] - left) / CELL - 0.5f).coerceIn(0f, cols - 1.001f)
                val n = fx.toInt()
                val u = fx - n
                val at = j * cols + n
                val upper = cover[at] + (cover[at + 1] - cover[at]) * u
                val lower = cover[at + cols] + (cover[at + cols + 1] - cover[at + cols]) * u
                row.over(i, c, upper + (lower - upper) * v)
            }
        }
    }

    /** A normalized Gaussian of standard deviation [sigma] (in samples), cut off at three and a half of them. */
    internal fun gaussian(sigma: Float): FloatArray {
        val reach = ceil(3.5f * sigma).toInt()
        val k = FloatArray(2 * reach + 1) { val d = (it - reach).toFloat(); exp(-d * d / (2f * sigma * sigma)) }
        val sum = k.sum()
        for (i in k.indices) k[i] /= sum
        return k
    }

    private const val CELL = 4f
    private const val BAND = 16
}
