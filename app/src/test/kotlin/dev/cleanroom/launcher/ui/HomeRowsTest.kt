package dev.cleanroom.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tasks 020 A1 and B2, 026 A: the rows' measures, and the block of clock and favorites. */
class HomeRowsTest {
    private val r = HomeRows
    private val steps = UiScale.STEPS.map { it / UiScale.STEPS[UiScale.DEFAULT_STEP] }

    @Test fun rowsFollowTheSizeStep() {
        assertEquals(listOf(38, 42, 48, 54, 63), steps.map { Math.round(r.LIST_PITCH * it) })
        assertEquals(31f, CompactRows.ICON * UiScale.STEPS[UiScale.DEFAULT_STEP], 0.1f)
        assertEquals(r.SQUARE_TO_ICON, r.SQUARE / (CompactRows.ICON * UiScale.STEPS[UiScale.DEFAULT_STEP]), 0.001f)
    }

    /** 024 to 026 A1: a row's panel keeps 2 dp around its plate at every step without a smaller gap between panels. */
    @Test fun panelsEnclosePlatesAtEveryStep() {
        for (t in dev.cleanroom.launcher.theme.Themes.ALL) for (dark in listOf(false, true)) {
            val gap = dev.cleanroom.launcher.theme.HomeKit.rowGapDp(t.resolve(dark, null, null))
            for (f in UiScale.STEPS) {
                val row = r.LIST_PITCH * f / UiScale.STEPS[UiScale.DEFAULT_STEP]
                assertTrue("${t.id} $f", row - gap >= CompactRows.ICON * f * dev.cleanroom.launcher.theme.Plates.GROW + 4f)
            }
        }
    }

    // ---- the block, in dp on a screen 960 high; rows of 48 with an icon of 31
    private val b = BlockPlacement
    private val after = b.rowsAfter(24, 8, 16, null)
    private fun place(ink: Int, n: Int, least: Int = 88) = b.place(960, ink, after, n * 48, 856, least)

    @Test fun theBlockStartsAtAFifthWhileItFits() {
        for (n in 0..10) {
            val p = place(150, n)
            assertEquals(192, p.inkTop); assertEquals(192 + 150 + 16, p.firstRow) // 24 to the icon, 8 of it inside the row
        }
    }

    @Test fun thenHigherThenTheRowsScrollBelowIt() {
        val higher = place(150, 11)
        assertEquals(856, higher.firstRow + 11 * 48); assertTrue(higher.inkTop in 88..191)
        for (n in 13..20) { val p = place(150, n); assertEquals(88, p.inkTop); assertEquals(88 + 166, p.firstRow) }
        var last = 1000
        for (n in 1..20) { val p = place(150, n); assertTrue(p.inkTop <= last); last = p.inkTop }
    }

    @Test fun withoutContentTheFirstRowIsAtThreeTenths() {
        assertEquals(288, place(0, 5).firstRow)
        assertEquals(856 - 12 * 48, place(0, 12, least = 128).firstRow)
        assertEquals(128, place(0, 20, least = 128).firstRow)
    }

    @Test fun aPanelKeepsItsOwnDistance() {
        assertEquals(16, b.rowsAfter(24, 8, 16, 0)); assertEquals(28, b.rowsAfter(24, 8, 16, -12)) // the leather reaches 12 above the row
        assertEquals(16, b.rowsAfter(24, 8, 16, 1))
    }

    @Test fun onlyWhatIsDrawnInTheStripsColumnHoldsItDown() {
        val boxes = intArrayOf(100, 300, 90, /* the time at the far side */ 380, 420, 60, /* a line below */ 100, 384, 200)
        assertEquals(60, Ink.bottomBetween(boxes, 384f, 432f)); assertEquals(200, Ink.bottomBetween(boxes, 0f, 150f))
        assertEquals(0, Ink.bottomBetween(boxes, 0f, 48f)); assertEquals(200, Ink.bottomBetween(boxes, 380f, 432f))
    }
}
