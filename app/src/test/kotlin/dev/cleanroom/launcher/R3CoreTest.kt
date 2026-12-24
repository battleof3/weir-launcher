package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.InstallTimes
import dev.cleanroom.launcher.search.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class InstallTimesTest {
    private fun tmp() = File.createTempFile("seen", ".tsv").also { it.delete() }

    @Test fun thePersonalProfileAlwaysUsesThePlatformTime() {
        val s = InstallTimes(tmp())
        assertEquals(1000L, s.timeFor("0|a/b", 1000, false, null, false, true, 9_000_000))
        // Enabled again, unsuspended, storage mounted again: in the list again, not new (answer 011 §1).
        assertEquals(1000L, s.timeFor("0|a/b", 1000, false, null, true, true, 9_000_000))
        // Uninstalled and installed again: the platform reports the new install.
        assertEquals(9_000_000L, s.timeFor("0|a/b", 9_000_000, false, 9_000_500, true, true, 9_001_000))
    }

    @Test fun aDecisionStoredByAnOlderVersionNoLongerMakesAReturningPersonalAppNew() {
        val f = tmp(); f.writeText("0|a/b\t8000000\n")
        assertEquals(1000L, InstallTimes(f).timeFor("0|a/b", 1000, false, null, false, true, 9_000_000))
    }

    @Test fun aWorkAppThatComesBackIsNotNew() {
        val s = InstallTimes(tmp())
        assertEquals(1000L, s.timeFor("11|a/b", 1000, true, null, false, true, 5_000))
        assertEquals(1000L, s.timeFor("11|a/b", 1000, true, null, true, true, 9_000_000))
        assertEquals(1000L, s.timeFor("11|a/b", 1000, true, 22_000, true, true, 9_000_000)) // a callback of long ago changes nothing
    }

    @Test fun lateInstallIntoTheWorkProfileUsesTheCallbackTimeAndIsRemembered() {
        val f = tmp()
        val s = InstallTimes(f)
        val now = 600_000L
        assertEquals(590_000L, s.timeFor("11|a/b", 1000, true, 590_000, true, true, now))
        s.save()
        assertEquals(590_000L, InstallTimes(f).timeFor("11|a/b", 1000, true, null, false)) // later run
        assertEquals(590_000L, s.timeFor("11|a/b", 1000, true, 590_000, true, true, 9_000_000)) // comes back much later
    }

    @Test fun reinstallIntoTheWorkProfileIsNewAlsoWhenTheListNeverShowedItGone() {
        val s = InstallTimes(tmp())
        s.timeFor("11|a/b", 0, true, 100_000, true, true, 100_100)
        assertEquals(500_000L, s.timeFor("11|a/b", 0, true, 500_000, false, true, 500_200))
    }

    @Test fun installsIntoBothProfilesAtOnceTieAtThePlatformTime() {
        val s = InstallTimes(tmp())
        val now = 1_000_000L
        val p = s.timeFor("0|e/f", 995_000, false, 996_000, true, true, now)
        val w = s.timeFor("11|e/f", 995_000, true, 997_000, true, true, now)
        assertEquals(995_000L, p); assertEquals(p, w)
    }

    @Test fun workOnlyAppsHaveNoPlatformTimeAndAreNewWhenTheyAppearForTheFirstTimeLater() {
        val f = tmp()
        val s = InstallTimes(f)
        assertEquals(0L, s.timeFor("11|w/a", 0, true, null, false, true, 5000)) // met on the first live read: old
        s.save()
        val s2 = InstallTimes(f)
        assertEquals(0L, s2.timeFor("11|w/a", 0, true, null, true, true, 9000)) // comes back: stays old
        assertEquals(9000L, s2.timeFor("11|w/b", 0, true, null, true, true, 9000)) // first seen later
        assertEquals(8000L, s2.timeFor("11|w/c", 0, true, 8000, true, true, 9500)) // the install callback's time
        assertEquals(9000L, s2.timeFor("11|w/b", 0, true, null, true, true, 99_999_999)) // stable
        assertEquals(0L, s2.timeFor("11|w/q", 0, true, null, false, false, 9000)) // quick path decides nothing
    }

    @Test fun decisionIsForgottenOnlyWhenThePackageIsGone() {
        val f = tmp()
        val s = InstallTimes(f)
        s.timeFor("11|x/y", 1, true, 900_000, true, true, 905_000)
        s.forgetGone(11, emptySet()) { false } // disabled, still installed
        assertEquals(900_000L, s.timeFor("11|x/y", 1, true, null, false))
        s.forgetGone(11, emptySet()) { it == "x" } // uninstalled
        assertEquals(1L, s.timeFor("11|x/y", 1, true, null, false))
    }

    @Test fun otherProfilesAreUntouched() {
        val s = InstallTimes(tmp())
        s.timeFor("12|x/y", 1, true, 900_000, true, true, 905_000)
        s.forgetGone(11, emptySet()) { true }
        assertEquals(900_000L, s.timeFor("12|x/y", 1, true, null, false))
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
