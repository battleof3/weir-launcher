package dev.cleanroom.launcher.companion

import dev.cleanroom.launcher.companion.CatBrain.State
import dev.cleanroom.launcher.companion.CatBrain.Target
import dev.cleanroom.launcher.theme.Themes
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 018: placement, easing, gravity, the idle schedule and the cat's state machine. One px is one dp here. */
class CompanionTest {
    private val e = Placement.Ext(12f, 12f, 12f, 12f)
    private val b = Placement.Bounds(424f, 52f, 936f)

    private fun letters(peakY: Float, peakU: Float) = Placement.Obstacles().apply {
        for (i in 0 until 28) {
            val y = 440f + i * 17f
            val bulge = dev.cleanroom.launcher.ui.StripGeometry.offset((y - peakY) / 17f, peakU - 18f, 7f)
            add(18f + bulge - 6f, y - 6f, 18f + bulge + 6f, y + 6f)
        }
    }

    private fun clear(o: Placement.Obstacles, s: Placement.Spot) {
        for (i in 0 until o.n) assertFalse("over letter $i", Placement.overlaps(s, e, o.v[i * 4], o.v[i * 4 + 1], o.v[i * 4 + 2], o.v[i * 4 + 3]))
    }

    @Test fun besideKeepsClearOfLettersAndFinger() {
        val s = Placement.Spot()
        for (fu in listOf(18f, 78f, 138f, 318f, 358f, 400f)) for (fy in listOf(450f, 650f, 900f)) {
            val o = letters(fy, minOf(292f, 90f + 1.15f * (fu - 18f)))
            assertTrue("$fu $fy", Placement.beside(s, o, fy, e, b, 8f, 18f, fu, fy, 24f, 4f))
            clear(o, s)
            assertTrue("finger at $fu $fy: ${s.u},${s.y}", Placement.distance(s.u, s.y, e, fu, fy) >= 23.99f)
            assertTrue(s.u + e.center <= b.maxU && s.u - e.edge >= 0f && s.y - e.top >= b.minY && s.y + e.bottom <= b.maxY)
        }
    }

    @Test fun eightFromTheSelectedLetterLevelWithTheFinger() {
        val o = letters(650f, 90f); val s = Placement.Spot()
        assertTrue(Placement.beside(s, o, 650f, e, b, 8f, 18f, 18f, 650f, 24f, 4f))
        assertEquals(650f, s.y, 0.01f)
        var right = 0f
        for (i in 0 until o.n) if (o.v[i * 4 + 3] > s.y - 12f && o.v[i * 4 + 1] < s.y + 12f) right = maxOf(right, o.v[i * 4 + 2])
        assertEquals(right + 8f, s.u - e.edge, 0.01f)
    }

    /** QA r27 p3: at the first item with the finger far from the strip it stays by the letter, not at the strip's edge. */
    @Test fun aboveTheFirstLetterWhenThereIsNoRoomBeside() {
        val o = Placement.Obstacles().apply { add(300f, 380f, 330f, 405f); add(340f, 370f, 400f, 430f); for (i in 1..20) add(maxOf(10f, 300f - 45f * i), 390f + 14f * i, maxOf(26f, 316f - 45f * i), 404f + 14f * i) }
        val s = Placement.Spot()
        assertTrue(Placement.beside(s, o, 392f, e, b, 8f, 18f, 318f, 392f, 24f, 4f))
        clear(o, s)
        assertTrue("${s.u},${s.y}", s.u in 300f..380f && s.y < 370f)
    }

    @Test fun nowhereFits() {
        val o = Placement.Obstacles().apply { add(0f, 0f, 420f, 1000f) }
        assertFalse(Placement.beside(Placement.Spot(), o, 500f, e, b, 8f, 18f, 0f, 0f, 24f, 4f))
    }

    @Test fun snapHysteresis() {
        assertTrue(Placement.attached(false, 71f, 72f, 88f))
        assertFalse(Placement.attached(false, 73f, 72f, 88f))
        assertTrue(Placement.attached(true, 87f, 72f, 88f))
        assertFalse(Placement.attached(true, 89f, 72f, 88f))
    }

