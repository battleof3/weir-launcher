package dev.cleanroom.launcher

import dev.cleanroom.launcher.list.SECTION_GAP_DP
import dev.cleanroom.launcher.list.SectionPlacement
import org.junit.Assert.assertEquals
import org.junit.Test

class SectionPlacementTest {
    private val h = 100
    private val gap = 60
    private fun rows(n: Int) = IntArray(n) { h }
    /** gap above rows listed in [starts] (except row 0, which has none). */
    private fun gaps(n: Int, starts: List<Int>) = IntArray(n) { if (it in starts && it > 0) gap else 0 }

    @Test fun middleSectionHasFirstEntryAtOneThird() {
        val n = 60; val starts = listOf(0, 10, 20, 30, 40, 50)
        val area = 1200
        val top = SectionPlacement.firstEntryTop(rows(n), gaps(n, starts), 30, area)
        assertEquals(400, top) // answer 009 §2: the entry's top at one third of the area
    }

    @Test fun firstSectionStaysAtTop() {
        val n = 60; val starts = listOf(0, 10, 20)
        assertEquals(0, SectionPlacement.firstEntryTop(rows(n), gaps(n, starts), 0, 1000))
    }

    @Test fun sectionNearStartCannotReachCenter() {
        val n = 60; val starts = listOf(0, 2, 20)
        // entry 2 sits 2 rows + the 60 px gap below the top, above the line (333): the list stays at its top
        assertEquals(260, SectionPlacement.firstEntryTop(rows(n), gaps(n, starts), 2, 1000))
    }

    @Test fun lastSectionIsShownBelowCenterWithListAtEnd() {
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
        assertEquals(1000 / 3 - gap, SectionPlacement.layoutOffset(rows(n), g, 30, 1000))
    }

    @Test fun variableRowHeights() {
        val hs = intArrayOf(100, 100, 150, 100, 100, 100, 100, 100)
        val g = IntArray(8)
        // row 5 top in content = 550; line in an area of 600 -> wanted 200; scroll 350; max = 850-600 = 250 -> clamped: 300
        assertEquals(300, SectionPlacement.firstEntryTop(hs, g, 5, 600))
        // row 3 top in content = 350; wanted 200; scroll 150
        assertEquals(200, SectionPlacement.firstEntryTop(hs, g, 3, 600))
    }

    @Test fun sectionRanges() {
        val starts = listOf(0, 4, 9)
        assertEquals(0 until 4, SectionPlacement.sectionRange(starts, 14, 0))
        assertEquals(4 until 9, SectionPlacement.sectionRange(starts, 14, 4))
        assertEquals(9 until 14, SectionPlacement.sectionRange(starts, 14, 9))
    }
}

class SectionPlacementR13Test {
    private val h = 100
    private val gap = 60
    private fun rows(n: Int) = IntArray(n) { h }
    private fun gaps(n: Int, starts: List<Int>) = IntArray(n) { if (it in starts && it > 0) gap else 0 }

    @Test fun moreMarkerIsAlwaysTheListAtItsEnd() {
        // 40 rows, the extra section (row 29 on) has 11 rows: long enough to be centered, but the more marker means the end.
        val n = 40; val g = gaps(n, listOf(0, 10, 20, 29)); val area = 1000
        val centered = SectionPlacement.firstEntryTop(rows(n), g, 29, area)
        val atEnd = SectionPlacement.firstEntryTop(rows(n), g, 29, area, toEnd = true)
        assertEquals(area / 3, centered)
        assertEquals(area - 11 * h, atEnd) // the last row ends at the area's bottom
        assertEquals(atEnd - gap, SectionPlacement.layoutOffset(rows(n), g, 29, area, toEnd = true))
    }

    @Test fun centerExtraMovesTheCenterDownWithoutChangingTheEnd() {
        val n = 60; val starts = listOf(0, 10, 20, 30, 40, 50); val g = gaps(n, starts)
        val plain = SectionPlacement.firstEntryTop(rows(n), g, 30, 1000)
        val extra = SectionPlacement.firstEntryTop(rows(n), g, 30, 1000, centerExtra = 140)
        assertEquals(plain + 47, extra) // (1000 + 140) / 3 = 380 vs 333
        assertEquals(SectionPlacement.firstEntryTop(rows(n), g, 59, 1000), SectionPlacement.firstEntryTop(rows(n), g, 59, 1000, centerExtra = 0))
    }
}

