package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Task 016 D1, D2: Glass's Beam and Aero's Sky, each in a light and a dark version (the light one first). A blurred shape is
 * blurred in its own, unturned frame (a Gaussian is the same in every direction), over all of it, and only then cut at the frame.
 */
internal object WallpapersCool {
    fun beam(): List<Wallpaper> = listOf(
        beam("beam-light", dark = false, g1 = 0xf4f5f8, g2 = 0xdfe2e9, first = 0.5f, second = 0.3f, ring = Rgba.hex(0x14161b, 0.7f),
            fringe1 = Rgba.hex(0x0096c8, 0.6f), fringe2 = Rgba.hex(0xe1328c, 0.5f), tone = 0xe9ebf0),
        beam("beam-dark", dark = true, g1 = 0x0c0d10, g2 = 0x1b1d23, first = 0.55f, second = 0.35f, ring = Rgba.hex(0xffffff, 0.85f),
            fringe1 = Rgba.hex(0x6edcff, 0.6f), fringe2 = Rgba.hex(0xff78c8, 0.5f), tone = 0x14161b),
    )

    fun sky(): List<Wallpaper> = listOf(
        sky("sky-light", dark = false, ground = listOf(0x6fc0f2, 0xa6def5, 0xbfeee0, 0xcdf0b0),
            a = Rgba.hex(0xffffff, 0.60f), b = Rgba.hex(0xebfffa, 0.55f), c = Rgba.hex(0xffffd7, 0.50f),
            big = 0.95f to 0.75f, small = 0.90f to 0.70f, tone = 0xaadfe6),
        sky("sky-dark", dark = true, ground = listOf(0x0a4fa8, 0x1b8fd6, 0x2bb7b0, 0x5fbf4a),
            a = Rgba.hex(0xffffff, 0.34f), b = Rgba.hex(0xbefff0, 0.36f), c = Rgba.hex(0xffffbe, 0.30f),
            big = 0.60f to 0.55f, small = 0.55f to 0.50f, tone = 0x2098c4),
    )

    private val BEAM = intArrayOf(0xff4d6d, 0xffb347, 0xf9f871, 0x5ee6a8, 0x4dabff, 0x9b6bff)
    private val BEAM_SECOND = intArrayOf(0x4dabff, 0x9b6bff, 0xff4d6d)

    private fun evenly(colors: IntArray) = colors.mapIndexed { i, c -> Stop(i / (colors.size - 1f), Rgba.hex(c)) }

    private fun beam(id: String, dark: Boolean, g1: Int, g2: Int, first: Float, second: Float, ring: Rgba, fringe1: Rgba, fringe2: Rgba, tone: Int) =
        Wallpaper(Themes.GLASS_ID, id, R.string.wallpaper_beam, listOf(
            Layer.FrameGradient(180f, listOf(Stop(0f, Rgba.hex(g1)), Stop(1f, Rgba.hex(g2)))),
            Band(-260f, 250f, 900f, 150f, -32f, 26f, evenly(BEAM), first),
            Band(-200f, 640f, 900f, 60f, -32f, 18f, evenly(BEAM_SECOND), second),
            Square(236f, 70f, 110f, 18f, 1.5f, ring, fringe1, fringe2),
        ), Rgba.hex(tone), dark)

    private fun sky(id: String, dark: Boolean, ground: List<Int>, a: Rgba, b: Rgba, c: Rgba, big: Pair<Float, Float>, small: Pair<Float, Float>, tone: Int): Wallpaper {
        fun bubble(x: Float, y: Float, size: Float, look: Pair<Float, Float>): List<Layer> {
            val (outline, center) = look
            val circle = Circle(x, y, size)
            // 32% across and 28% down the bounding square; the farthest corner is the lower right one.
            val gx = x + 0.32f * size
            val gy = y + 0.28f * size
            val far = hypot(0.68f * size, 0.72f * size)
            val white = Rgba.hex(0xffffff)
            return listOf(
                Layer.RadialDisc(circle, gx, gy, far, listOf(Stop(0f, white.alpha(center)), Stop(0.6f, white.alpha(0.05f)))),
                Layer.Ring(circle.cx, circle.cy, circle.r - 1.5f, circle.r, white.alpha(outline)),
            )
        }
        return Wallpaper(Themes.AERO_ID, id, R.string.wallpaper_sky, listOf<Layer>(
            Layer.FrameGradient(170f, listOf(Stop(0f, Rgba.hex(ground[0])), Stop(0.38f, Rgba.hex(ground[1])), Stop(0.68f, Rgba.hex(ground[2])), Stop(1f, Rgba.hex(ground[3])))),
            Streak(Oval(-160f, 120f, 760f, 120f), -24f, 22f, a),
            Streak(Oval(-220f, 380f, 820f, 90f), -24f, 20f, b),
            Streak(Oval(-140f, 600f, 760f, 140f), -24f, 26f, c),
        ) + bubble(262f, 64f, 84f, big) + bubble(34f, 96f, 38f, small) + bubble(70f, 742f, 62f, small), Rgba.hex(tone), dark)
    }