    @Test fun snappedAboveOrBelowTheFinger() {
        val s = Placement.Spot()
        Placement.snapped(s, 40f, 120f, 600f, e, b, 28f, 1f)
        assertEquals(600f - 28f, s.y + e.bottom, 0.01f); assertEquals(40f, s.u, 0.01f)
        Placement.snapped(s, 40f, 120f, 470f, e, b, 28f, 0f)
        assertEquals(470f + 28f, s.y - e.top, 0.01f); assertEquals(40f, s.u, 0.01f)
        assertTrue(Placement.above(true, 440f + 28f + e.bottom, e, 440f, 28f, 6f))
        assertFalse(Placement.above(false, 440f + 28f + e.bottom, e, 440f, 28f, 6f))
        assertFalse(Placement.above(true, 440f + 27f + e.bottom, e, 440f, 28f, 6f))
    }

    /** QA r27 p3 F1: from below the finger to above it there is no long step, and it stays 24 dp clear all the way. */
    @Test fun roundTheFingerWithoutAJump() {
        val s = Placement.Spot(); val fu = 60f; val fy = 500f
        val round = fu + 26f + 28f
        var x = 0f; var y = 0f
        for (i in 0..100) {
            Placement.snapped(s, 45f, round, fy, e, b, 28f, i / 100f)
            assertTrue("at $i", Placement.distance(s.u, s.y, e, fu, fy) >= 24f)
            if (i % 10 == 0) { if (i > 0) assertTrue("step at $i", kotlin.math.hypot(s.u - x, s.y - y) < 35f); x = s.u; y = s.y }
        }
    }

    /** QA r27 p3 F2: a long stroke strays from its way, by 1.5 dp at the most, and its weight changes along it. */
    @Test fun theScribbleIsNoRulersLine() {
        val w = (0..129).map { Hand.waver(it.toFloat()) }
        assertTrue(w.all { kotlin.math.abs(it) <= 1.5f })
        assertTrue(kotlin.math.sqrt(w.map { it * it }.average()) > 0.5)
        val p = (0..129).map { Hand.weight(it.toFloat()) }
        assertTrue(p.all { it in 0f..1f } && p.max() - p.min() > 0.6f)
    }

    @Test fun draggedBesideAndAbove() {
        val s = Placement.Spot()
        Placement.dragged(s, 200f, 500f, e, b, 34f, 38f)
        assertEquals(234f, s.u, 0.01f); assertEquals(462f, s.y, 0.01f)
        Placement.dragged(s, 400f, 60f, e, b, 34f, 38f)
        assertEquals(366f, s.u, 0.01f); assertEquals(98f, s.y, 0.01f)
    }

    @Test fun neverAtRestOverTheButton() {
        val s = Placement.Spot(380f, 900f)
        Placement.clearOfButton(s, e, b, 352f, 856f, 416f, 920f)
        assertFalse(Placement.overlaps(s, e, 352f, 856f, 416f, 920f))
    }

    @Test fun restingSizeShrinksThenHides() {
        assertEquals(1f, Placement.restScale(Placement.Ext(12f, 12f, 11f, 11f), 30f, 0.75f))
        assertEquals(0.8f, Placement.restScale(Placement.Ext(12f, 12f, 10f, 10f), 16f, 0.75f), 0.001f)
        assertEquals(0f, Placement.restScale(Placement.Ext(12f, 12f, 10f, 10f), 14f, 0.75f))
    }

    @Test fun easingDoesNotDependOnTheFrameRate() {
        var a = 100f; repeat(9) { a -= a * Follow.share(1f / 120f) }
        var c = 100f; c -= c * Follow.share(9f / 120f)
        assertEquals(c, a, 0.01f)
        assertEquals(36.8f, c, 0.1f)
    }

