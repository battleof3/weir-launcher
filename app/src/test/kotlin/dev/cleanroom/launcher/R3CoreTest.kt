package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.InstallTimes
import dev.cleanroom.launcher.search.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class InstallTimesTest {
    private fun tmp() = File.createTempFile("seen", ".tsv").also { it.delete() }
    private val no: (String) -> Boolean = { false }

    @Test fun theOwnProfileAlwaysUsesThePlatformTime() {
        val s = InstallTimes(tmp())
        s.installed(0, "a", 5_000, 0)
        assertEquals(1000L, s.timeFor(0, "a", 1000, true))
        assertEquals(9_000_000L, s.timeFor(0, "a", 9_000_000, true)) // installed again: the platform reports the new install
    }

    @Test fun theFirstReadOfAnotherProfileListsNothingAsNew() {
        val s = InstallTimes(tmp())
        s.seen(11, mapOf("a" to 990L, "b" to 0L), 1000, no)
        assertEquals(0L, s.timeFor(11, "a", 990, false)); assertEquals(0L, s.timeFor(11, "b", 0, false))
    }

    @Test fun aPackageMetLaterIsNewFromThatReadAlsoWhenTheLauncherWasNotRunning() {
        val f = tmp()
        InstallTimes(f).apply { seen(11, mapOf("a" to 1L), 1000, no); save() }
        val s = InstallTimes(f) // the next start; "b" was installed in between, an old personal app
        s.seen(11, mapOf("a" to 1L, "b" to 5L), 9_000_000, no)
        assertEquals(9_000_000L, s.timeFor(11, "b", 5, false)); assertEquals(0L, s.timeFor(11, "a", 1, false))
        s.seen(11, mapOf("a" to 1L, "b" to 5L), 99_000_000, no)
        assertEquals(9_000_000L, s.timeFor(11, "b", 5, false)) // stays at the first time
    }

    @Test fun manyPackagesAtOnceAreNewToo() {
        val s = InstallTimes(tmp())
        s.seen(11, mapOf("a" to 0L), 1000, no)
        s.seen(11, (1..60).associate { "p$it" to 0L } + ("a" to 0L), 9000, no)
        assertEquals(9000L, s.timeFor(11, "p60", 0, false))
    }

    @Test fun aPackageThatComesBackKeepsItsTime() {
        val s = InstallTimes(tmp())
        s.seen(11, mapOf("a" to 0L, "b" to 0L), 1000, no)
        s.seen(11, mapOf("b" to 0L), 2000, no) // disabled: not listed, still installed
        s.seen(11, mapOf("a" to 0L, "b" to 0L), 9000, no)
        assertEquals(0L, s.timeFor(11, "a", 0, false))
    }

    @Test fun removedAndInstalledAgainIsNew() {
        val s = InstallTimes(tmp())
        s.seen(11, mapOf("a" to 0L, "b" to 0L), 1000, no)
        s.removed(11, "a") // the system's report
        s.seen(11, mapOf("b" to 0L), 2000) { it == "b" } // "b" is listed, so it is never asked about
        s.seen(11, mapOf("a" to 0L, "b" to 0L), 3000, no)
        assertEquals(3000L, s.timeFor(11, "a", 0, false)); assertEquals(0L, s.timeFor(11, "b", 0, false))
        s.seen(11, mapOf("a" to 0L), 4000) { it == "b" } // found gone by a read
        s.seen(11, mapOf("a" to 0L, "b" to 0L), 5000, no)
        assertEquals(5000L, s.timeFor(11, "b", 0, false))
    }

    @Test fun anInstallTheSystemReportsIsAlwaysNew() {
        val s = InstallTimes(tmp())
        s.installed(11, "a", 900, 0) // even before the profile's first read
        s.seen(11, mapOf("a" to 0L, "b" to 0L), 1000, no)
        assertEquals(900L, s.timeFor(11, "a", 0, false)); assertEquals(0L, s.timeFor(11, "b", 0, false))
        s.installed(11, "b", 7000, 0) // on record as old
        assertEquals(7000L, s.timeFor(11, "b", 0, false))
    }

    @Test fun installsIntoBothProfilesAtOnceTieAtThePlatformTime() {
        val s = InstallTimes(tmp())
        s.installed(11, "e", 997_000, 995_000)
        assertEquals(995_000L, s.timeFor(11, "e", 995_000, false))
    }

    @Test fun anEmptyReadChangesNothing() {
        val s = InstallTimes(tmp())
        s.seen(11, emptyMap(), 500) { true }
        s.seen(11, mapOf("a" to 0L), 1000, no) // still the first read
        assertEquals(0L, s.timeFor(11, "a", 0, false))
        s.seen(11, emptyMap(), 2000) { true }
        s.seen(11, mapOf("a" to 0L), 3000, no)
        assertEquals(0L, s.timeFor(11, "a", 0, false))
    }

    @Test fun profilesAreSeparateAndARemovedOneIsForgotten() {
        val s = InstallTimes(tmp())
        s.seen(11, mapOf("a" to 0L), 1000, no); s.seen(12, mapOf("a" to 0L), 1000, no)
        assertEquals(setOf(11L, 12L), s.profiles())
        s.forgetProfile(11)
        assertEquals(setOf(12L), s.profiles())
        s.seen(12, mapOf("a" to 0L, "b" to 0L), 2000, no)
        assertEquals(2000L, s.timeFor(12, "b", 0, false))
    }

    @Test fun theOlderFileKeepsItsTimesAndCallsNothingElseNew() {
        val f = tmp(); val old = tmp(); old.writeText("11|\t0\n11|a/b\t8000\n11|w/x\t0\n0|p/q\t7\n")
        val s = InstallTimes(f, old)
        s.seen(11, mapOf("a" to 0L, "w" to 0L, "n" to 0L), 9000, no)
        assertEquals(8000L, s.timeFor(11, "a", 0, false)); assertEquals(0L, s.timeFor(11, "w", 0, false)); assertEquals(0L, s.timeFor(11, "n", 0, false))
        s.save()
        assertFalse(old.exists())
        assertEquals(8000L, InstallTimes(f, old).timeFor(11, "a", 0, false))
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
