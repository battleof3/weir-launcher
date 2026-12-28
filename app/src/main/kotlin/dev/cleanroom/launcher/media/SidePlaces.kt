package dev.cleanroom.launcher.media

import android.media.session.PlaybackState

/** Task 022 A1: what a place beside play/pause shows, the best first. */
enum class Offer { SKIP, JUMP, NONE;
    companion object {
        fun back(actions: Long) = of(actions, PlaybackState.ACTION_SKIP_TO_PREVIOUS, PlaybackState.ACTION_REWIND)
        fun forward(actions: Long) = of(actions, PlaybackState.ACTION_SKIP_TO_NEXT, PlaybackState.ACTION_FAST_FORWARD)
        private fun of(actions: Long, skip: Long, jump: Long) = if (actions and skip != 0L) SKIP else if (actions and jump != 0L) JUMP else NONE
    }
}

/**
 * Task 022 A5: one of the two places, for one session. A better offer shows at once. One that is taken back stays for [CALM_MS], counted
 * from the end of a state in which players take actions back for a moment ([update]'s busy), and never longer than [MOST_MS] in all.
 * Pure arithmetic: the times come from outside.
 */
class SidePlace {
    var shown: Offer? = null; private set
    private var latest = Offer.NONE
    private var takenAt = NEVER
    private var calmFrom = NEVER

    /** The session says [offer] now. Returns when to ask again with [tick], or [NEVER]. */
    fun update(offer: Offer, busy: Boolean, now: Long): Long {
        latest = offer
        val s = shown
        if (s == null || offer <= s) { shown = offer; takenAt = NEVER; calmFrom = NEVER; return NEVER }
        if (takenAt == NEVER) takenAt = now
        if (busy) calmFrom = NEVER else if (calmFrom == NEVER) calmFrom = now
        return tick(now)
    }

    fun tick(now: Long): Long {
        if (takenAt == NEVER) return NEVER
        val end = minOf(takenAt + MOST_MS, if (calmFrom == NEVER) Long.MAX_VALUE else calmFrom + CALM_MS)
        if (now < end) return end
        shown = latest; takenAt = NEVER; calmFrom = NEVER
        return NEVER
    }

    companion object {
        const val CALM_MS = 1000L
        const val MOST_MS = 5000L
        const val NEVER = Long.MIN_VALUE
        /** States in which a player may take its actions back for a moment. */
        fun busy(state: Int) = state == PlaybackState.STATE_BUFFERING || state == PlaybackState.STATE_CONNECTING ||
            state == PlaybackState.STATE_SKIPPING_TO_NEXT || state == PlaybackState.STATE_SKIPPING_TO_PREVIOUS || state == PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM
    }
}
