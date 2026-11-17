package dev.cleanroom.launcher.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AgendaFormatTest {
    private fun ev(b: Long, e: Long, allDay: Boolean = false) = AgendaEvent(1, b, e, allDay, "t", 1, 0)
    private fun local(y: Int, m: Int, d: Int, h: Int, min: Int) = Calendar.getInstance().apply { clear(); set(y, m, d, h, min) }.timeInMillis
    private fun utc(y: Int, m: Int, d: Int) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(y, m, d) }.timeInMillis

    @Test fun endedEventsAreNotCurrent() {
        val now = local(2026, 10, 17, 12, 0)
        assertFalse(AgendaFormat.isCurrent(ev(local(2026, 10, 17, 10, 0), local(2026, 10, 17, 11, 0)), now))
        assertTrue(AgendaFormat.isCurrent(ev(local(2026, 10, 17, 11, 30), local(2026, 10, 17, 12, 30)), now)) // in progress
        assertTrue(AgendaFormat.isCurrent(ev(local(2026, 10, 17, 13, 0), local(2026, 10, 17, 14, 0)), now))
    }

    @Test fun allDayEventCountsThroughItsLastDay() {
        val e = ev(utc(2026, 10, 17), utc(2026, 10, 18), allDay = true)
        assertTrue(AgendaFormat.isCurrent(e, local(2026, 10, 17, 23, 59)))
        assertFalse(AgendaFormat.isCurrent(e, local(2026, 10, 18, 0, 0)))
        assertEquals(AgendaFormat.dayStart(local(2026, 10, 17, 9, 0)), AgendaFormat.listDay(e, local(2026, 10, 17, 9, 0)))
    }

    @Test fun runningMultiDayEventIsListedUnderToday() {
        val now = local(2026, 10, 17, 12, 0)
        val e = ev(local(2026, 10, 16, 22, 0), local(2026, 10, 18, 2, 0))
        assertEquals(AgendaFormat.dayStart(now), AgendaFormat.listDay(e, now))
    }

    @Test fun rangeEndsAtMidnightOfTheLastDay() {
        val now = local(2026, 10, 17, 12, 0)
        assertEquals(local(2026, 10, 24, 0, 0), AgendaFormat.dayStart(now, 7))
        assertEquals(local(2026, 10, 18, 0, 0), AgendaFormat.dayStart(now, 1))
    }
}
