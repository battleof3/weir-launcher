package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.weather.WeatherAnim.Group
import org.junit.Assert.*
import org.junit.Test

class WeatherAnimTest {
    @Test fun everyConditionHasAGroup() {
        for (c in WeatherCondition.values()) for (day in listOf(true, false)) WeatherAnim.group(c, day)
        assertEquals(Group.SUN, WeatherAnim.group(WeatherCondition.CLEAR, true))
        assertEquals(Group.MOON, WeatherAnim.group(WeatherCondition.CLEAR, false))
        assertEquals(Group.CLOUD, WeatherAnim.group(WeatherCondition.FOG, true))
        assertEquals(Group.RAIN, WeatherAnim.group(WeatherCondition.DRIZZLE, false))
        assertEquals(Group.SNOW, WeatherAnim.group(WeatherCondition.SNOW, true))
        assertEquals(Group.THUNDER, WeatherAnim.group(WeatherCondition.THUNDER, true))
    }

    @Test fun everyAnimationStartsAndEndsAtRest() {
        for (g in Group.values()) {
            for (t in listOf(0f, 1f)) {
                val f = WeatherAnim.frame(g, t)
                assertEquals(0f, f.dx, 0.01f); assertEquals(0f, f.dy, 1e-4f)
                assertEquals(0f, f.rotation, 1e-3f); assertEquals(1f, f.scale, 1e-4f)
            }
        }
    }

    @Test fun groupsMoveInTheirOwnWay() {
        assertTrue(Group.values().filter { it != Group.UNKNOWN }.any { g -> (1..99).any { WeatherAnim.frame(g, it / 100f) != WeatherAnim.Frame() } })
        assertTrue(WeatherAnim.particle(Group.RAIN, 0, 0.3f) != null)
        assertTrue(WeatherAnim.particle(Group.SNOW, 1, 0.5f) != null)
        assertNull(WeatherAnim.particle(Group.SUN, 0, 0.5f))
        assertNull(WeatherAnim.particle(Group.RAIN, 0, 0f))
        assertTrue(WeatherAnim.flash(Group.THUNDER, 0.1f) > 0.5f)
        assertEquals(0f, WeatherAnim.flash(Group.RAIN, 0.1f), 0f)
    }

    @Test fun cloudDriftIsSymmetric() {
        assertEquals(-WeatherAnim.frame(Group.CLOUD, 0.25f).dx, WeatherAnim.frame(Group.CLOUD, 0.75f).dx, 1e-4f)
    }

    @Test fun durationIsAboutOneAndAHalfSeconds() = assertTrue(WeatherAnim.DURATION_MS in 1000..2000)

    @Test fun workingSignTiming() {
        assertEquals(300L, WeatherAnim.workingRemainingMs(0))
        assertEquals(100L, WeatherAnim.workingRemainingMs(200))
        assertEquals(0L, WeatherAnim.workingRemainingMs(5000))
        assertFalse(WeatherAnim.workingExpired(14_999)); assertTrue(WeatherAnim.workingExpired(15_000))
        for (i in 0..20) assertTrue(WeatherAnim.workingAlpha(i / 20f) in 0.549f..1.0001f)
    }
}