    /** A turn by [degrees] as on screen (y down; positive is clockwise): from frame coordinates to the shape's own. */
    class Turn(private val cx: Float, private val cy: Float, degrees: Float) {
        private val c = cos(Math.toRadians(degrees.toDouble())).toFloat()
        private val s = sin(Math.toRadians(degrees.toDouble())).toFloat()
        fun u(x: Float, y: Float) = (x - cx) * c + (y - cy) * s
        fun v(x: Float, y: Float) = (y - cy) * c - (x - cx) * s
    }

    /** The share of a Gaussian of standard deviation [sigma] that lies below [x] (its integral up to x). */
    private fun below(x: Float, sigma: Float): Float {
        val z = x / (sigma * sqrt(2f))
        val t = 1f / (1f + 0.3275911f * abs(z))
        val tail = t * (0.254829592f + t * (-0.284496736f + t * (1.421413741f + t * (-1.453152027f + t * 1.061405429f)))) * exp(-z * z)
        return if (z >= 0f) 1f - 0.5f * tail else 0.5f * tail
    }

    /**
     * A rectangle at [x], [y] of size [w] x [h] turned by [degrees] about its center, with [stops] from its top to its bottom,
     * blurred by [sigma], at [opacity]. The blur separates: along the rectangle it is the difference of two integrals, across it
     * the gradient's own profile blurred once, kept as a table.
     */
    data class Band(val x: Float, val y: Float, val w: Float, val h: Float, val degrees: Float, val sigma: Float, val stops: List<Stop>, val opacity: Float) : Layer.Drawn() {
        override fun painter(): WallpaperRenderer.Painter {
            val turn = Turn(x + w / 2f, y + h / 2f, degrees)
            val reachU = w / 2f + 3.5f * sigma
            val reachV = h / 2f + 3.5f * sigma
            val size = ceil(2f * reachV / STEP).toInt() + 1
            val red = FloatArray(size); val green = FloatArray(size); val blue = FloatArray(size); val alpha = FloatArray(size)
            val samples = ceil(h / STEP).toInt()
            val dv = h / samples
            for (i in 0 until size) {
                val v = i * STEP - reachV
                var r = 0f; var g = 0f; var b = 0f; var sum = 0f
                for (k in 0 until samples) {
                    val at = -h / 2f + (k + 0.5f) * dv
                    val weight = exp(-(v - at) * (v - at) / (2f * sigma * sigma))
                    val c = colorAt(stops, (at + h / 2f) / h)
                    r += c.r * weight; g += c.g * weight; b += c.b * weight; sum += weight
                }
                if (sum > 0f) { red[i] = r / sum; green[i] = g / sum; blue[i] = b / sum }
                alpha[i] = below(h / 2f - v, sigma) - below(-h / 2f - v, sigma)
            }
            val along = FloatArray(ceil(2f * reachU / STEP).toInt() + 1) { val u = it * STEP - reachU; below(w / 2f - u, sigma) - below(-w / 2f - u, sigma) }
            return WallpaperRenderer.Painter { row ->
                for (i in 0 until row.width) {
                    val fv = (turn.v(row.x[i], row.y) + reachV) / STEP
                    if (fv < 0f || fv >= size - 1) continue
                    val fu = (turn.u(row.x[i], row.y) + reachU) / STEP
                    if (fu < 0f || fu >= along.size - 1) continue
                    val j = fv.toInt(); val t = fv - j
                    val n = fu.toInt(); val s = fu - n
                    val a = (alpha[j] + (alpha[j + 1] - alpha[j]) * t) * (along[n] + (along[n + 1] - along[n]) * s) * opacity
                    if (a > 0f) row.over(i, red[j] + (red[j + 1] - red[j]) * t, green[j] + (green[j + 1] - green[j]) * t, blue[j] + (blue[j + 1] - blue[j]) * t, a)
                }
            }
        }
        private companion object { const val STEP = 1f }
    }

