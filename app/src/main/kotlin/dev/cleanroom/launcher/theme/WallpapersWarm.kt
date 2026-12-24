package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Task 016 D3 to D5: Linen, Honeycomb and Latte, each in a light and a dark version (the light one first). */
internal object WallpapersWarm {
    // ------------------------------------------------------------------ D3 Linen

    fun linen(): List<Wallpaper> = listOf(
        linen("linen-light", false, 0xefe8db, 0xd6cab6, Rgba.hex(0x4a3a28, 0.10f), Rgba.hex(0xffffff, 0.30f)),
        linen("linen", true, 0x4c4039, 0x1d1917, Rgba.hex(0x000000, 0.20f), Rgba.hex(0xffffff, 0.04f)),
    )

    private fun linen(id: String, dark: Boolean, l1: Int, l2: Int, vertical: Rgba, across: Rgba) =
        Wallpaper(Themes.SKEUOMORPHIC_ID, id, R.string.wallpaper_linen, listOf(
            Layer.Vignette(195f, 0f, 468f, 675.2f, listOf(Stop(0f, Rgba.hex(l1)), Stop(1f, Rgba.hex(l2)))),
            Threads(vertical, across),
        ), Rgba.hex(mix(l1, l2)), dark)

    /**
     * Threads 1 unit wide every 3 units: the vertical ones from the frame's left edge, then the horizontal ones from its bottom
     * edge over them. Width and spacing are whole pixels at the real size, so no thread is wider than another and no patches show.
     */
    data class Threads(val vertical: Rgba, val across: Rgba) : Layer.Drawn() {
        override fun painter() = WallpaperRenderer.Painter { row ->
            val wide = threadPixels(row.scale); val step = stepPixels(row.scale)
            val left = row.offX.roundToInt()
            val bottom = (row.offY + FRAME_H * row.scale).roundToInt()
            for (i in 0 until row.width) if (Math.floorMod(i - left, step) < wide) row.over(i, vertical)
            val py = (row.y * row.scale + row.offY - 0.5f).roundToInt()
            if (Math.floorMod(bottom - 1 - py, step) < wide) for (i in 0 until row.width) row.over(i, across)
        }
    }

    fun threadPixels(scale: Float) = max(1, scale.roundToInt())
    fun stepPixels(scale: Float) = max(2, (3f * scale).roundToInt())

    // ------------------------------------------------------------------ D4 Honeycomb

    fun honeycomb(): List<Wallpaper> = listOf(
        honeycomb("honeycomb-light", false, intArrayOf(0xfbf1dc, 0xf6e6c6, 0xf0dab0, 0xe6c88e), Rgba.hex(0x5a3a12, 0.12f), listOf(
            Rgba.hex(0xffffff, 0.50f), Rgba.hex(0x8a5f14, 0.10f), Rgba.hex(0xd9a84e, 0.30f), Rgba.hex(0x8a5f14, 0.07f),
            Rgba.hex(0xffffff, 0.30f), Rgba.hex(0x8a5f14, 0.10f), Rgba.hex(0xffffff, 0.45f), Rgba.hex(0xd9a84e, 0.28f))),
        honeycomb("honeycomb", true, intArrayOf(0x472f42, 0x3a2733, 0x33231f, 0x2a1b10), Rgba.hex(0xffffff, 0.055f), listOf(
            Rgba.hex(0xffffff, 0.07f), Rgba.hex(0x000000, 0.16f), Rgba.hex(0xd9a84e, 0.14f), Rgba.hex(0x000000, 0.10f),
            Rgba.hex(0xffffff, 0.035f), Rgba.hex(0x000000, 0.16f), Rgba.hex(0xffffff, 0.06f), Rgba.hex(0xd9a84e, 0.12f))),
    )

    /** D4: the centers of the eight tinted cells, in the table's order. */
    val TINTED = floatArrayOf(308f, 38.1f, 374f, 76.2f, 374f, 0f, 110f, 152.4f, 242f, 381f, 44f, 723.9f, 110f, 762f, 44f, 800.1f)

    private fun honeycomb(id: String, dark: Boolean, g: IntArray, line: Rgba, tints: List<Rgba>) =
        Wallpaper(Themes.HIVE_ID, id, R.string.wallpaper_honeycomb, listOf(
            Layer.FrameGradient(168f, listOf(Stop(0f, Rgba.hex(g[0])), Stop(0.30f, Rgba.hex(g[1])), Stop(0.62f, Rgba.hex(g[2])), Stop(1f, Rgba.hex(g[3])))),
            Comb(line, tints),
        ), Rgba.hex(mix(g[1], g[2])), dark)

