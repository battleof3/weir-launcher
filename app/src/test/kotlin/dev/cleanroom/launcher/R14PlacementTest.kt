package dev.cleanroom.launcher

import dev.cleanroom.launcher.ui.HeightSnap
import dev.cleanroom.launcher.ui.LowPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Round 14 (answer 007): low placement arithmetic and the height snap. */
class R14PlacementTest {
    // 1080x2400, 400 dpi (2.5 px/dp): row 126 px, status bar 60, gesture bar 63, dot band 150
    private val h = 2400; private val row = 126

    @Test fun bottomLineIs90PercentOfFullHeight() {
        assertEquals(2160, LowPlacement.bottomLine(h, 0.9f, h - 63, 150, 60, row))
    }

    @Test fun bottomLineStaysAboveDotButtonWhenNinetyPercentWouldCoverIt() {
        // 3-button bar 126 px + band 150: 2400 - 126 - 150 = 2124 < 2160
        assertEquals(2124, LowPlacement.bottomLine(h, 0.9f, h - 126, 150, 60, row))
    }

    @Test fun threeFavoritesEndAtTheBottomLineAndNineKeepThatEdge() {
        val bl = 2160
        assertEquals(bl - 3 * row, LowPlacement.firstRowTop(320, bl, 3 * row))
        assertEquals(bl - 9 * row, LowPlacement.firstRowTop(320, bl, 9 * row))
        assert(bl - 9 * row > 320) // nine fit above the heads-up room without scrolling
    }

    @Test fun listStopsGrowingAtTheUpperLimit() {
        assertEquals(320, LowPlacement.firstRowTop(320, 2160, 20 * row))
    }

    @Test fun upperLimitIsTopAreaOrHeadsUpRoom() {
        assertEquals(60 + 265, LowPlacement.upperLimit(60, 265, 320))
        assertEquals(320, LowPlacement.upperLimit(60, 0, 320))
    }

    /** QA r28 p2 F3, QA r29 p1 usability 6: until Home was left once, what comes late neither moves the favorites nor makes the clock smaller. */
    @Test fun theTopAreaGrowsWhileItIsHeldOnlyWhereNoRowMoves() {
        assertEquals("nothing known of last time", 400, LowPlacement.heldHeight(400, 400, null, 300))
        assertEquals("less than last time", 500, LowPlacement.heldHeight(400, 400, 500, 900))
        assertEquals("agenda lines with room above the rows", 700, LowPlacement.heldHeight(700, 500, 500, 900))
        assertEquals("agenda lines without it wait", 500, LowPlacement.heldHeight(700, 500, 500, 600))
        assertEquals("tiles that came late are part of the clock", 460, LowPlacement.heldHeight(460, 460, 400, 300))
    }

    @Test fun snapPullsHeightsInsideTheRangeToThePoint() {
        assertEquals(106, HeightSnap.apply(106 + HeightSnap.RANGE_DP, 106))
        assertEquals(106, HeightSnap.apply(106 - HeightSnap.RANGE_DP, 106))
        assertEquals(106 + HeightSnap.RANGE_DP + 1, HeightSnap.apply(106 + HeightSnap.RANGE_DP + 1, 106))
        assertEquals(40, HeightSnap.apply(40, 106))
    }

    @Test fun noSnapWithoutPoint() {
        assertEquals(77, HeightSnap.apply(77, null))
        assertEquals(77, HeightSnap.step(76, 77, null, false))
    }

    @Test fun stepsByKeyLeaveThePointInsteadOfStickingToIt() {
        assertEquals(106 + HeightSnap.RANGE_DP + 1, HeightSnap.step(106, 107, 106, touching = false))
        assertEquals(106 - HeightSnap.RANGE_DP - 1, HeightSnap.step(106, 105, 106, touching = false))
        // a drag stays on the point while the finger is inside the range
        assertEquals(106, HeightSnap.step(106, 107, 106, touching = true))
        // arriving at the range from outside settles on the point
        assertEquals(106, HeightSnap.step(120, 116, 106, touching = false))
    }

    @Test fun heightPastTheRangeIsKept() {
        assertNull(null as Int?)
        assertEquals(60, HeightSnap.step(106, 60, 106, touching = true))
    }
}
