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
