package dev.cleanroom.launcher.ui.clock

import org.junit.Assert.assertEquals
import org.junit.Test

/** QA r23 part 2: Glance's date may wrap after the weekday, never between the day and the month. */
class DateWrapTest {
    private fun glued(text: String, weekday: String): String {
        val b = StringBuilder(text)
        for (i in ClockFormat.gluedSpaces(text, weekday)) b.setCharAt(i, '_')
        return b.toString()
    }

    @Test fun dayAndMonthStayTogether() {
        assertEquals("Thursday, 24_December", glued("Thursday, 24 December", "Thursday"))
        assertEquals("Thursday, December_24", glued("Thursday, December 24", "Thursday"))
        assertEquals("THURSDAY, 24_DECEMBER", glued("THURSDAY, 24 DECEMBER", "Thursday"))
        assertEquals("jeudi 24_décembre", glued("jeudi 24 décembre", "jeudi"))
        assertEquals("a name in words, 24_x", glued("a name in words, 24 x", "a name in words"))
    }

    @Test fun otherOrdersStayAsTheyAre() {
        assertEquals("24 December, Thursday", glued("24 December, Thursday", "Thursday"))
        assertEquals("Thursday", glued("Thursday", "Thursday"))
        assertEquals("24 December", glued("24 December", ""))
    }
}
