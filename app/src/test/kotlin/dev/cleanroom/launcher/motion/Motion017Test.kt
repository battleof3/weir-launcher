package dev.cleanroom.launcher.motion

import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.Wallpapers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class Motion017Test {
    @Test fun stretchFollowsTheTable() {
        for ((d, s) in listOf(24f to 9.6f, 48f to 16f, 96f to 24f, 192f to 32f, 384f to 38.4f)) {
            assertEquals(s, Pull.stretch(d), 0.001f)
            assertEquals(-s, Pull.stretch(-d), 0.001f)
            assertEquals(d, Pull.finger(s), 0.01f)
        }
        assertTrue(Pull.stretch(100_000f) < 48f)
    }

    private fun first(from: Float, below: Float): Float {
        var t = 0f
        while (Pull.spring(from, 0f, t) > below) t += 0.001f
        return t
    }

    @Test fun springComesBackAsB3Says() {
        val s0 = 32f // released from d = 192
        assertTrue(first(s0, s0 / 2) in 0.072f..0.098f)
        assertTrue(first(s0, s0 / 10) in 0.165f..0.225f)
        assertEquals(0f, Pull.spring(s0, 0f, 0.5f), 0f)
        var t = 0f
        while (t < 1f) { assertTrue(Pull.spring(s0, 0f, t) >= 0f); t += 0.005f }
    }

    @Test fun flingStretchesAboutTwentyFour() {
        var t = 0f
        var top = 0f
        while (t < 0.5f) { top = maxOf(top, Pull.spring(0f, 5000f, t)); t += 0.001f }
        assertTrue("$top", top in 20f..28f)
        assertEquals(0f, Pull.spring(0f, 5000f, 0.6f), 0f)
        assertTrue(Pull.spring(0f, -5000f, 0.05f) < -20f)
        assertTrue("a fling starts moving", Pull.spring(0f, 1300f, 0.0002f) > 0f)
    }

    @Test fun positions() {
        assertEquals(0f, Position.strip(0, 29), 0f)
        assertEquals(0f, Position.strip(1, 29), 0f)
        assertEquals(1f, Position.strip(28, 29), 0f)
        assertEquals(13f / 27f, Position.strip(14, 29), 0.0001f)
        assertEquals(0f, Position.strip(1, 2), 0f)
        assertEquals(0.5f, Position.list(500f, 1000f, true, true), 0f)
        assertEquals(1f, Position.list(990f, 1000f, true, false), 0f)
        assertEquals(0f, Position.list(0f, 0f, false, false), 0f)
        assertEquals(0.5f, Position.k(500f, 1000f), 0f)
        assertEquals(1f, Position.k(5000f, 1000f), 0f)
        assertEquals(1.233f, Position.stretched(1f, -32f), 0.001f)
        assertEquals(-0.117f, Position.stretched(0f, 16f), 0.001f)
    }

    @Test fun aNewTargetIsNearlyReachedAfter180ms() {
        val e = Eased()
        e.aim(1f)
        assertEquals(0f, e.value, 0f)
        var t = 0f
        while (abs(e.value - 1f) > 0.05f) { e.step(1f / 60f, 0f); t += 1f / 60f }
        assertTrue("$t", t in 0.12f..0.24f)
        // By hand: added at once, the rest keeps shrinking.
        e.jump(0f); e.aim(0.5f); e.follow(0.6f)
        assertEquals(0.1f, e.value, 0.001f)
    }

    private fun about(x: Float, y: Float, z: Float, degrees: Float): FloatArray {
        val h = Math.toRadians(degrees / 2.0).toFloat()
        return Tilt.matrix(x * sin(h), y * sin(h), z * sin(h), cos(h))
    }

    @Test fun tiltFromUprightAndFlat() {
        val flat = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        val upright = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
        for (neutral in listOf(flat, upright)) {
            fun at(axisX: Float, axisY: Float, axisZ: Float, deg: Float) =
                Tilt.rollPitch(Tilt.turn(neutral, Tilt.multiply(neutral, about(axisX, axisY, axisZ, deg))))
            // Right edge away: a positive turn about the screen's up axis.
            at(0f, 1f, 0f, 20f).let { (r, q) -> assertEquals(1f, r, 0.01f); assertEquals(0f, q, 0.01f) }
            at(0f, 1f, 0f, -20f).let { (r, _) -> assertEquals(-1f, r, 0.01f) }
            at(1f, 0f, 0f, -20f).let { (r, q) -> assertEquals(1f, q, 0.01f); assertEquals(0f, r, 0.01f) }
            at(1f, 0f, 0f, 10f).let { (_, q) -> assertEquals(-0.5f, q, 0.01f) }
            at(0f, 0f, 1f, 20f).let { (r, q) -> assertEquals(0f, r, 0.01f); assertEquals(0f, q, 0.01f) }
            at(0f, 1f, 0f, 60f).let { (r, _) -> assertEquals(1f, r, 0f) }
        }
    }

    @Test fun lyingStill() {
        val s = Tilt.Stillness()
        val a = about(0f, 1f, 0f, 0f)
        assertTrue(!s.still(a, 0f))
        assertTrue(!s.still(about(0f, 1f, 0f, 1f), 2.9f))
        assertTrue(s.still(a, 3.1f))
        assertTrue(!s.still(about(0f, 1f, 0f, 2f), 3.2f))
    }

    @Test fun smoothingReaches90PercentInTime() {
        val s = Smooth()
        var t = 0f
        while (s.value < 0.9f) { s.step(1f, 18f, 1f / 60f); t += 1f / 60f }
        assertTrue("$t", t in 0.15f..0.3f)
    }

    @Test fun everyWallpaperLayerHasAnAmount() {
        for (theme in listOf(Themes.DAYLIGHT_ID, Themes.PURE_BLACK_ID, Themes.WALLPAPER_TINT_ID, Themes.PAPER_ID, Themes.FROSTED_GLASS_ID,
            Themes.GLASS_ID, Themes.AERO_ID, Themes.SKEUOMORPHIC_ID, Themes.HIVE_ID, Themes.CAT_CAFE_ID)) for (w in Wallpapers.of(theme)) {
            val g = Amounts.art(w)
            if (g.size > 1) assertEquals("${w.themeId}-${w.id}", w.layers.indices.toList(), g.flatMap { it.layers.toList() })
            assertEquals(theme != Themes.PURE_BLACK_ID, Amounts.moves(w))
        }
    }

    @Test fun linenNeverMovesByWholeThreadSpacings() {
        assertTrue(Amounts.linenPixels(-45f, 9) % 9 != 0)
    }

    @Test fun platesStayClearOfTheIcon() {
        assertEquals(1f, Amounts.plateKeep(0f, -2f, false), 0.001f)
        assertEquals(2f / 3.5f, Amounts.plateKeep(1.5f, -2f, false), 0.001f)
        assertEquals(0f, Amounts.plateKeep(0f, -1f, true), 0.001f)
    }
}
