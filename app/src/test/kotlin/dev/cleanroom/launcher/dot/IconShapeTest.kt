package dev.cleanroom.launcher.dot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 027 A1, A2: what counts as a picture's shape, and how large it is drawn. */
class IconShapeTest {
    private val n = 200
    private fun picture(vararg parts: (Int, Int) -> Int) = IntArray(n * n) { i -> parts.maxOf { it(i % n, i / n) } }
    private fun rect(x0: Int, y0: Int, x1: Int, y1: Int, a: Int = 255) = { x: Int, y: Int -> if (x in x0 until x1 && y in y0 until y1) a else 0 }
    private fun disc(cx: Double, cy: Double, r: Double, a: Int = 255) = { x: Int, y: Int -> if (Math.hypot(x + .5 - cx, y + .5 - cy) <= r) a else 0 }
    private fun shape(vararg parts: (Int, Int) -> Int) = IconShape.measure(picture(*parts), n)

    @Test fun marginsDontCount() {
        val s = shape(rect(80, 90, 120, 110))!!
        assertEquals(0.2f, s.long, 0.001f); assertEquals(0.5f, s.middleX, 0.001f); assertEquals(0.5f, s.middleY, 0.001f)
        assertEquals(0.5f, s.fill, 0.001f)
    }

    @Test fun faintPartsDontCountButTheirReachIsKnown() {
        val s = shape(rect(80, 80, 120, 120), disc(100.0, 100.0, 90.0, 60))!!
        assertEquals(0.2f, s.long, 0.001f); assertEquals(0.45f, s.faint, 0.006f)
        // Below a tenth it doesn't matter where it ends.
        assertEquals(0.1f, shape(rect(80, 80, 120, 120), disc(100.0, 100.0, 90.0, 20))!!.faint, 0.001f)
        // Of the most opaque part, not of full opacity.
        assertEquals(0.9f, shape(rect(80, 80, 120, 120, 100), disc(100.0, 100.0, 90.0, 50))!!.long, 0.01f)
    }

    @Test fun strayPixels() {
        val stray = shape(rect(80, 80, 120, 120), rect(3, 3, 5, 5))!! // 4 of 40,000 pixels: 0.01 %
        assertEquals(0.2f, stray.long, 0.001f); assertTrue(stray.strays); assertEquals(0.1f, stray.faint, 0.001f)
        val gone = IconShape.strays(picture(rect(80, 80, 120, 120), rect(3, 3, 5, 5)), n)!!
        assertTrue(gone[3 * n + 3]); assertFalse(gone[100 * n + 100])
        // Large enough: a part of the shape.
        assertTrue(shape(rect(80, 80, 120, 120), rect(3, 3, 6, 6))!!.long > 0.5f)
        // Inside the bounds of the rest it is drawn as always.
        val inside = shape(rect(20, 20, 180, 24), rect(20, 176, 180, 180), rect(100, 100, 102, 102))!!
        assertFalse(inside.strays); assertNull(IconShape.strays(picture(rect(20, 20, 180, 24), rect(20, 176, 180, 180), rect(100, 100, 102, 102)), n))
        // Nothing but such spots: all count.
        val only = shape(rect(20, 20, 22, 22), rect(178, 178, 180, 180))!!
        assertEquals(0.8f, only.long, 0.001f); assertFalse(only.strays)
    }

    @Test fun emptyPictures() {
        assertNull(shape(rect(0, 0, 0, 0)))
        assertNull(shape(rect(90, 90, 114, 110)))
        assertNotNull(shape(rect(90, 90, 115, 110)))
    }

    @Test fun solidIconsAreSmaller() {
        val b = IconSize.BUTTON
        assertEquals(23f, b.length(shape(disc(100.0, 100.0, 90.0))!!.fill, false), 0.01f)
        assertEquals(23f, b.length(1f, false), 0.01f)
        assertEquals(24.25f, b.length(0.675f, false), 0.01f)
        assertEquals(25.5f, b.length(0.60f, false), 0.01f)
        assertEquals(25.5f, b.length(shape(rect(20, 80, 180, 107))!!.fill, false), 0.01f)
        assertEquals(25.5f, b.length(1f, true), 0.01f) // what the launcher colors itself
        assertEquals(18f, IconSize.MENU.length(1f, false), 0.01f); assertEquals(25f, IconSize.PICKER.length(1f, false), 0.01f)
    }

    @Test fun faintPartsStayNearTheMiddle() {
        val s = shape(rect(80, 80, 120, 120), disc(100.0, 100.0, 90.0, 60))!!
        val box = IconSize.BUTTON.box(s, false)
        assertEquals(16f, box * s.faint, 0.01f); assertTrue(box * s.long < 23f)
        // A solid shape alone isn't held back by its own edge.
        assertEquals(23f, IconSize.BUTTON.box(shape(rect(20, 20, 180, 180))!!, false) * 0.8f, 0.01f)
    }

    @Test fun theLaunchersOwnDrawings() {
        assertTrue(OwnArt.TABLE.isNotEmpty())
        for (s in OwnArt.TABLE.values) assertTrue(s.long > IconShape.EMPTY && s.long <= 1f && !s.strays)
    }
}
