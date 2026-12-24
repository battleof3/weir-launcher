package dev.cleanroom.launcher.ui.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Task 008 B: the pure rules of the clock layouts: the colon, today's steps and today's screen time. */
class ClockLogicTest {
    @Test fun aStoredDashboardIsGlance() { // answer 010: the layout's old name in settings written before round 23
        val g = dev.cleanroom.launcher.data.ClockLayout.GLANCE
        assertEquals(g, dev.cleanroom.launcher.data.ClockLayout.fromId("dashboard"))
        assertEquals(g, dev.cleanroom.launcher.data.ClockLayout.fromId("glance"))
        assertEquals("glance", g.id)
        assertEquals(dev.cleanroom.launcher.data.ClockLayout.STANDARD, dev.cleanroom.launcher.data.ClockLayout.fromId("something else"))
    }

    // UsageEvents.Event values (the android.jar of unit tests keeps constants).
    private val on = 15; private val off = 16; private val locked = 17; private val unlocked = 18
    private val min = 60_000L

    @Test fun separatorIsTheRunBetweenHoursAndMinutes() {
        assertEquals(2 to 3, ClockFormat.separator("12:30"))
        assertEquals(1 to 2, ClockFormat.separator("9:05 AM"))
        assertEquals(5 to 6, ClockFormat.separator("PM 12.30"))
        assertNull(ClockFormat.separator("12 Uhr"))
    }

    @Test fun aNewDayStartsAtTheCountersValueNow() {
        assertEquals(false to 5000L, StepSource.baseFor("100", "99", 3000, 5000))
        assertEquals(false to 5000L, StepSource.baseFor("100", null, null, 5000))
    }
    @Test fun theSameDayKeepsItsBase() = assertEquals(true to 3000L, StepSource.baseFor("100", "100", 3000, 5000))
    @Test fun aCounterBelowTheBaseMeansARestart() = assertEquals(false to 0L, StepSource.baseFor("100", "100", 3000, 40))
    @Test fun aDeviceStartedTodayCountsFromZero() {
        assertEquals(false to 0L, StepSource.baseFor("100", "100", 3000, 5000, bootedToday = true))
        assertEquals(true to 0L, StepSource.baseFor("100", "100", 0, 5000, bootedToday = true))
    }

    @Test fun screenTimeCountsOnlyOnAndUnlocked() {
        val e = listOf(10 * min to on, 11 * min to unlocked, 31 * min to off, 31 * min to locked)
        assertEquals(20 * min, ScreenTime.total(e, 0, 100 * min, interactiveNow = false, lockedNow = true))
    }
    @Test fun screenTimeRunsUntilNowWhileInUse() {
        assertEquals(40 * min, ScreenTime.total(listOf(60 * min to on, 60 * min to unlocked), 0, 100 * min, interactiveNow = true, lockedNow = false))
    }
    @Test fun screenTimeSinceMidnightWhenAlreadyInUse() {
        assertEquals(30 * min, ScreenTime.total(listOf(30 * min to off, 30 * min to locked), 0, 100 * min, interactiveNow = false, lockedNow = true))
        assertEquals(100 * min, ScreenTime.total(emptyList(), 0, 100 * min, interactiveNow = true, lockedNow = false))
        assertEquals(0L, ScreenTime.total(emptyList(), 0, 100 * min, interactiveNow = false, lockedNow = true))
    }
    @Test fun screenTimeWithoutALockScreen() {
        val e = listOf(10 * min to on, 20 * min to off, 50 * min to on)
        assertEquals(60 * min, ScreenTime.total(e, 0, 100 * min, interactiveNow = true, lockedNow = false))
    }
}
