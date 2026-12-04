package dev.cleanroom.launcher

import dev.cleanroom.launcher.settings.SettingItem
import dev.cleanroom.launcher.settings.SettingsCategory
import dev.cleanroom.launcher.settings.SettingsPage
import dev.cleanroom.launcher.settings.SettingsSearchMatcher
import dev.cleanroom.launcher.settings.SettingsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchMatcherTest {
    private val strip = SettingItem.Choice("strip_home", "Letter strip on Home", null, listOf("Shown", "Hidden"), 0) {}
    private val density = SettingItem.Choice("density", "Result density", "How many rows each source shows", listOf("Fewest", "Standard", "Most"), 1) {}
    private val media = SettingItem.Toggle("media", "Media controls on Home", "Shows what is playing", true) { true }

    @Test fun matchesWordStartsOfNameValuesAndNote() {
        assertTrue(SettingsSearchMatcher.matches("strip", strip))
        assertTrue(SettingsSearchMatcher.matches("hidd", strip))      // a value that is not the current one
        assertTrue(SettingsSearchMatcher.matches("dens", density))
        assertTrue(SettingsSearchMatcher.matches("playing", media))   // the note
        assertFalse(SettingsSearchMatcher.matches("trip", strip))     // not a word start
    }

    @Test fun foldsCaseAndAccents() {
        val i = SettingItem.Info("a", "Météo", null)
        assertTrue(SettingsSearchMatcher.matches("METEO", i))
    }

    @Test fun everyQueryWordMustMatch() {
        assertTrue(SettingsSearchMatcher.matches("media home", media))
        assertFalse(SettingsSearchMatcher.matches("media list", media))
    }

    @Test fun searchReturnsCategoryAndSection() {
        val pages = listOf(
            SettingsPage(SettingsCategory.APP_LIST, listOf(SettingsSection("strip", "Letter strip", listOf(strip)))),
            SettingsPage(SettingsCategory.SEARCH, listOf(SettingsSection("results", "Results", listOf(density)))),
        )
        val hits = SettingsSearchMatcher.search("density", pages) { it.name }
        assertEquals(1, hits.size)
        assertEquals(SettingsCategory.SEARCH, hits[0].category)
        assertEquals("results", hits[0].sectionId)
    }
}
