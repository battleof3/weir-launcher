package dev.cleanroom.launcher.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 026 C1 and C2. Lengths are dp; the strip has all 29 entries. "Phone" is the emulator: 432 x 960. */
class StripBulgeTest {
    private val g = StripGeometry
    private val glyphs = listOf("★", "#") + ('A'..'Z').map { it.toString() } + "…"
    private val m = glyphs.indexOf("M")

    private class Screen(val name: String, val w: Float, val larger: Boolean, val slot: Float, val letter: Float, val bottom: Float)
    private val phone = Screen("larger", 432f, true, 18f, 16f, 836f)
    private val compact = Screen("compact", 432f, false, 15.7f, 11f, 836f)
    private val screens = listOf(compact, phone,
        Screen("larger 320", 320f, true, 16f, 14f, 587f), Screen("compact 320", 320f, false, 13f, 11f, 587f),
        Screen("larger 360x800", 360f, true, 15.9f, 13.9f, 676f), Screen("compact 360x800", 360f, false, 13.6f, 11f, 676f),
        Screen("larger 360x640", 360f, true, 15f, 13f, 492f), Screen("compact 360x640", 360f, false, 12.6f, 11f, 492f),
        Screen("largest step", 432f, true, 19.7f, 17.7f, 836f), Screen("smallest step", 432f, true, 14.1f, 12.1f, 836f))
    /** Every slider at both ends, alone and together, and the defaults. */
    private val sliders = listOf(29, 22, 75).flatMap { a -> listOf(26, 10, 90).map { a to it } }

    private fun strip(s: Screen, travel: Int = 29, distance: Int = 26, tilt: Int = 24, left: Boolean = false) = StripBulge().apply {
        dp = 1f; shape = if (s.larger) g.LARGER else g.COMPACT; width = s.w; slot = s.slot; letter = s.letter
        top = s.bottom - glyphs.size * s.slot
        this.travel = travel; this.distance = distance; this.tilt = tilt; this.left = left
        count(glyphs.size)
        for (i in glyphs.indices) { own[i] = StripTuning.fixed(glyphs[i]); size[i] = if (i == 0) 0.85f else 1f; half[i] = if (glyphs[i] in "MW") 0.45f else if (glyphs[i] == "I") 0.15f else 0.33f }
    }
    private fun StripBulge.at(item: Int, d: Float, grown: Float = 1f, off: Float = 0f) = apply { set(line + d, top + (item + 0.5f + off) * slot, grown) }
    private fun StripBulge.off(i: Int) = u[i] - line

    // ---- C1
    /** T9's table: offsets within 3 dp, heights within 2, of the letters above and below. */
    @Test fun theLettersStandAsInTheTable() {
        for ((s, rows) in listOf(compact to listOf(0f to listOf(26, 21, 10, 1, 0, 0), 71f to listOf(107, 95, 63, 27, 3, 0), 250f to listOf(107, 95, 63, 27, 3, 0)),
            phone to listOf(0f to listOf(26, 21, 10, 1, 0, 0), 71f to listOf(97, 85, 55, 22, 2, 0), 250f to listOf(97, 85, 55, 22, 2, 0)))) {
            val high = if (s.larger) listOf(0, 24, 45, 62, 78, 93) else listOf(0, 17, 33, 48, 63, 79)
            for ((d, want) in rows) for (left in listOf(false, true)) {
                val b = strip(s, left = left).at(m, d)
                for (k in 0..5) for (i in listOf(m - k, m + k)) {
                    assertEquals("${s.name} d=$d $k", want[k].toFloat(), b.off(i), 1.2f)
                    assertEquals("${s.name} d=$d $k", high[k].toFloat(), abs(b.y[i] - b.y[m]), 2f)
                }
            }
        }
    }

    @Test fun theLimitIsAShareOfTheWidth() {
        assertEquals(104f, strip(screens[4]).at(m, 250f).u[m], 1f); assertEquals(104f, strip(screens[5]).at(m, 250f).u[m], 1f)
        assertEquals(93f, strip(screens[2]).at(m, 250f).u[m], 1f); assertEquals(93f, strip(screens[3]).at(m, 250f).u[m], 1f)
        for (s in screens) for ((travel, distance) in sliders) {
            val b = strip(s, travel, distance); val room = s.w - 4f - 2 * 28f - 6f - 1f - s.letter // the indicator beside it
            assertEquals("${s.name} $travel $distance", maxOf(distance.toFloat(), minOf(s.w * travel / 100f, room) - b.line), b.at(m, 1000f).off(m), 0.01f)
            for (d in listOf(0f, 10f, 50f)) assertEquals(minOf(b.capNow(), distance + 1.15f * d), b.at(m, d).p, 0.001f)
        }
        val b = strip(compact, 22, 90); for (d in listOf(0f, 30f, 71f, 250f)) assertEquals(90f, b.at(m, d).p, 0f)
        assertEquals(71f, strip(compact).fullAt(), 1f)
    }

