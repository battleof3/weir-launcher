package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.InstallTimes
import dev.cleanroom.launcher.search.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class InstallTimesTest {
    private fun tmp() = File.createTempFile("seen", ".tsv").also { it.delete() }

    @Test fun platformTimeIsTheBaseForEveryProfileAndAvailabilityNeverChangesIt() {
        val s = InstallTimes(tmp())
        // Same call before and after a disable/enable cycle (nothing is derived from "now"): identical result.
        assertEquals(1000L, s.timeFor("11|a/b", 1000, null, false))
        assertEquals(1000L, s.timeFor("11|a/b", 1000, null, true))
        assertEquals(1000L, s.timeFor("0|a/b", 1000, null, false))
    }

    @Test fun lateInstallIntoProfileUsesTheCallbackTimeAndIsRemembered() {
        val f = tmp()
        val s = InstallTimes(f)
        assertEquals(500_000L, s.timeFor("11|a/b", 1000, 500_000, true))
        s.save()
        assertEquals(500_000L, InstallTimes(f).timeFor("11|a/b", 1000, null, false)) // later run
        assertEquals(1000L, s.timeFor("11|c/d", 1000, 500_000, false)) // already in the list: an update, not an install
        assertEquals(1000L, s.timeFor("11|e/f", 1000, 1000 + InstallTimes.LATE_MS, true)) // installs into both profiles: seconds apart
    }

    @Test fun workOnlyAppsHaveNoPlatformTimeAndCountFromTheirFirstSightingAfterTheBaseline() {
        val f = tmp()
        val s = InstallTimes(f)
        assertEquals(0L, s.timeFor("11|w/a", 0, null, false, true, 5000)) // met on the first live read: old
        s.markRead(11)
        s.save()
        val s2 = InstallTimes(f)
        assertEquals(0L, s2.timeFor("11|w/a", 0, null, false, true, 9000)) // stays old
        assertEquals(9000L, s2.timeFor("11|w/b", 0, null, true, true, 9000)) // appeared later: seen now
        assertEquals(8000L, s2.timeFor("11|w/c", 0, 8000, true, true, 9500)) // install callback wins
        assertEquals(9000L, s2.timeFor("11|w/b", 0, null, false, true, 99999)) // stable
        assertEquals(0L, s2.timeFor("11|w/q", 0, null, false, false, 9000)) // quick path decides nothing
    }

    @Test fun decisionIsForgottenOnlyWhenThePackageIsGone() {
        val f = tmp()
        val s = InstallTimes(f)
        s.timeFor("11|x/y", 1, 900_000, true)
        s.forgetGone(11, emptySet()) { false } // disabled, still installed
        assertEquals(900_000L, s.timeFor("11|x/y", 1, null, false))
        s.forgetGone(11, emptySet()) { it == "x" } // uninstalled
        assertEquals(1L, s.timeFor("11|x/y", 1, 900_000, false))
    }

    @Test fun otherProfilesAreUntouched() {
        val s = InstallTimes(tmp())
        s.timeFor("12|x/y", 1, 900_000, true)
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
