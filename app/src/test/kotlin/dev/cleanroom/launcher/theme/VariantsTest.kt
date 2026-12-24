package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.data.DayTimes
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.WeatherPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs

/** Task 014 A3 to A5, B1; T5, T6, T7, T8. */
class VariantsTest {
    private val noon = ZonedDateTime.of(2026, 6, 1, 12, 0, 0, 0, ZoneOffset.UTC)
    private val midnight = noon.withHour(0)
    private fun shown(s: Settings, systemDark: Boolean = false, now: ZonedDateTime = noon) = Variants.shown(s, true, systemDark, now)

    @Test fun defaultsAreTodaysLook() {
        val dark = setOf("default", "night", "pure_black", "wallpaper_tint", "glass", "clear_glass", "aero", "skeuomorphic", "hive")
        for (t in Themes.ALL) for (sys in listOf(false, true)) {
            val s = shown(Settings(themeId = t.id), sys)
            assertEquals(t.id, s.spec.id)
            assertEquals(t.id, if (t.id == "test") sys else t.id in dark, s.dark)
        }
    }

    @Test fun thePairStaysInStep() {
        var s = Variants.choose(Settings(), "daylight", true)
        assertEquals("daylight" to false, shown(s).let { it.spec.id to it.dark })
        s = Variants.setMode(s, LightDark.DARK, true)
        assertEquals("night", s.themeId); assertEquals("night", shown(s).spec.id)
        s = Variants.setMode(s, LightDark.SYSTEM, true)
        assertEquals("daylight", shown(s, false).spec.id); assertEquals("night", shown(s, true).spec.id)
        val tapped = Variants.choose(s, "night", true) // the marked entry too
        assertEquals(LightDark.DARK, Variants.mode(tapped, Themes.NIGHT)); assertEquals("night", shown(tapped, false).spec.id)
        val flipped = Variants.flip(s, true, true, noon)
        assertEquals("daylight", flipped.themeId); assertEquals(LightDark.LIGHT, Variants.mode(flipped, Themes.NIGHT))
        // Another theme keeps its own value meanwhile.
        val glass = Variants.setMode(Variants.choose(flipped, "glass", true), LightDark.LIGHT, true)
        assertFalse(shown(glass).dark)
        assertEquals(LightDark.LIGHT, Variants.mode(Variants.choose(glass, "paper", true), Themes.FROSTED_GLASS))
        assertTrue(shown(Variants.choose(glass, "default", true)).dark)
        assertEquals(glass.lightDark, Variants.decode(Variants.encode(glass.lightDark)))
    }

    @Test fun flipStoresLightOrDark() {
        for (t in Themes.ALL) for (m in LightDark.entries) {
            val s = Variants.setMode(Settings(themeId = t.id), m, true)
            val before = shown(s).dark
            val f = Variants.flip(s, true, false, noon)
            assertEquals(!before, shown(f).dark)
            assertTrue(Variants.mode(f, Themes.byId(f.themeId, true)) in listOf(LightDark.LIGHT, LightDark.DARK))
        }
    }

    @Test fun followingTheSystemNeedsAndroid10() {
        for (sdk in 26..28) assertFalse(LightDark.SYSTEM in Variants.offered(sdk))
        for (sdk in 29..36) assertEquals(4, Variants.offered(sdk).size)
    }

    @Test fun fixedHours() {
        val s = Variants.setMode(Settings(), LightDark.DAY_NIGHT, true)
        fun dark(s: Settings, h: Int, m: Int) = shown(s, now = noon.withHour(h).withMinute(m)).dark
        assertTrue(dark(s, 6, 59)); assertFalse(dark(s, 7, 0)); assertFalse(dark(s, 18, 59)); assertTrue(dark(s, 19, 0)); assertTrue(dark(s, 0, 0))
        val night = s.copy(lightFrom = 22 * 60, darkFrom = 6 * 60) // light across midnight
        assertFalse(dark(night, 23, 0)); assertFalse(dark(night, 0, 0)); assertFalse(dark(night, 5, 59)); assertTrue(dark(night, 6, 0)); assertTrue(dark(night, 21, 59))
        assertEquals(60_000L, DayNight.untilChange(s, noon.withHour(18).withMinute(59)))
        assertEquals(12 * 3600_000L, DayNight.untilChange(s, noon.withHour(19)))
    }

    @Test fun theSunNeedsWeatherWithAPlace() {
        val place = WeatherPlace("x", 40.7128, -74.0060)
        val on = Settings(weatherOn = true, weatherPlace = place)
        assertEquals(DayTimes.SUN, DayNight.times(on))
        assertEquals(DayTimes.FIXED, DayNight.times(on.copy(weatherOn = false)))
        assertEquals(DayTimes.FIXED, DayNight.times(Settings(weatherOn = true)))
        assertEquals(DayTimes.FIXED, DayNight.times(on.copy(weatherOn = false, dayTimes = DayTimes.SUN))) // the choice is kept
        assertEquals(DayTimes.FIXED, DayNight.times(on.copy(dayTimes = DayTimes.FIXED)))
        val device = on.copy(weatherWhere = dev.cleanroom.launcher.data.WeatherWhere.DEVICE)
        assertEquals(DayTimes.FIXED, DayNight.times(device)); assertEquals(DayTimes.SUN, DayNight.times(device.copy(devicePlace = 1.0 to 2.0)))
    }

    private fun check(lat: Double, lon: Double, date: String, zone: Int, rise: String?, set: String?, up: Boolean) {
        val now = LocalDate.parse(date).atTime(12, 0).atZone(ZoneOffset.ofHours(zone))
        val d = Sun.day(now, lat, lon)
        for ((want, got) in listOf(rise to d.rise, set to d.set)) {
            if (want == null) assertEquals(null, got)
            else assertTrue("$date $lat: $want, got $got", abs(LocalTime.parse(want).toSecondOfDay() - got!!.toLocalTime().toSecondOfDay()) <= 180)
        }
        assertEquals(up, d.up)
        val s = Variants.setMode(Settings(weatherOn = true, weatherPlace = WeatherPlace("x", lat, lon)), LightDark.DAY_NIGHT, true)
        if (rise == null) for (h in 0..23) assertEquals(!up, shown(s, now = now.withHour(h)).dark)
        else {
            assertTrue(shown(s, now = d.rise!!.minusMinutes(1)).dark); assertFalse(shown(s, now = d.rise!!.plusMinutes(1)).dark)
            assertFalse(shown(s, now = d.set!!.minusMinutes(1)).dark); assertTrue(shown(s, now = d.set!!.plusMinutes(1)).dark)
            val wait = DayNight.untilChange(s, d.set!!.minusMinutes(10))
            assertTrue("$wait", wait in 599_000L..602_000L)
        }
    }

    @Test fun sunriseAndSunset() {
        check(40.7128, -74.0060, "2026-06-21", -4, "05:25", "20:31", true)
        check(51.5074, -0.1278, "2026-12-21", 0, "08:04", "15:53", true)
        check(-33.8688, 151.2093, "2026-12-21", 11, "05:41", "20:05", true)
        check(69.6492, 18.9553, "2026-06-21", 2, null, null, true)
        check(69.6492, 18.9553, "2026-12-21", 1, null, null, false)
    }
}
