package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Task 016 D1, D2 and T14, T15: Beam and Sky, by points of their rendered pixels (one pixel per unit of the frame). */
class CoolWallpapersTest {
    private class Picture(w: Wallpaper) {
        val all = IntArray(W * H)
        init {
            WallpaperRenderer.paint(WallpaperRenderer.painters(w), Cover(W, H), W, 0, H) { band, top, rows -> System.arraycopy(band, 0, all, top * W, rows * W) }
        }
        fun at(x: Float, y: Float) = all[y.toInt().coerceIn(0, H - 1) * W + x.toInt().coerceIn(0, W - 1)]
    }

    private fun rgb(p: Int) = floatArrayOf(((p shr 16) and 0xFF).toFloat(), ((p shr 8) and 0xFF).toFloat(), (p and 0xFF).toFloat())
    private fun assertNear(what: String, expected: Int, actual: Int, tolerance: Float) {
        val e = rgb(expected); val a = rgb(actual)
        for (i in 0..2) assertEquals("$what: ${"%06x".format(actual and 0xFFFFFF)} instead of ${"%06x".format(expected and 0xFFFFFF)}", e[i], a[i], tolerance)
    }
    private fun mix(under: Int, over: Int, a: Float): Int {
        val u = rgb(under); val o = rgb(over)
        val c = IntArray(3) { Math.round(u[it] + (o[it] - u[it]) * a) }
        return (c[0] shl 16) or (c[1] shl 8) or c[2]
    }
    private fun light(p: Int) = rgb(p).sum()

    private fun all(theme: String) = Wallpapers.of(theme).map { it.id to Picture(it) }.toMap()

    /** The point [u] along and [v] across a shape at ([cx], [cy]) turned by [degrees]. */
    private fun turned(cx: Float, cy: Float, degrees: Float, u: Float, v: Float): Pair<Float, Float> {
        val c = cos(Math.toRadians(degrees.toDouble())).toFloat(); val s = sin(Math.toRadians(degrees.toDouble())).toFloat()
        return (cx + u * c - v * s) to (cy + u * s + v * c)
    }

    @Test fun oneWallpaperInTwoVersionsTheLightOneFirst() {
        assertEquals(listOf("beam-light", "beam-dark"), Wallpapers.of(Themes.GLASS_ID).map { it.id })
        assertEquals(listOf("sky-light", "sky-dark"), Wallpapers.of(Themes.AERO_ID).map { it.id })
        for (t in listOf(Themes.GLASS_ID, Themes.AERO_ID)) assertEquals(listOf(false, true), Wallpapers.of(t).map { it.dark })
    }

    @Test fun beamGroundAndBeams() {
        val pictures = all(Themes.GLASS_ID)
        for ((id, ground, opacity) in listOf(Triple("beam-dark", 0x0c0d10 to 0x1b1d23, 0.55f to 0.35f), Triple("beam-light", 0xf4f5f8 to 0xdfe2e9, 0.5f to 0.3f))) {
            val p = pictures.getValue(id)
            // Far from both beams and the square.
            assertNear("$id top", ground.first, p.at(20f, 1f), 2f)
            assertNear("$id bottom", ground.second, p.at(380f, 842f), 2f)
            fun groundAt(y: Float) = mix(ground.first, ground.second, y / 844f)
            // The middle line of the first beam, between its third and fourth colors, with the blur's little loss at 75 of 26.
            val middle = (0xf9f871 to 0x5ee6a8).let { mix(it.first, it.second, 0.5f) }
            val (x, y) = turned(190f, 325f, -32f, 0f, 0f)
            assertNear("$id beam center", mix(groundAt(y), middle, opacity.first), p.at(x, y), 14f)
            // Red above, violet below (before it is turned: top to bottom).
            val above = turned(190f, 325f, -32f, 0f, -60f).let { rgb(p.at(it.first, it.second)) }
            val under = turned(190f, 325f, -32f, 0f, 60f).let { rgb(p.at(it.first, it.second)) }
            assertTrue("$id red above", above[0] - above[2] > under[0] - under[2])
            // The second beam: violet in its middle.
            val (x2, y2) = turned(250f, 670f, -32f, 0f, 0f)
            val second = rgb(p.at(x2, y2)); val bare = rgb(groundAt(y2))
            assertTrue("$id second beam", (second[2] - bare[2]) - (second[1] - bare[1]) > 6f)
        }
    }

    @Test fun beamsDoNotFadeAtTheFramesEdges() {
        val p = all(Themes.GLASS_ID).getValue("beam-dark")
        // The first beam's middle line where it leaves the frame at the left and at the right: as strong as in the middle.
        val c = cos(Math.toRadians(-32.0)).toFloat()
        fun chroma(x: Float, y: Float) = rgb(p.at(x, y)).let { it.max() - it.min() }
        val middle = turned(190f, 325f, -32f, 0f, 0f).let { chroma(it.first, it.second) }
        for (edge in listOf(1f, 388f)) {
            val (x, y) = turned(190f, 325f, -32f, (edge - 190f) / c, 0f)
            assertEquals("at x = $edge", middle, chroma(x, y), 8f)
        }
    }

