package dev.cleanroom.launcher.notif

/** Short relative time for a notification: "now", "5m", "3h", "2d" (spec 06 §6.2, design choice). */
object RelativeTime {
    fun format(now: Long, whenMs: Long): String {
        val d = (now - whenMs).coerceAtLeast(0) / 1000
        return when {
            d < 60 -> "now"
            d < 3600 -> "${d / 60}m"
            d < 86400 -> "${d / 3600}h"
            else -> "${d / 86400}d"
        }
    }
}
