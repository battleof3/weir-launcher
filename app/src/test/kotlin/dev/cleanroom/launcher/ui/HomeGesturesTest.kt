package dev.cleanroom.launcher.ui

import dev.cleanroom.launcher.ui.DoubleTap.Area
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 024 B2 and B3: the quick settings' zone, what is remembered about the way to them, and the double tap. */
class HomeGesturesTest {
    private val d = DoubleTap(slop = 20f, near = 250f, betweenMs = 300, longPressMs = 400)
    private var t = 10_000L
    private fun tap(a: Area?, x: Float = 100f, y: Float = 100f, key: Any? = null, wait: Long = 100, hold: Long = 50, still: Boolean = true, since: Long = 1): Area? {
        t += wait; d.down(x, y, t, a, still, since)
        t += hold; return d.up(t, key)
    }

    @Test fun twoTapsInOneArea() {
        for (a in Area.entries) { assertNull(tap(a, wait = 5000)); assertEquals(a, tap(a)) }
        assertNull("a third tap begins anew", tap(Area.EDGE))
        assertEquals(Area.EDGE, tap(Area.EDGE))
    }

    @Test fun notAPair() {
        fun none(second: () -> Area?) { assertNull(tap(Area.EMPTY, wait = 5000)); assertNull(second()) }
        none { tap(Area.EMPTY, wait = 301) }
        none { tap(Area.EMPTY, x = 400f) }
        none { tap(Area.EMPTY, hold = 400) }
        none { tap(Area.EDGE) }
        none { tap(null) }
        assertNull(tap(Area.EMPTY, wait = 5000)); assertNull(tap(null)); assertNull("one of the three was outside", tap(Area.EMPTY))
        assertNull(tap(Area.EMPTY, wait = 5000, hold = 400)); assertNull("after a long press", tap(Area.EMPTY))
    }

    @Test fun movesAndSecondFingers() {
        tap(Area.EMPTY, wait = 5000)
        t += 100; d.down(100f, 100f, t, Area.EMPTY, true, 1); d.move(100f, 121f); assertNull(d.up(t + 50))
        assertNull("the swipe broke the pair", tap(Area.EMPTY))
        t += 5000; d.down(100f, 100f, t, Area.EMPTY, true, 1); d.other(); assertNull(d.up(t + 50)); t += 50
        assertNull(tap(Area.EMPTY))
    }

    @Test fun theStripNeedsTheSameEntryTwice() {
        assertNull(tap(Area.STRIP, key = "A", wait = 5000)); assertNull(tap(Area.STRIP, key = "B"))
        assertEquals("the second and the third agree", Area.STRIP, tap(Area.STRIP, key = "B"))
    }

    @Test fun aMovingListAndHomeJustShown() {
        assertNull(tap(Area.EMPTY, wait = 5000, still = false)); assertNull(tap(Area.EMPTY))
        t += 5000
        assertNull(tap(Area.EMPTY, since = t)); assertNull("the first came too soon", tap(Area.EMPTY, since = t - 150))
        assertNull(tap(Area.EMPTY, wait = 5000, since = t + 4700)); assertEquals(Area.EMPTY, tap(Area.EMPTY, since = 1))
        // The strip's own first tap moves the list or brings Home up.
        assertNull(tap(Area.STRIP, key = "A", wait = 5000)); assertEquals(Area.STRIP, tap(Area.STRIP, key = "A", still = false, since = t + 60))
        // Elsewhere Home must have been there before the first tap.
        assertNull(tap(Area.EMPTY, wait = 5000)); assertNull(tap(Area.EMPTY, since = t + 50))
    }

    @Test fun zoneIsTheOuter24Dp() {
        assertEquals(24f, QuickWay.ZONE_DP)
        assertTrue(QuickWay.inZone(1020f, 1080, false, 60f)); assertFalse(QuickWay.inZone(1019f, 1080, false, 60f))
        assertTrue(QuickWay.inZone(59f, 1080, true, 60f)); assertFalse(QuickWay.inZone(60f, 1080, true, 60f))
    }
}
