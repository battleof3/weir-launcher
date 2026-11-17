package dev.cleanroom.launcher

import dev.cleanroom.launcher.list.SectionPlacement
import org.junit.Assert.assertEquals
import org.junit.Test

class SectionPlacementTest {
    private val h = 100
    private val gap = 60
    private fun rows(n: Int) = IntArray(n) { h }
    /** gap above rows listed in [starts] (except row 0, which has none). */
    private fun gaps(n: Int, starts: List<Int>) = IntArray(n) { if (it in starts && it > 0) gap else 0 }

    @Test fun middleSectionHasFirstEntryCentred() {
        val n = 60; val starts = listOf(0, 10, 20, 30, 40, 50)
        val area = 1000
        val top = SectionPlacement.firstEntryTop(rows(n), gaps(n, starts), 30, area)
        assertEquals(area / 2 - h / 2, top)
    }

    @Test fun firstSectionStaysAtTop() {
        val n = 60; val starts = listOf(0, 10, 20)
        assertEquals(0, SectionPlacement.firstEntryTop(rows(n), gaps(n, starts), 0, 1000))
    }

    @Test fun sectionNearStartCannotReachCentre() {
        val n = 60; val starts = listOf(0, 3, 20)
        // entry 3 sits 3 rows + the 60 px gap below the top, above the centre (450): the list stays at its top
        assertEquals(360, SectionPlacement.firstEntryTop(rows(n), gaps(n, starts), 3, 1000))
    }

    @Test fun lastSectionIsShownBelowCentreWithListAtEnd() {
        val n = 30; val starts = listOf(0, 10, 20, 29)
        val g = gaps(n, starts); val area = 1000
        val total = n * h + g.sum()
        val top = SectionPlacement.firstEntryTop(rows(n), g, 29, area)
        // list at its end: the last row's bottom is the area's bottom
        assertEquals(area - h, top)
        assert(total > area)
    }

    @Test fun contentShorterThanAreaStaysAtTop() {
        val n = 5; val g = gaps(n, listOf(0, 2, 4))
        assertEquals(2 * h + gap, SectionPlacement.firstEntryTop(rows(n), g, 2, 2000) )
    }

    @Test fun layoutOffsetSubtractsGap() {
        val n = 60; val starts = listOf(0, 10, 20, 30, 40, 50); val g = gaps(n, starts)
        assertEquals(1000 / 2 - h / 2 - gap, SectionPlacement.layoutOffset(rows(n), g, 30, 1000))
    }

    @Test fun variableRowHeights() {
        val hs = intArrayOf(100, 100, 150, 100, 100, 100, 100, 100)
        val g = IntArray(8)
        // row 5 top in content = 550; centred in an area of 400 -> wanted 200 - 50 = 150; scroll 400; max = 850-400 = 450
        assertEquals(150, SectionPlacement.firstEntryTop(hs, g, 5, 400))
    }

    @Test fun sectionRanges() {
        val starts = listOf(0, 4, 9)
        assertEquals(0 until 4, SectionPlacement.sectionRange(starts, 14, 0))
        assertEquals(4 until 9, SectionPlacement.sectionRange(starts, 14, 4))
        assertEquals(9 until 14, SectionPlacement.sectionRange(starts, 14, 9))
    }
}
