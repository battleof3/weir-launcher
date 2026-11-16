package dev.cleanroom.launcher

import dev.cleanroom.launcher.list.DAY_MS
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.*
import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    private val engine = SearchEngine(normalizer)
    private val apps = listOf(
        entry("Spotify"), entry("Google Maps"), entry("Café"), entry("Chrome"), entry("PhotoEditor"),
        entry("Яндекс"), entry("Maps Lite"), entry("Chromatic"),
    )

    private fun find(q: String, usage: Map<EntryKey, Int> = emptyMap(), list: List<dev.cleanroom.launcher.model.AppEntry> = apps) =
        engine.search(list, engine.query(q), usage).map { it.entry.label }

    private fun tier(q: String, label: String) =
        Matcher.match(engine.query(q), entry(label))?.tier

    @Test fun tiers() {
        assertEquals(1, tier("chrome", "Chrome"))
        assertEquals(2, tier("spo", "Spotify"))
        assertEquals(3, tier("maps", "Google Maps"))
        assertEquals(3, tier("edit", "PhotoEditor"))
        assertEquals(4, tier("otif", "Spotify"))
        assertEquals(3, tier("map", "Google Maps")) // also a word start, which ranks higher than substring
        assertEquals(4, tier("map", "Bitmap"))
        assertEquals(5, tier("spotfy", "Spotify"))
    }

    @Test fun caseAccentsSpaces() {
        assertTrue(find("CAFE").contains("Café"))
        assertTrue(find("cafe").contains("Café"))
        assertTrue(find("café").contains("Café"))
        assertTrue(find("googlemaps").contains("Google Maps"))
        assertTrue(find("google maps").contains("Google Maps"))
        assertTrue(find("yan").contains("Яндекс"))
        assertTrue(find("Ян").contains("Яндекс"))
        assertTrue(find("яндекс").contains("Яндекс"))
    }

    @Test fun substringNeedsTwoChars() {
        assertEquals(4, tier("ot", "Spotify"))
        assertNull(tier("o", "Spotify"))
        assertEquals(2, tier("s", "Spotify"))
        assertEquals(3, tier("m", "Google Maps"))
    }

    @Test fun initialsDoNotMatch() {
        assertFalse(find("gm").contains("Google Maps"))
        assertNull(tier("gm", "Google Maps"))
    }

    @Test fun typoThresholds() {
        assertEquals(0, Matcher.typoAllowance(1)); assertEquals(0, Matcher.typoAllowance(5))
        assertEquals(1, Matcher.typoAllowance(6)); assertEquals(1, Matcher.typoAllowance(7))
        assertEquals(2, Matcher.typoAllowance(8)); assertEquals(2, Matcher.typoAllowance(10))
        assertEquals(3, Matcher.typoAllowance(11))
        assertTrue(find("spotfy").contains("Spotify"))
        assertFalse(find("sptfy").contains("Spotify"))
        assertTrue(find("spotiyf").contains("Spotify")) // swap counts as one edit
        assertNull(tier("spotxxy", "Spotify")) // two edits at length 7
        assertEquals(5, tier("googlemapz", "Google Maps")) // 2 edits allowed at length 10
        assertEquals(1, Matcher.cjkAllowance(4)); assertEquals(0, Matcher.cjkAllowance(3))
    }

    @Test fun typoAtLaterWordStart() {
        assertEquals(5, tier("mapzz1", "Google Mapzz2"))
    }

    @Test fun editDistance() {
        assertEquals(1, Matcher.editDistance("ab", "ba", 3))
        assertEquals(3, Matcher.editDistance("abc", "ca", 3)) // optimal string alignment
        assertEquals(4, Matcher.editDistance("abcdef", "uvwxyz", 3)) // capped at max+1
    }

    @Test fun rankingTiersThenUsageThenAlpha() {
        val list = listOf(entry("Chromatic"), entry("Chrome"), entry("Super Chrome"), entry("Archrome"), entry("Chrom Zed"))
        // exact, word start, substring, then typo matches (alphabetical)
        assertEquals(listOf("Chrome", "Super Chrome", "Archrome", "Chrom Zed", "Chromatic"), find("chrome", list = list))
    }

    @Test fun usageBreaksTiesWithinTier() {
        val a = entry("Alpha One"); val b = entry("Alpha Two")
        val usage = mapOf(b.key to 5)
        assertEquals(listOf("Alpha Two", "Alpha One"), find("alpha", usage, listOf(a, b)))
        assertEquals(listOf("Alpha One", "Alpha Two"), find("alpha", emptyMap(), listOf(b, a)))
    }

    @Test fun typoTierFewerEditsFirstAfterUsage() {
        val a = entry("Spotifyx"); val b = entry("Spotify")
        val r = engine.search(listOf(a, b), engine.query("spotfy"), emptyMap())
        assertEquals(listOf(5, 5), r.map { it.tier })
        assertEquals(listOf("Spotify", "Spotifyx"), r.map { it.entry.label }) // equal edits → alphabetical
    }

    @Test fun cappedAt50() {
        val many = (1..80).map { entry("App $it") }
        assertEquals(50, find("app", list = many).size)
    }

    @Test fun emptyQueryGivesNothing() { assertTrue(find("  ").isEmpty()) }

    // --- empty-query suggestions (§5)
    private val now = 100 * DAY_MS
    private fun sug(l: List<SearchLaunch>, e: List<dev.cleanroom.launcher.model.AppEntry>) =
        Suggestions.build(l, e, now).map { it.entry.label to it.reason }

    @Test fun suggestionsOrderAndDedup() {
        val a = entry("A"); val b = entry("B"); val c = entry("C", installed = now - 1000); val d = entry("D")
        val launches = listOf(
            SearchLaunch(b.key, now - 60_000),            // most recent, <15 min → (a)
            SearchLaunch(d.key, now - 2 * DAY_MS),
            SearchLaunch(a.key, now - 13 * DAY_MS),
            SearchLaunch(c.key, now - 20 * DAY_MS),       // outside 14 days
        )
        assertEquals(
            listOf("B" to Reason.RECENT_SEARCH, "D" to Reason.FREQUENT_SEARCH, "A" to Reason.FREQUENT_SEARCH, "C" to Reason.NEW_APP),
            sug(launches, listOf(a, b, c, d)),
        )
    }

    @Test fun recentOnlyWithin15Minutes() {
        val a = entry("A")
        assertEquals(listOf("A" to Reason.FREQUENT_SEARCH), sug(listOf(SearchLaunch(a.key, now - 16 * 60_000)), listOf(a)))
        assertEquals(listOf("A" to Reason.RECENT_SEARCH), sug(listOf(SearchLaunch(a.key, now - 14 * 60_000)), listOf(a)))
    }

    @Test fun recencyWeighting() {
        val a = entry("A"); val b = entry("B")
        // A: two old launches (~0.07 each); B: one recent launch (~0.99)... B also is (a) so use older recents
        val l = listOf(
            SearchLaunch(a.key, now - 12 * DAY_MS), SearchLaunch(a.key, now - 13 * DAY_MS),
            SearchLaunch(b.key, now - 3 * DAY_MS),
        )
        assertEquals(listOf("B", "A"), sug(l, listOf(a, b)).map { it.first })
        val l2 = l + SearchLaunch(a.key, now - 11 * DAY_MS) + SearchLaunch(a.key, now - 10 * DAY_MS) +
            SearchLaunch(a.key, now - 9 * DAY_MS) + SearchLaunch(a.key, now - 8 * DAY_MS)
        assertEquals(listOf("A", "B"), sug(l2, listOf(a, b)).map { it.first })
    }

    @Test fun trimmedToSixDroppingNewThenFrequentNeverRecent() {
        val e = (1..12).map { entry("App${'a' + it}", installed = if (it > 7) now - it * 1000L else 0) }
        val hist = e.take(7).mapIndexed { i, x -> SearchLaunch(x.key, now - (i + 1) * DAY_MS) }
        val r = sug(hist, e) // 7 frequent + 5 new = 12 → drop all new, then 1 frequent
        assertEquals(6, r.size)
        assertTrue(r.all { it.second == Reason.FREQUENT_SEARCH })
        assertEquals(e[0].label, r[0].first)

        val recent = listOf(SearchLaunch(e[6].key, now - 1000)) + hist
        val r2 = sug(recent, e)
        assertEquals(e[6].label to Reason.RECENT_SEARCH, r2[0])
        assertEquals(6, r2.size)
    }

    @Test fun mixedKeepsNewWhenRoom() {
        val a = entry("A"); val n1 = entry("N1", installed = now - 1000); val n2 = entry("N2", installed = now - 2000)
        val r = sug(listOf(SearchLaunch(a.key, now - 5 * DAY_MS)), listOf(a, n1, n2))
        assertEquals(listOf("A", "N1", "N2"), r.map { it.first })
    }

    @Test fun nothingToSuggest() { assertTrue(sug(emptyList(), listOf(entry("A"))).isEmpty()) }

    @Test fun launchesOfRemovedAppsIgnored() {
        val gone = entry("Gone")
        assertTrue(sug(listOf(SearchLaunch(gone.key, now - 1000)), emptyList()).isEmpty())
    }
}