class StripIndexAfterTest {
    private fun items(vararg l: String) = listOf<dev.cleanroom.launcher.list.StripItem>(dev.cleanroom.launcher.list.StripItem.Favorites) +
        l.map { dev.cleanroom.launcher.list.StripItem.Letter(it) } + dev.cleanroom.launcher.list.StripItem.More

    @Test fun missingLetterLeadsToTheNextSection() {
        val it = items("A", "C", "M")
        assertEquals(2, dev.cleanroom.launcher.list.stripIndexAfter(it, dev.cleanroom.launcher.list.StripItem.Letter("B")))
        assertEquals(3, dev.cleanroom.launcher.list.stripIndexAfter(it, dev.cleanroom.launcher.list.StripItem.Letter("D")))
        assertEquals(1, dev.cleanroom.launcher.list.stripIndexAfter(it, dev.cleanroom.launcher.list.StripItem.Letter("#")))
    }

    @Test fun letterAfterTheLastSectionLeadsToTheMoreMarker() {
        val it = items("A", "C")
        assertEquals(3, dev.cleanroom.launcher.list.stripIndexAfter(it, dev.cleanroom.launcher.list.StripItem.Letter("Z")))
    }
}

class SectionPlacementR16Test {
    private val h = 100
    private fun rows(n: Int) = IntArray(n) { h }

    @Test fun firstLetterStaysAtTopEvenWhenItsEntryIsBelowTheLine() {
        val n = 60; val g = IntArray(n); g[10] = 50
        // row 10 sits at 1050, the line of a 1200 area is 400; stayTop keeps the list at its top
        assertEquals(1050, SectionPlacement.firstEntryTop(rows(n), g, 10, 1200, stayTop = true))
    }

    @Test fun lastLettersScrollToTheEnd() {
        val n = 60; val g = IntArray(n); g[50] = 50
        val area = 1200
        val total = n * h + g.sum()
        // alphabet ends at row 55 (rows 55.. are the extra section): the letter at row 50 has 5 rows below it, they fit under the line
        val top = SectionPlacement.firstEntryTop(rows(n), g, 50, area, alphaEnd = 55)
        assertEquals(50 * h + 50 - (total - area), top)
        // a letter with a long remainder is placed at the line
        assertEquals(400, SectionPlacement.firstEntryTop(rows(n), g, 20, area, alphaEnd = 55))
    }
}

class R20PlacementTest {
    private val h = 100
    private val gap = 60
    private fun rows(n: Int) = IntArray(n) { h }
    private fun gaps(n: Int, starts: List<Int>) = IntArray(n) { if (it in starts && it > 0) gap else 0 }

    @Test fun firstLetterAfterHashLeavesListAtTop() {
        // QA r17: several entries in the # section; the first letter (row 8) would scroll the list 45 px to reach the line.
        val n = 60; val starts = listOf(0, 8, 20, 40)
        val area = 1200
        val top = SectionPlacement.firstEntryTop(rows(n), gaps(n, starts), 8, area, stayTop = true)
        assertEquals(8 * h + gap, top)
    }

    @Test fun lastLettersKeepTheirSectionOnScreen() {
        // The list's end is further than the section's start: the section's first entry stops at the area's top, never above it.
        val n = 40; val starts = listOf(0, 5, 10)
        val area = 3000
        val top = SectionPlacement.firstEntryTop(rows(n), gaps(n, starts), 10, area, alphaEnd = 12)
        assert(top >= 0) { "top=$top" }
    }

    /** Answer 023: 32 dp as drawn at the default size step, in proportion at the others. */
    @Test fun theSpaceBetweenSectionsAtEverySizeStep() {
        val drawn = dev.cleanroom.launcher.ui.UiScale.STEPS.map { SECTION_GAP_DP * it }
        assertEquals(32f, drawn[dev.cleanroom.launcher.ui.UiScale.DEFAULT_STEP], 0.01f)
        assertEquals(25f, drawn.first(), 0.1f); assertEquals(41.7f, drawn.last(), 0.1f)
    }
}
