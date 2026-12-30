package dev.cleanroom.launcher.icons

import dev.cleanroom.launcher.entry
import dev.cleanroom.launcher.list.AppListBuilder
import dev.cleanroom.launcher.model.EntryKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 013 A3 (what is kept, for how long, and what names a cached icon), A2 (search), task 012 E (hidden entries). */
class ChosenIconsTest {
    private val pick = IconPick("pack.a", "ic_mail")
    private val a = entry("Alpha"); private val work = entry("Alpha", work = true)
    private val never = { _: String, _: Long -> false }
    private val here = { _: Long -> false }

    @Test fun storedAndReadBack() {
        val m = ChosenIcons(mapOf(a.key.id to pick, work.key.id to IconPick.OWN, "0/x/.C" to IconPick("pack.b", "cal_", calendar = true)),
            mapOf(a.key.id to IconLoan("0/a/.Old", 77), "0/x/.C" to IconLoan("0/x/.D", 78, open = false)))
        assertEquals(m, ChosenIconStore.decode(ChosenIconStore.encode(m).lines()))
        assertTrue(ChosenIconStore.decode(listOf("garbage", "a\tb\tc\td", "0/x/.C\tp\tbad name\td", "loan\t0/x/.C\t0/x/.D\tlate\t1")) == ChosenIcons())
    }

    @Test fun kept_whileOutOfReach_goneWithTheApp() {
        val m = ChosenIcons(mapOf(a.key.id to pick))
        assertEquals(m, ChosenIconStore.reconcile(m, listOf(a), setOf(0), 5, here, never))
        assertEquals("disabled app", m, ChosenIconStore.reconcile(m, emptyList(), setOf(0), 5, here, never))
        assertTrue("uninstalled app", ChosenIconStore.reconcile(m, emptyList(), setOf(0), 5, here, { _, _ -> true }).picks.isEmpty())
        assertEquals("profile not readable now", m, ChosenIconStore.reconcile(m, emptyList(), emptySet(), 5, here, { _, _ -> true }))
    }

    @Test fun workProfileHasItsOwn_andGoesWithIt() {
        val m = ChosenIcons(mapOf(a.key.id to pick, work.key.id to IconPick("pack.a", "ic_clock")))
        assertEquals(m, ChosenIconStore.reconcile(m, listOf(a, work), setOf(0, 10), 5, here, never))
        assertEquals(setOf(a.key.id), ChosenIconStore.reconcile(m, listOf(a), setOf(0), 5, { it == 10L }, never).picks.keys)
    }

    private val one = entry("One", comp = "multi/.One"); private val two = entry("Two", comp = "multi/.Two"); private val three = entry("Three", comp = "multi/.Three")
    private val clock = IconPick("pack.a", "ic_clock")
    private fun rec(m: ChosenIcons, now: Long, vararg listed: dev.cleanroom.launcher.model.AppEntry, from: EntryKey? = null) =
        ChosenIconStore.reconcile(m, listed.toList(), setOf(0), now, here, never) { from }

    /** Answer 021: the only entry left shows the icon, and has none again when the other returns. */
    @Test fun lentToTheOnlyEntryLeft() {
        val m = ChosenIcons(mapOf(one.key.id to pick))
        assertEquals("two are left: neither has it", m, rec(m, 5, two, three))
        val lent = rec(m, 5, two)
        assertEquals(mapOf(one.key.id to pick, two.key.id to pick), lent.picks); assertEquals(1, lent.count)
        assertEquals("no change", lent, rec(lent, 6, two))
        assertEquals("another entry returns first", lent, rec(lent, 7, two, three))
        assertEquals("on to the next one", setOf(one.key.id, three.key.id), rec(lent, 7, three).picks.keys)
        assertEquals("the whole app away", lent, rec(lent, 7))
        assertEquals(m, rec(lent, 8, one, two, three))
    }

    @Test fun neitherChoiceIsLost() {
        val both = ChosenIcons(mapOf(one.key.id to pick, two.key.id to clock))
        assertEquals(both, rec(both, 5, two))
        val lent = rec(ChosenIcons(mapOf(one.key.id to pick)), 5, two)
        val changed = lent.with(two.key.id, clock)
        assertEquals(2, changed.count)
        assertEquals("chosen meanwhile", mapOf(one.key.id to pick, two.key.id to clock), rec(rec(changed, 6, two), 7, one, two).picks)
        val cleared = rec(lent.with(two.key.id, null), 6, two)
        assertEquals("cleared meanwhile: not lent again", setOf(one.key.id), cleared.picks.keys)
        assertEquals(ChosenIcons(mapOf(one.key.id to pick)), rec(cleared, 7, one, two))
    }

