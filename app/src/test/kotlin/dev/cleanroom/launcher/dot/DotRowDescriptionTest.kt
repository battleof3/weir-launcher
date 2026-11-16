package dev.cleanroom.launcher.dot

import org.junit.Assert.assertEquals
import org.junit.Test

class DotRowDescriptionTest {
    @Test fun assignedRowNamesTheAssignment() =
        assertEquals("Swipe up, Open Calendar", DotMenuPanel.rowDescription("Swipe up", "Open Calendar", "Not set"))

    @Test fun workAssignmentKeepsItsSuffix() =
        assertEquals("Tap, Clock, work profile", DotMenuPanel.rowDescription("Tap", "Clock, work profile", "Not set"))

    @Test fun unassignedOrBlankSaysNotSet() {
        assertEquals("Tap, Not set", DotMenuPanel.rowDescription("Tap", null, "Not set"))
        assertEquals("Tap, Not set", DotMenuPanel.rowDescription("Tap", " ", "Not set"))
    }
}
