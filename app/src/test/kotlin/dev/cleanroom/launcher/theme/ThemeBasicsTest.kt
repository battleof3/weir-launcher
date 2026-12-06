package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Tasks 008 / 010: every built-in theme carries the agreed dark value and icon color (010 B, C4). */
class ThemeBasicsTest {
    @Test fun sixThemesUseTheAgreedDarkValueAndIconColor() {
        for ((id, b) in Themes.BASICS) {
            val spec = Themes.ALL.first { it.id == id }
            for (dark in listOf(false, true)) {
                val t = spec.resolve(dark, null)
                assertEquals("$id dark value", b.dark, t.dark)
                assertEquals("$id icon color", b.iconColor, t.colors.iconColor)
            }
        }
    }

    @Test fun defaultIsDarkInBothModesAndTestThemeIconColorDiffers() {
        val d = Themes.DEFAULT
        assertEquals(true, d.resolve(false, null).dark)
        assertEquals(true, d.resolve(true, null).dark)
        for (dark in listOf(false, true)) assertNotEquals(d.resolve(dark, null).colors.iconColor, Themes.TEST.resolve(dark, null).colors.iconColor)
    }

    @Test fun tealFallbackTextMatchesTheAgreedValue() {
        assertEquals(Themes.BASICS.getValue(Themes.WALLPAPER_TINT_ID).iconColor, Themes.wallpaperTintText(177.8f))
    }
}
