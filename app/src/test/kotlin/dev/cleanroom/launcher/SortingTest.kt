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
        assertEquals(StripItem.Favourites, m.stripItems.first())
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

    @Test fun usageMapKeyType() { assertEquals("0/x", EntryKey("x", 0).id) }
}
