package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.data.TempUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class WeatherLogicTest {
    private val min = 60_000L; private val hour = 60 * min
    private val now = 1_000 * 24 * hour

    @Test fun aRequestIsDueWhenTheIntervalHasPassed() {
        assertEquals(listOf(0, 30, 60, 120, 240, 360, 720, 1440), WeatherSchedule.STOPS)
        for (m in WeatherSchedule.STOPS.drop(1)) {
            assertTrue(WeatherSchedule.due(now, 0, false, m))
            assertFalse("$m", WeatherSchedule.due(now, now - m * min + 1, false, m))
            assertTrue("$m", WeatherSchedule.due(now, now - m * min, false, m))
            // After a failure half an hour is enough, and never less.
            assertFalse(WeatherSchedule.due(now, now - 30 * min + 1, true, m))
            assertTrue(WeatherSchedule.due(now, now - 30 * min, true, m))
        }
    }

    @Test fun offMakesNoRequest() {
        for (last in listOf(0L, 1L, now - 1000 * hour, now, now + 1000 * hour)) for (f in listOf(false, true)) assertFalse(WeatherSchedule.due(now, last, f, 0))
        assertEquals(null, WeatherSchedule.wait(0, true))
    }

    @Test fun aLastAttemptAheadOfTheClockCounts() {
        assertFalse(WeatherSchedule.due(now, now + 5 * min, false, 240))
        assertTrue(WeatherSchedule.due(now, now + 5 * min + 1, false, 240))
    }

    @Test fun oldWeatherFadesAndBecomesADash() {
        fun look(age: Long, m: Int) = WeatherSchedule.look(age, m)
        val fades = mapOf(0 to 4 * hour, 30 to hour, 60 to 90 * min, 120 to 150 * min, 240 to 270 * min, 360 to 390 * min, 720 to 750 * min, 1440 to 1470 * min)
        for ((m, at) in fades) {
            val gone = maxOf(at, 24 * hour)
            assertEquals(WeatherSchedule.Look.NORMAL, look(0, m)); assertEquals("$m", WeatherSchedule.Look.NORMAL, look(at - 1, m))
            if (at < gone) { assertEquals("$m", WeatherSchedule.Look.FADED, look(at, m)); assertEquals(WeatherSchedule.Look.FADED, look(gone - 1, m)) }
            assertEquals("$m", WeatherSchedule.Look.GONE, look(gone, m))
            assertEquals(WeatherSchedule.Look.NORMAL, look(-5 * min, m)); assertEquals(WeatherSchedule.Look.FADED, look(-5 * min - 1, m))
        }
    }

    @Test fun theNextLookIsNotMissed() {
        for (m in WeatherSchedule.STOPS) for (speed in listOf(1L, 60L)) {
            var age = -10 * min / speed; var look = WeatherSchedule.look(age, m, speed); var steps = 0
            while (age < 30 * hour / speed) {
                val next = WeatherSchedule.nextLook(age, m, speed)
                assertTrue(next > 0)
                // Nothing changes before that.
                assertEquals(look, WeatherSchedule.look(age + next - 1, m, speed))
                age += next; look = WeatherSchedule.look(age, m, speed); steps++
            }
            assertTrue("$m: $steps", steps < 40)
        }
        assertEquals("the spoken age moves on each hour", hour, WeatherSchedule.nextLook(5 * hour, 0))
    }

    @Test fun aStoredIntervalThatIsNoneIsTheDefault() { assertEquals(240, WeatherSchedule.valid(7)); assertEquals(0, WeatherSchedule.valid(0)); assertEquals(1440, WeatherSchedule.valid(1440)) }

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

    @Test fun limitIsFiveMinutes() { assertEquals(5 * 60_000L, lim) }

    @Test fun manualAllowedRespectsTheLimit() {
        val now = 100_000_000L
        assertTrue(WeatherSchedule.manualAllowed(now, 0))
        assertFalse(WeatherSchedule.manualAllowed(now, now - lim + 1))
        assertTrue(WeatherSchedule.manualAllowed(now, now - lim))
        assertFalse(WeatherSchedule.manualAllowed(now, now))
        assertTrue(WeatherSchedule.manualAllowed(500, 1000)) // clock went back
    }
}
