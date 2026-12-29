package dev.cleanroom.launcher.ui

import dev.cleanroom.launcher.ui.SwipeAwayRule.Way
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeAwayTest {
    private fun goes(way: Way, dx: Float, dy: Float, vx: Float = 0f, vy: Float = 0f) =
        SwipeAwayRule.goes(way, dx, dy, vx, vy, width = 300f, height = 60f, minFling = 200f)

    @Test fun `sideways or down, never up`() {
        assertEquals(Way.NONE, SwipeAwayRule.way(5f, 5f, 8f))
        assertEquals(Way.SIDE, SwipeAwayRule.way(-20f, 10f, 8f))
        assertEquals(Way.SIDE, SwipeAwayRule.way(20f, -10f, 8f))
        assertEquals(Way.DOWN, SwipeAwayRule.way(5f, 20f, 8f))
        assertEquals(Way.NONE, SwipeAwayRule.way(5f, -40f, 8f))
    }

    @Test fun `goes past a third, else springs back`() {
        assertTrue(goes(Way.SIDE, 101f, 0f)); assertTrue(goes(Way.SIDE, -101f, 0f))
        assertFalse(goes(Way.SIDE, 99f, 0f))
        assertTrue(goes(Way.DOWN, 0f, 21f)); assertFalse(goes(Way.DOWN, 0f, 19f))
        assertFalse(goes(Way.NONE, 0f, -50f))
    }

    @Test fun `a fling the way it was moved takes it, one back does not`() {
        assertTrue(goes(Way.SIDE, -30f, 0f, vx = -500f))
        assertFalse(goes(Way.SIDE, -30f, 0f, vx = 500f))
        assertTrue(goes(Way.DOWN, 0f, 10f, vy = 500f))
        assertFalse(goes(Way.DOWN, 0f, 10f, vy = -500f))
    }

    @Test fun `the time does not run under a finger and what was left goes on`() {
        val c = Countdown()
        assertEquals(2500L, c.start(1000, 2500))
        c.hold(2000); c.hold(2500) // a second look at the same finger changes nothing
        assertEquals(1500L, c.release(60_000))
        c.hold(60_500)
        assertEquals(1000L, c.release(90_000))
    }

    @Test fun `a message shown under a finger waits for it, a stopped one has no time`() {
        val c = Countdown()
        c.start(0, 2500); c.hold(100)
        assertNull(c.start(200, 4000))
        assertEquals(4000L, c.release(5000))
        assertNull(c.release(5000))
        c.stop(); c.hold(6000)
        assertNull(c.release(7000))
    }
}
