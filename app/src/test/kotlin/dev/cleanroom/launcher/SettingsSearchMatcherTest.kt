package dev.cleanroom.launcher

import dev.cleanroom.launcher.settings.RowPart
import dev.cleanroom.launcher.settings.SettingItem
import dev.cleanroom.launcher.settings.SettingsCategory
import dev.cleanroom.launcher.settings.SettingsIndex
import dev.cleanroom.launcher.settings.SettingsPage
import dev.cleanroom.launcher.settings.SettingsSection
import dev.cleanroom.launcher.settings.Shown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 025 B2, B3 and C: which rows show, and what the search finds in which order. */
class SettingsSearchMatcherTest {
    private fun choice(id: String, name: String, note: String?, vararg values: String) = SettingItem.Choice(id, name, note, values.toList(), 0) {}
    private val strip = choice("t_strip", "Strip on Home", null, "Shown", "Hidden")
    private val density = choice("density", "Number of results", "How many rows each source shows", "Fewest", "Standard").apply { meta.advanced = true; meta.changed = 1 }
    private val media = SettingItem.Toggle("t_media", "Media controls", "Shows what is playing", true) { true }
    private val lock = choice("lock_taps", "Double tap", null, "a").apply { meta.parts = listOf(RowPart("t_edge", "Top edge", "Off", advanced = true, needs = "why")) }
    private val pages = listOf(
        SettingsPage(SettingsCategory.APP_LIST, listOf(SettingsSection("strip", "Letters", listOf(strip, media)))),
        SettingsPage(SettingsCategory.SEARCH, listOf(SettingsSection("results", "Results", listOf(density, lock)))))
    private val index = SettingsIndex(pages) { if (it == SettingsCategory.SEARCH) "Search" else "List of apps" }
    private fun ids(q: String) = index.search(q).map { it.part?.id ?: it.item.id }

    @Test fun nameValuesNotesAndPlaces() {
        assertEquals(listOf("t_strip"), ids("hidd"))        // a value that is not the current one
        assertEquals(listOf("t_media"), ids("playing"))     // the note
        assertEquals(listOf("t_strip", "t_media"), ids("letters")) // the card
        assertEquals(emptyList<String>(), ids("trip"))      // not a word's start
        assertEquals(emptyList<String>(), ids("  ,"))
        assertEquals(listOf("density"), ids("NÚMBER"))
    }

    @Test fun everyWordHasToMatch() { assertEquals(listOf("t_media"), ids("media list")); assertEquals(emptyList<String>(), ids("media search")) }

    /** C1: "density" is the setting's name of before; it isn't in any text now. */
    @Test fun oldWords() = assertEquals(listOf("density"), ids("result density"))

    @Test fun namesThenValuesThenTheRest() = assertEquals(listOf("t_strip", "t_media", "density"), ids("sho"))

    @Test fun aSettingInsideARow() {
        val h = index.search("top edge").first()
        assertEquals("lock_taps", h.item.id); assertEquals("Top edge", h.title.toString()); assertTrue(h.advanced); assertEquals("why", h.needs)
    }

    @Test fun whatSimpleShows() {
        assertTrue(Shown.shows(strip, false)); assertFalse(Shown.shows(density, false)); assertTrue(Shown.shows(density, true))
        assertTrue(Shown.shows(density, false, setOf("density"))); assertTrue(Shown.marked(density, false)); assertFalse(Shown.marked(density, true))
        val off = choice("x", "X", "note", "a").apply { meta.needs = "reason" }
        assertFalse(Shown.shows(off, false)); assertTrue(Shown.shows(off, true)); assertFalse(off.usable); assertEquals("reason", off.line)
        off.meta.attention = true
        assertTrue(Shown.shows(off, false)); assertTrue(off.usable); assertEquals("note", off.line)
        assertEquals(1, Shown.page(SettingsPage(SettingsCategory.SEARCH, listOf(SettingsSection("a", "A", listOf(density)), SettingsSection("b", "B", listOf(strip)))), false).sections.size)
    }

    @Test fun moreInAdvanced() { assertNull(Shown.more(pages[0])); assertEquals(1, Shown.more(pages[1])) }
}
