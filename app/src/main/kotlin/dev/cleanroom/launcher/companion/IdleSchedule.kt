package dev.cleanroom.launcher.companion

/**
 * Task 018 D2: when idle acts happen. Times in ms on one clock; [random] gives [0, 1). The first act comes 8 to 25 s after the
 * companion settles, the next ones 15 to 45 s apart, and none from [quiet] after the last touch on.
 */
class IdleSchedule(var random: () -> Float, var quiet: Long = 120_000L) {
    var lastTouch = 0L
        private set
    /** The next act's time, or [NEVER]. */
    var next = NEVER
        private set

    fun touched(now: Long) { lastTouch = now; next = NEVER }
    fun settled(now: Long) { next = now + between(8_000, 25_000) }
    fun acted(now: Long) { next = now + between(15_000, 45_000) }
    fun stop() { next = NEVER }
    /** When the quiet time ends. */
    val end get() = lastTouch + quiet
    fun over(now: Long) = now >= end
    /** [next] if an act may still start then. */
    fun due(): Long = if (next < end) next else NEVER

    private fun between(a: Int, b: Int): Long = a + (random() * (b - a)).toLong()

    companion object { const val NEVER = Long.MAX_VALUE }
}
