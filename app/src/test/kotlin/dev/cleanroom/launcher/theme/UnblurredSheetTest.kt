package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** QA r28 p4b: the dot button's menu showed what was behind it in Daylight and Night, where nothing blurs. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class UnblurredSheetTest {
    @Test fun sheetsMadeForABlurAreSolidWithoutOne() {
        for (t in listOf(ThemeLooks.daylight(null), ThemeLooks.night(null))) assertEquals(0xFF, ThemeKit.sheetColorUnblurred(t) ushr 24)
    }
}
