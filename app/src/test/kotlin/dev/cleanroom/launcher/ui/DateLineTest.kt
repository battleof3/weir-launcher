package dev.cleanroom.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** QA r37 part B: Standard's date is never cut off; letters get smaller where its short form doesn't fit either. */
class DateLineTest {
    /** A line of 11 letters, each a little more than half its size wide. */
    private fun wide(size: Float) = size * 11 * 0.55f

    @Test fun aLineThatFitsKeepsItsSize() = assertEquals(19f, DateTextView.shrunk(19f, 200f, ::wide), 0f)

    @Test fun aLineTooWideShrinksUntilItFits() {
        for (room in listOf(60f, 80f, 100f, 114f)) {
            val s = DateTextView.shrunk(19f, room, ::wide)
            assertTrue("$room", wide(s) <= room && wide(s) > room * 0.95f)
        }
    }

    /** Letter spacing and rounding make the width not quite proportional. */
    @Test fun alsoWithAWidthThatDoesNotFollowTheSize() {
        val s = DateTextView.shrunk(38f, 120f) { wide(it) + 14f }
        assertTrue(wide(s) + 14f <= 120f)
    }

    @Test fun neverSmallerThanTheLeast() = assertEquals(19f * DateTextView.LEAST, DateTextView.shrunk(19f, 1f, ::wide), 0.01f)

    /** Android 14's curve for a large system font: 9 sp are 45 px here, 8 sp nearly as many. In px the line gets as small as it has to (clock "15:27" at 140%). */
    @Test fun inPixelsALittleTooWideStillFits() { val px = DateTextView.shrunk(45f, 499f) { it * 508f / 45f }; assertTrue(px * 508f / 45f <= 499f); assertTrue(px > 43f) }
}