    /** An ellipse (its box before it is turned) turned by [degrees] about its center and blurred by [sigma]. */
    data class Streak(val oval: Oval, val degrees: Float, val sigma: Float, val color: Rgba) : Layer.Drawn() {
        override fun painter(): WallpaperRenderer.Painter {
            val turn = Turn(oval.cx, oval.cy, degrees)
            val reachU = oval.rx + 3.5f * sigma
            val reachV = oval.ry + 3.5f * sigma
            val cols = ceil(2f * reachU / CELL).toInt() + 1
            val rows = ceil(2f * reachV / CELL).toInt() + 1
            // How much of each cell the ellipse covers (samples at the grid's points), then the blur across and down.
            val source = FloatArray(cols * rows)
            for (j in 0 until rows) for (i in 0 until cols) {
                var inside = 0
                for (sy in 0 until SUB) for (sx in 0 until SUB) {
                    val u = (i * CELL - reachU + ((sx + 0.5f) / SUB - 0.5f) * CELL) / oval.rx
                    val v = (j * CELL - reachV + ((sy + 0.5f) / SUB - 0.5f) * CELL) / oval.ry
                    if (u * u + v * v <= 1f) inside++
                }
                source[j * cols + i] = inside / (SUB * SUB).toFloat()
            }
            val kernel = WallpaperRenderer.gaussian(sigma / CELL)
            val half = kernel.size / 2
            val across = FloatArray(cols * rows)
            for (j in 0 until rows) for (i in 0 until cols) {
                var sum = 0f
                for (k in max(-half, -i)..min(half, cols - 1 - i)) sum += source[j * cols + i + k] * kernel[k + half]
                across[j * cols + i] = sum
            }
            val cover = FloatArray(cols * rows)
            for (j in 0 until rows) for (k in max(-half, -j)..min(half, rows - 1 - j)) {
                val weight = kernel[k + half]
                for (i in 0 until cols) cover[j * cols + i] += across[(j + k) * cols + i] * weight
            }
            return WallpaperRenderer.Painter { row ->
                for (i in 0 until row.width) {
                    val fv = (turn.v(row.x[i], row.y) + reachV) / CELL
                    if (fv < 0f || fv >= rows - 1) continue
                    val fu = (turn.u(row.x[i], row.y) + reachU) / CELL
                    if (fu < 0f || fu >= cols - 1) continue
                    val n = fu.toInt(); val s = fu - n
                    val j = fv.toInt(); val t = fv - j
                    val at = j * cols + n
                    val upper = cover[at] + (cover[at + 1] - cover[at]) * s
                    val lower = cover[at + cols] + (cover[at + cols + 1] - cover[at + cols]) * s
                    row.over(i, color, upper + (lower - upper) * t)
                }
            }
        }
        private companion object { const val CELL = 3f; const val SUB = 3 }
    }

    /**
     * D1's pane: a square at [x], [y] of side [side], turned by [degrees] clockwise, its outline [width] wide inside, with the
     * fringes of A3 (copies 1 unit smaller, moved by 2 units in the square's own frame) outside it only. Sharp corners.
     */
    data class Square(val x: Float, val y: Float, val side: Float, val degrees: Float, val width: Float, val color: Rgba, val fringe1: Rgba, val fringe2: Rgba) : Layer.Drawn() {
        override fun painter(): WallpaperRenderer.Painter {
            val turn = Turn(x + side / 2f, y + side / 2f, degrees)
            val half = side / 2f
            val reach = half * 1.5f + 4f
            fun box(u: Float, v: Float, h: Float): Float {
                val du = abs(u) - h; val dv = abs(v) - h
                return if (du > 0f && dv > 0f) hypot(du, dv) else max(du, dv)
            }
            return WallpaperRenderer.Painter { row ->
                if (abs(row.y - y - half) <= reach) {
                    for (i in row.span(x + half - reach, x + half + reach)) {
                        val u = turn.u(row.x[i], row.y); val v = turn.v(row.x[i], row.y)
                        val d = box(u, v, half)
                        if (d > 2f) continue
                        val inside = row.edge(d)
                        val outline = inside - row.edge(box(u, v, half - width))
                        if (outline > 0f) row.over(i, color, outline)
                        val outside = 1f - inside
                        if (outside > 0f) {
                            val one = row.edge(box(u - 2f, v - 2f, half - 1f))
                            if (one > 0f) row.over(i, fringe1, one * outside)
                            val two = row.edge(box(u + 2f, v + 2f, half - 1f))
                            if (two > 0f) row.over(i, fringe2, two * outside)
                        }
                    }
                }
            }
        }
    }
}
