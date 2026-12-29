package dev.cleanroom.launcher.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 023. Lengths are dp; the strip has all 29 entries. "Phone" is the emulator: 432 x 960. */
class StripBulgeTest {
    private val g = StripGeometry
    private val glyphs = listOf("★", "#") + ('A'..'Z').map { it.toString() } + "…"
    private val m = glyphs.indexOf("M")

    private class Screen(val name: String, val w: Float, val h: Float, val larger: Boolean, val slot: Float, val letter: Float, val bottom: Float, val nav: Float, val step: Float = 1f)
    private val phone = Screen("larger", 432f, 960f, true, 18f, 16f, 836f, 24f)
    private val compact = Screen("compact", 432f, 960f, false, 15.6f, 11f, 836f, 24f)
    private val screens = listOf(phone, compact,
        Screen("larger 320", 320f, 711f, true, 16f, 14f, 587f, 24f), Screen("compact 320", 320f, 711f, false, 13f, 11f, 587f, 24f),
        Screen("larger 360x800", 360f, 800f, true, 15.9f, 13.9f, 676f, 24f),
        Screen("larger 360x640", 360f, 640f, true, 15f, 13f, 492f, 48f), Screen("compact 360x640", 360f, 640f, false, 12.6f, 11f, 492f, 48f),
        Screen("largest step", 432f, 960f, true, 19.7f, 17.7f, 836f, 24f, 1.3f), Screen("smallest step", 432f, 960f, true, 14.1f, 12.1f, 836f, 24f, 0.783f))

    private fun strip(s: Screen, travel: Int = 40, spread: Int = 110, tilt: Int = 24, left: Boolean = false, button: Boolean = true) = StripBulge().apply {
        dp = 1f; shape = if (s.larger) g.LARGER else g.COMPACT; width = s.w; height = s.h; slot = s.slot; letter = s.letter; step = s.step
        top = s.bottom - glyphs.size * s.slot; ceiling = 24f; ground = s.h - s.nav; this.button = if (button) ground - 76f else ground
        this.travel = travel; apart = spread; this.tilt = tilt; this.left = left
        count(glyphs.size)
        for (i in glyphs.indices) { own[i] = StripTuning.own(glyphs[i]); size[i] = if (i == 0) 0.85f else 1f; half[i] = if (glyphs[i] in "MW") 0.45f else if (glyphs[i] == "I") 0.15f else 0.33f }
    }
    private fun StripBulge.at(item: Int, d: Float, grown: Float = 1f, off: Float = 0f) = apply { set(line + d, top + (item + 0.5f + off) * slot, grown) }
    private fun StripBulge.off(i: Int) = u[i] - line

    // ---- A
    @Test fun theLetterStopsAtTheSettingsShareOfTheWidth() {
        for (s in screens) for (travel in listOf(30, 40, 55, 75)) {
            val b = strip(s, travel).at(m, 1000f)
            val room = s.w - 4f - 2 * 28f - 6f - 1f - s.letter // the indicator beside it
            assertEquals("${s.name} $travel", maxOf(b.p0, minOf(s.w * travel / 100f, room) - b.line), b.off(m), 0.01f)
        }
        for ((d, want) in listOf(0f to 72f, 30f to 106.5f, 60f to 141f, 120f to 144.8f, 250f to 144.8f)) assertEquals(want, strip(phone).at(m, d).p, 0.1f)
        for ((d, want) in listOf(0f to 26.4f, 60f to 95.4f, 112f to 154.8f, 250f to 154.8f)) assertEquals(want, strip(compact).at(m, d).p, 0.5f)
    }

    @Test fun onANarrowScreenTheLettersStillSpreadOver24() {
        val s = screens[2]; val b = strip(s, travel = 30)
        assertEquals(0f, b.at(m, 0f).q, 0f); assertEquals(0.5f, b.at(m, 12f).q, 0.001f); assertEquals(1f, b.at(m, 24f).q, 0f)
        assertEquals(b.p0, b.p, 0f)
    }

    // ---- B
    @Test fun reachesThreeLettersThenSeven() {
        for (s in screens) {
            val b = strip(s)
            fun moved() = (0 until m).count { b.off(it) > 0.01f }
            b.at(m, 0f); assertEquals(3, moved())
            b.at(m, 400f); assertEquals(7, moved())
            assertEquals(b.p, b.off(m), 0.001f)
        }
    }

    // ---- C
    @Test fun atP0TheLettersStandAsBefore() {
        for (s in screens) {
            val b = strip(s).at(m, 0f)
            for (i in glyphs.indices) assertEquals(b.top + (i + 0.5f) * s.slot + b.spread.at(b.slots(i)), b.y[i], 0.001f)
            assertTrue(b.alpha.take(b.n).all { it == 1f })
        }
    }

