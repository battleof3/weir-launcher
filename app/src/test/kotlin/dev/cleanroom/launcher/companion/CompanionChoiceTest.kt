package dev.cleanroom.launcher.companion

import dev.cleanroom.launcher.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 025 D and E: the companion's switch and "Always use the same one" over what is stored. */
class CompanionChoiceTest {
    @Test fun theThreeStoredForms() {
        val off = Settings()
        assertFalse(CompanionChoice.on(off))
        assertEquals("own", CompanionChoice.turn(off, true).companion)
        val own = Settings(companion = "own")
        assertTrue(CompanionChoice.on(own)); assertFalse(CompanionChoice.same(own))
        val named = Settings(companion = "cat")
        assertTrue(CompanionChoice.on(named)); assertTrue(CompanionChoice.same(named))
    }

    @Test fun offKeepsTheChoice() {
        for (c in listOf("own", "cat")) {
            val s = Settings(companion = c)
            assertEquals("", CompanionChoice.turn(s, false).companion)
            assertEquals(c, CompanionChoice.turn(CompanionChoice.turn(s, false), true).companion)
        }
    }

    @Test fun theNameIsRemembered() {
        val first = CompanionChoice.always(Settings(companion = "own"), true, now = "sun")
        assertEquals("sun", first.companion)
        val moon = CompanionChoice.pick(first, "moon")
        val own = CompanionChoice.always(moon, false, "sun")
        assertEquals("own", own.companion)
        assertEquals("moon", CompanionChoice.always(own, true, "sun").companion)
        // One by name from 0.9.0, which stored nothing else.
        assertEquals("cat", CompanionChoice.always(CompanionChoice.always(Settings(companion = "cat"), false, "sun"), true, "sun").companion)
    }
}
