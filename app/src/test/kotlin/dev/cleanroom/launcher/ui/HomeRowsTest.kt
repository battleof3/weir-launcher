package dev.cleanroom.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 020 A1 and B2: the favorites' pitch for a screen, and the block of clock and favorites. */
class HomeRowsTest {
    private val r = HomeRows

    @Test fun ninePlainRowsFitOrThePitchShrinksTo50() {
        assertEquals(60f, r.pitchFor(960f, 24f, 24f), 0f)
        assertEquals(60f, r.pitchFor(800f, 24f, 24f), 0f)
        assertEquals(50f, r.pitchFor(640f, 24f, 48f), 0f)
        for (h in 560..1000 step 10) for (nav in listOf(16f, 24f, 48f)) {
            val p = r.pitchFor(h.toFloat(), 24f, nav)
            assertTrue(p in 50f..60f)
            if (p > 50f) assertTrue("$h", 128f + 9 * p <= h * 0.9f + 0.01f)
        }
    }

    // ---- the block, in dp on a screen 960 high; rows of 60 with an icon of 40
    private val b = BlockPlacement
    private val after = b.rowsAfter(24, 10, 16, null)
    private fun place(ink: Int, n: Int, least: Int = 88) = b.place(960, ink, after, n * 60, 856, least)

    @Test fun theBlockStartsAtAFifthWhileItFits() {
        for (n in 0..8) {
            val p = place(150, n)
            assertEquals(192, p.inkTop); assertEquals(192 + 150 + 14, p.firstRow) // 24 to the icon, 10 of it inside the row
        }
    }

    @Test fun thenHigherThenTheRowsScrollBelowIt() {
        val higher = place(150, 9)
        assertEquals(856, higher.firstRow + 9 * 60); assertTrue(higher.inkTop in 88..191)
        for (n in 11..20) { val p = place(150, n); assertEquals(88, p.inkTop); assertEquals(88 + 164, p.firstRow) }
        var last = 1000
        for (n in 1..20) { val p = place(150, n); assertTrue(p.inkTop <= last); last = p.inkTop }
    }

    @Test fun withoutContentTheFirstRowIsAtThreeTenths() {
        assertEquals(288, place(0, 5).firstRow)
        assertEquals(856 - 600, place(0, 10, least = 128).firstRow)
        assertEquals(128, place(0, 20, least = 128).firstRow)
    }

    @Test fun aPanelKeepsItsOwnDistance() {
        assertEquals(16, b.rowsAfter(24, 10, 16, 0)); assertEquals(28, b.rowsAfter(24, 10, 16, -12)) // the leather reaches 12 above the row
        assertEquals(15, b.rowsAfter(24, 10, 16, 1))
    }

    @Test fun onlyWhatIsDrawnInTheStripsColumnHoldsItDown() {
        val boxes = intArrayOf(100, 300, 90, /* the time at the far side */ 380, 420, 60, /* a line below */ 100, 384, 200)
        assertEquals(60, Ink.bottomBetween(boxes, 384f, 432f)); assertEquals(200, Ink.bottomBetween(boxes, 0f, 150f))
        assertEquals(0, Ink.bottomBetween(boxes, 0f, 48f)); assertEquals(200, Ink.bottomBetween(boxes, 380f, 432f))
    }
}
