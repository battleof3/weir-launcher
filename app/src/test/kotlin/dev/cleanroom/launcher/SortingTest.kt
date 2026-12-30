package dev.cleanroom.launcher

import dev.cleanroom.launcher.list.*
import dev.cleanroom.launcher.model.EntryKey
import org.junit.Assert.*
import org.junit.Test

class SortingTest {
    private fun labels(l: List<dev.cleanroom.launcher.model.AppEntry>, c: Comparator<dev.cleanroom.launcher.model.AppEntry>) =
        l.sortedWith(c).map { it.label }

    @Test fun naturalDigits() {
        val l = listOf(entry("App 10"), entry("App 2"), entry("app 1"))
        assertEquals(listOf("app 1", "App 2", "App 10"), labels(l, AlphabeticalOrder))
    }

    @Test fun ignoresCaseAndAccents() {
        val l = listOf(entry("Zebra"), entry("émile"), entry("Eagle"), entry("ebony"))
        assertEquals(listOf("Eagle", "ebony", "émile", "Zebra"), labels(l, AlphabeticalOrder))
    }

    @Test fun tieBreaks() {
        val personal = entry("Same", comp = "p.b/.A")
        val work = entry("Same", comp = "p.a/.A", work = true)
        val comp2 = entry("Same", comp = "p.c/.A")
        val sorted = listOf(work, comp2, personal).sortedWith(AlphabeticalOrder)
        assertEquals(listOf(personal, comp2, work), sorted) // personal before work, then component
        // original label compared before profile
        val lower = entry("same", comp = "p.z/.A")
        assertEquals(listOf("Same", "same"), listOf(lower, personal).sortedWith(AlphabeticalOrder).map { it.label })
    }

    @Test fun mostUsedFirstWithAlphabeticalFallback() {
        val a = entry("Alpha"); val b = entry("Bravo"); val c = entry("Charlie"); val d = entry("Delta")
        val usage = mapOf(c.key to 3, d.key to 3, b.key to 1)
        assertEquals(listOf("Charlie", "Delta", "Bravo", "Alpha"), labels(listOf(a, b, c, d), mostUsedOrder(usage)))
        assertEquals(listOf("Alpha", "Bravo", "Charlie", "Delta"), labels(listOf(d, c, b, a), AlphabeticalOrder))
    }

    @Test fun listModelSectionsAndExtra() {
        val now = 10 * DAY_MS
        val e = listOf(entry("Zoom"), entry("1Pass"), entry("Éclair"), entry("Apple"), entry("Avocado", installed = now - 1000), entry("Old", installed = now - 5 * DAY_MS))
        val m = AppListBuilder.build(e, false, emptyMap(), now)
        assertEquals(listOf("#", "A", "E", "O", "Z"), m.sections.map { it.letter })
        assertEquals(listOf("1Pass"), listOf((m.rows[0] as AppRow).entry.label))
        assertEquals("#", (m.rows[0] as AppRow).marker)
        assertNull((m.rows[2] as AppRow).marker) // Avocado after Apple
        assertTrue(m.rows[m.extraRow] === SettingsRow)
        assertEquals(listOf("Avocado"), m.rows.drop(m.extraRow + 1).map { (it as NewAppRow).entry.label })
        assertEquals(StripItem.Favorites, m.stripItems.first())
        assertEquals(StripItem.More, m.stripItems.last())
        assertEquals(7, m.stripItems.size)
        assertEquals(m.extraRow, m.rowForStrip(6))
        assertEquals(0, m.rowForStrip(1))
        assertEquals(6, m.stripForRow(m.extraRow))
        assertEquals(2, m.stripForRow(2)) // Avocado is in section A
    }

    @Test fun newestFirstAndCapped() {
        val now = 100 * DAY_MS
        val e = (1..15).map { entry("App$it", installed = now - it * 1000L) }
        val m = AppListBuilder.build(e, false, emptyMap(), now)
        val extra = m.rows.drop(m.extraRow + 1).map { (it as NewAppRow).entry.label }
        assertEquals(10, extra.size)
        assertEquals("App1", extra.first())
    }

