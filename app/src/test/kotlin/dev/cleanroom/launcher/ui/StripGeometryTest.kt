package dev.cleanroom.launcher.ui

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The strip at rest, the room between its letters and the separate indicator; the bulge itself: [StripBulgeTest]. Lengths are dp. */
class StripGeometryTest {
    private val g = StripGeometry
    private val rest = 11f

    // ---- answer 015
    private val capRest = g.CAP_HEIGHT * rest

    private fun spread(slot: Float) = StripGeometry.Spread().apply { set(slot, capRest, 1.5f, 14f) }

    @Test fun lettersNeverTouchAndStayInOrder() {
        for (slot in listOf(10f, 11f, 12f, 13.3f, 15f, 20f, 40f)) {
            val m = spread(slot)
            assertEquals("slot $slot", 2f, m.peak, 0.1f)
            for (step in 0..200) for (grown in listOf(0.3f, 0.7f, 1f)) {
                val phase = step / 200f
                for (i in -14..13) {
                    fun mid(t: Float) = t * slot + m.at(t) * grown
                    fun size(t: Float) = capRest * (1f + (g.scale(t, m.peak) - 1f) * grown)
                    val a = i + phase; val b = a + 1f
                    val gap = mid(b) - mid(a) - (size(a) + size(b)) / 2f
                    assertTrue("slot $slot, between $a and $b grown $grown: $gap", gap >= 1f)
                }
            }
        }
    }

    @Test fun theMoveIsZeroAtTheFingerOutwardAndContinuous() {
        val m = spread(13.3f)
        assertEquals(0f, m.at(0f), 0f)
        var last = m.at(-20f); var t = -20f
        assertEquals(0f, last, 0f)
        while (t < 20f) {
            t += 0.01f
            val now = m.at(t)
            assertTrue("$t", abs(now - last) < 0.12f)
            assertTrue(if (t > 0f) now >= 0f else now <= 0.01f)
            assertEquals(-now, m.at(-t), 0.001f)
            last = now
        }
        assertEquals(0f, m.at(20f), 0f)
    }

    @Test fun fewLettersNeedNoRoom() { for (t in -5..5) assertEquals(0f, spread(30f).at(t.toFloat()), 0f) }

    @Test fun veryShortScreensGetTheLargestSizeThatFits() {
        val m = spread(8f)
        assertTrue(m.peak < 2f && m.peak > 1.4f)
        for (t in -100..100) assertTrue(abs(m.at(t / 10f)) <= 14f)
    }

    // ---- C3
    private fun band(n: Int, bottom: Float, height: Float, step: Float = 1f, content: Float = 0f, companion: Boolean = false, bar: Float = 24f) =
        StripGeometry.Band().also { g.band(it, n, bottom, height, 18f * step, 16f * step, 1f, bar, content, companion) }

    @Test fun aFullStripAtTheDefaultStepHasRoomBelowTheThirtyPercentLine() {
        val b = band(29, 840f, 960f)
        assertEquals(18f, b.pitch, 0f); assertEquals(16f, b.letter, 0f); assertEquals(318f, b.top, 0.01f)
        val few = band(10, 840f, 960f)
        assertEquals(18f, few.pitch, 0f); assertEquals(660f, few.top, 0.01f)
    }