    @Test fun thePencilBouncesAndLiesStill() {
        val f = Fall(1f); var y = 100f; var still = false; var bounces = 0; var t = 0f; var last = 0f
        while (!still && t < 5f) { val (n, done) = f.drop(y, 900f, 1f / 60f); y = n; still = done; if (last > 0 && f.speed < 0) bounces++; last = f.speed; t += 1f / 60f }
        assertTrue(still); assertEquals(900f, y, 0.01f); assertTrue(bounces >= 1); assertTrue("took $t", t < 2f)
    }

    @Test fun theBubbleReachesItsSpeed() {
        val f = Fall(1f); var y = 900f
        repeat(90) { y = f.rise(y, 70f, 1f / 60f).first }
        assertEquals(96f, f.speed, 0.1f)
    }

    @Test fun idleTimes() {
        for (r in listOf(0f, 0.999f)) {
            val s = IdleSchedule({ r })
            s.touched(0); s.settled(1000)
            assertTrue(s.due() - 1000 in 8_000..25_000)
            s.acted(30_000); assertTrue(s.due() - 30_000 in 15_000..45_000)
            s.acted(110_000); assertEquals(IdleSchedule.NEVER, s.due()) // none starts from two minutes after the last touch
        }
    }

    @Test fun actsEndAsTheyStarted() {
        for (k in CompanionKind.entries) for (a in Acts.Act.entries) {
            val d = Acts.duration(k, a); if (d == 0f) continue
            assertTrue("$k $a", d <= 1.5f)
            val l = Acts.Look(); Acts.sample(k, a, d, l)
            assertEquals("$k $a", 0f, l.dx, 0.01f); assertEquals("$k $a", 0f, l.dy, 0.01f)
            assertEquals("$k $a", 1f, l.scaleX, 0.01f); assertEquals("$k $a", 1f, l.alpha, 0.01f); assertEquals("$k $a", 1f, l.rays, 0.01f)
            assertTrue("$k $a ${l.angle}", abs(l.angle) < 0.1f || k == CompanionKind.SUN) // eight rays: 45 degrees looks the same
        }
    }

    @Test fun eachThemesOwn() {
        val want = mapOf(Themes.HIVE_ID to "bee", Themes.PAPER_ID to "pencil", Themes.AERO_ID to "bubble", Themes.SKEUOMORPHIC_ID to "needle",
            Themes.GLASS_ID to "sun", Themes.CAT_CAFE_ID to "cat", Themes.NIGHT_ID to "moon", Themes.DAYLIGHT_ID to "kite", Themes.PURE_BLACK_ID to "spark",
            Themes.DEFAULT_ID to "spark", Themes.WALLPAPER_TINT_ID to "spark", Themes.FROSTED_GLASS_ID to "bubble")
        for ((theme, id) in want) assertEquals(theme, id, CompanionKind.of("own", theme)!!.id)
        assertEquals("paw", CompanionKind.of("paw", Themes.HIVE_ID)!!.id)
        assertEquals(null, CompanionKind.of("", Themes.HIVE_ID))
    }

    // ---- the cat

    private fun cat(x: Float = 200f, y: Float = 400f) = CatBrain(1f) { 0.5f }.also { it.x = x; it.y = y; it.sit(0) }

    private fun run(c: CatBrain, from: Long, to: Long): List<State> {
        val seen = ArrayList<State>()
        var t = from
        while (t <= to) { if (c.tick(t)) seen += c.state; t += 10 }
        return seen
    }

    @Test fun startledAfterARestThenStepsToTheFinger() {
        val c = cat()
        c.chase(Target.FINGER, 400f, 400f, 5000)
        assertEquals(State.STARTLED, c.state); assertEquals(5400, c.nextAt)
        assertFalse(c.tick(5390))
        assertTrue(c.tick(5400)); assertEquals(State.RUNNING, c.state); assertEquals(214f, c.x, 0.01f)
        assertEquals(5530, c.nextAt)
        run(c, 5410, 9000)
        assertEquals(State.SITTING, c.state)
        assertEquals(44f, 400f - c.x, 0.6f) // the last step is shortened to the arrival distance
    }

