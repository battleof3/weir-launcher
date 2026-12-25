package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Task 016 D3 to D5: Linen, Honeycomb and Latte, sampled where each layer must be. */
class WarmWallpapersTest {
    private class Picture(val w: Wallpaper, val width: Int, height: Int) {
        val px = IntArray(width * height).also { all ->
            WallpaperRenderer.paint(WallpaperRenderer.painters(w), Cover(width, height), width, 0, height) { band, top, rows ->
                System.arraycopy(band, 0, all, top * width, rows * width)
            }
        }
        fun at(x: Int, y: Int) = px[y * width + x]
    }

    private fun picture(theme: String, id: String, width: Int = 390, height: Int = 844) = Picture(Wallpapers.of(theme).first { it.id == id }, width, height)

    private fun channels(c: Int) = intArrayOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    private fun near(expected: Int, actual: Int, tolerance: Int = 2) {
        val e = channels(expected); val a = channels(actual)
        assertTrue("expected #${Integer.toHexString(expected and 0xFFFFFF)}, got #${Integer.toHexString(actual and 0xFFFFFF)}",
            (0..2).all { abs(e[it] - a[it]) <= tolerance })
    }
    private fun over(color: Int, alpha: Float, below: Int) = Contrast.over(Contrast.withAlpha(color, Math.round(alpha * 255)), below or (0xFF shl 24))

    @Test fun theListsAreLightThenDark() {
        assertEquals(listOf("linen-light", "linen"), Wallpapers.of(Themes.SKEUOMORPHIC_ID).map { it.id })
        assertEquals(listOf("honeycomb-light", "honeycomb"), Wallpapers.of(Themes.HIVE_ID).map { it.id })
        assertEquals(listOf("latte-light", "latte"), Wallpapers.of(Themes.CAT_CAFE_ID).map { it.id })
    }

    @Test fun linenIsLitFromAboveAndWoven() {
        val p = picture(Themes.SKEUOMORPHIC_ID, "linen")
        // Vertical threads at x = 0, 3, 6, ...; horizontal ones at rows 843, 840, ..., 0. Rows 1 and 842 hold none.
        near(0x4c4039, p.at(196, 1))
        near(0x1d1917, p.at(1, 842))
        // A vertical thread is 20% black on the cloth beside it, a horizontal one 4% white, over the vertical ones.
        near(over(0, 0.20f, p.at(196, 1)), p.at(195, 1))
        near(over(0xFFFFFF, 0.04f, p.at(1, 842)), p.at(1, 843))
        near(over(0xFFFFFF, 0.04f, p.at(196, 1)), p.at(196, 0))
    }

    /** At the emulator's size every thread has the same width and spacing: no wider stripes. */
    @Test fun linenThreadsAreEvenAtTheRealSize() {
        val scale = Cover(1080, 2400).scale
        val wide = WallpapersWarm.threadPixels(scale); val step = WallpapersWarm.stepPixels(scale)
        assertEquals(3, wide); assertEquals(9, step)
        val p = picture(Themes.SKEUOMORPHIC_ID, "linen-light", 1080, 600)
        // Across a row without a horizontal thread, the darker pixels (vertical threads) come in runs of [wide] every [step].
        val y = (0 until 600).first { row -> Math.floorMod(Math.round(Cover(1080, 600).offY + 844 * Cover(1080, 600).scale) - 1 - row, step) >= wide }
        fun light(x: Int) = channels(p.at(x, y)).sum()
        val dark = (400 until 700).map { x -> light(x) < (light(x - step / 2 - 1) + light(x + step / 2 + 1)) / 2 - 8 }
        val runs = mutableListOf<Int>(); var n = 0
        for (d in dark) if (d) n++ else { if (n > 0) runs += n; n = 0 }
        assertTrue("runs $runs", runs.drop(1).all { it == wide })
    }

    @Test fun honeycombSidesAndTintedCellsLieOnTheGrid() {
        val d = picture(Themes.HIVE_ID, "honeycomb")
        val comb = d.w.layers[1] as WallpapersWarm.Comb
        // Every tinted center is a center of one of D4's two lattices.
        for (n in 0 until 8) {
            val x = WallpapersWarm.TINTED[2 * n]; val y = WallpapersWarm.TINTED[2 * n + 1]
            fun whole(v: Float) = abs(v - Math.round(v)) < 0.01f
            assertTrue("cell $n", whole((x - 44f) / 132f) && whole((y - 38.1f) / 76.2f) || whole((x - 110f) / 132f) && whole(y / 76.2f))
            assertEquals(n, WallpapersWarm.tintAt(x, y))
        }
        // The cell at (308, 38.1) is filled 7% white over the gradient; its neighbor at (242, 76.2) is not.
        val gradient = Picture(d.w.copy(layers = listOf(d.w.layers[0])), 390, 844)
        near(over(0xFFFFFF, 0.07f, gradient.at(308, 38)), d.at(308, 38))
        near(gradient.at(242, 76), d.at(242, 76), 1)
        near(over(0, 0.16f, gradient.at(374, 76)), d.at(374, 76))
        // The side shared by the cells at (44, 190.5) and (44, 266.7) lies at y = 228.6: one unit of 5.5% white, drawn once.
        val side = (227..230).map { channels(d.at(44, it)).sum() - channels(gradient.at(44, it)).sum() }
        assertTrue("$side", side.sum() in 30..55)
        assertEquals(0.055f, comb.line.a, 1e-4f)
    }

    @Test fun latteHasTheCupAndThreePaws() {
        val light = picture(Themes.CAT_CAFE_ID, "latte-light")
        near(0xfbf5ea, light.at(318, 78 + 85)) // the rim
        near(0xb98562, light.at(318, 78 + 66)) // the coffee
        near(0xd9b08c, light.at(318, 78 + 45)) // the milk
        near(0xfbf5ea, light.at(306, 72)); near(0xfbf5ea, light.at(330, 72)) // the two lobes of the heart
        near(0xd9b08c, light.at(318, 58)) // above the notch
        near(0xd9b08c, light.at(318, 108)) // below the point
        near(0xfbf5ea, light.at(318, 100))
        val gradient = Picture(light.w.copy(layers = listOf(light.w.layers[0])), 390, 844)
        // The pad's middle: (0, 6) turned 20 degrees counterclockwise about (60, 790).
        near(over(0x3a2a22, 0.10f, gradient.at(62, 795)), light.at(62, 795))
        val paws = light.w.layers.filterIsInstance<WallpapersWarm.Paw>()
        assertEquals(listOf(20f, 12f, 24f), paws.map { it.turn })
        for (p in paws) assertTrue(p.distance(p.x, p.y - 4f) > 0f) // between pad and toes the ground shows
        val dark = picture(Themes.CAT_CAFE_ID, "latte")
        near(0x33251e, dark.at(10, 0)); near(0xa87750, dark.at(318, 123))
    }

    @Test fun heartIsSymmetric() {
        val h = WallpapersWarm.HEART
        for (dx in listOf(4f, 12f, 20f)) for (y in listOf(60f, 70f, 85f, 98f)) {
            assertEquals(WallpapersWarm.distance(h, 318f - dx, y), WallpapersWarm.distance(h, 318f + dx, y), 0.05f)
        }
        val xs = (h.indices step 2).map { h[it] }
        assertEquals(50f, xs.max() - xs.min(), 6f)
    }
}
