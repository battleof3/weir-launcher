package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 008 A8 and A5: the accent setting's colors and Wallpaper tint's hue. */
class AccentsTest {
    @Test fun atLeastSixColorsWithDistinctIds() {
        assertTrue(Accents.PALETTE.size >= 6)
        assertEquals(Accents.PALETTE.size, Accents.PALETTE.map { it.id }.toSet().size)
        assertEquals(null, Accents.byId(""))
    }

    @Test fun aReadableColorIsKeptAndAWeakOneMovesInLightnessOnly() {
        val black = listOf(Contrast.OPAQUE_BLACK)
        assertEquals(0xFFE8A33A.toInt(), Accents.adjust(0xFFE8A33A.toInt(), black, 4.5))
        val weak = 0xFF102080.toInt()
        val moved = Accents.adjust(weak, black, 4.5)
        assertTrue(Contrast.ratio(moved, Contrast.OPAQUE_BLACK) >= 4.5)
        assertEquals(ThemeLooks.hue(weak), ThemeLooks.hue(moved), 3f)
    }

    @Test fun aChosenAccentReplacesTheThemesOwnWhereTheThemeFollowsIt() {
        val red = Accents.byId("red")!!.color
        for (spec in listOf(Themes.DAYLIGHT, Themes.NIGHT, Themes.PURE_BLACK, Themes.GLASS)) {
            val own = spec.resolve(true, null, null).colors; val c = spec.resolve(true, null, red).colors
            assertNotEquals(spec.id, own.accent, c.accent)
            assertNotEquals(spec.id, own.homeAccent, c.homeAccent)
            assertNotEquals(spec.id, own.switchThumbOn, c.switchThumbOn)
            assertEquals(spec.id, ThemeLooks.hue(red), ThemeLooks.hue(c.accent), 4f)
        }
        for (spec in listOf(Themes.DEFAULT, Themes.PAPER, Themes.WALLPAPER_TINT))
            assertEquals(spec.id, spec.resolve(true, null, null).colors, spec.resolve(true, null, red).colors)
    }

    @Test fun tintUsesTheWallpapersHueOrTeal() {
        fun hue(c: Int?) = ThemeLooks.tintHue(c?.let { WallpaperTones(it, null, null, false) })
        val teal = ThemeLooks.hue(ThemeLooks.TEAL)
        assertEquals(ThemeLooks.hue(0xFFC62828.toInt()), hue(0xFFC62828.toInt()), 0.1f)
        assertEquals(ThemeLooks.hue(0xFF1E4FC2.toInt()), hue(0xFF1E4FC2.toInt()), 0.1f)
        for (c in listOf(null, 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF808080.toInt(), 0xFFF8F8FA.toInt(), 0xFF040406.toInt())) assertEquals(teal, hue(c), 0.1f)
    }

    @Test fun tintAccentIsAcrossTheColorWheel() {
        for (h in listOf(0f, 90f, 178f, 300f)) {
            val a = ThemeLooks.hue(ThemeLooks.wallpaperTint(WallpaperTones(Contrast.hsl(h, 0.8f, 0.5f), null, null, true)).colors.accent)
            val d = ((a - h) % 360 + 360) % 360
            assertEquals(215f, d, 6f)
        }
    }
}
