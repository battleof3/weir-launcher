package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.data.DayTimes
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.WeatherWhere
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Task 014 A3 to A5 and B1: which theme and variant the settings ask for. Pure functions of the settings, the system's dark mode
 * and the time, so the first frame, the previews, the tile and the tests all get the same answer.
 */
object Variants {
    /** What is shown: the entry of the theme setting (for the pair of A3 the one of the variant shown) and its variant. */
    data class Shown(val spec: ThemeSpec, val dark: Boolean)

    /** Follow the system is offered from Android 10 (A4). */
    fun offered(sdk: Int): List<LightDark> = LightDark.entries.filter { it != LightDark.SYSTEM || sdk >= 29 }

    /** "Light or dark" of [spec]. A pair without a stored value has the value of the entry chosen (A3). */
    fun mode(s: Settings, spec: ThemeSpec): LightDark = s.lightDark[spec.modeKey] ?: spec.defaultMode

    /** The variant of [mode] at [now]. */
    fun dark(mode: LightDark, s: Settings, systemDark: Boolean, now: ZonedDateTime): Boolean = when (mode) {
        LightDark.LIGHT -> false
        LightDark.DARK -> true
        LightDark.SYSTEM -> systemDark
        LightDark.DAY_NIGHT -> DayNight.isNight(s, now)
    }

    fun shown(s: Settings, debug: Boolean, systemDark: Boolean, now: ZonedDateTime): Shown {
        val spec = Themes.byId(s.themeId, debug)
        val dark = dark(mode(s, spec), s, systemDark, now)
        return if (spec.only == null) Shown(spec, dark) else Shown(if (dark) Themes.NIGHT else Themes.DAYLIGHT, dark)
    }

    /** The settings after choosing the theme [id]: Daylight and Night also set their pair's value (A3). */
    fun choose(s: Settings, id: String, debug: Boolean): Settings {
        val only = Themes.byId(id, debug).only ?: return s.copy(themeId = id)
        return s.copy(themeId = id, lightDark = s.lightDark + (ThemeSpec.PAIR_KEY to if (only) LightDark.DARK else LightDark.LIGHT))
    }

    /** The settings after choosing [mode] for the current theme; Light and Dark move the pair's mark (A3). */
    fun setMode(s: Settings, mode: LightDark, debug: Boolean): Settings {
        val spec = Themes.byId(s.themeId, debug)
        val id = if (spec.only == null) s.themeId else when (mode) {
            LightDark.LIGHT -> Themes.DAYLIGHT_ID
            LightDark.DARK -> Themes.NIGHT_ID
            else -> s.themeId
        }
        return s.copy(themeId = id, lightDark = s.lightDark + (spec.modeKey to mode))
    }

    /** B1: the other variant than the one shown now, stored as Light or Dark. */
    fun flip(s: Settings, debug: Boolean, systemDark: Boolean, now: ZonedDateTime): Settings =
        setMode(s, if (shown(s, debug, systemDark, now).dark) LightDark.LIGHT else LightDark.DARK, debug)

    fun encode(m: Map<String, LightDark>) = m.entries.sortedBy { it.key }.joinToString(";") { it.key + "=" + it.value.id }
    fun decode(s: String?): Map<String, LightDark> = s.orEmpty().split(';').mapNotNull { e ->
        LightDark.fromId(e.substringAfter('=', ""))?.let { e.substringBefore('=') to it }
    }.toMap()
}

/** Task 014 A5: day and night by fixed hours or by the sun. */
object DayNight {
    /** The place Sunrise and sunset uses: null while weather is off or no place is known. */
    fun place(s: Settings): Pair<Double, Double>? = when {
        !s.weatherOn -> null
        s.weatherWhere == WeatherWhere.DEVICE -> s.devicePlace
        else -> s.weatherPlace?.let { it.lat to it.lon }
    }

    /** What decides now: the sun only with a place, whatever was chosen (the choice is kept). */
    fun times(s: Settings): DayTimes = if (place(s) == null) DayTimes.FIXED else s.dayTimes ?: DayTimes.SUN

