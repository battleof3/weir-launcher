package dev.cleanroom.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Answer 022: when a failure counts, what is remembered about it, and that one request never brings two panels. */
class QuickWayTest {
    private val hour = 3_600_000L
    private var stored: String? = null
    private var wall = 1_000 * hour
    private fun memory(build: String = "a;1") = QuickMemory(build, { wall }, { stored }, { stored = it })

    /** Home, the system and a clock. Each panel takes the focus [slow] or [fallbackSlow] ms after it was asked for; null: never. */
    private inner class Phone(var memory: QuickMemory = memory()) : QuickWay.Host {
        var t = 0L
        private val queue = ArrayList<Triple<Long, Int, () -> Unit>>()
        private var order = 0
        var slow: Long? = 100
        var fallbackSlow: Long? = 100
        var error = false
        var ordinary = 0; var fallbacks = 0
        val fallbackTimes = ArrayList<Long>()
        val log = ArrayList<String>()
        override var access = false
        override var resumed = true
        override var focused = true
        override var opened = 0
        var way = QuickWay(this, memory)
        override fun now() = t
        override fun after(ms: Long, run: () -> Unit) { queue += Triple(t + ms, order++, run) }
        override fun settled(run: () -> Unit) = after(0, run)
        override fun ordinary(failed: () -> Unit) { ordinary++; if (error) failed() else slow?.let { after(it) { panel() } } }
        override fun fallback() { fallbacks++; fallbackTimes += t; fallbackSlow?.let { after(it) { panel() } } }
        override fun log(text: String) { log += text }
        private fun panel() { if (focused) { focused = false; way.focusChanged(false) } }
        fun run(ms: Long) {
            val end = t + ms
            while (true) {
                val next = queue.filter { it.first <= end }.minWithOrNull(compareBy({ it.first }, { it.second })) ?: break
                queue.remove(next); t = maxOf(t, next.first); next.third()
            }
            t = end
        }
        fun close() { if (!focused) { focused = true; way.focusChanged(true) } }
        /** One request, and Home again 4 s later. */
        fun ask() { way.request(); run(4000); close() }
        fun restart() { memory = memory(); way = QuickWay(this, memory) }
        fun marked() { slow = null; ask(); ask(); assertTrue(memory.marked); slow = 100; ordinary = 0; fallbacks = 0; log.clear(); fallbackTimes.clear() }
    }

    @Test fun aSlowPanelWorked() {
        val p = Phone(); p.slow = 1400
        repeat(5) { p.ask() }
        assertEquals(5, p.ordinary); assertEquals(0, p.fallbacks); assertEquals(null, stored)
        assertTrue(p.log.none { it.startsWith("counted") })
    }

    @Test fun aBusyPhoneIsntCounted() {
        val p = Phone(); p.slow = null; p.fallbackSlow = 800
        repeat(5) { p.ask() }
        assertEquals(5, p.ordinary); assertEquals(5, p.fallbacks); assertEquals(null, stored)
        p.fallbackSlow = 501; repeat(3) { p.ask() }; assertEquals(null, stored)
        p.fallbackSlow = null; repeat(3) { p.ask() }; assertEquals(null, stored)
        p.fallbackSlow = 500; p.ask(); p.ask(); assertTrue(p.memory.marked)
    }

    @Test fun aSilentFailureCountsAndTheThirdDoesntWait() {
        val p = Phone(); p.slow = null
        p.ask(); assertEquals(listOf(1500L), p.fallbackTimes); assertFalse(p.memory.marked)
        p.ask(); assertTrue(p.memory.marked)
        val t = p.t; p.ask()
        assertEquals(t, p.fallbackTimes.last()); assertEquals(2, p.ordinary); assertEquals(3, p.fallbacks)
    }

    @Test fun anErrorCountsAtOnce() {
        val p = Phone(); p.error = true
        for (i in 1..3) { val t = p.t; p.ask(); assertEquals(t, p.fallbackTimes.last()); assertEquals(i, p.fallbacks); assertEquals(i >= 2, p.memory.marked) }
        assertEquals(2, p.ordinary)
    }

    @Test fun notInARowIsNoMark() {
        val p = Phone()
        repeat(4) { p.slow = null; p.ask(); p.slow = 100; p.ask() }
        assertEquals(null, stored)
        // What wasn't counted doesn't break the row, and doesn't make it.
        p.slow = null; p.ask(); p.fallbackSlow = 900; p.ask(); assertFalse(p.memory.marked); p.fallbackSlow = 100; p.ask(); assertTrue(p.memory.marked)
    }

    @Test fun aFocusChangeThatHadArrivedIsTakenInFirst() {
        val p = Phone(); p.slow = 1500
        p.ask(); assertEquals(0, p.fallbacks); assertTrue(p.log.any { it.startsWith("worked") })
    }

