package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/** QA r28 p4b, 007 T3: the Theme row in settings showed "Default" while the test theme was chosen. */
class ThemeRowTest {
    @Test fun everyOfferedThemeIsFoundInTheOfferedList() {
        for (debug in listOf(true, false)) for (spec in Themes.offered(debug))
            assertEquals(spec.id, Themes.offered(debug).indexOf(Themes.byId(spec.id, debug)).let { Themes.offered(debug)[it].id })
    }

    @Test fun releaseRefusesTheTestTheme() {
        assertEquals(Themes.DEFAULT_ID, Themes.byId(Themes.TEST_ID, false).id)
    }
}