    @Test fun neighborsAre77ApartAtTheCap() {
        for (s in screens) for (spread in listOf(50, 110, 150)) {
            val b = strip(s, spread = spread, button = false).at(m, 400f)
            val want = maxOf(s.slot + b.spread.at(1f), minOf(70f * s.step * spread / 100f, 0.11f * s.h))
            for (i in listOf(m, m + 1)) if (s.h > 700f) assertEquals("${s.name} $spread", want, b.y[i] - b.y[i - 1], 0.05f)
            else assertTrue(b.y[i] - b.y[i - 1] <= want + 0.05f)
        }
        for (s in listOf(phone, compact)) { val b = strip(s).at(m, 400f); assertEquals(77f, b.y[m] - b.y[m - 1], 0.1f); assertEquals(77f, b.y[m + 1] - b.y[m], 0.1f) }
    }

    @Test fun theDistancesGrowWithTheFingerAndShrinkOutward() {
        for (s in screens) {
            val b = strip(s); var was = 0f
            for (d in 0..200) { val now = b.at(m, d.toFloat()).let { it.y[m] - it.y[m - 1] }; assertTrue(now >= was - 0.001f && (d == 0 || now - was < 4.5f)); was = now }
            var last = Float.MAX_VALUE
            for (i in m downTo 1) { val apart = b.y[i] - b.y[i - 1]; assertTrue("${s.name} $i", apart <= last + 0.01f || i < m - 3); if (i < m - 8) assertTrue(apart < 1.2f * s.slot); last = apart }
        }
    }

    @Test fun orderSizeAndTheFiveKeptLetters() {
        for (s in screens) for (left in listOf(false, true)) for (sp in listOf(50, 110, 150)) for (tr in listOf(30, 40, 75)) {
            val b = strip(s, tr, sp, left = left)
            for (item in glyphs.indices) for (d in listOf(0f, 15f, 30f, 60f, 120f, 250f)) for (off in listOf(-0.6f, 0f, 0.6f)) {
                b.at(item, d, off = off); val at = "${s.name} ${glyphs[item]} d=$d off=$off travel=$tr spread=$sp"
                for (i in 1 until b.n) assertTrue(at, b.y[i] > b.y[i - 1] + 5f)
                for (i in glyphs.indices) {
                    val hh = 0.37f * b.letter * b.scale[i]
                    if (b.alpha[i] > 0f) assertTrue("$at: ${glyphs[i]} cut off", b.y[i] - hh >= b.ceiling && b.y[i] + hh <= b.ground)
                    if (abs(i - item) > 2) continue
                    assertEquals("$at: ${glyphs[i]} faded", 1f, b.alpha[i], 0.001f)
                    val besideButton = b.u[i] - 0.33f * b.letter * b.scale[i] >= StripTuning.BUTTON_SIDE
                    assertTrue("$at: ${glyphs[i]} on the button", besideButton || b.y[i] + hh <= b.button)
                }
                if (off == 0f) assertEquals(b.spread.peak, b.scale[item], 0.001f)
            }
        }
    }

    /** Nothing jumps: neither along the strip, nor on the way out, nor while it grows in. */
    @Test fun everyPlaceIsContinuous() {
        for (s in screens) {
            val b = strip(s, tilt = 36)
            fun check(what: String, steps: Int, most: Float, turn: Float, put: (Int) -> Unit) {
                val u = FloatArray(b.n); val y = FloatArray(b.n); val a = FloatArray(b.n); val v = FloatArray(b.n)
                for (k in 0..steps) {
                    put(k)
                    for (i in 0 until b.n) {
                        if (k > 0) {
                            assertTrue("${s.name} $what $k ${glyphs[i]}: ${b.u[i] - u[i]},${b.y[i] - y[i]}", abs(b.u[i] - u[i]) < most && abs(b.y[i] - y[i]) < most)
                            assertTrue("${s.name} $what $k ${glyphs[i]}: angle ${a[i]} to ${b.angle[i]}", abs(b.angle[i] - a[i]) <= turn)
                            assertTrue("${s.name} $what $k ${glyphs[i]}: opacity", abs(b.alpha[i] - v[i]) < 0.3f)
                        }
                        u[i] = b.u[i]; y[i] = b.y[i]; a[i] = b.angle[i]; v[i] = b.alpha[i]
                    }
                }
            }
            for (d in listOf(0f, 60f, 250f)) check("along d=$d", 29 * 20, 8f, 9f) { b.set(b.line + d, b.top + it * b.slot / 20f, 1f) }
            for (item in listOf(1, m, 26)) check("out at ${glyphs[item]}", 1200, 4f, 9f) { b.at(item, it / 4f) }
            for (item in listOf(1, m, 26)) check("in at ${glyphs[item]}", 100, 5f, 9f) { b.at(item, 200f, it / 100f) }
        }
    }

