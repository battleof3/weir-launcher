package dev.cleanroom.launcher.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 013 B. Lengths here are dp on the emulator: 432 wide, the line 18 from the edge, rest letters 11. */
class StripGeometryTest {
    private val g = StripGeometry
    private val width = 432f
    private val line = 18f
    private val rest = 11f
    private val c = g.COMPACT
    private val p0 = c.p0
    private val cap = g.cap(width, line, p0)

    private fun p(d: Float) = g.peakOffset(d, p0, cap)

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

    @Test fun distanceIsZeroOnTheLineAndTowardTheEdge() {
        assertEquals(0f, g.distance(line, line), 0f)
        assertEquals(0f, g.distance(2f, line), 0f)
        assertEquals(42f, g.distance(60f, line), 0f)
    }

    @Test fun startsAtP0WithoutAJumpAndOnlyGrows() {
        assertEquals(p0, p(0f), 0f)
        assertEquals(p0, p(-30f), 0f)
        assertEquals(p0 + 1.15f * 25f, p(25f), 0.001f)
        var last = p(0f)
        var d = 0.5f
        while (d < 500f) {
            val now = p(d)
            assertTrue(now >= last && now - last <= g.FACTOR * 0.5f + 0.001f)
            last = now; d += 0.5f
        }
    }

    // ---- task 020 C: both strip sizes on three widths
    private val widths = listOf(320f, 360f, 432f)
    private fun peak(shape: StripGeometry.Shape, w: Float, d: Float) = g.peakOffset(d, shape.p0, g.cap(w, shape.line, shape.p0))

    @Test fun capIs37PercentOfTheWidthFromTheStripsEdge() {
        for (w in widths) for (s in listOf(g.LARGER, g.COMPACT)) {
            assertEquals("$w", w * 0.37f, s.line + peak(s, w, 1000f), 0.01f)
            assertTrue(s.line + peak(s, w, 1000f) in w / 3f..w * 0.4f)
        }
    }

    @Test fun peakOffsetsOfT14AndT12() {
        for ((d, want) in listOf(0f to 72f, 30f to 106.5f, 60f to 131.8f, 120f to 131.8f, 250f to 131.8f)) assertEquals("d=$d", want, peak(g.LARGER, 432f, d), 0.1f)
        for ((d, want) in listOf(0f to 26.4f, 60f to 95.4f, 120f to 141.8f, 250f to 141.8f)) assertEquals("d=$d", want, peak(g.COMPACT, 432f, d), 0.1f)
        // Narrow screens: the larger bulge has less left to grow.
        assertEquals(90.4f, peak(g.LARGER, 320f, 60f), 0.1f)
        assertEquals(105.2f, peak(g.LARGER, 360f, 60f), 0.1f)
    }

    @Test fun largerReachesTenLettersThenFourteen() {
        for (w in widths) {
            val s = g.LARGER; val cp = g.cap(w, s.line, s.p0)
            fun moved(p: Float) = (1..28).count { g.fall(it.toFloat(), g.reach(p, s.p0, cp, s)) > 0f }
            assertEquals(10, moved(s.p0)); assertEquals(14, moved(cp))
            for (p in listOf(s.p0, cp)) { val r = g.reach(p, s.p0, cp, s); assertTrue(g.offset(r / 2, p, r) / p in 0.4f..0.6f) }
        }
    }

