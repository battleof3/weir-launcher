package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 012 A: the wallpapers' pure mathematics and the list per theme. */
class WallpaperTest {
    private fun assertColor(expected: Int, actual: Rgba, tolerance: Float = 0.6f) {
        assertEquals(((expected shr 16) and 0xFF).toFloat(), actual.r, tolerance)
        assertEquals(((expected shr 8) and 0xFF).toFloat(), actual.g, tolerance)
        assertEquals((expected and 0xFF).toFloat(), actual.b, tolerance)
    }

    @Test fun listPerThemeInTheGivenOrder() {
        fun ids(t: String) = Wallpapers.of(t).map { it.id }
        val pair = listOf("sand", "mist", "sage", "ember", "dusk", "pine")
        assertEquals(pair, ids(Themes.DAYLIGHT_ID))
        assertEquals(pair, ids(Themes.NIGHT_ID))
        assertEquals(listOf("white", "black"), ids(Themes.PURE_BLACK_ID))
        assertEquals(listOf("teal-light", "indigo-light", "rose-light", "teal", "indigo", "rose"), ids(Themes.WALLPAPER_TINT_ID))
        assertEquals(listOf("paper", "paper-dark"), ids(Themes.PAPER_ID))
        assertEquals(listOf("glass-light", "glass"), ids(Themes.FROSTED_GLASS_ID))
        assertTrue(ids(Themes.DEFAULT_ID).isEmpty())
        assertTrue(ids(Themes.TEST_ID).isEmpty())
    }

    /** Task 014 C1: half light, half dark, the light ones first; the screen puts those of the variant shown first. */
    @Test fun lightAndDarkVersionsAndTheShownOnesFirst() {
        for (t in Themes.ALL.map { it.id }) {
            val all = Wallpapers.of(t)
            if (all.isEmpty()) continue
            val half = all.size / 2
            assertEquals(List(half) { false } + List(half) { true }, all.map { it.dark })
            assertEquals(all, Wallpapers.shownFirst(t, false))
            assertEquals(all.drop(half) + all.take(half), Wallpapers.shownFirst(t, true))
        }
    }

    /** Task 014 C2: the light landscapes have the dark ones' shapes; Glass, light, has the same too. */
    @Test fun lightVersionsKeepTheShapes() {
        fun shapes(w: Wallpaper) = w.layers.map {
            when (it) {
                is Layer.Shape -> it.oval.toString()
                is Layer.Ring -> "${it.cx},${it.cy},${it.outer}"
                is Layer.RadialDisc -> it.circle.toString()
                is Layer.LinearDisc -> it.circle.toString()
                else -> it.javaClass.simpleName
            }
        }
        for (t in listOf(Themes.WALLPAPER_TINT_ID, Themes.FROSTED_GLASS_ID, Themes.PAPER_ID)) {
            val (light, dark) = Wallpapers.of(t).partition { !it.dark }
            for ((l, d) in light.zip(dark)) assertEquals(l.id, shapes(d), shapes(l))
        }
    }

    @Test fun newWallpapersColorsAreTheGivenOnes() {
        fun of(t: String, id: String) = Wallpapers.of(t).first { it.id == id }
        assertColor(0xffffff, (of(Themes.PURE_BLACK_ID, "white").layers.single() as Layer.Fill).color)
        val indigo = of(Themes.WALLPAPER_TINT_ID, "indigo-light")
        val sky = indigo.layers.first() as Layer.FrameGradient
        assertEquals(listOf(Rgba.hsl(235f, 0.52f, 0.84f), Rgba.hsl(235f, 0.50f, 0.89f), Rgba.hsl(235f, 0.44f, 0.93f)), sky.stops.map { it.color })
        assertEquals(Rgba.hsl((235f + 215f) % 360f, 0.48f, 0.78f), (indigo.layers.last() as Layer.Shape).color)
        val dots = of(Themes.PAPER_ID, "paper-dark").layers[1] as Layer.Dots
        assertEquals(Rgba.hex(0xf3f0e7, 0.13f), dots.color)
        val glass = of(Themes.FROSTED_GLASS_ID, "glass-light")
        assertEquals(0.5f, (glass.layers[1] as Layer.RadialDisc).stops.first().color.a, 1e-6f)
        assertEquals(0.8f, (glass.layers.last() as Layer.Shape).color.a, 1e-6f)
    }

    @Test fun coverTakesTheLargerFactorAndCenters() {
        val tall = Cover(1080, 2400) // taller than the frame: the height decides
        assertEquals(2400f / 844f, tall.scale, 1e-5f)
        assertEquals((1080f - 390f * tall.scale) / 2f, tall.offX, 1e-3f)
        assertEquals(0f, tall.offY, 1e-3f)
        assertEquals(195f, tall.frameX(540f), 1e-3f)
        val wide = Cover(1000, 1600)
        assertEquals(1000f / 390f, wide.scale, 1e-5f)
        assertEquals(0f, wide.offX, 1e-3f)
        assertEquals(422f, wide.frameY(800f), 1e-3f)
    }

