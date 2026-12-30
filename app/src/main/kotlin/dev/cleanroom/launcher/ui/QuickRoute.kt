package dev.cleanroom.launcher.ui

/**
 * Task 024 B2: whether the status-bar service's way to the quick settings works on this system. Two failures in a row are remembered until
 * the system is updated ([build] changes), so that later swipes don't wait for it. [read] and [write]: the stored text.
 */
class QuickRoute(private val build: String, private val read: () -> String?, private val write: (String?) -> Unit) {
    private val failures: Int get() = read()?.split(';', limit = 2)?.takeIf { it.size == 2 && it[1] == build }?.get(0)?.toIntOrNull() ?: 0
    val broken get() = failures >= LIMIT
    fun failed() = write("${minOf(failures + 1, LIMIT)};$build")
    fun worked() { if (read() != null) write(null) }

    companion object {
        const val LIMIT = 2
        /** Home keeps the window focus this long: nothing opened. */
        const val WAIT_MS = 500L

        /** Task 025 M3: how far in from the screen's edge on the strip's side a swipe down opens the quick settings. */
        const val ZONE_DP = 24f

        /** Whether a swipe down from [x] starts in that zone, [zone] px wide. */
        fun inZone(x: Float, width: Int, left: Boolean, zone: Float) = if (left) x < zone else x >= width - zone

        fun of(c: android.content.Context): QuickRoute {
            val p = c.getSharedPreferences("routes", android.content.Context.MODE_PRIVATE)
            return QuickRoute(android.os.Build.FINGERPRINT, { try { p.getString("quick_settings", null) } catch (e: ClassCastException) { null } }, { v -> p.edit().putString("quick_settings", v).apply() })
        }
    }
}
