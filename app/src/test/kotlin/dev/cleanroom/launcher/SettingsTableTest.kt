package dev.cleanroom.launcher

import dev.cleanroom.launcher.settings.EverydayWords
import dev.cleanroom.launcher.settings.OldWords
import dev.cleanroom.launcher.settings.SearchWords
import dev.cleanroom.launcher.settings.SettingsSearchMatcher
import dev.cleanroom.launcher.settings.SettingsTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Task 025 A2, T1, T2 and C1: the list of settings in the code is the table in docs/DECISIONS.md, and nothing of 0.9.0 got lost. */
class SettingsTableTest {
    private val repo = File(".").absoluteFile.let { d -> generateSequence(d) { it.parentFile }.first { File(it, "docs/DECISIONS.md").isFile } }
    private val pageNames = mapOf("Appearance" to "APPEARANCE", "Icons" to "ICONS", "Clock and weather" to "CLOCK", "Home" to "HOME", "App list and letters" to "APP_LIST",
        "Dot button" to "DOT", "Search" to "SEARCH", "Notifications" to "NOTIFICATIONS")
    private val table: List<List<String>> = File(repo, "docs/DECISIONS.md").readLines()
        .dropWhile { !it.startsWith("| # | Id | Row |") }.drop(2).takeWhile { it.startsWith("|") }.map { l -> l.trim('|').split('|').map { it.trim() } }
    /** Rows of 0.9.0 with their name and every text that could find them. */
    private val before = javaClass.getResourceAsStream("/settings-0.9.0.tsv")!!.bufferedReader().readLines().map { it.split('\t') }

    @Test fun theCodeHasTheTable() {
        assertEquals(85, table.size)
        assertEquals(table.map { listOf(it[0], it[1], it[2], pageNames[it[3]], it[4], it[8] == "Advanced", it[9]) },
            SettingsTable.ALL.map { listOf(it.no, it.id, it.row, it.page.name, it.card, it.advanced, it.behind) })
    }

    @Test fun rowsInEachMode() {
        val rows = SettingsTable.ALL.map { it.row }.distinct()
        assertEquals(67, rows.size)
        assertEquals(30, rows.count { !SettingsTable.advanced(it) })
    }

    @Test fun everySettingIsOnOnePage() {
        assertEquals(SettingsTable.ALL.size, SettingsTable.ALL.map { it.id }.toSet().size)
        for ((row, all) in SettingsTable.ALL.groupBy { it.row }) assertEquals("$row is on one card", 1, all.map { it.page to it.card }.toSet().size)
    }

    @Test fun everySettingOf090HasAPlaceAndItsWords() {
        for (r in before.filter { !it[0].startsWith("about_") && !it[0].startsWith("weather_credit") && !it[0].startsWith("weather_link") && it[0] != "notif_broken" }) {
            val place = SettingsTable.place(r[0])
            assertNotNull("${r[0]} has a row", place)
            val found = (listOf(r[0], place!!.row) + SettingsTable.ALL.filter { it.row == place.row }.map { it.id }).flatMap { OldWords.of(it) }.toSet()
            for (t in r.drop(1)) for (w in SettingsSearchMatcher.words(t)) assertTrue("\"$w\" of ${r[0]}", w in found)
        }
    }

    /** QA r40 part B: every row has words of its own beyond those of 0.9.0, a word is in few rows, and DECISIONS has the same table. */
    @Test fun everydayWords() {
        val words = EverydayWords.WORDS
        val ids = SettingsTable.ALL.flatMap { listOf(it.id, it.row) }.toSet()
        assertEquals(emptySet<String>(), words.keys - ids)
        for (row in SettingsTable.ALL.map { it.row }.distinct()) assertTrue(row, words.keys.any { k -> k == row || SettingsTable.ALL.any { it.id == k && it.row == row } })
        for ((id, all) in words) {
            assertEquals(id, all.split(' '), SettingsSearchMatcher.words(all)); assertEquals(id, all.split(' ').size, all.split(' ').toSet().size)
            for (w in all.split(' ')) assertTrue("$w of $id is an old word already", OldWords.of(id).none { it.startsWith(w) })
        }
        val often = words.values.flatMap { it.split(' ') }.groupingBy { it }.eachCount().filter { it.value > 3 }
        assertTrue("$often", often.isEmpty())
        val inDocs = File(repo, "docs/DECISIONS.md").readLines().dropWhile { it != "| Id | Everyday words |" }.drop(2).takeWhile { it.startsWith("|") }
            .associate { l -> l.trim('|').split('|').map { it.trim() }.let { it[0] to it[1] } }
        assertEquals(inDocs, words)
    }

    /** QA r41 part C: each plain name means a setting there is, and DECISIONS has the same table. */
    @Test fun plainNames() {
        assertEquals(emptySet<String>(), SearchWords.MAIN.values.toSet() - SettingsTable.ALL.flatMap { listOf(it.id, it.row) }.toSet())
        val inDocs = File(repo, "docs/DECISIONS.md").readLines().dropWhile { it != "| Main setting | Plain names |" }.drop(2).takeWhile { it.startsWith("|") }
            .flatMap { l -> l.trim('|').split('|').map { it.trim() }.let { c -> c[1].split(", ").map { it to c[0] } } }.toMap()
        assertEquals(inDocs, SearchWords.MAIN)
    }
}
