package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.data.TempUnit
import java.text.NumberFormat
import java.util.Locale

/** Task 005 B3/B1: the pure rules of the weather schedule and of what is shown, kept apart so they can be unit tested. */
object WeatherSchedule {
    /** Hard floor of the refresh interval in release builds: at most one attempt per 30 minutes (task 005 B3). */
    const val MIN_INTERVAL_MS = 30 * 60_000L
    /** Data younger than this is shown normally; older (up to [HIDE_MS]) it is shown faded. */
    const val FRESH_MS = 60 * 60_000L
    /** Data older than this is hidden. */
    const val HIDE_MS = 6 * 60 * 60_000L

    /** Never below [MIN_INTERVAL_MS] unless this is a debug build and a positive [overrideMs] was set. */
    fun interval(debug: Boolean, overrideMs: Long): Long = if (debug && overrideMs > 0) overrideMs else MIN_INTERVAL_MS
    fun fresh(debug: Boolean, overrideMs: Long): Long = if (debug && overrideMs > 0) overrideMs else FRESH_MS
    fun hide(debug: Boolean, overrideMs: Long): Long = if (debug && overrideMs > 0) overrideMs else HIDE_MS

    enum class Shown { NORMAL, FADED, HIDDEN }

    /** [age] is now minus the time the data were received; a clock set back (negative age) counts as just received. */
    fun shown(age: Long, freshMs: Long, hideMs: Long): Shown = when {
        age >= hideMs -> Shown.HIDDEN
        age >= freshMs -> Shown.FADED
        else -> Shown.NORMAL
    }

    /** Task 006 A1: manual refresh attempts are allowed at most once per 5 minutes; within that a manual request makes none. */
    const val MANUAL_LIMIT_MS = 5 * 60_000L

    fun manualLimit(debug: Boolean, overrideMs: Long): Long = if (debug && overrideMs > 0) overrideMs else MANUAL_LIMIT_MS

    /** Whether a manual request may make a network request now (the last manual attempt is older than [limitMs], never, or the clock went back). */
    fun manualAllowed(now: Long, lastManual: Long, limitMs: Long): Boolean = lastManual <= 0 || now < lastManual || now - lastManual >= limitMs

    /** Whether an attempt is due: the last one is at least [intervalMs] ago (or never, or the clock went back). */
    fun due(now: Long, lastAttempt: Long, intervalMs: Long): Boolean = lastAttempt <= 0 || now < lastAttempt || now - lastAttempt >= intervalMs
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