    /** Half a cell's height: the distance from its middle to each side. */
    private const val APOTHEM = 38.1f
    private const val SIN60 = 0.8660254f

    /**
     * Flat-top hexagons of side 44 on the two lattices of D4. A point belongs to the cell whose center is nearest, so the distance to
     * that cell's side draws every shared side once.
     */
    data class Comb(val line: Rgba, val tints: List<Rgba>) : Layer.Drawn() {
        override fun painter() = WallpaperRenderer.Painter { row ->
            val y = row.y
            // The nearest row of centers on each lattice: (44 + 132 i, 38.1 + 76.2 j) and (110 + 132 i, 76.2 j).
            val yA = 38.1f + ((y - 38.1f) / 76.2f).roundToInt() * 76.2f
            val yB = (y / 76.2f).roundToInt() * 76.2f
            for (i in 0 until row.width) {
                val x = row.x[i]
                val xA = 44f + ((x - 44f) / 132f).roundToInt() * 132f
                val xB = 110f + ((x - 110f) / 132f).roundToInt() * 132f
                val a = (x - xA) * (x - xA) + (y - yA) * (y - yA)
                val b = (x - xB) * (x - xB) + (y - yB) * (y - yB)
                val cx = if (a <= b) xA else xB; val cy = if (a <= b) yA else yB
                val dx = abs(x - cx); val dy = abs(y - cy)
                val inside = APOTHEM - max(dy, SIN60 * dx + 0.5f * dy) // distance to the cell's side
                val cov = row.edge(inside - 0.5f) - row.edge(inside + 0.5f)
                if (cov > 0f) row.over(i, line, cov)
                val tint = tintAt(cx, cy)
                if (tint >= 0) row.over(i, tints[tint])
            }
        }
    }

    /** Which of [TINTED] has its center at ([cx], [cy]); -1: none. */
    fun tintAt(cx: Float, cy: Float): Int {
        var n = 0
        while (n < TINTED.size) {
            if (abs(cx - TINTED[n]) < 1f && abs(cy - TINTED[n + 1]) < 1f) return n / 2
            n += 2
        }
        return -1
    }

    // ------------------------------------------------------------------ D5 Latte

    private class Cafe(val c1: Int, val c2: Int, val rim: Int, val coffee: Int, val milk: Int, val heart: Int, val paws: Int, val opacity: FloatArray)

    fun latte(): List<Wallpaper> = listOf(
        latte("latte-light", false, Cafe(0xefe1cf, 0xe2cdb6, 0xfbf5ea, 0xb98562, 0xd9b08c, 0xfbf5ea, 0x3a2a22, floatArrayOf(0.10f, 0.08f, 0.06f))),
        latte("latte", true, Cafe(0x33251e, 0x211713, 0xe6d8c4, 0x6f4630, 0xa87750, 0xf3e6d5, 0xf3e6d5, floatArrayOf(0.09f, 0.07f, 0.055f))),
    )

    private fun latte(id: String, dark: Boolean, k: Cafe): Wallpaper {
        fun circle(r: Float, color: Int) = Layer.Shape(Oval(318f - r, 78f - r, 2f * r, 2f * r), Rgba.hex(color))
        return Wallpaper(Themes.CAT_CAFE_ID, id, R.string.wallpaper_latte, listOf(
            Layer.FrameGradient(180f, listOf(Stop(0f, Rgba.hex(k.c1)), Stop(1f, Rgba.hex(k.c2)))),
            circle(92f, k.rim), circle(74f, k.coffee), circle(58f, k.milk),
            Heart(Rgba.hex(k.heart)),
            Paw(60f, 790f, 20f, Rgba.hex(k.paws, k.opacity[0])),
            Paw(104f, 752f, 12f, Rgba.hex(k.paws, k.opacity[1])),
            Paw(40f, 716f, 24f, Rgba.hex(k.paws, k.opacity[2])),
        ), Rgba.hex(mix(k.c1, k.c2)), dark)
    }

