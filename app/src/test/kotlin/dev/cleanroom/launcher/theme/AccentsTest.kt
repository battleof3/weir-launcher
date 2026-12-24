package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 008 A8 and A5: the accent setting's colors and Wallpaper tint's hue. */
class AccentsTest {
    private fun hue(c: Int) = Tones.hct(c)[0]

    @Test fun atLeastSixColorsWithDistinctIds() {
        assertTrue(Accents.PALETTE.size >= 6)
        assertEquals(Accents.ALL.size, Accents.ALL.map { it.id }.toSet().size)
        assertEquals(null, Accents.byId(""))
    }

    @Test fun aReadableColorIsKeptAndAWeakOneMovesInToneOnly() {
        val black = listOf(Contrast.OPAQUE_BLACK)
        assertEquals(0xFFE8A33A.toInt(), Legibility.fitOrNull(0xFFE8A33A.toInt(), black, 4.5))
        val weak = 0xFF102080.toInt()
        val moved = Legibility.fitOrNull(weak, black, 4.5)!!
        assertTrue(Contrast.ratio(moved, Contrast.OPAQUE_BLACK) >= 4.5)
        assertEquals(hue(weak), hue(moved), 3.0)
    }

    @Test fun aChosenAccentReplacesTheThemesOwnWhereTheThemeFollowsIt() {
        val red = Accents.byId("red")!!.color
        for (spec in listOf(Themes.DAYLIGHT, Themes.NIGHT, Themes.PURE_BLACK, Themes.FROSTED_GLASS)) {
            val own = spec.resolve(true, null, null).colors; val c = spec.resolve(true, null, red).colors
            assertNotEquals(spec.id, own.accent, c.accent)
            assertNotEquals(spec.id, own.homeAccent, c.homeAccent)
            assertNotEquals(spec.id, own.switchThumbOn, c.switchThumbOn)
            assertEquals(spec.id, hue(red), hue(c.accent), 4.0)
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
            // In both variants the accent has the hue of the color across the wheel, whatever its tone.
            for ((dark, raw) in listOf(true to Contrast.hsl(h + 215f, 0.85f, 0.66f), false to Contrast.hsl(h + 215f, 0.72f, 0.42f))) {
                val a = ThemeLooks.wallpaperTint(WallpaperTones(Contrast.hsl(h, 0.8f, 0.5f), null, null, true), dark).colors.accent
                assertEquals("$h $dark", hue(raw), hue(a), 5.0)
            }
        }
    }
}