    // ---- D
    @Test fun lettersPointAtTheFinger() {
        for (s in listOf(phone, compact)) for (left in listOf(false, true)) for (d in listOf(0f, 60f, 250f)) for (item in listOf(8, m, 19)) {
            val b = strip(s, left = left).at(item, d); val sign = if (left) -1 else 1
            val above = (0 until item).filter { b.alpha[it] > 0 }.map { b.angle[it] * sign }; val below = (item + 1 until b.n).filter { b.alpha[it] > 0 }.map { b.angle[it] * sign }
            assertTrue("${s.name} $d", above.average() > 4 && below.average() < -4)
            assertEquals(0f, b.angle[item], 0f)
            val toward = above.takeLast(5).count { it > 0 } + below.take(5).count { it < 0 }
            assertTrue("${s.name} d=$d ${glyphs[item]}: $toward of 10", toward >= 8)
            assertTrue(b.angle.all { abs(it) <= 24f })
        }
    }

    @Test fun leftIsTheMirrorOfRight() {
        val r = strip(phone).at(m, 60f); val l = strip(phone, left = true).at(m, 60f)
        for (i in glyphs.indices) { assertEquals(-r.angle[i], l.angle[i], 0f); assertEquals(r.u[i], l.u[i], 0f); assertEquals(r.y[i], l.y[i], 0f) }
    }

    @Test fun uprightWithoutTiltAndBeforeItGrows() {
        assertTrue(strip(phone, tilt = 0).at(m, 60f).angle.all { it == 0f })
        assertTrue(strip(phone).at(m, 60f, grown = 0f).angle.all { it == 0f })
        val b = strip(phone)
        for (off in listOf(-0.49f, -0.2f, 0.3f, 0.49f)) assertEquals(0f, b.at(m, 60f, off = off).angle[m], 0f)
        // Then it grows without a step larger than the drawn ones.
        var was = 0f; val k0 = glyphs.indexOf("K")
        for (k in 50..110) { val a = b.at(k0, 60f, off = k / 100f).angle[k0]; assertTrue("$k: $was to $a", abs(a - was) <= 2f); was = a }
        assertTrue("$was", was > 5f)
    }

    @Test fun ownSharesNeverChangeAndNeighborsDiffer() {
        val own = glyphs.map { StripTuning.own(it) }
        assertEquals(own, glyphs.map { StripTuning.own(it) })
        assertTrue(own.all { abs(it) <= 0.4f }); assertEquals(0f, own.sum(), 0.02f)
        for (i in 1 until own.size) assertTrue(glyphs[i], abs(own[i] - own[i - 1]) >= 0.23f)
        // The same with fewer entries: an entry keeps its own when others come and go.
        assertEquals(own[m], StripTuning.own("M"), 0f)
        for (c in 0x5D0..0x5EA) assertTrue(abs(StripTuning.own(String(Character.toChars(c)))) <= 0.4f)
    }

    @Test fun fewAnglesForEnlargedLetters() {
        for (tilt in listOf(24, 36)) {
            val seen = HashSet<Float>(); val b = strip(phone, tilt = tilt)
            for (y in 0..580) for (d in listOf(0f, 20f, 40f, 63f, 200f)) { b.set(b.line + d, b.top + y * 0.9f, 1f); for (i in glyphs.indices) { assertEquals(0f, b.angle[i] % 1f, 0f); if (b.scale[i] > 1f) seen.add(b.angle[i] + 0f) } }
            assertTrue("${seen.size}", seen.size <= 2 * StripTuning.ANGLES + 1)
        }
    }

    /** Neighboring letters stay apart at every finger height, distance, size and setting. */
    @Test fun neighborsNeverOverlap() {
        for (s in screens) for (sp in listOf(50, 110, 150)) for (tr in listOf(30, 40, 75)) for (tilt in listOf(24, 36)) {
            val b = strip(s, tr, sp, tilt)
            for (d in listOf(0f, 10f, 25f, 45f, 60f, 120f, 300f)) for (step in 0..56) for (grown in listOf(0.5f, 1f)) {
                b.set(b.line + d, b.top + (step / 2f + 0.5f + (step % 5) / 10f) * b.slot, grown)
                for (i in 0 until b.n - 1) if (b.alpha[i] > 0f && b.alpha[i + 1] > 0f)
                    assertTrue("${s.name} spread=$sp travel=$tr tilt=$tilt d=$d step=$step grown=$grown: ${glyphs[i]}${glyphs[i + 1]} ${b.angle[i]} ${b.angle[i + 1]}", apart(box(b, i), box(b, i + 1)))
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