    @Test fun theBandGivesWayInTheOrderOfC3() {
        // Less room above the line: the pitch first, down to 15.
        val a = band(29, 760f, 960f)
        assertEquals(288f, a.top, 0.01f); assertTrue(a.pitch in 15f..18f); assertEquals(a.pitch - 2f, a.letter, 0.001f)
        // Then past the line at 15.
        val b = band(29, 640f, 800f)
        assertEquals(15f, b.pitch, 0f); assertEquals(205f, b.top, 0.01f); assertEquals(13f, b.letter, 0f)
        // Then the pitch again, up to 8 below the bar, and below 13 the compact strip's letters.
        val c = band(29, 400f, 640f)
        assertEquals(32f, c.top, 0.01f); assertTrue(c.pitch < 13f); assertEquals(11f, c.letter, 0f)
        // Content in the column: 8 below it; with a companion 44 while the pitch stays at 15.
        assertEquals(308f, band(29, 700f, 960f, content = 300f).top, 0.01f)
        assertEquals(344f, band(29, 800f, 960f, content = 300f, companion = true).top, 0.01f)
        assertEquals(308f, band(29, 700f, 960f, content = 300f, companion = true).top, 0.01f)
        // The smallest step's own pitch is below 15 and doesn't shrink before the line is passed.
        val s = band(29, 640f, 960f, step = 0.9f / 1.15f)
        assertEquals(18f * 0.9f / 1.15f, s.pitch, 0.001f)
        for (n in 1..40) for (h in listOf(560f, 640f, 800f, 960f)) for (st in listOf(0.78f, 1f, 1.3f)) for (ct in listOf(0f, 200f, 330f)) {
            val x = band(n, h - 100f, h, st, ct); assertTrue(x.top >= 32f - 0.01f && (ct == 0f || x.top >= ct + 7.9f)); assertEquals(h - 100f, x.top + n * x.pitch, 0.01f)
        }
    }

    /** C4: beside the letter whatever the finger does, above it (below near the top) only while the finger would cover it. */
    @Test fun indicatorKeepsItsPlaceAndMovesOutOfTheFingersWay() {
        for (w in listOf(320f, 360f, 432f)) for (s in listOf(g.LARGER, g.COMPACT)) {
            val cap = maxOf(26f, w * StripTuning.TRAVEL_DEFAULT / 100f - s.line)
            var was = 0f; var lifted = 0; var d = 0f
            while (s.line + d <= w) {
                val peakU = s.line + minOf(cap, 26f + StripTuning.LEAD * d); val u = g.indicatorU(peakU, 17f, 6f, 28f)
                assertTrue(u + 28f <= w - 4f)
                was = g.indicatorLift(was, u, s.line + d, 600f, 28f, 24f, 24f)
                assertTrue("w=$w d=$d", kotlin.math.hypot(u - s.line - d, was) >= 52f - 0.01f)
                if (was != 0f) { lifted++; assertTrue(was < 0f) }
                d += 1f
            }
            assertTrue(lifted > 0); assertEquals(0f, g.indicatorLift(0f, 160f, s.line, 600f, 28f, 24f, 24f), 0f)
        }
    }

    @Test fun indicatorGoesBelowNearTheTopAndDoesNotFlicker() {
        val u = 180f
        assertTrue(g.indicatorLift(0f, u, u, 90f, 28f, 24f, 24f) > 0f)
        assertEquals(-52f, g.indicatorLift(-52f, u, u, 110f, 28f, 24f, 24f), 0f)
        assertEquals(52f, g.indicatorLift(52f, u, u, 110f, 28f, 24f, 24f), 0f)
        assertEquals(-52f, g.indicatorLift(-52f, u, u + 54f, 600f, 28f, 24f, 24f), 0f)
        assertEquals(0f, g.indicatorLift(0f, u, u + 54f, 600f, 28f, 24f, 24f), 0f)
        assertEquals(0f, g.indicatorLift(-52f, u, u + 58f, 600f, 28f, 24f, 24f), 0f)
    }

    @org.junit.Test fun `a held letter moves up only as far as the control needs`() {
        val foot = { i: Int -> i * 20f + 50f }
        org.junit.Assert.assertEquals(14, StripGeometry.clearItem(28, Float.MAX_VALUE, foot))
        org.junit.Assert.assertEquals(14, StripGeometry.clearItem(28, 330f, foot))
        org.junit.Assert.assertEquals(10, StripGeometry.clearItem(28, 250f, foot))
        org.junit.Assert.assertEquals(2, StripGeometry.clearItem(28, 0f, foot))
        org.junit.Assert.assertEquals(0, StripGeometry.clearItem(0, 0f, foot))
    }
}
