package dev.cleanroom.launcher.notif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmptyGuardTest {
    @Test fun anEmptyAnswerCountsOnlyWhenItStays() {
        val g = EmptyGuard()
        assertEquals(0L, g.check(false, 1000, 0))
        assertTrue(g.check(true, 2000, 0) > 0)
        assertTrue(g.check(true, 3400, 0) > 0)
        assertEquals(0L, g.check(true, 3500, 0))
        // A real answer in between starts over.
        assertTrue(g.check(true, 5000, 0) > 0); assertEquals(0L, g.check(false, 5300, 0)); assertTrue(g.check(true, 6600, 0) > 0)
    }

    @Test fun cutOffNeverCounts() {
        val g = EmptyGuard()
        assertTrue(g.check(true, 1000, 7000) > 0); assertTrue(g.check(true, 6900, 7000) > 0)
        assertEquals(0L, g.check(true, 7000, 7000))
    }
}