    fun isNight(s: Settings, now: ZonedDateTime): Boolean {
        val p = place(s)
        if (p != null && times(s) == DayTimes.SUN) return !Sun.isUp(now.toInstant(), p.first, p.second)
        return !fixedLight(now.hour * 60 + now.minute, s.lightFrom, s.darkFrom)
    }

    /** Fixed hours, minutes of the day: light from [light] up to [dark]; may span midnight. */
    fun fixedLight(minute: Int, light: Int, dark: Int): Boolean =
        if (light < dark) minute in light until dark else minute >= light || minute < dark

    /** Milliseconds from [now] to the next change, or to a time to look again (never more than a day). */
    fun untilChange(s: Settings, now: ZonedDateTime): Long {
        val p = place(s)
        val day = 86_400_000L
        if (p != null && times(s) == DayTimes.SUN) {
            val from = now.toInstant()
            val up = Sun.isUp(from, p.first, p.second)
            var a = from
            while (a.toEpochMilli() - from.toEpochMilli() < day) {
                val b = a.plusSeconds(600)
                if (Sun.isUp(b, p.first, p.second) != up) return Sun.crossing(a, b, p.first, p.second).toEpochMilli() - from.toEpochMilli() + 1
                a = b
            }
            return day
        }
        fun at(minute: Int): Long {
            var t = now.toLocalDate().atTime(minute / 60, minute % 60).atZone(now.zone)
            if (!t.isAfter(now)) t = now.toLocalDate().plusDays(1).atTime(minute / 60, minute % 60).atZone(now.zone)
            return t.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
        }
        return minOf(at(s.lightFrom), at(s.darkFrom)).coerceIn(1, day)
    }
}

/** Sunrise and sunset worked out on the device (low-precision solar position, better than a minute this century). */
object Sun {
    /** The sun's center at sunrise and sunset: 0.833 degrees below the horizon. */
    private const val HORIZON = -0.833

    /** The height of the sun's center above the horizon in degrees. */
    fun altitude(t: Instant, lat: Double, lon: Double): Double {
        val d = t.toEpochMilli() / 86_400_000.0 + 2440587.5 - 2451545.0 // days from J2000
        val g = Math.toRadians(357.529 + 0.98560028 * d)
        val q = 280.459 + 0.98564736 * d
        val l = Math.toRadians(q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val ra = Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l))
        val dec = Math.asin(Math.sin(e) * Math.sin(l))
        val sidereal = Math.toRadians((18.697374558 + 24.06570982441908 * d) * 15 + lon)
        val phi = Math.toRadians(lat)
        return Math.toDegrees(Math.asin(Math.sin(phi) * Math.sin(dec) + Math.cos(phi) * Math.cos(dec) * Math.cos(sidereal - ra)))
    }

    fun isUp(t: Instant, lat: Double, lon: Double) = altitude(t, lat, lon) > HORIZON

    /** The moment between [a] and [b] at which the sun crosses the horizon, to a tenth of a second. */
    fun crossing(a: Instant, b: Instant, lat: Double, lon: Double): Instant {
        var lo = a.toEpochMilli(); var hi = b.toEpochMilli()
        val up = isUp(a, lat, lon)
        while (hi - lo > 100) { val m = (lo + hi) / 2; if (isUp(Instant.ofEpochMilli(m), lat, lon) == up) lo = m else hi = m }
        return Instant.ofEpochMilli(hi)
    }

    /** Sunrise and sunset on the local day of [now]; [rise] or [set] null when there is none, [up] = the sun at noon then. */
    class Day(val rise: ZonedDateTime?, val set: ZonedDateTime?, val up: Boolean)

    fun day(now: ZonedDateTime, lat: Double, lon: Double): Day {
        val zone: ZoneId = now.zone
        val end = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        var a = now.toLocalDate().atStartOfDay(zone).toInstant()
        var rise: ZonedDateTime? = null; var set: ZonedDateTime? = null
        while (a < end) {
            val b = minOf(a.plusSeconds(600), end)
            val up = isUp(a, lat, lon)
            if (up != isUp(b, lat, lon)) crossing(a, b, lat, lon).atZone(zone).let { if (up) set = it else rise = it }
            a = b
        }
        return Day(rise, set, isUp(now.toLocalDate().atTime(12, 0).atZone(zone).toInstant(), lat, lon))
    }
}
