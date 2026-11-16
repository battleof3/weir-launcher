package dev.cleanroom.launcher.notif

/**
 * Debounce with a ceiling for bursts of notification changes (spec 06 §9.5). Every change restarts a short quiet period,
 * so a burst gives one publication straight to the final state; the ceiling keeps a never-ending stream from starving
 * the screen (the first change of a burst is never held longer than [maxMs]).
 * Pure: the caller supplies the clock and does the scheduling.
 */
class Coalescer(private val quietMs: Long, private val maxMs: Long) {
    private var first = -1L

    /** A change happened at [now]; returns the delay after which to publish (replacing any pending publication). */
    fun onChange(now: Long): Long {
        if (first < 0) first = now
        return minOf(quietMs, maxOf(0L, first + maxMs - now))
    }

    /** The publication ran: the next change starts a new burst. */
    fun published() { first = -1L }
}