    @Test fun thePaneIsAnOutlineWithFringesOutside() {
        val pictures = all(Themes.GLASS_ID)
        val p = pictures.getValue("beam-dark")
        val bare = Picture(Wallpapers.of(Themes.GLASS_ID)[1].let { it.copy(layers = it.layers.dropLast(1)) })
        fun on(u: Float, v: Float) = turned(291f, 125f, 18f, u, v).let { p.at(it.first, it.second) }
        // Not filled: the middle is the ground, and so is the inside next to the outline.
        for ((u, v) in listOf(0f to 0f, 0f to 40f, -50f to 0f)) turned(291f, 125f, 18f, u, v).let { assertEquals("inside", bare.at(it.first, it.second), p.at(it.first, it.second)) }
        assertTrue("outline", light(on(0f, -54.2f)) > 500f)
        assertTrue("outline", light(on(54.2f, 0f)) > 500f)
        // Copy 1 moves by (+2, +2): cyan beyond the right and lower sides; copy 2 pink beyond the left and upper ones.
        for ((u, v) in listOf(55.7f to 0f, 0f to 55.7f)) { val c = rgb(on(u, v)); assertTrue("cyan $u $v", c[2] > c[0] + 25f) }
        for ((u, v) in listOf(-55.7f to 0f, 0f to -55.7f)) { val c = rgb(on(u, v)); assertTrue("pink $u $v", c[0] > c[1] + 25f) }
    }

    @Test fun skyGroundStreaksAndBubbles() {
        val pictures = all(Themes.AERO_ID)
        for (dark in listOf(true, false)) {
            val id = if (dark) "sky-dark" else "sky-light"
            val p = pictures.getValue(id)
            val s = if (dark) listOf(0x0a4fa8, 0x1b8fd6, 0x2bb7b0, 0x5fbf4a) else listOf(0x6fc0f2, 0xa6def5, 0xbfeee0, 0xcdf0b0)
            assertNear("$id top", s[0], p.at(20f, 1f), 6f)
            assertNear("$id bottom", s[3], p.at(385f, 842f), 6f)
            // Each streak: brighter at its center than the ground line beside it, by about its share of white.
            val line = GradientLine(170f, 0f, 0f, FRAME_W, FRAME_H)
            val stops = listOf(0f, 0.38f, 0.68f, 1f).mapIndexed { i, at -> Stop(at, Rgba.hex(s[i])) }
            fun ground(x: Float, y: Float) = colorAt(stops, line.t(x, y)).let { (Math.round(it.r) shl 16) or (Math.round(it.g) shl 8) or Math.round(it.b) }
            val colors = if (dark) listOf(0xffffff to 0.34f, 0xbefff0 to 0.36f, 0xffffbe to 0.30f) else listOf(0xffffff to 0.60f, 0xebfffa to 0.55f, 0xffffd7 to 0.50f)
            for ((i, center) in listOf(220f to 180f, 190f to 425f, 240f to 670f).withIndex()) {
                val (color, a) = colors[i]
                assertNear("$id streak $i", mix(ground(center.first, center.second), color, a), p.at(center.first, center.second), 8f)
            }
            // Bubbles: a white outline and a bright spot up and left of the middle.
            for ((x, y, size) in listOf(Triple(262f, 64f, 84f), Triple(34f, 96f, 38f), Triple(70f, 742f, 62f))) {
                val r = size / 2f
                val spot = light(p.at(x + 0.32f * size, y + 0.28f * size))
                val far = light(p.at(x + 0.68f * size, y + 0.72f * size))
                assertTrue("$id spot at $x,$y: $spot, $far", spot > far + 30f)
                assertTrue("$id outline at $x,$y", light(p.at(x + r, y + 0.7f)) > light(p.at(x + r, y - 3f)) + 40f)
            }
        }
    }

    /** T15: the plain gradients step by at most the dither's one level from pixel to pixel down the frame's side. */
    @Test fun noBandingInTheGrounds() {
        for (theme in listOf(Themes.GLASS_ID, Themes.AERO_ID)) for (w in Wallpapers.of(theme)) {
            val only = Picture(w.copy(layers = w.layers.take(1)))
            for (y in 8 until H - 8 step 8) for (c in 0..2) {
                fun mean(top: Int) = (top until top + 8).sumOf { rgb(only.all[it * W])[c].toDouble() } / 8
                assertTrue("${w.id} at $y", abs(mean(y) - mean(y - 8)) < 4.0)
            }
        }
    }

    private companion object { const val W = 390; const val H = 844 }
}