    @Test fun moreLettersBendFartherOut() {
        assertEquals(3.5f, strip(compact).at(m, 0f).reach, 0f); assertEquals(4.5f, strip(compact).at(m, 71f).reach, 0.02f)
        val b = strip(phone, 75).at(m, 100f); assertEquals(3.5f + 115f / 81f, b.reach, 0.001f)
    }

    @Test fun nothingOutsideTheBulgeMovesSideways() {
        for (s in screens) for (d in listOf(0f, 71f, 250f)) {
            val b = strip(s).at(m, d)
            for (i in glyphs.indices) {
                if (abs(i - m) >= b.reach) { assertEquals(0f, b.off(i), 0f); assertEquals(0f, b.angle[i], 0f) }
                assertEquals(b.top + (i + 0.5f) * s.slot + b.spread.at(b.slots(i)), b.y[i], 0.001f) // only the room of answer 015
            }
        }
    }

    /**
     * Nothing jumps: neither along the strip, nor on the way out, nor while it grows in. Where two wide letters have little
     * room, on a small screen, at a larger size or at the tilt's top end, one that turns upright can take up to 14 degrees of the other's at once.
     */
    @Test fun everyPlaceIsContinuous() {
        for (s in screens) for (tilt in listOf(24, 36)) {
            val b = strip(s, tilt = tilt)
            fun check(what: String, steps: Int, most: Float, turn: Float, put: (Int) -> Unit) {
                val u = FloatArray(b.n); val y = FloatArray(b.n); val a = FloatArray(b.n)
                for (k in 0..steps) {
                    put(k)
                    for (i in 0 until b.n) {
                        if (k > 0) {
                            assertTrue("${s.name} $what $k ${glyphs[i]}: ${b.u[i] - u[i]},${b.y[i] - y[i]}", abs(b.u[i] - u[i]) < most && abs(b.y[i] - y[i]) < most)
                            assertTrue("${s.name} $what $k ${glyphs[i]}: angle ${a[i]} to ${b.angle[i]}", abs(b.angle[i] - a[i]) <= turn)
                        }
                        u[i] = b.u[i]; y[i] = b.y[i]; a[i] = b.angle[i]
                    }
                }
            }
            for (d in listOf(0f, 60f, 250f)) check("along d=$d", 29 * 20, 4f, if (tilt == 24 && s.w == 432f && s.slot < 19f) 7f else 14f) { b.set(b.line + d, b.top + it * b.slot / 20f, 1f) }
            for (item in listOf(1, m, 26)) check("out at ${glyphs[item]}", 1200, 1f, 3f) { b.at(item, it / 4f) }
            for (item in listOf(1, m, 26)) check("in at ${glyphs[item]}", 100, 2f, 3f) { b.turned = it / 100f; b.at(item, 200f, it / 100f) }
        }
    }

    /** The indicator is whole on the screen, 4 dp clear of every letter as drawn, and not under the finger, whatever the sliders say. */
    @Test fun theIndicatorIsClearOfEveryLetter() {
        for (s in screens) for ((travel, distance) in sliders) for (item in listOf(0, 1, 3, m, 27, 28)) {
            val b = strip(s, travel, distance, 36); var was = 0f; var d = 0f
            while (b.line + d < s.w) {
                b.at(item, d); val f = b.top + (item + 0.5f) * b.slot; val u = g.indicatorU(b.line + b.p, b.letter + 1f, 6f, 28f)
                was = g.indicatorLift(was, u, b.line + d, f, 28f, 24f, 24f); val at = "${s.name} travel=$travel distance=$distance ${glyphs[item]} d=$d"
                assertTrue(at, u + 28f <= s.w && f + was - 28f >= 24f)
                assertTrue(at, hypot(u - b.line - d, was) >= 52f - 0.01f)
                for (i in glyphs.indices) {
                    val o = box(b, i); val dx = -u - o.x; val dy = f + was - o.y // in the letter's own axes
                    val x = abs(dx * cos(o.a) + dy * sin(o.a)) - o.hw; val y = abs(-dx * sin(o.a) + dy * cos(o.a)) - o.hh
                    assertTrue("$at: ${glyphs[i]} ${hypot(maxOf(x, 0f), maxOf(y, 0f))}", hypot(maxOf(x, 0f), maxOf(y, 0f)) >= 28f + 4f)
                }
                d += 3f
            }
        }
    }