    @Test fun somethingElseEndsTheWait() {
        val cases: List<Phone.() -> Unit> = listOf({ opened = 2 }, { opened = 2; way.look(); opened = 0 }, { way.elseOpened() }, { way.paused(); resumed = false }, { opened = 2; focused = false; way.focusChanged(false) })
        for (error in listOf(false, true)) for (c in cases) {
            val p = Phone(); p.slow = null
            if (error) p.ask() // one counted before stays one
            val fallbacks = p.fallbacks
            p.way.request(); p.run(500); p.c(); p.run(4000)
            assertEquals(fallbacks, p.fallbacks); assertFalse(p.memory.marked); assertTrue(p.log.last().startsWith("not counted"))
            p.opened = 0; p.resumed = true; p.close(); p.ask()
            assertEquals(error, p.memory.marked); p.memory.forget()
        }
    }

    @Test fun whatWasOpenAndClosesDoesntEndTheWait() {
        val p = Phone(); p.slow = null; p.opened = 6
        p.way.request(); p.opened = 2; p.run(700); p.way.look(); p.run(3000)
        assertEquals(1, p.fallbacks); p.close()
        p.opened = 6; p.way.request(); p.opened = 2; p.way.look(); p.opened = 6; p.run(4000)
        assertEquals("opened again", 1, p.fallbacks)
    }

    @Test fun askedAgainNothingIsAskedTwice() {
        val p = Phone(); p.slow = null
        p.way.request(); p.run(500); p.way.request(); p.run(1050); p.way.request(); p.run(3000)
        assertEquals(1, p.ordinary); assertEquals(listOf(1500L), p.fallbackTimes)
        p.close(); p.fallbackSlow = 900; p.way.request(); p.run(2100); p.way.request(); p.run(3000)
        assertEquals("while the fallback is on its way", 2, p.ordinary); assertEquals(2, p.fallbacks)
    }

    @Test fun anOldTimerDoesntEndANewWait() {
        val p = Phone(); p.slow = null
        p.way.request(); p.run(1000); p.way.elseOpened(); p.way.request(); p.run(1000); assertEquals(0, p.fallbacks)
        p.run(500); assertEquals(1, p.fallbacks)
    }

    @Test fun withoutAFocusNothingIsConcluded() {
        val p = Phone(); p.slow = null; p.focused = false
        repeat(3) { p.way.request(); p.run(4000) }
        assertEquals(3, p.ordinary); assertEquals(0, p.fallbacks); assertEquals(null, stored)
        p.way.request(); p.run(300); p.close(); p.run(4000)
        assertEquals("the focus came meanwhile and stayed", 1, p.fallbacks)
    }

    @Test fun theFirstRequestAfterAStartTriesAgain() {
        val p = Phone(); p.marked()
        p.ask(); assertEquals(0, p.ordinary); assertEquals(1, p.fallbacks)
        p.restart(); repeat(6) { p.ask() }
        assertEquals(6, p.ordinary); assertEquals(1, p.fallbacks); assertEquals(null, stored)
        assertEquals(1, p.log.count { it.startsWith("worked; a retry") })
    }

    @Test fun oneCountedRetryRenewsTheMark() {
        val p = Phone(); p.marked(); p.slow = null; p.restart()
        wall += hour; val before = stored
        p.ask(); assertEquals(1, p.ordinary); assertTrue(stored != before)
        p.ask(); assertEquals(1, p.ordinary)
    }

    @Test fun aRetryThatIsntCountedIsFollowedByAnother() {
        val p = Phone(); p.marked(); p.slow = null; p.fallbackSlow = 800; p.restart()
        p.ask(); p.ask(); assertEquals(2, p.ordinary); assertTrue(p.memory.marked)
        p.fallbackSlow = 100; p.ask(); p.ask(); assertEquals(3, p.ordinary)
    }

    @Test fun aDayLaterAndAClockSetBackTryAgain() {
        for (d in listOf(24 * hour, 25 * hour, -48 * hour, -1L)) {
            val p = Phone(); p.marked(); wall += d
            assertFalse(p.memory.recent); assertTrue(p.memory.marked)
            p.ask(); assertEquals(1, p.ordinary); assertEquals(0, p.fallbacks); assertEquals(null, stored)
        }
        val p = Phone(); p.marked(); wall += 24 * hour - 1
        assertTrue(p.memory.recent); p.ask(); assertEquals(0, p.ordinary)
    }

    @Test fun withTheAccessAMarkIsLeftAlone() {
        val p = Phone(); p.marked(); p.access = true; p.restart(); wall += 100 * hour
        repeat(3) { p.ask() }
        assertEquals(0, p.ordinary); assertEquals(3, p.fallbacks); assertTrue(p.log.none { "a retry" in it && "not a retry" !in it })
        p.access = false; p.ask(); assertEquals("the access was taken away", 1, p.ordinary)
    }

    @Test fun theMarkBelongsToOneSystemAndBadTextIsNone() {
        val p = Phone(); p.marked()
        assertTrue(memory().marked); assertTrue(memory().recent); assertFalse(memory("a;2").marked)
        val m = memory("a;2"); m.failed(); assertFalse(m.marked); m.failed(); assertTrue(m.marked)
        for (bad in listOf("", "x", "x;a;1", ";", "2")) { stored = bad; assertFalse(memory().marked); assertFalse(memory().recent) }
        stored = "${wall};a;1"; memory().age(25); assertFalse(memory().recent)
        memory().forget(); assertEquals(null, stored)
    }
}
