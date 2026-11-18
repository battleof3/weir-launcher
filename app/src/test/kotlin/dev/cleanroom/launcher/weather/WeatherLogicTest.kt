package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.data.TempUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class WeatherLogicTest {
    @Test fun releaseIntervalIsAlwaysThirtyMinutes() {
        for (o in listOf(0L, 1L, 1000L, 60_000L, Long.MAX_VALUE, -5L)) {
            assertEquals(30 * 60_000L, WeatherSchedule.interval(false, o))
            assertEquals(30 * 60_000L, WeatherSchedule.fresh(false, o) / 2)
            assertEquals(6 * 60 * 60_000L, WeatherSchedule.hide(false, o))
        }
        assertEquals(30 * 60_000L, WeatherSchedule.interval(true, 0))
        assertEquals(60_000L, WeatherSchedule.interval(true, 60_000))
    }

    @Test fun dueRespectsTheInterval() {
        val i = WeatherSchedule.interval(false, 0)
        assertTrue(WeatherSchedule.due(1000, 0, i))
        assertFalse(WeatherSchedule.due(100_000_000, 100_000_000 - i + 1, i))
        assertTrue(WeatherSchedule.due(100_000_000, 100_000_000 - i, i))
        assertTrue(WeatherSchedule.due(500, 1000, i)) // clock went back
    }

    @Test fun freshFadedHidden() {
        val f = WeatherSchedule.FRESH_MS; val h = WeatherSchedule.HIDE_MS
        assertEquals(WeatherSchedule.Shown.NORMAL, WeatherSchedule.shown(f - 1, f, h))
        assertEquals(WeatherSchedule.Shown.FADED, WeatherSchedule.shown(f, f, h))
        assertEquals(WeatherSchedule.Shown.FADED, WeatherSchedule.shown(h - 1, f, h))
        assertEquals(WeatherSchedule.Shown.HIDDEN, WeatherSchedule.shown(h, f, h))
        assertEquals(WeatherSchedule.Shown.NORMAL, WeatherSchedule.shown(-5, f, h))
    }

    @Test fun unitsAutoFollowsPlatformThenRegion() {
        val us = Locale.US; val de = Locale.GERMANY
        assertTrue(WeatherFormat.fahrenheit(TempUnit.AUTO, de, "fahrenhe"))
        assertFalse(WeatherFormat.fahrenheit(TempUnit.AUTO, us, "celsius"))
        assertTrue(WeatherFormat.fahrenheit(TempUnit.AUTO, us, null))
        assertTrue(WeatherFormat.fahrenheit(TempUnit.AUTO, us, "default"))
        assertFalse(WeatherFormat.fahrenheit(TempUnit.AUTO, de, "default"))
        assertTrue(WeatherFormat.fahrenheit(TempUnit.FAHRENHEIT, de, "celsius"))
        assertFalse(WeatherFormat.fahrenheit(TempUnit.CELSIUS, us, "fahrenhe"))
    }

    @Test fun textRoundsAndKeepsSigns() {
        assertEquals("\u206612°\u2069", WeatherFormat.text(12.4, false, Locale.US))
        assertEquals("\u206654°\u2069", WeatherFormat.text(12.4, true, Locale.US))
        assertEquals("\u20660°\u2069", WeatherFormat.text(-0.3, false, Locale.US))
        assertTrue(WeatherFormat.text(-3.0, false, Locale.US).contains("3°"))
    }
}

class WeatherManualTest {
    private val lim = WeatherSchedule.MANUAL_LIMIT_MS

    @Test fun limitIsFiveMinutesInRelease() {
        assertEquals(5 * 60_000L, lim)
        for (o in listOf(0L, 1L, 1000L, -5L, Long.MAX_VALUE)) assertEquals(lim, WeatherSchedule.manualLimit(false, o))
        assertEquals(lim, WeatherSchedule.manualLimit(true, 0))
        assertEquals(lim, WeatherSchedule.manualLimit(true, -1))
        assertEquals(2000L, WeatherSchedule.manualLimit(true, 2000))
    }

    @Test fun manualAllowedRespectsTheLimit() {
        val now = 100_000_000L
        assertTrue(WeatherSchedule.manualAllowed(now, 0, lim))
        assertFalse(WeatherSchedule.manualAllowed(now, now - lim + 1, lim))
        assertTrue(WeatherSchedule.manualAllowed(now, now - lim, lim))
        assertFalse(WeatherSchedule.manualAllowed(now, now, lim))
        assertTrue(WeatherSchedule.manualAllowed(500, 1000, lim)) // clock went back
    }
}
