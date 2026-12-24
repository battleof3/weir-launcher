package dev.cleanroom.launcher

import dev.cleanroom.launcher.dot.DotAction
import dev.cleanroom.launcher.settings.TimeStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 014 A5 and B2: the hour controls of Day and night, and the flip action's id. */
class LightDarkControlsTest {
    private fun at(h: Int, m: Int) = h * 60 + m

    @Test fun hoursGoRoundTheDayAndKeepTheMinutes() {
        assertEquals(at(8, 0), TimeStep.step(at(7, 0), 1, 0, at(19, 0)))
        assertEquals(at(23, 30), TimeStep.step(at(0, 30), -1, 0, at(19, 0)))
        assertEquals(at(0, 30), TimeStep.step(at(23, 30), 1, 0, at(19, 0)))
    }

    @Test fun minutesGoByFiveWithinTheHour() {
        assertEquals(at(7, 5), TimeStep.step(at(7, 0), 0, 1, at(19, 0)))
        assertEquals(at(7, 55), TimeStep.step(at(7, 0), 0, -1, at(19, 0)))
        assertEquals(at(7, 0), TimeStep.step(at(7, 55), 0, 1, at(19, 0)))
        // A time between two steps (set by another route) goes to the neighboring step.
        assertEquals(at(7, 5), TimeStep.step(at(7, 3), 0, 1, at(19, 0)))
        assertEquals(at(7, 0), TimeStep.step(at(7, 3), 0, -1, at(19, 0)))
    }

    @Test fun theTwoTimesCannotBecomeTheSame() {
        assertNull(TimeStep.step(at(18, 0), 1, 0, at(19, 0)))
        assertNull(TimeStep.step(at(19, 5), 0, -1, at(19, 0)))
    }

    @Test fun flipIsABuiltInAction() {
        assertTrue(DotAction.Builtin.FLIP_LIGHT_DARK in DotAction.Builtin.ALL)
        assertEquals("builtin:flip_light_dark", DotAction.Builtin(DotAction.Builtin.FLIP_LIGHT_DARK).id)
    }
}
