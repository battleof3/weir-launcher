package dev.cleanroom.launcher.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 031 B and C. */
class HomePullTest {
    private val far = 120f
    private fun opens(way: Float, speed: Float = 0f, farthest: Float = way) = HomePull.opens(way, farthest, speed, far)

    @Test fun homeFollowsOnTheCurve() {
        for ((d, s) in listOf(24f to 10f, 48f to 18f, 100f to 30f, 200f to 42f, 400f to 53f)) {
            assertEquals(s, HomePull.shift(d), 0.6f); assertEquals(-s, HomePull.shift(-d), 0.6f)
            assertEquals(d, HomePull.finger(HomePull.shift(d)), 0.05f)
        }
        assertEquals(0f, HomePull.shift(0f), 0f)
        assertTrue(HomePull.shift(100_000f) < HomePull.LIMIT)
        assertEquals("half the finger's speed at first", 0.5f, HomePull.shift(0.1f) / 0.1f, 0.01f)
    }

    @Test fun theFirstLineThatFitsDecides() {
        assertFalse("16 dp, however fast", opens(15f, 2000f)); assertTrue(opens(17f, 2000f))
        assertTrue("a flick", opens(60f, 325f)); assertFalse(opens(60f, 275f))
        assertFalse("on the way back", opens(170f, -325f, 180f)); assertTrue(opens(170f, -275f, 180f))
        assertFalse("more than a quarter back", opens(200f, 0f, 270f)); assertTrue(opens(200f, 0f, 264f))
        assertTrue("a flick forward after going back", opens(100f, 400f, 300f))
        assertTrue("an eighth of the screen", opens(120f)); assertFalse(opens(116f))
        assertFalse(opens(0f)); assertFalse(opens(-50f, -500f, 0f))
    }

    private fun speed(vararg at: Pair<Long, Float>) = TouchSpeed().apply { at.forEach { add(it.first, it.second) } }.now()

    @Test fun theSpeedIsThatOfTheTouchItself() {
        assertEquals("an even movement", 500f, speed(*(0L..100L step 8).map { it to it * 0.5f }.toTypedArray()), 0.5f)
        assertEquals("the lift repeats the last place", 500f, speed(*((0L..96L step 8).map { it to it * 0.5f } + (104L to 48f)).toTypedArray()), 0.5f)
        assertEquals("only down and up", 1000f, speed(0L to 0f, 80L to 80f), 0.5f)
        assertEquals("two moves", 1000f, speed(0L to 0f, 30L to 30f, 60L to 60f, 80L to 80f), 0.5f)
        assertEquals("a finger that has stopped", 0f, speed(0L to 0f, 40L to 200f, 300L to 200f), 0f)
        assertEquals("back at the end", -500f, speed(*((0L..200L step 10).map { it to it * 1f } + (1L..10L).map { 200 + it * 10 to 200f - it * 5f }).toTypedArray()), 1f)
        assertEquals(0f, speed(), 0f); assertEquals(0f, speed(5L to 3f), 0f); assertEquals(0f, speed(5L to 3f, 5L to 90f), 0f)
    }

    @Test fun aLongTouchKeepsItsLastPart() {
        val s = TouchSpeed()
        for (t in 0L..20_000L step 4) s.add(t, if (t < 19_000) 0f else (t - 19_000) * 0.3f)
        assertEquals(300f, s.now(), 1f)
    }
}
