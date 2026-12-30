package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.data.TempUnit
import java.text.NumberFormat
import java.util.Locale

/**
 * Tasks 005 B and 029 D: when the weather updates and how old weather looks, kept apart so that it can be unit tested. Times are ms, the interval is
 * the setting's, in minutes, 0 for Off. [speed]: debug builds can shorten all times by one factor; 1 everywhere else.
 */
object WeatherSchedule {
    private const val MIN = 60_000L
    private const val HOUR = 60 * MIN
    /** The stops of "Update weather automatically", in its order. */
    val STOPS = listOf(0, 30, 60, 120, 240, 360, 720, 1440)
    const val DEFAULT_MINUTES = 240
    /** After a failed attempt the next one comes this much later, if that is sooner than the interval; no interval is shorter. */
    const val RETRY_MS = 30 * MIN
    /** Requests by hand: one in this time, counted from the last that didn't fail. */
    const val MANUAL_LIMIT_MS = 5 * MIN
    /** A time further ahead than this means that the clock was changed. */
    const val AHEAD_MS = 5 * MIN
    /** With Off a value counts as overdue after this. */
    const val OFF_OVERDUE_MS = 4 * HOUR
    const val GONE_MS = 24 * HOUR

    fun valid(minutes: Int): Int = if (minutes in STOPS) minutes else DEFAULT_MINUTES

    /** How long after an attempt the next automatic one may come; null with Off. */
    fun wait(minutes: Int, failed: Boolean, speed: Long = 1): Long? = if (minutes == 0) null else (minutes * MIN).let { if (failed) minOf(it, RETRY_MS) else it } / speed

    /** Whether an automatic attempt may be made now. */
    fun due(now: Long, last: Long, failed: Boolean, minutes: Int, speed: Long = 1): Boolean {
        val wait = wait(minutes, failed, speed) ?: return false
        return last <= 0 || last - now > AHEAD_MS / speed || now - last >= wait
    }

    /** Whether a request by hand may go out now. */
    fun manualAllowed(now: Long, lastManual: Long, speed: Long = 1): Boolean = lastManual <= 0 || now < lastManual || now - lastManual >= MANUAL_LIMIT_MS / speed

    enum class Look { NORMAL, FADED, /** A dash and the neutral symbol. */ GONE }

    /** The age from which a value counts as overdue. */
    fun overdue(minutes: Int, speed: Long = 1): Long = (if (minutes == 0) OFF_OVERDUE_MS else maxOf(minutes * MIN + 30 * MIN, HOUR)) / speed

    /** [age]: now minus the time of the last update that succeeded. */
    fun look(age: Long, minutes: Int, speed: Long = 1): Look = when {
        age >= maxOf(overdue(minutes, speed), GONE_MS / speed) -> Look.GONE
        age >= overdue(minutes, speed) || age < -AHEAD_MS / speed -> Look.FADED
        else -> Look.NORMAL
    }

    /** How long until the look changes, or the age in whole hours that is spoken with an old value. */
    fun nextLook(age: Long, minutes: Int, speed: Long = 1): Long {
        if (age < -AHEAD_MS / speed) return -AHEAD_MS / speed - age
        val hour = (HOUR / speed).coerceAtLeast(1)
        val marks = listOf(overdue(minutes, speed), GONE_MS / speed) + if (look(age, minutes, speed) == Look.NORMAL) emptyList() else listOf((age / hour + 1) * hour)
        return marks.filter { it > age }.min() - age
    }
}

/** Task 005 B1 units and number formatting. */
object WeatherFormat {
    private val FAHRENHEIT_REGIONS = setOf("US", "BS", "BZ", "KY", "PW", "LR", "FM", "MH")

    /** Whether [unit] means Fahrenheit for [locale]. [platformPref] is the platform's answer ("fahrenhe", "celsius", ...) or null. */
    fun fahrenheit(unit: TempUnit, locale: Locale, platformPref: String?): Boolean = when (unit) {
        TempUnit.CELSIUS -> false
        TempUnit.FAHRENHEIT -> true
        TempUnit.AUTO -> when (platformPref) {
            "fahrenhe" -> true
            "celsius", "kelvin" -> false
            else -> locale.country.uppercase(Locale.ROOT) in FAHRENHEIT_REGIONS
        }
    }

    fun toFahrenheit(c: Double) = c * 9.0 / 5.0 + 32.0

    /**
     * "12°" in the locale's digits. The number and the degree sign are wrapped in a left-to-right isolate (U+2066 .. U+2069), so
     * in a right-to-left layout the minus sign and the degree sign stay with the number instead of jumping to the other side.
     */
    fun text(tempC: Double, fahrenheit: Boolean, locale: Locale): String = "\u2066${number(tempC, fahrenheit, locale)}°\u2069"

    /** The rounded temperature in the locale's digits, no unit (for spoken descriptions). */
    fun number(tempC: Double, fahrenheit: Boolean, locale: Locale): String {
        val v = if (fahrenheit) toFahrenheit(tempC) else tempC
        val r = Math.round(v) // a long: never "-0"
        return NumberFormat.getIntegerInstance(locale).apply { isGroupingUsed = false }.format(r)
    }
}
