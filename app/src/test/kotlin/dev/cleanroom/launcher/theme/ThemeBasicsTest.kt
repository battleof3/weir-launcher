package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Tasks 008 / 010: every built-in theme carries the agreed dark value and icon color (010 B, C4). */
class ThemeBasicsTest {
    @Test fun sixThemesUseTheAgreedDarkValueAndIconColor() {
        for ((id, b) in Themes.BASICS) {
            val spec = Themes.ALL.first { it.id == id }
            val t = spec.resolve(b.dark, null) // the variant it had before task 014
            assertEquals("$id dark value", b.dark, t.dark)
            assertEquals("$id icon color", b.iconColor, t.colors.iconColor)
            assertEquals("$id default", if (b.dark) LightDark.DARK else LightDark.LIGHT, spec.defaultMode)
            if (spec.only == null) {
                val other = spec.resolve(!b.dark, null)
                assertEquals("$id other dark value", !b.dark, other.dark)
                assertNotEquals("$id other icon color", b.iconColor, other.colors.iconColor)
            }
        }
    }

    @Test fun defaultHasTwoVariantsAndTestThemeIconColorDiffers() {
        val d = Themes.DEFAULT
        assertEquals(false, d.resolve(false, null).dark)
        assertEquals(0xFF1B1B1B.toInt(), d.resolve(false, null).colors.textPrimary)
        assertEquals(true, d.resolve(true, null).dark)
        for (test in TestThemes.ALL) for (dark in listOf(false, true)) assertNotEquals(d.resolve(dark, null).colors.iconColor, test.resolve(dark, null).colors.iconColor)
    }

    @Test fun tealFallbackTextMatchesTheAgreedValue() {
        assertEquals(Themes.BASICS.getValue(Themes.WALLPAPER_TINT_ID).iconColor, Themes.wallpaperTintText(177.8f))
    }
}