    /** Task 025 M2: the loan ends with the return, however long that takes; one that 0.9.0 forgot after 14 days can't be told from a choice. */
    @Test fun theLoanEndsAfterAnyTime() {
        val m = ChosenIcons(mapOf(one.key.id to pick))
        val lent = rec(m, 5, two)
        for (days in listOf(1, 13, 15, 75)) {
            val late = 5 + days * dev.cleanroom.launcher.list.DAY_MS
            assertEquals(m, rec(lent, late, one, two))
            val again = rec(ChosenIconStore.decode(ChosenIconStore.encode(lent).lines()), late, two) // the launcher was restarted meanwhile
            assertEquals(lent, again); assertEquals(1, again.count)
            assertEquals(m, rec(again, late + 1, one, two))
            assertEquals("chosen during the loan", setOf(one.key.id, two.key.id), rec(again.with(two.key.id, clock), late + 1, one, two).picks.keys)
        }
        val forgotten = lent.copy(loans = lent.loans.mapValues { it.value.copy(open = false) })
        assertEquals(ChosenIcons(mapOf(one.key.id to pick, two.key.id to pick)), rec(forgotten, 99, one, two))
    }

    @Test fun theFavoritesOwnIconGoesWithIt() {
        val m = ChosenIcons(mapOf(two.key.id to clock, one.key.id to pick))
        assertEquals(pick, rec(m, 5, three, from = one.key).picks[three.key.id])
        assertEquals(clock, rec(m, 5, three).picks[three.key.id])
        assertEquals(m, rec(rec(m, 5, three), 6, one, two, three))
    }

    private val plate = IconStyle.SYSTEM.plate
    private fun style(p: PickSet, line: Int = -1, dark: Boolean = true) = IconStyle(null, dark = dark, plate = plate.copy(line = line), picked = p)
    private val src = mapOf("pack.a" to PickSource("pack.a", "1.1", true))

    @Test fun withoutChoicesNothingChanges() {
        assertEquals("", style(PickSet.NONE).fullKey)
        assertEquals("", style(PickSet.NONE, dark = false).fullKey)
    }

    @Test fun keysFollowEverythingThatChangesTheLook() {
        val set = PickSet(mapOf(a.key.id to pick), src)
        val base = style(set)
        assertNotEquals("", base.fullKey)
        assertEquals("other entries keep their files", "", base.baseKey)
        val others = listOf(style(set, dark = false), style(set, line = 5), style(set.copy(sources = emptyMap())),
            style(set.copy(sources = mapOf("pack.a" to PickSource("pack.a", "2.2", true)))), style(set.copy(picks = mapOf(a.key.id to IconPick("pack.a", "ic_clock")))))
        for (o in others) assertNotEquals(base.fullKey, o.fullKey)
        assertNotEquals(base.entryKey(a.key, false), style(set, dark = false).entryKey(a.key, false))
    }

    @Test fun packGoneMeansNothingChosen() {
        assertNull(style(PickSet(mapOf(a.key.id to pick), emptyMap())).pickFor(a.key))
        assertEquals(IconPick.OWN, style(PickSet(mapOf(a.key.id to IconPick.OWN), emptyMap())).pickFor(a.key))
    }

    @Test fun calendarChoiceFollowsTheDate() {
        val c = IconPick("pack.a", "cal_", true)
        val s = PickSet(mapOf(a.key.id to c), src)
        assertNotEquals(IconStyle(null, day = 20260101, picked = s).entryKey(a.key, false), IconStyle(null, day = 20260102, picked = s).entryKey(a.key, false))
        assertEquals(IconStyle(null, day = 20260101, picked = PickSet(mapOf(a.key.id to pick), src)).fullKey, IconStyle(null, day = 20260102, picked = PickSet(mapOf(a.key.id to pick), src)).fullKey)
    }

    @Test fun searchFindsByReadableNameOnce() {
        val c = PackCatalog(listOf(PackCatalog.Section("New", listOf("mail_box", "_7zip")), PackCatalog.Section("Mail", listOf("mail_box", "mail"))), emptyMap())
        assertEquals("7zip", PackCatalog.readable("_7zip")); assertEquals("Mail box", PackCatalog.readable("mail_box"))
        assertEquals(listOf("mail_box", "mail"), c.search("MAIL"))
        assertEquals(listOf("mail_box"), c.search("mail_box"))
        assertEquals(3, c.count)
    }

    @Test fun hiddenEntriesLeaveListAndStrip() {
        val z = entry("Zeta")
        val now = 1_000_000L
        val m = AppListBuilder.build(listOf(a, z), false, emptyMap(), now) { it === z }
        assertEquals(1, m.rows.count { it is dev.cleanroom.launcher.list.AppRow })
        assertEquals(AppListBuilder.build(listOf(a), false, emptyMap(), now).stripItems.size, m.stripItems.size)
    }
}
