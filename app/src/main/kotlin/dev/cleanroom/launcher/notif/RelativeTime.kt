package dev.cleanroom.launcher.notif

import android.content.Context
import dev.cleanroom.launcher.R

/**
 * Short time for a notification (spec 06 §6.2, design choice; task 004 C1/T23): "now" under a minute, "5m" under an
 * hour, then the time of day in the system's format (12 or 24 hour, language and region) for the rest of today, and
 * "2d" for earlier days. Words and units come from string resources.
 */
object RelativeTime {
    enum class Kind { NOW, MINUTES, CLOCK, DAYS }

    /** Which form applies; [startOfToday] is local midnight. Pure, for tests. */
    fun kind(now: Long, whenMs: Long, startOfToday: Long): Kind {
        val d = (now - whenMs).coerceAtLeast(0) / 1000
        return when {
            d < 60 -> Kind.NOW
            d < 3600 -> Kind.MINUTES
            whenMs >= startOfToday -> Kind.CLOCK
            else -> Kind.DAYS
        }
    }

    /**
     * The moment (ms, same clock as [whenMs]) at which the text for [whenMs] next changes by itself: the next whole minute
     * of the notification's own age while it reads "now" or minutes (round 12: the row and the panel must change at the
     * same instants, not on a free-running clock tick), else the next midnight ([nextMidnight]), when "2d" counts on. Pure.
     */
    fun nextChange(now: Long, whenMs: Long, startOfToday: Long, nextMidnight: Long): Long {
        val age = (now - whenMs).coerceAtLeast(0)
        return when (kind(now, whenMs, startOfToday)) {
            Kind.NOW, Kind.MINUTES -> whenMs + (age / 60_000 + 1) * 60_000
            Kind.CLOCK, Kind.DAYS -> nextMidnight
        }
    }

    /** [nextChange] with local midnights taken from the default time zone. */
    fun nextChange(now: Long, whenMs: Long): Long {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
        return nextChange(now, whenMs, start, cal.timeInMillis)
    }

    /** Skeleton for the locale's best time pattern: 24-hour or 12-hour (task 004 C1/T23). */
    fun skeleton(is24: Boolean) = if (is24) "Hm" else "hm"

    /** Renders [whenMs] with [pattern] in [locale] and [zone]. Pure, for tests. */
    fun render(whenMs: Long, pattern: String, locale: java.util.Locale, zone: java.util.TimeZone): String =
        java.text.SimpleDateFormat(pattern, locale).apply { timeZone = zone }.format(java.util.Date(whenMs))

    /** Time of day by the system's 12/24-hour setting and the current locale, read afresh on every call. */
    fun clock(context: Context, whenMs: Long): String {
        val locale = context.resources.configuration.locales[0]
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton(android.text.format.DateFormat.is24HourFormat(context)))
        return render(whenMs, pattern, locale, java.util.TimeZone.getDefault())
    }

    fun format(context: Context, now: Long, whenMs: Long): String {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        val d = (now - whenMs).coerceAtLeast(0) / 1000
        return when (kind(now, whenMs, start)) {
            Kind.NOW -> context.getString(R.string.notif_time_now)
            Kind.MINUTES -> context.getString(R.string.notif_time_min, d / 60)
            Kind.CLOCK -> clock(context, whenMs)
            Kind.DAYS -> context.getString(R.string.notif_time_days, ((start - whenMs).coerceAtLeast(0) / 86_400_000L) + 1)
        }
    }
}
