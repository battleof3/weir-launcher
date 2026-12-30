package dev.cleanroom.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 025 M1: the weather's touch target. */
class TouchRoomTest {
    private val screen = Box(0, 0, 1080, 2400)
    private fun grow(d: Box, vararg n: Box) = TouchRoom.grow(d, screen, n.toList(), 120)

    @Test fun growsEvenlyWhereItIsFree() {
        assertEquals(Box(440, 990, 560, 1110), grow(Box(470, 1030, 530, 1070)))
        assertEquals("large enough: as it is", Box(400, 900, 600, 1100), grow(Box(400, 900, 600, 1100)))
    }

    @Test fun givesWayToOneSide() {
        assertEquals("a row right below", Box(440, 950, 560, 1070), grow(Box(470, 1030, 530, 1070), Box(0, 1070, 1080, 1190)))
        assertEquals("the screen's edge", Box(0, 990, 120, 1110), grow(Box(10, 1030, 70, 1070)))
        assertEquals("the item after it", Box(420, 990, 540, 1110), grow(Box(470, 1030, 530, 1070), Box(540, 1030, 700, 1070)))
    }

    @Test fun takesAllTheRoomThereIs() {
        val date = Box(0, 900, 1080, 1010); val row = Box(0, 1090, 1080, 1210)
        assertEquals(Box(440, 1010, 560, 1090), grow(Box(470, 1030, 530, 1070), date, row))
        assertEquals(Box(460, 990, 550, 1110), grow(Box(470, 1030, 530, 1070), Box(300, 1030, 460, 1070), Box(550, 1030, 700, 1070)))
    }

    @Test fun neverEntersANeighborAndHoldsWhatIsDrawn() {
        val r = java.util.Random(25)
        repeat(3000) {
            val x = 200 + r.nextInt(600); val y = 200 + r.nextInt(1500)
            val d = Box(x, y, x + 20 + r.nextInt(140), y + 20 + r.nextInt(140))
            val n = List(6) { val a = r.nextInt(1000); val b = r.nextInt(2000); Box(a, b, a + 20 + r.nextInt(500), b + 20 + r.nextInt(300)) }.filter { !it.meets(d) }
            val g = TouchRoom.grow(d, screen, n, 120)
            assertTrue(g.l <= d.l && g.t <= d.t && g.r >= d.r && g.b >= d.b)
            assertTrue(g.w <= maxOf(120, d.w) && g.h <= maxOf(120, d.h))
            for (o in n) assertFalse("$d in $n gives $g", g.meets(o))
        }
    }
}