    @Test fun anglesFollowTheSettingAndStopAtIt() {
        for (w in widths) for (s in listOf(g.LARGER, g.COMPACT)) for (most in 0..24 step 2) {
            val cp = g.cap(w, s.line, s.p0)
            fun largest(d: Float) = (0..1500).maxOf { abs(g.lean(it / 100f, g.peakOffset(d, s.p0, cp), s.p0, cp, s, false, most.toFloat())) }
            assertEquals(most.toFloat(), largest(400f), 0.05f)
            for (d in listOf(0f, 10f, 30f, 60f, 120f)) assertTrue(largest(d) <= most + 0.001f)
            assertEquals(0f, g.lean(0f, cp, s.p0, cp, s, false, most.toFloat()), 0f)
        }
        // C7: at d = 60 on 432 dp, 12 degrees with the larger strip, about 10 with the compact one.
        fun at60(s: StripGeometry.Shape): Float { val cp = g.cap(432f, s.line, s.p0); return (0..1500).maxOf { abs(g.lean(it / 100f, g.peakOffset(60f, s.p0, cp), s.p0, cp, s, false, 12f)) } }
        assertEquals(12f, at60(g.LARGER), 0.05f); assertEquals(10f, at60(g.COMPACT), 1f)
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

    @Test fun leadOverTheFingerAlwaysGrowsBeforeTheCap() {
        var last = p(0f)
        var d = 1f
        while (p(d) < cap) {
            val lead = p(d) - d
            assertTrue(lead > last); last = lead; d += 1f
        }
    }

    @Test fun reachWidensFromThreeToSevenLettersEachSide() {
        assertEquals(3.5f, g.reach(p0, p0, cap, c), 0f)
        assertEquals(7.5f, g.reach(cap, p0, cap, c), 0f)
        assertEquals(5.5f, g.reach((p0 + cap) / 2, p0, cap, c), 0.001f)
        // With the finger level with a letter: that many letters on each side are moved.
        assertEquals(3, (1..20).count { g.fall(it.toFloat(), 3.5f) > 0f })
        assertEquals(7, (1..20).count { g.fall(it.toFloat(), 7.5f) > 0f })
        // A screen too narrow for any growth keeps 02 §3's bulge.
        assertEquals(3.5f, g.reach(p0, p0, g.cap(40f, line, p0), c), 0f)
    }

    @Test fun offsetAndSlopeFollowTheBell() {
        assertEquals(cap, g.offset(0f, cap, 7.5f), 0.001f)
        assertEquals(cap / 2, g.offset(3.75f, cap, 7.5f), 0.01f)
        assertEquals(0f, g.offset(7.5f, cap, 7.5f), 0f)
        for (at in listOf(0.5f, 2f, 3.75f, 6f)) {
            val numeric = (g.offset(at, cap, 7.5f) - g.offset(at + 0.001f, cap, 7.5f)) / 0.001f
            assertEquals(numeric, g.slope(at, cap, 7.5f), 0.5f)
        }
    }

    @Test fun leanSignsMirrorAndZeros() {
        // Right edge: above the peak clockwise (positive), below counterclockwise.
        assertTrue(g.lean(-2f, cap, p0, cap, c, false, 12f) > 0f)
        assertTrue(g.lean(2f, cap, p0, cap, c, false, 12f) < 0f)
        assertEquals(-g.lean(-2f, cap, p0, cap, c, false, 12f), g.lean(-2f, cap, p0, cap, c, true, 12f), 0f)
        assertEquals(-g.lean(2f, cap, p0, cap, c, false, 12f), g.lean(2f, cap, p0, cap, c, true, 12f), 0f)
        assertEquals(0f, g.lean(0f, cap, p0, cap, c, false, 12f), 0f) // the peak
        assertEquals(0f, g.lean(7.5f, cap, p0, cap, c, false, 12f), 0f) // at rest
        assertEquals(0f, g.lean(-12f, p0, p0, cap, c, false, 12f), 0f)
    }

    @Test fun leanIsTwelveDegreesAtTheSteepestAndGentlerForSmallerBulges() {
        assertEquals(12f, -g.lean(3.75f, cap, p0, cap, c, false, 12f), 0.01f)
        var last = 0f
        for (d in listOf(0f, 25f, 60f, 300f)) {
            val largest = (1..800).maxOf { abs(g.lean(it / 100f, p(d), p0, cap, c, false, 12f)) }
            assertTrue(largest > last && largest <= 12.001f)
            last = largest
        }
        assertEquals(4.8f, abs(g.lean(1.75f, p0, p0, cap, c, false, 12f)), 0.2f) // the smallest bulge, against the cap of task 020
    }

    /** Neighboring letters' boxes stay apart at every finger height, distance, strip size, pitch and angle up to the slider's end. */
    @Test fun neighboringLettersDoNotOverlap() {
        class Case(val shape: StripGeometry.Shape, val slot: Float, val letter: Float)
        val cases = listOf(Case(g.COMPACT, 13.3f, 11f), Case(g.COMPACT, 16f, 11f), Case(g.COMPACT, 40f, 11f),
            Case(g.LARGER, 18f, 16f), Case(g.LARGER, 15f, 13f), Case(g.LARGER, 14.1f, 12.1f), Case(g.LARGER, 23.5f, 20.9f), Case(g.LARGER, 12f, 11f))
        for (cs in cases) for (w in widths) for (d in listOf(0f, 25f, 60f, 300f)) {
            val s = cs.shape; val cp = g.cap(w, s.line, s.p0); val pk = g.peakOffset(d, s.p0, cp); val reach = g.reach(pk, s.p0, cp, s)
            val sp = StripGeometry.Spread().apply { set(cs.slot, g.CAP_HEIGHT * cs.letter, 1.5f, 14f * cs.letter / 11f) }
            for (step in 0..9) {
                val boxes = (-16..16).map { i ->
                    val rest = i + step / 10f - 0.45f; val slots = rest + sp.at(rest) / cs.slot
                    val size = cs.letter * g.scale(rest, sp.peak)
                    val angle = if (abs(rest) <= 0.5f) 0f else Math.toRadians(g.drawnLean(slots, pk, s.p0, cp, s, false, 24f, 1f).toDouble()).toFloat()
                    // A common capital: 0.66 em by the cap height, turned.
                    Box(-g.offset(slots, pk, reach), slots * cs.slot, size * 0.66f / 2, size * 0.72f / 2, angle)
                }
                for (i in 0 until boxes.size - 1) assertTrue("${cs.slot}/${cs.letter} w=$w d=$d step=$step i=${i - 16}", apart(boxes[i], boxes[i + 1]))
            }
        }
    }

    private class Box(val x: Float, val y: Float, val hw: Float, val hh: Float, val a: Float)

    /** Separating axis test for two turned rectangles. */
    private fun apart(a: Box, b: Box): Boolean = listOf(a.a, a.a + 1.5708f, b.a, b.a + 1.5708f).any { axis ->
        fun radius(o: Box) = abs(cos(o.a - axis)) * o.hw + abs(sin(o.a - axis)) * o.hh
        abs((b.x - a.x) * cos(axis) + (b.y - a.y) * sin(axis)) > radius(a) + radius(b)
    }

    /** C4: beside the letter whatever the finger does, above it (below near the top) only while the finger would cover it. */
    @Test fun indicatorKeepsItsPlaceAndMovesOutOfTheFingersWay() {
        for (w in widths) for (s in listOf(g.LARGER, g.COMPACT)) {
            var was = 0f; var lifted = 0; var d = 0f
            while (s.line + d <= w) {
                val peakU = s.line + peak(s, w, d); val u = g.indicatorU(peakU, 17f, 6f, 28f)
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
}
