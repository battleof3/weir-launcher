package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.FirstSeenStore
import dev.cleanroom.launcher.search.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FirstSeenStoreTest {
    private fun tmp() = File.createTempFile("seen", ".tsv").also { it.delete() }

    @Test fun firstRunIsOldThenNewEntriesGetTheirSeenTime() {
        val f = tmp()
        val s = FirstSeenStore(f)
        assertEquals(0L, s.timeFor("11|a/b", 1000)) // met before the profile was read live: old
        s.retainOnly(11, setOf("11|a/b"))
        s.save()
        val s2 = FirstSeenStore(f) // later run
        assertEquals(0L, s2.timeFor("11|a/b", 5000))
        assertEquals(5000L, s2.timeFor("11|c/d", 5000)) // installed while the launcher ran
        assertEquals(5000L, s2.timeFor("11|c/d", 9000)) // stays
        s2.save()
        assertEquals(5000L, FirstSeenStore(f).timeFor("11|c/d", 99999))
    }

    @Test fun removedEntryIsForgottenSoReinstallIsNew() {
        val f = tmp()
        FirstSeenStore(f).apply { timeFor("11|x/y", 1); retainOnly(11, setOf("11|x/y")); save() }
        val s = FirstSeenStore(f)
        s.timeFor("11|x/y", 10)
        s.retainOnly(11, emptySet())
        assertEquals(777L, s.timeFor("11|x/y", 777))
    }

    @Test fun otherProfilesAreUntouched() {
        val f = tmp()
        FirstSeenStore(f).apply { timeFor("11|x/y", 1); timeFor("12|x/y", 1); retainOnly(12, setOf("12|x/y")); save() }
        val s = FirstSeenStore(f)
        s.retainOnly(11, emptySet())
        assertEquals(0L, s.timeFor("12|x/y", 50))
    }
}