    @Test fun gradientLineFollowsTheCssRule() {
        val down = GradientLine(180f, 0f, 0f, 390f, 844f)
        assertEquals(844f, down.length, 1e-3f)
        assertEquals(0f, down.t(100f, 0f), 1e-5f)
        assertEquals(1f, down.t(100f, 844f), 1e-5f)
        val glass = GradientLine(165f, 0f, 0f, 390f, 844f)
        assertEquals(390f * 0.258819f + 844f * 0.965926f, glass.length, 1e-2f)
        assertEquals(0.5f, glass.t(195f, 422f), 1e-5f)
        // The corners the line points away from and toward are 0% and 100%.
        assertEquals(0f, glass.t(0f, 0f), 1e-4f)
        assertEquals(1f, glass.t(390f, 844f), 1e-4f)
        val orb = GradientLine(150f, 226f, 392f, 150f, 150f)
        assertEquals(150f * 0.5f + 150f * 0.866025f, orb.length, 1e-3f)
        assertEquals(0f, orb.t(226f, 392f), 1e-4f)
    }

    @Test fun hslNotation() {
        assertColor(0xff0000, Rgba.hsl(0f, 1f, 0.5f))
        assertColor(0x00ff00, Rgba.hsl(120f, 1f, 0.5f))
        assertColor(0x808080, Rgba.hsl(77f, 0f, 0.5f), 0.6f)
        assertColor(0x1e5250, Rgba.hsl(178f, 0.46f, 0.22f), 1f)
        assertColor(0xff0000, Rgba.hsl(360f, 1f, 0.5f))
    }

    @Test fun stopsInterpolateAndHoldTheirEnds() {
        val s = listOf(Stop(0.1f, Rgba.hex(0x000000)), Stop(0.9f, Rgba.hex(0xc8c8c8)))
        assertEquals(0f, colorAt(s, 0f).r, 1e-4f)
        assertEquals(100f, colorAt(s, 0.5f).r, 1e-3f)
        assertEquals(200f, colorAt(s, 1f).r, 1e-4f)
    }

    @Test fun crescentLiesAlongTheUpperRightEdge() {
        val moon = CrescentShape.of(309f, 101f, 46f, -9f, 5f, 18f)
        assertEquals(-7.01f, moon.dx, 0.01f) // turned counterclockwise, the other circle lies down and left
        assertEquals(7.54f, moon.dy, 0.01f)
        assertTrue(moon.contains(309f + 22f * 0.68f, 101f - 22f * 0.73f))
        assertFalse(moon.contains(309f - 22f * 0.68f, 101f + 22f * 0.73f))
        assertFalse(moon.contains(309f, 101f))
    }

    @Test fun tintUsesTheOppositeHueForTheSun() {
        val teal = Wallpapers.of(Themes.WALLPAPER_TINT_ID).first { it.id == "teal" }
        val last = teal.layers.last() as Layer.Shape
        assertEquals(Rgba.hsl((178f + 215f) % 360f, 0.36f, 0.21f), last.color)
    }

    @Test fun flatColorsStayExactAndGradientsAreDithered() {
        fun pixels(w: Wallpaper, width: Int, height: Int): IntArray {
            val all = IntArray(width * height)
            WallpaperRenderer.paint(WallpaperRenderer.painters(w), Cover(width, height), width, 0, height) { band, top, rows ->
                System.arraycopy(band, 0, all, top * width, rows * width)
            }
            return all
        }
        assertTrue(pixels(Wallpapers.of(Themes.PURE_BLACK_ID)[0], 39, 84).all { it == 0xFFFFFFFF.toInt() })
        assertTrue(pixels(Wallpapers.of(Themes.PURE_BLACK_ID)[1], 39, 84).all { it == 0xFF000000.toInt() })
        val paper = pixels(Wallpapers.of(Themes.PAPER_ID)[0], 390, 844)
        assertEquals(0xFFF3F0E7.toInt(), paper[0])
        val glass = pixels(Wallpapers.of(Themes.FROSTED_GLASS_ID)[1], 390, 844)
        assertTrue(glass.all { it ushr 24 == 0xFF })
    }

    @Test fun gaussianIsNormalized() {
        val k = WallpaperRenderer.gaussian(14f)
        assertEquals(1f, k.sum(), 1e-4f)
        assertEquals(k.first(), k.last(), 1e-9f)
    }
}
