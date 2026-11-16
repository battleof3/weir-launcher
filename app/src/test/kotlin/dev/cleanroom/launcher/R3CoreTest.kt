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

class SearchStackTest {
    private fun h(s: Section) = SearchItem.Header(s)
    private fun m(t: String) = SearchItem.Message(t)
    private fun web() = SearchItem.WebRow("q", WebEngine.entries.first { it != WebEngine.OFF }, true)

    @Test fun sectionsAreReversedSoTheyReadTopDownAndAppsStayFirst() {
        fun r(n: String) = SearchItem.Result(dev.cleanroom.launcher.model.AppEntry(dev.cleanroom.launcher.model.EntryKey("a/$n", 0), "a", n, false, 0, false, true, normalizer.normalize(n)), null)
        val a = r("a1"); val b = r("a2")
        val c1 = SearchItem.ShowMore(1); val c2 = SearchItem.ShowMore(2)
        val ch = h(Section.CONTACTS)
        val wh = h(Section.WEB); val w = web()
        val out = SearchStack.order(listOf(a, b, ch, c1, c2, wh, w))
        // adapter order, bottom to top: apps, contacts block reversed, web block reversed
        assertEquals(listOf(a, b, c2, c1, ch, w, wh), out)
    }

    @Test fun webBlockComesFirstWhenNoAppResult() {
        val wh = h(Section.WEB); val w = web()
        val ch = h(Section.CONTACTS); val c1 = SearchItem.ShowMore(1)
        val out = SearchStack.order(listOf(ch, c1, wh, w))
        assertEquals(listOf(w, wh, c1, ch), out)
    }

    @Test fun plainListIsUnchanged() {
        val l = listOf(m("x"), m("y"))
        assertEquals(l, SearchStack.order(l))
    }
}