    // ---- C2
    /** T9's last two rows, for the lowest and highest shares. */
    @Test fun theTiltsAreThoseOfTheTable() {
        for (s in listOf(compact, phone)) for ((d, want) in listOf(0f to listOf(0..0, 7..24, 6..24, 1..7, 0..0, 0..0), 71f to listOf(0..0, 7..24, 7..24, 6..24, 1..7, 0..0), 250f to listOf(0..0, 7..24, 7..24, 6..24, 1..7, 0..0)))
            for (r in listOf(-0.4f, 0f, 0.4f)) for (left in listOf(false, true)) {
                val b = strip(s, left = left); b.own.fill(r); b.at(m, d)
                for (k in 0..5) for (i in listOf(m - k, m + k)) {
                    val above = i < m
                    // r always turns the letter toward the finger or away from it, the same way on both sides.
                    val toward = b.angle[i] * (if (above) 1 else -1) * (if (left) -1 else 1)
                    assertTrue("${s.name} d=$d $k r=$r: $toward", toward in want[k].first - 1f..want[k].last.toFloat())
                }
            }
    }

    @Test fun theAngleIsTheTasksFormula() {
        val b = strip(compact).at(m, 71f); val i = m - 2
        val across = maxOf(b.line + 71f, b.line + b.p + 80f) - b.u[i]; val down = b.y[m] - b.y[i]
        assertEquals(24f * (0.75f * across / hypot(across, down) + StripTuning.fixed(glyphs[i])), b.angle[i], 0.6f)
        for (r in listOf(-0.4f, 0f, 0.4f)) for (across2 in listOf(0f, 30f, 300f)) for (down2 in listOf(-80f, -1f, 1f, 80f)) assertTrue(abs(StripBulge.lean(across2, down2, r)) <= 1f)
        assertEquals(1f, StripBulge.lean(100f, 1f, 0.4f), 0f)
    }

    /** T9b: over 1,000 passes the shares are spread evenly, and a sum never goes beyond the setting. */
    @Test fun sharesAreDrawnEvenly() {
        val random = kotlin.random.Random(7); val b = strip(compact); val tenths = IntArray(10); val seen = HashSet<Float>()
        val i = m - 2
        repeat(1000) {
            b.at(27, 71f); b.passes { StripTuning.own(random.nextFloat()) } // the bulge is elsewhere
            b.at(m, 71f); b.passes { StripTuning.own(random.nextFloat()) }; b.at(m, 71f)
            val r = b.own[i]; assertTrue(abs(r) <= 0.4f); tenths[((r + 0.4f) / 0.08f).toInt().coerceIn(0, 9)]++
            assertTrue(b.angle.all { abs(it) <= 24f }); seen += b.angle[i]
        }
        assertTrue(tenths.toList().toString(), tenths.all { it in 65..135 }); assertTrue("${seen.size}", seen.size >= 10)
    }

    @Test fun aShareStaysForOnePass() {
        var drawn = 0; val b = strip(compact); val i = m
        fun go(item: Float) { b.set(b.line, b.top + (item + 0.5f) * b.slot, 1f); b.passes { if (it == i) drawn++; 0.1f } }
        b.begin(false); go(m - 3f); assertEquals(1, drawn)
        repeat(5) { go(m - 3f); go(m + 2f) }; assertEquals("within the bulge", 1, drawn)
        go(m + 6f); go(m + 6f); assertEquals(1, drawn)
        go(m - 1f); assertEquals("reached again", 2, drawn)
        go(m + 9f); go(m - 9f); go(m + 9f); go(m + 0f); assertEquals("passed over between two frames, then reached", 3, drawn)
        b.begin(true); go(m + 0f); assertEquals("a new touch", 4, drawn)
    }

