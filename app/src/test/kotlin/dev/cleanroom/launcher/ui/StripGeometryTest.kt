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
    private val p0 = g.P0_REST_SIZES * rest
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

    @Test fun capIsAQuarterOfTheWidthFromTheOppositeEdge() {
        assertEquals(width * 0.75f, line + p(1000f), 0.001f)
        // Within the range the task gives for this screen.
        val dCap = (cap - p0) / g.FACTOR
        assertTrue(dCap > 189f && dCap < 275f)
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
        assertEquals(3.5f, g.reach(p0, p0, cap), 0f)
        assertEquals(7.5f, g.reach(cap, p0, cap), 0f)
        assertEquals(5.5f, g.reach((p0 + cap) / 2, p0, cap), 0.001f)
        // With the finger level with a letter: that many letters on each side are moved.
        assertEquals(3, (1..20).count { g.fall(it.toFloat(), 3.5f) > 0f })
        assertEquals(7, (1..20).count { g.fall(it.toFloat(), 7.5f) > 0f })
        // A screen too narrow for any growth keeps 02 §3's bulge.
        assertEquals(3.5f, g.reach(p0, p0, g.cap(40f, line, p0)), 0f)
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
        assertTrue(g.lean(-2f, cap, p0, cap, left = false) > 0f)
        assertTrue(g.lean(2f, cap, p0, cap, left = false) < 0f)
        assertEquals(-g.lean(-2f, cap, p0, cap, false), g.lean(-2f, cap, p0, cap, true), 0f)
        assertEquals(-g.lean(2f, cap, p0, cap, false), g.lean(2f, cap, p0, cap, true), 0f)
        assertEquals(0f, g.lean(0f, cap, p0, cap, false), 0f) // the peak
        assertEquals(0f, g.lean(7.5f, cap, p0, cap, false), 0f) // at rest
        assertEquals(0f, g.lean(-12f, p0, p0, cap, false), 0f)
    }

    @Test fun leanIsTwelveDegreesAtTheSteepestAndGentlerForSmallerBulges() {
        assertEquals(12f, -g.lean(3.75f, cap, p0, cap, false), 0.01f)
        var last = 0f
        for (d in listOf(0f, 25f, 60f, 120f, 300f)) {
            val largest = (1..800).maxOf { abs(g.lean(it / 100f, p(d), p0, cap, false)) }
            assertTrue(largest > last && largest <= 12.001f)
            last = largest
        }
        assertTrue(abs(g.lean(1.75f, p0, p0, cap, false)) < 3f)
    }

    /** Neighboring letters' boxes stay apart at every finger height, distance and number of items (band about 480 high). */
    @Test fun neighbouringLettersDoNotOverlap() {
        val gap = 4f
        for (items in listOf(3, 12, 20, 28)) for (d in listOf(0f, 25f, 60f, 120f, 200f, 300f)) {
            val slot = 480f / items
            val peak = ((slot - gap) / (0.72f * rest)).coerceIn(1.25f, 2f)
            val pk = p(d)
            val reach = g.reach(pk, p0, cap)
            var finger = 0f
            while (finger <= items) {
                val boxes = (0 until items).map { i ->
                    val slots = i + 0.5f - finger
                    val size = rest * (1f + (peak - 1f) * g.fall(slots, g.REACH_MIN))
                    val angle = Math.toRadians(g.lean(slots, pk, p0, cap, false).toDouble()).toFloat()
                    // A wide capital: 0.95 em by the cap height, turned.
                    Box(g.offset(slots, pk, reach), i * slot, size * 0.95f / 2, size * 0.72f / 2, angle)
                }
                for (i in 0 until items - 1) assertTrue("items=$items d=$d finger=$finger i=$i", apart(boxes[i], boxes[i + 1]))
                finger += 0.1f
            }
        }
    }

    private class Box(val x: Float, val y: Float, val hw: Float, val hh: Float, val a: Float)

    /** Separating axis test for two turned rectangles. */
    private fun apart(a: Box, b: Box): Boolean = listOf(a.a, a.a + 1.5708f, b.a, b.a + 1.5708f).any { axis ->
        fun radius(o: Box) = abs(cos(o.a - axis)) * o.hw + abs(sin(o.a - axis)) * o.hh
        abs((b.x - a.x) * cos(axis) + (b.y - a.y) * sin(axis)) > radius(a) + radius(b)
    }

    private fun place(d: Float, fingerY: Float = 600f): Pair<StripGeometry.Spot, Float> {
        val out = StripGeometry.Spot()
        val pk = p(d)
        g.indicator(out, line + pk, line + d, fingerY, width, 28f, 4f, 12f, 6f, 24f, 0f, 900f, line, pk, g.reach(pk, p0, cap) * 17f)
        return out to line + pk
    }

    @Test fun indicatorBesideTheLetterOnScreenAndClearOfTheFinger() {
        var d = 0f
        while (d <= 414f) {
            val (s, peakU) = place(d)
            val fingerU = line + d
            assertTrue(s.u + 28f <= width - 4f + 0.01f && s.u - 28f >= 0f)
            assertTrue("under the finger at $d", abs(s.u - fingerU) >= 28f + 24f - 0.01f || abs(s.y - 600f) >= 28f + 24f)
            // Level with the letter it stays on its center side; lifted, it is beyond the letters at that height.
            if (s.y == 600f) assertTrue(s.u - 28f >= peakU + 12f)
            else assertTrue(s.u - 28f >= line + g.offset(48f / (g.reach(p(d), p0, cap) * 17f), p(d), 1f) + 12f)
            if (d <= 180f) assertEquals(peakU + 12f + 6f + 28f, s.u, 0.001f)
            d += 1f
        }
    }

    @Test fun indicatorStaysOnScreenAtTheTop() {
        val (s, _) = place(400f, fingerY = 60f)
        assertTrue(s.y - 28f >= 0f && s.y > 60f)
    }
}