    @Test fun setsOffOnlyWhenFarEnough() {
        val c = cat()
        c.chase(Target.FINGER, 255f, 400f, 5000); assertEquals(State.SITTING, c.state)
        c.chase(Target.FINGER, 258f, 400f, 5010); assertEquals(State.STARTLED, c.state)
    }

    @Test fun noStartleRightAfterRunning() {
        val c = cat()
        c.sit(5000); c.pickup(5000)
        val d = cat(); d.chase(Target.PLACE, 200f, 300f, 200); assertEquals(State.RUNNING, d.state)
    }

    @Test fun eightDirections() {
        val want = listOf(Triple(CatPose.SIDE, 0f, false), Triple(CatPose.SIDE, 20f, false), Triple(CatPose.TOWARD, 0f, false), Triple(CatPose.SIDE, -20f, true),
            Triple(CatPose.SIDE, 0f, true), Triple(CatPose.SIDE, 20f, true), Triple(CatPose.AWAY, 0f, false), Triple(CatPose.SIDE, -20f, false))
        for ((i, w) in want.withIndex()) {
            val c = cat(); val a = Math.toRadians(45.0 * i)
            c.chase(Target.FINGER, 200f + 120f * Math.cos(a).toFloat(), 400f + 120f * Math.sin(a).toFloat(), 100)
            assertEquals("sector $i", w, Triple(c.pose, c.turn, c.mirrored))
        }
    }

    @Test fun takesItsExactPlaceAtTheStrip() {
        val c = cat()
        c.chase(Target.PLACE, 100f, 100f, 100)
        run(c, 100, 8000)
        assertEquals(State.SITTING, c.state); assertEquals(100f, c.x, 0f); assertEquals(100f, c.y, 0f)
        assertEquals(CatBrain.NEVER, c.nextAt)
    }

    @Test fun yawnsSleepsAndStaysStill() {
        val c = cat()
        c.yawn(0)
        assertEquals(CatPose.YAWN, c.pose)
        run(c, 0, 1200); assertEquals(State.SLEEPING, c.state)
        val before = c.picture; c.tick(2000); assertTrue(c.picture != before)
        run(c, 2000, 25_000)
        assertEquals(State.SLEEPING, c.state); assertEquals(CatBrain.NEVER, c.nextAt); assertEquals(0, c.picture)
        c.tap(30_000); assertEquals(State.STARTLED, c.state)
        run(c, 30_000, 31_000); assertEquals(State.SITTING, c.state)
    }

    @Test fun aTapScratchesAndItEnds() {
        val c = cat(); c.tap(100); assertEquals(State.SCRATCH_SELF, c.state)
        assertTrue(run(c, 100, 1500).contains(State.SCRATCH_SELF))
        run(c, 1510, 1700); assertEquals(State.SITTING, c.state)
    }

    @Test fun runsToAnEdgeFacesItAndScratches() {
        val c = cat(200f, 150f)
        c.toEdge(CatBrain.Edge.TOP, 200f, 70f, 100)
        assertEquals(State.RUNNING, c.state)
        run(c, 100, 1500)
        assertEquals(State.SCRATCH_EDGE, c.state); assertEquals(70f, c.y, 0.5f); assertEquals(0f, c.turn)
        run(c, 1500, 4000); assertEquals(State.SITTING, c.state); assertEquals(70f, c.y, 0.5f)
    }

    @Test fun stepsAreOfTheirLength() {
        val c = cat(); c.chase(Target.FINGER, 400f, 600f, 100)
        var t = 100L; var x = c.x; var y = c.y; val lengths = ArrayList<Float>()
        while (c.state == State.RUNNING && t < 9000) { if (c.tick(t)) { lengths += hypot(c.x - x, c.y - y); x = c.x; y = c.y }; t += 1 }
        assertTrue(lengths.dropLast(1).all { abs(it - 14f) < 0.01f }); assertTrue(lengths.last() <= 14.01f)
    }
}
