package dev.cleanroom.launcher.agenda

import android.content.pm.ActivityInfo
import dev.cleanroom.launcher.agenda.CalendarStack.Plan
import org.junit.Assert.assertEquals
import org.junit.Test

/** Task 030 item 2: what goes beneath a day or an event, by what the calendar app declares. */
class CalendarStackTest {
    private val start = ScreenEntry("Start", "cal")
    private val day = ScreenEntry("Day", "cal")
    private fun plan(s: ScreenEntry?, v: ScreenEntry = day) = CalendarStack.plan(s, v)

    @Test fun separateEntries() {
        assertEquals(Plan.TOGETHER, plan(start))
        assertEquals("not opened again while on top, but the day is another entry", Plan.TOGETHER, plan(start.copy(launchMode = ActivityInfo.LAUNCH_SINGLE_TOP)))
        assertEquals("the day may pass the request on, with the start screen drawn behind it", Plan.IN_TURN, plan(start, day.copy(opaque = false)))
    }

    @Test fun oneEntryForAll() {
        assertEquals(Plan.IN_TURN, plan(start, start))
        assertEquals(Plan.ALONE, start.copy(launchMode = ActivityInfo.LAUNCH_SINGLE_TOP).let { plan(it, it) })
    }

    @Test fun whatClosesOthersIsNotOpened() {
        for (m in listOf(ActivityInfo.LAUNCH_SINGLE_TASK, ActivityInfo.LAUNCH_SINGLE_INSTANCE, ActivityInfo.LAUNCH_SINGLE_INSTANCE_PER_TASK)) assertEquals(Plan.ALONE, plan(start.copy(launchMode = m)))
        assertEquals(Plan.ALONE, plan(start.copy(clears = true)))
        assertEquals(Plan.ALONE, plan(start.copy(documentMode = ActivityInfo.DOCUMENT_LAUNCH_INTO_EXISTING)))
    }

    @Test fun oneCalendarInTheRecentApps() {
        assertEquals(Plan.ALONE, plan(start, day.copy(affinity = "other")))
        assertEquals(Plan.ALONE, plan(start, day.copy(launchMode = ActivityInfo.LAUNCH_SINGLE_INSTANCE)))
        assertEquals(Plan.ALONE, plan(start.copy(affinity = null), day.copy(affinity = null)))
    }

    @Test fun withoutAStartScreen() = assertEquals(Plan.ALONE, plan(null))
}
