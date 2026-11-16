package dev.cleanroom.launcher

import dev.cleanroom.launcher.ui.WallpaperTone
import org.junit.Assert.assertFalse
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
    @Test fun primaryOutweighsTertiary() = assertTrue(WallpaperTone.isLight(false, white, dark, dark))
}
