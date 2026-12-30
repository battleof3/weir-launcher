package dev.cleanroom.launcher.dot

import kotlin.math.abs
import kotlin.math.max

/**
 * Task 027 A2: the drawn shape of a picture, in shares of the picture's box. [fill]: how much of a square as wide as the shape's longer side it
 * covers. [faint]: how far from the shape's middle, across or down, anything reaches that is at least a tenth as opaque as the most opaque part.
 * [strays]: there are stray spots, which aren't to be drawn.
 */
data class IconShape(val left: Float, val top: Float, val right: Float, val bottom: Float, val fill: Float, val faint: Float, val strays: Boolean = false) {
    val long get() = max(right - left, bottom - top)
    val middleX get() = (left + right) / 2f
    val middleY get() = (top + bottom) / 2f

    companion object {
        /** Less opaque than this share of the most opaque part: faint, it doesn't count. */
        const val COUNTS = 0.40f
        /** Faint parts at least this opaque have to stay near the middle. */
        const val SEEN = 0.10f
        /** A separate spot smaller than this share of the box may be a stray one. */
        const val STRAY = 0.0002f
        /** A shape shorter than this share of the box is no picture. */
        const val EMPTY = 1f / 8f
        /** Around a stray spot its soft edge goes with it. */
        private const val EDGE = 2

        /** The shape in a square picture of [n] by [n] pixels, of which only the opacity (0 to 255) matters; null: the picture is empty. */
        fun measure(alpha: IntArray, n: Int): IconShape? = look(alpha, n).first

        /** The pixels of the stray spots and of their edges. */
        fun strays(alpha: IntArray, n: Int): BooleanArray? = look(alpha, n).second

        private fun look(alpha: IntArray, n: Int): Pair<IconShape?, BooleanArray?> {
            var most = 0
            for (a in alpha) if (a > most) most = a
            if (most == 0) return null to null
            val counts = most * COUNTS; val seen = most * SEEN
            // The separate spots: each counted pixel gets its spot's number. Small ones are kept apart.
            val spot = IntArray(n * n)
            val stack = IntArray(n * n)
            val limit = STRAY * n * n
            class Spot { var size = 0; var x0 = n; var y0 = n; var x1 = -1; var y1 = -1
                fun add(x: Int, y: Int) { size++; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
                fun add(s: Spot) { size += s.size; if (s.x0 < x0) x0 = s.x0; if (s.x1 > x1) x1 = s.x1; if (s.y0 < y0) y0 = s.y0; if (s.y1 > y1) y1 = s.y1 } }
            val spots = ArrayList<Spot>()
            for (start in alpha.indices) {
                if (alpha[start] < counts || spot[start] != 0) continue
                val s = Spot(); spots.add(s)
                val id = spots.size
                var top = 0
                stack[top++] = start; spot[start] = id
                while (top > 0) {
                    val i = stack[--top]; val x = i % n; val y = i / n
                    s.add(x, y)
                    for (yy in max(0, y - 1)..minOf(n - 1, y + 1)) for (xx in max(0, x - 1)..minOf(n - 1, x + 1)) {
                        val k = yy * n + xx
                        if (spot[k] == 0 && alpha[k] >= counts) { spot[k] = id; stack[top++] = k }
                    }
                }
            }
            val rest = Spot()
            for (s in spots) if (s.size >= limit) rest.add(s)
            val only = rest.size == 0 // only such spots: all of them count
            val stray = BooleanArray(spots.size + 1)
            var any = false
            if (only) for (s in spots) rest.add(s)
            else {
                val bounds = intArrayOf(rest.x0, rest.y0, rest.x1, rest.y1)
                for ((i, s) in spots.withIndex()) if (s.size < limit) {
                    if (s.x0 >= bounds[0] && s.y0 >= bounds[1] && s.x1 <= bounds[2] && s.y1 <= bounds[3]) rest.size += s.size
                    else { stray[i + 1] = true; any = true }
                }
            }
            val mask = if (!any) null else BooleanArray(n * n).also { m ->
                for (i in spot.indices) if (stray[spot[i]]) {
                    val x = i % n; val y = i / n
                    for (yy in max(0, y - EDGE)..minOf(n - 1, y + EDGE)) for (xx in max(0, x - EDGE)..minOf(n - 1, x + EDGE)) {
                        val k = yy * n + xx
                        if (spot[k] == 0 || stray[spot[k]]) m[k] = true
                    }
                }
            }
            val long = max(rest.x1 - rest.x0, rest.y1 - rest.y0) + 1
            if (long < n * EMPTY) return null to mask
            // Twice the middle, in whole pixels.
            val mx = rest.x0 + rest.x1 + 1; val my = rest.y0 + rest.y1 + 1
            var reach = 0
            for (i in alpha.indices) if (alpha[i] >= seen && (mask == null || !mask[i])) {
                val x = i % n; val y = i / n
                reach = max(reach, max(max(abs(2 * x - mx), abs(2 * x + 2 - mx)), max(abs(2 * y - my), abs(2 * y + 2 - my))))
            }
            val f = n.toFloat()
            return IconShape(rest.x0 / f, rest.y0 / f, (rest.x1 + 1) / f, (rest.y1 + 1) / f, rest.size / (long.toFloat() * long), reach / 2f / f, any) to mask
        }
    }
}

/** Task 027 A1, A3: how large pictures are in one place, in dp: the longer side of the shape, that of a solid full-color one, and the square faint parts stay within. */
data class IconSize(val line: Float, val solid: Float, val room: Float) {
    /** The longer side for a shape that fills [fill] of its square; what the launcher colors itself ([colored]) always has the full length. */
    fun length(fill: Float, colored: Boolean): Float =
        if (colored) line else line - (line - solid) * ((fill - OPEN) / (FULL - OPEN)).coerceIn(0f, 1f)

    /** The side of the whole picture's box, so that [s] gets its length and its faint parts keep within [room]. */
    fun box(s: IconShape, colored: Boolean): Float = minOf(length(s.fill, colored) / s.long, if (s.faint > 0f) room / 2f / maxOf(s.faint, s.long / 2f) else Float.MAX_VALUE)

    fun times(f: Float) = IconSize(line * f, solid * f, room * f)

    companion object {
        /** Up to here a shape is open, from [FULL] on solid. */
        const val OPEN = 0.60f
        const val FULL = 0.75f

        val BUTTON = IconSize(25.5f, 23f, 32f)
        val MENU = IconSize(20f, 18f, 24f)
        /** At the default size step (its factor: UiScale.STEPS[DEFAULT_STEP]); the place is CompactRows.ICON_LARGE times that factor. */
        val PICKER = IconSize(28f, 25f, 37.26f)
        val CHOOSER = IconSize(23f, 23f, 56f)
    }
}
