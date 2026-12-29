package dev.cleanroom.launcher.ui

import dev.cleanroom.launcher.ui.WidgetFrame.Cells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 024 E2. */
class WidgetFrameTest {
    private val area = 1040 // 416 dp at density 2.5: a cell is 208 px
    private fun wish(w: Int, h: Int, wider: Boolean = false, target: Cells? = null) = WidgetFrame.Wish((w * 2.5f).toInt(), (h * 2.5f).toInt(), wider, target, 40, 40, 2.5f, 1040)

    @Test fun cellsAsTheGuideCountsThem() = assertEquals(listOf(1, 1, 2, 2, 3, 4, 5), listOf(20f, 40f, 41f, 110f, 180f, 250f, 320f).map(WidgetFrame::cells))

    @Test fun theWidthIsTheWholeAreaOnlyForOneThatCanBeMadeWider() {
        assertEquals(area, WidgetFrame.width(wish(110, 110, wider = true), area))
        assertEquals(416, WidgetFrame.width(wish(110, 110), area))
        assertEquals(area, WidgetFrame.width(wish(600, 110), area))
    }

    @Test fun aSquareIsNotSqueezed() {
        for (a in listOf(700, 750, 1040, 2000)) for (w in listOf(wish(110, 110), wish(110, 110, wider = true), wish(40, 40, target = Cells(3, 3)), wish(170, 110, target = Cells(2, 2)))) {
            val narrow = WidgetFrame.width(wish((w.minW / 2.5f).toInt(), (w.minH / 2.5f).toInt(), target = w.target), a)
            assertTrue("$a", WidgetFrame.height(w, a) >= narrow)
        }
    }

    @Test fun neverSmallerThanItsMinimumWithThePadding() {
        val w = wish(175, 175)
        assertTrue(WidgetFrame.width(w, 750) >= w.minW + w.padW && WidgetFrame.height(w, 750) >= w.minH + w.padH)
    }

    @Test fun theCellsItNamesCount() {
        assertEquals(208, WidgetFrame.height(wish(40, 40, target = Cells(4, 1)), area))
        assertEquals(832, WidgetFrame.width(wish(40, 40, target = Cells(4, 1)), area))
    }

    @Test fun theBlockHasTheSameDefaultSize() = assertEquals(WidgetFrame.width(wish(110, 110), area), WidgetFrame.width(wish(110, 110), 700))

    @Test fun aCellDoesNotGrowWithAWideScreen() = assertEquals(225f, WidgetFrame.cell(3000, 2.5f), 0f)
}