    @Test fun withoutRecentAppsTheEndHoldsOnlyTheSettingsEntry() {
        val now = 10 * DAY_MS
        val e = listOf(entry("Apple"), entry("Avocado", installed = now - 1000))
        val m = AppListBuilder.build(e, false, emptyMap(), now, recent = false)
        assertTrue(m.rows.last() === SettingsRow)
        assertEquals(m.extraRow, m.rows.size - 1)
        assertEquals(StripItem.More, m.stripItems.last())
        assertEquals(m.extraRow, m.rowForStrip(m.stripItems.size - 1))
        assertEquals(listOf("Apple", "Avocado"), m.rows.filterIsInstance<AppRow>().map { it.entry.label })
    }

    @Test fun usageMapKeyType() { assertEquals("0/x", EntryKey("x", 0).id) }
}

class FavoritesLogicTest {
    private val day = DAY_MS
    private fun fav(e: dev.cleanroom.launcher.model.AppEntry, since: Long? = null) =
        dev.cleanroom.launcher.data.Fav(e.key, e.packageName, since)

    private fun rec(f: List<dev.cleanroom.launcher.data.Fav>, e: List<dev.cleanroom.launcher.model.AppEntry>, now: Long, ok: Set<Long> = setOf(0L, 10L)) =
        dev.cleanroom.launcher.data.FavoritesLogic.reconcile(f, e, ok, now)

    @Test fun unavailableIsRememberedThenRestoredInPlace() {
        val a = entry("A"); val b = entry("B"); val c = entry("C")
        val favs = listOf(fav(a), fav(b), fav(c))
        val gone = rec(favs, listOf(a, c), 1000)
        assertEquals(listOf(a.key, b.key, c.key), gone.map { it.key }) // slot kept
        assertEquals(1000L, gone[1].missingSince)
        val back = rec(gone, listOf(a, b, c), 5000)
        assertNull(back[1].missingSince)
        assertEquals(listOf(a.key, b.key, c.key), back.map { it.key })
    }

    @Test fun definitelyUninstalledIsDroppedAtOnce() {
        val a = entry("A"); val b = entry("B")
        val r = dev.cleanroom.launcher.data.FavoritesLogic.reconcile(listOf(fav(a), fav(b)), listOf(a), setOf(0L), 0) { pkg, _ -> pkg == b.packageName }
        assertEquals(listOf(a.key), r.map { it.key })
    }

    @Test fun discardedAfter14Days() {
        val a = entry("A"); val b = entry("B")
        val gone = rec(listOf(fav(a), fav(b)), listOf(a), 0)
        assertEquals(2, rec(gone, listOf(a), 14 * day).size)
        assertEquals(listOf(a.key), rec(gone, listOf(a), 14 * day + 1).map { it.key })
    }

    @Test fun failedProfileLeftUntouched() {
        val w = entry("W", work = true)
        val f = listOf(fav(w))
        assertEquals(f, rec(f, emptyList(), 10 * day, ok = setOf(0L)))
    }

    @Test fun movesToSingleRemainingActivity() {
        val old = entry("App", comp = "p/.Old")
        val new = entry("App", comp = "p/.New")
        val r = rec(listOf(fav(old)), listOf(new), 0)
        assertEquals(listOf(new.key), r.map { it.key })
    }

    /** Answer 021: it was dropped before. */
    @Test fun rememberedWhenSeveralActivitiesRemain() {
        val old = entry("App", comp = "p/.Old")
        val n1 = entry("App1", comp = "p/.N1"); val n2 = entry("App2", comp = "p/.N2")
        assertEquals(listOf(fav(old, 0)), rec(listOf(fav(old)), listOf(n1, n2), 0))
    }

    @Test fun workAndPersonalAreSeparateFavorites() {
        val p = entry("Same", comp = "p/.A"); val w = entry("Same", comp = "p/.A", work = true)
        val r = rec(listOf(fav(p), fav(w)), listOf(p, w), 0)
        assertEquals(2, r.size)
    }
}