    /** A letter still leaning when the finger comes down again turns from there to its new angle. */
    @Test fun touchedAgainTheLettersTurnFromWhereTheyAre() {
        val b = strip(compact); val i = m - 2
        b.own.fill(0.4f); b.at(m, 71f); b.kept = 0.5f; b.at(m, 71f, grown = 0.5f); val was = b.angle[i]; assertTrue(was in 9f..13f)
        b.begin(true); b.own.fill(-0.4f); b.at(m, 71f, grown = 0.5f); assertEquals(was, b.angle[i], 0f)
        var last = was
        for (k in 1..20) { b.turned = k / 20f; b.at(m, 71f, grown = 0.5f + k / 40f); assertTrue(abs(b.angle[i] - last) <= 2f); last = b.angle[i] }
        val new = strip(compact).also { it.own.fill(-0.4f) }.at(m, 71f).angle[i]; assertEquals(new, last, 0f)
        b.kept = 0f; b.at(m, 71f, grown = 0.01f); assertTrue(b.angle.all { it == 0f })
    }

    @Test fun leftIsTheMirrorOfRight() {
        val r = strip(phone).at(m, 60f); val l = strip(phone, left = true).at(m, 60f)
        for (i in glyphs.indices) { assertEquals(-r.angle[i], l.angle[i], 0f); assertEquals(r.u[i], l.u[i], 0f); assertEquals(r.y[i], l.y[i], 0f) }
    }

    @Test fun uprightWithoutTiltAndAtTheFinger() {
        assertTrue(strip(phone, tilt = 0).at(m, 60f).angle.all { it == 0f })
        assertTrue(strip(phone).at(m, 60f, grown = 0f).angle.all { it == 0f })
        val b = strip(phone)
        for (off in listOf(-0.49f, -0.2f, 0.3f, 0.49f)) assertEquals(0f, b.at(m, 60f, off = off).angle[m], 0f)
    }

    @Test fun fixedSharesDifferBetweenNeighbors() {
        val own = glyphs.map { StripTuning.fixed(it) }
        assertTrue(own.all { abs(it) <= 0.4f })
        for (i in 1 until own.size) assertTrue(glyphs[i], abs(own[i] - own[i - 1]) >= 0.23f)
        for (c in 0x5D0..0x5EA) assertTrue(abs(StripTuning.fixed(String(Character.toChars(c)))) <= 0.4f)
    }

    @Test fun anglesAreWholeDegrees() {
        val b = strip(phone, tilt = 36)
        for (y in 0..580) for (d in listOf(0f, 20f, 40f, 63f, 200f)) { b.set(b.line + d, b.top + y * 0.9f, 1f); for (i in glyphs.indices) assertEquals(0f, b.angle[i] % 1f, 0f) }
    }

    /** Neighboring letters stay apart, in order and on the screen at every finger height, distance, size and setting. */
    @Test fun neighborsNeverOverlap() {
        val random = kotlin.random.Random(3)
        for (s in screens) for ((travel, distance) in sliders) for (tilt in listOf(0, 24, 36)) {
            val b = strip(s, travel, distance, tilt)
            for (d in listOf(0f, 10f, 30f, 71f, 130f, 180f, 250f)) for (step in 0..56) for (grown in listOf(0.5f, 1f)) {
                if (step % 8 == 0) for (i in 0 until b.n) b.own[i] = StripTuning.own(random.nextFloat())
                b.set(b.line + d, b.top + (step / 2f + 0.5f + (step % 5) / 10f) * b.slot, grown)
                for (i in 0 until b.n - 1)
                    assertTrue("${s.name} distance=$distance travel=$travel tilt=$tilt d=$d step=$step grown=$grown: ${glyphs[i]}${glyphs[i + 1]} ${b.angle[i]} ${b.angle[i + 1]}", b.y[i + 1] > b.y[i] && apart(box(b, i), box(b, i + 1)))
                assertTrue(b.y[0] - box(b, 0).hh > 24f && b.u.all { it < s.w })
            }
        }
    }

    private class Box(val x: Float, val y: Float, val hw: Float, val hh: Float, val a: Float)
    private fun box(b: StripBulge, i: Int) = Box(-b.u[i], b.y[i], b.half[i] * b.letter * b.size[i] * b.scale[i], 0.36f * b.letter * b.size[i] * b.scale[i], Math.toRadians(b.angle[i].toDouble()).toFloat())

    /** Separating axis test for two turned rectangles. */
    private fun apart(a: Box, b: Box): Boolean = listOf(a.a, a.a + 1.5708f, b.a, b.a + 1.5708f).any { axis ->
        fun radius(o: Box) = abs(cos(o.a - axis)) * o.hw + abs(sin(o.a - axis)) * o.hh
        abs((b.x - a.x) * cos(axis) + (b.y - a.y) * sin(axis)) > radius(a) + radius(b)
    }
}
