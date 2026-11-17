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
    @Test fun lightColoursGiveDarkIcons() = assertTrue(WallpaperTone.isLight(false, white, white, null))
    @Test fun darkColoursKeepLightIcons() = assertFalse(WallpaperTone.isLight(false, dark, dark, dark))
    @Test fun midGreyIsNotLight() = assertFalse(WallpaperTone.isLight(false, mid, null, null)) // luminance about 0.22
    @Test fun noColours() = assertFalse(WallpaperTone.isLight(false, null, null, null))
    @Test fun primaryOutweighsTertiary() = assertTrue(WallpaperTone.isLight(false, white, mid, dark))

    // Round 8: the veil behind Home's white labels follows the brightest main colour.
    @Test fun scrimDarkWallpaperIsLight() = assertEquals(WallpaperTone.SCRIM_MIN, WallpaperTone.scrimAlpha(false, dark, dark, null))
    @Test fun scrimWhiteWallpaperIsStrongest() = assertEquals(WallpaperTone.SCRIM_MAX, WallpaperTone.scrimAlpha(false, white, null, null))
    @Test fun scrimOneBrightColourAmongDarkOnesStillCounts() = assertEquals(WallpaperTone.SCRIM_MAX, WallpaperTone.scrimAlpha(false, dark, dark, white))
    @Test fun scrimDarkTextHintIsStrongest() = assertEquals(WallpaperTone.SCRIM_MAX, WallpaperTone.scrimAlpha(true, dark, null, null))
    @Test fun scrimNoColoursIsMinimum() = assertEquals(WallpaperTone.SCRIM_MIN, WallpaperTone.scrimAlpha(false, null, null, null))
    @Test fun scrimMidGreyIsBetween() { val a = WallpaperTone.scrimAlpha(false, mid, null, null); assertTrue(a > WallpaperTone.SCRIM_MIN && a < WallpaperTone.SCRIM_MAX) }
}
