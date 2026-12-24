package dev.cleanroom.launcher.notif

/**
 * Whether an empty snapshot of the shade is believed while the launcher holds notifications. Removals are normally reported one by
 * one; an answer that is suddenly empty mostly means that the system has cut the listener off for a moment (a profile was removed).
 * It counts once it has been empty for [HOLD_MS], and never while the listener is known to be cut off.
 */
class EmptyGuard {
    private var since = -1L

    /** 0: go on with the snapshot; else how long to wait before looking again. [suspicious]: empty although notifications are held. */
    fun check(suspicious: Boolean, now: Long, cutOffUntil: Long): Long {
        if (!suspicious) { since = -1L; return 0L }
        if (since < 0) since = now
        if (now >= cutOffUntil && now - since >= HOLD_MS) { since = -1L; return 0L }
        return AGAIN_MS
    }

    companion object {
        /** As long as previews may stay after the listener was lost (answer 012 on 06 §9.7: about 1.5 s). */
        const val HOLD_MS = 1500L
        const val AGAIN_MS = 300L
    }
}
