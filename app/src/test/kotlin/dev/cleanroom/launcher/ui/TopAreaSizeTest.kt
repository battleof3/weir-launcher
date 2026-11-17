package dev.cleanroom.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TopAreaSizeTest {
    @Test fun nothingToTellForAnEmptySize() = assertEquals(0, TopArea.pxToDp(0, 2.5f))

    /** 810 x 210 px at 400 dpi are the 324 x 84 dp the clock widget got at once in round 8. */
    @Test fun roundsToDp() {
        assertEquals(324, TopArea.pxToDp(810, 2.5f))
        assertEquals(84, TopArea.pxToDp(210, 2.5f))
    }

    @Test fun aVisibleSizeIsNeverZeroDp() = assertEquals(1, TopArea.pxToDp(1, 2.5f))
}
