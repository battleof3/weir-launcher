package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.InstallTimes
import dev.cleanroom.launcher.search.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class InstallTimesTest {
    private fun tmp() = File.createTempFile("seen", ".tsv").also { it.delete() }

    @Test fun platformTimeIsTheBaseForEveryProfileWhenNothingAppeared() {
        val s = InstallTimes(tmp())
        assertEquals(1000L, s.timeFor("11|a/b", 1000, null, false))
        assertEquals(1000L, s.timeFor("11|a/b", 1000, 777, false)) // a callback alone changes nothing
        assertEquals(1000L, s.timeFor("0|a/b", 1000, null, false))
    }

    @Test fun lateInstallIntoProfileUsesTheCallbackTimeAndIsRemembered() {
        val f = tmp()
        val s = InstallTimes(f)
        val now = 600_000L
        assertEquals(590_000L, s.timeFor("11|a/b", 1000, 590_000, true, true, now))
        s.save()
        assertEquals(590_000L, InstallTimes(f).timeFor("11|a/b", 1000, null, false)) // later run
        assertEquals(1000L, s.timeFor("11|c/d", 1000, 590_000, false, true, now)) // already in the list: an update, not an install
    }

    @Test fun installsIntoBothProfilesAtOnceTieAtThePlatformTime() {
        val s = InstallTimes(tmp())
        val now = 1_000_000L
        val p = s.timeFor("0|e/f", 995_000, 996_000, true, true, now)
        val w = s.timeFor("11|e/f", 995_000, 997_000, true, true, now)
        assertEquals(995_000L, p); assertEquals(p, w)
    }

    @Test fun becomingAvailableAgainCountsTheSameInBothProfilesAndIgnoresAStaleCallback() {
        val s = InstallTimes(tmp())
        // Earlier: the work copy was installed long ago (callback at 22_000), the personal one much earlier (platform time 1000).
        s.timeFor("11|a/b", 1000, 22_000, true, true, 22_500)
        s.timeFor("0|a/b", 1000, null, false)
        // Disabled and enabled again at 9_000_000: both copies appear in the list again.
        val now = 9_000_000L
        val w = s.timeFor("11|a/b", 1000, 22_000, true, true, now)
        val p = s.timeFor("0|a/b", 1000, null, true, true, now)
        assertEquals(now, w); assertEquals(now, p)
    }

    @Test fun workOnlyAppsHaveNoPlatformTimeAndAreNewWhenTheyAppearLater() {
        val f = tmp()
        val s = InstallTimes(f)
        assertEquals(0L, s.timeFor("11|w/a", 0, null, false, true, 5000)) // met on the first live read: old
        s.save()
        val s2 = InstallTimes(f)
        assertEquals(0L, s2.timeFor("11|w/a", 0, null, false, true, 9000)) // stays old
        assertEquals(9000L, s2.timeFor("11|w/b", 0, null, true, true, 9000)) // appeared later: seen now
        assertEquals(8000L, s2.timeFor("11|w/c", 0, 8000, true, true, 9500)) // install callback wins when fresh
        assertEquals(9000L, s2.timeFor("11|w/b", 0, null, false, true, 99999)) // stable
        assertEquals(0L, s2.timeFor("11|w/q", 0, null, false, false, 9000)) // quick path decides nothing
    }

    @Test fun decisionIsForgottenOnlyWhenThePackageIsGone() {
        val f = tmp()
        val s = InstallTimes(f)
        s.timeFor("11|x/y", 1, 900_000, true, true, 905_000)
        s.forgetGone(11, emptySet()) { false } // disabled, still installed
        assertEquals(900_000L, s.timeFor("11|x/y", 1, null, false))
        s.forgetGone(11, emptySet()) { it == "x" } // uninstalled
        assertEquals(1L, s.timeFor("11|x/y", 1, 900_000, false))
    }

    @Test fun otherProfilesAreUntouched() {
        val s = InstallTimes(tmp())
        s.timeFor("12|x/y", 1, 900_000, true, true, 905_000)
        s.forgetGone(11, emptySet()) { true }
        assertEquals(900_000L, s.timeFor("12|x/y", 1, null, false))
    }
}

class NewlyInstalledOrderTest {
    @Test fun sameInstallTimeInBothProfilesListsPersonalBeforeWorkAndNewestFirst() {
        val now = 10 * dev.cleanroom.launcher.list.DAY_MS
        val t = now - 1000
        val l = listOf(
            entry("Beta", comp = "b/.M", work = true, installed = t), entry("Beta", comp = "b/.M", installed = t),
            entry("Alpha", comp = "a/.M", work = true, installed = t), entry("Alpha", comp = "a/.M", installed = t),
            entry("Newer", comp = "n/.M", work = true, installed = t + 500),
        )
        val m = dev.cleanroom.launcher.list.AppListBuilder.build(l, false, emptyMap(), now)
        val extra = m.rows.drop(m.extraRow + 1).map { (it as dev.cleanroom.launcher.list.NewAppRow).entry }
        assertEquals(listOf("Newer", "Alpha", "Alpha", "Beta", "Beta"), extra.map { it.label })
        assertEquals(listOf(true, false, true, false, true), extra.map { it.isWork })
    }
}

class InstallTimesArrivalOrderTest {
    @Test fun packagesEnabledMomentsApartKeepTheirOrderInTheExtraSection() {
        val f = File.createTempFile("seen", ".tsv").also { it.delete() }
        val s = InstallTimes(f)
        val now = 5_000_000L
        // "App 10" came back at +0 ms, "Maps" 800 ms later; both appear in the same read (same pass time).
        val app10 = s.timeFor("0|app10/.A", 1000, now - 800, true, true, now)
        val maps = s.timeFor("0|maps/.M", 1000, now - 0, true, true, now)
        assertTrue(maps > app10)
        val list = dev.cleanroom.launcher.list.AppListBuilder.build(
            listOf(entry("App 10", installed = app10), entry("Maps", installed = maps)), false, emptyMap(), now)
        val extra = list.rows.drop(list.extraRow + 1).map { (it as dev.cleanroom.launcher.list.NewAppRow).entry.label }
        assertEquals(listOf("Maps", "App 10"), extra)
    }
}
