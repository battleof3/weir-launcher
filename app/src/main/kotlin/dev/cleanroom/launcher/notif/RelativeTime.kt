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
            Kind.CLOCK -> android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(whenMs))
            Kind.DAYS -> context.getString(R.string.notif_time_days, ((start - whenMs).coerceAtLeast(0) / 86_400_000L) + 1)
        }
    }
}
