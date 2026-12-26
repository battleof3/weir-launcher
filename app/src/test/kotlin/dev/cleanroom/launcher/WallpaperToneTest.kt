package dev.cleanroom.launcher

import dev.cleanroom.launcher.ui.WallpaperTone
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperToneTest {
    private val white = 0xFFF5F5F5.toInt()
    private val dark = 0xFF0F0F19.toInt()
    private val mid = 0xFF808080.toInt()

    @Test fun hintWins() = assertTrue(WallpaperTone.isLight(true, dark, null, null))
    @Test fun lightColorsGiveDarkIcons() = assertTrue(WallpaperTone.isLight(false, white, white, null))
    @Test fun darkColorsKeepLightIcons() = assertFalse(WallpaperTone.isLight(false, dark, dark, dark))
    @Test fun midGrayIsNotLight() = assertFalse(WallpaperTone.isLight(false, mid, null, null)) // luminance about 0.22
    @Test fun noColors() = assertFalse(WallpaperTone.isLight(false, null, null, null))
    @Test fun primaryOutweighsTertiary() = assertTrue(WallpaperTone.isLight(false, white, mid, dark))

    // Round 8: the veil behind Home's white labels follows the brightest main colour.
    @Test fun scrimDarkWallpaperIsLight() = assertEquals(WallpaperTone.SCRIM_MIN, WallpaperTone.scrimAlpha(false, dark, dark, null))
    @Test fun scrimWhiteWallpaperIsStrongest() = assertEquals(WallpaperTone.SCRIM_MAX, WallpaperTone.scrimAlpha(false, white, null, null))
    @Test fun scrimOneBrightColorAmongDarkOnesStillCounts() = assertEquals(WallpaperTone.SCRIM_MAX, WallpaperTone.scrimAlpha(false, dark, dark, white))
    @Test fun scrimDarkTextHintIsStrongest() = assertEquals(WallpaperTone.SCRIM_MAX, WallpaperTone.scrimAlpha(true, dark, null, null))
    @Test fun scrimNoColorsIsMinimum() = assertEquals(WallpaperTone.SCRIM_MIN, WallpaperTone.scrimAlpha(false, null, null, null))
    @Test fun scrimMidGrayIsBetween() { val a = WallpaperTone.scrimAlpha(false, mid, null, null); assertTrue(a > WallpaperTone.SCRIM_MIN && a < WallpaperTone.SCRIM_MAX) }
}