    /** D5's four Bézier curves as a closed outline (x, y, x, y, ...): the left half from the point up to the notch, then its mirror image. */
    val HEART: FloatArray by lazy {
        val left = ArrayList<Float>()
        fun curve(p: FloatArray) {
            for (n in 0 until STEPS) {
                val t = n / STEPS.toFloat(); val u = 1f - t
                for (k in 0..1) left.add(u * u * u * p[k] + 3 * u * u * t * p[2 + k] + 3 * u * t * t * p[4 + k] + t * t * t * p[6 + k])
            }
        }
        curve(floatArrayOf(318f, 104f, 296f, 90f, 288f, 76f, 296f, 64f))
        curve(floatArrayOf(296f, 64f, 302f, 55f, 313f, 57f, 318f, 66f))
        val all = ArrayList<Float>(left)
        all.add(318f); all.add(66f)
        for (i in left.size - 2 downTo 2 step 2) { all.add(636f - left[i]); all.add(left[i + 1]) }
        all.toFloatArray()
    }
    private const val STEPS = 24

    /** The signed distance from ([x], [y]) to the closed outline [p], negative inside. */
    fun distance(p: FloatArray, x: Float, y: Float): Float {
        var best = Float.MAX_VALUE
        var inside = false
        var j = p.size - 2
        var i = 0
        while (i < p.size) {
            val ax = p[j]; val ay = p[j + 1]; val bx = p[i]; val by = p[i + 1]
            val ex = bx - ax; val ey = by - ay
            val len = ex * ex + ey * ey
            val t = if (len <= 0f) 0f else (((x - ax) * ex + (y - ay) * ey) / len).coerceIn(0f, 1f)
            val dx = x - ax - t * ex; val dy = y - ay - t * ey
            best = min(best, dx * dx + dy * dy)
            if ((ay > y) != (by > y) && x < ax + ex * (y - ay) / ey) inside = !inside
            j = i
            i += 2
        }
        return if (inside) -sqrt(best) else sqrt(best)
    }

    data class Heart(val color: Rgba) : Layer.Drawn() {
        override fun painter() = WallpaperRenderer.Painter { row ->
            if (row.y > 54f && row.y < 108f) for (i in row.span(290f, 346f)) {
                val cov = row.edge(distance(HEART, row.x[i], row.y))
                if (cov > 0f) row.over(i, color, cov)
            }
        }
    }

    /** The pad and the four toes: center from the paw's origin, width, height. */
    private val PAW = floatArrayOf(0f, 6f, 16f, 13f, -11f, -3f, 6.4f, 8.4f, -4f, -9f, 6.4f, 8.4f, 4f, -9f, 6.4f, 8.4f, 11f, -3f, 6.4f, 8.4f)

    /** A paw at ([x], [y]), turned [turn] degrees counterclockwise as seen. */
    data class Paw(val x: Float, val y: Float, val turn: Float, val color: Rgba) : Layer.Drawn() {
        private val c = cos(Math.toRadians(turn.toDouble())).toFloat()
        private val s = sin(Math.toRadians(turn.toDouble())).toFloat()

        /** The signed distance (first order) to the paw, negative inside. */
        fun distance(px: Float, py: Float): Float {
            val dx = px - x; val dy = py - y
            val lx = dx * c - dy * s; val ly = dx * s + dy * c
            var best = Float.MAX_VALUE
            var n = 0
            while (n < PAW.size) {
                val rx = PAW[n + 2] / 2f; val ry = PAW[n + 3] / 2f
                val ex = lx - PAW[n]; val ey = ly - PAW[n + 1]
                val k0 = sqrt(ex * ex / (rx * rx) + ey * ey / (ry * ry))
                val k1 = sqrt(ex * ex / (rx * rx * rx * rx) + ey * ey / (ry * ry * ry * ry))
                best = min(best, if (k1 <= 0f) -min(rx, ry) else k0 * (k0 - 1f) / k1)
                n += 4
            }
            return best
        }

        override fun painter() = WallpaperRenderer.Painter { row ->
            if (abs(row.y - y) < REACH) for (i in row.span(x - REACH, x + REACH)) {
                val cov = row.edge(distance(row.x[i], row.y))
                if (cov > 0f) row.over(i, color, cov)
            }
        }
        private companion object { const val REACH = 22f }
    }

    private fun mix(a: Int, b: Int) = Contrast.blend(a or (0xFF shl 24), b or (0xFF shl 24), 0.5f) and 0xFFFFFF
}
