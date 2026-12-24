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
        val m = mapOf(a.key.id to pick, work.key.id to IconPick.OWN, "0/x/.C" to IconPick("pack.b", "cal_", calendar = true))
        assertEquals(m, ChosenIconStore.decode(ChosenIconStore.encode(m).lines()))
        assertTrue(ChosenIconStore.decode(listOf("garbage", "a\tb\tc\td", "0/x/.C\tp\tbad name\td")).isEmpty())
    }

    @Test fun kept_whileOutOfReach_goneWithTheApp() {
        val m = mapOf(a.key.id to pick)
        assertEquals(m, ChosenIconStore.reconcile(m, listOf(a), setOf(0), here, never))
        assertEquals("disabled app", m, ChosenIconStore.reconcile(m, emptyList(), setOf(0), here, never))
        assertTrue("uninstalled app", ChosenIconStore.reconcile(m, emptyList(), setOf(0), here) { _, _ -> true }.isEmpty())
        assertEquals("profile not readable now", m, ChosenIconStore.reconcile(m, emptyList(), emptySet(), here) { _, _ -> true })
    }

    @Test fun workProfileHasItsOwn_andGoesWithIt() {
        val m = mapOf(a.key.id to pick, work.key.id to IconPick("pack.a", "ic_clock"))
        assertEquals(m, ChosenIconStore.reconcile(m, listOf(a, work), setOf(0, 10), here, never))
        assertEquals(setOf(a.key.id), ChosenIconStore.reconcile(m, listOf(a), setOf(0), { it == 10L }, never).keys)
    }

    @Test fun followsTheOnlyActivityAfterARename() {
        val old = EntryKey(a.key.component.replace(".Main", ".Old"), 0)
        assertEquals(mapOf(a.key.id to pick), ChosenIconStore.reconcile(mapOf(old.id to pick), listOf(a), setOf(0), here, never))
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
