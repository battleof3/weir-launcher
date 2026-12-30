package dev.cleanroom.launcher.ui

import dev.cleanroom.launcher.motion.Pull

/**
 * Task 031 B to D: Home's shift under the finger, its spring back, and the one motion with which a swipe opens search. One clock drives all of it, so
 * that nothing can end half done: [finish] and [drop] put everything in its place from any point.
 */
class HomeMotion(private val density: Float, private val host: Host) {
    interface Host {
        /** Draws Home's content [px] from its place. */
        fun shift(px: Float)
        /** Home, the strip and what belongs to them, 1 to 0. */
        fun homeAlpha(a: Float)
        /** Search's own alpha, and field and results [px] from their place toward the field's side. */
        fun search(alpha: Float, px: Float)
        /** Search has arrived, or the opening was ended: Home no longer shows behind it. */
        fun arrived()
    }

    var s = 0f
        private set
    /** Search is coming in and Home is leaving. */
    var opening = false
        private set
    /** Home is still seen while it leaves. */
    var leaving = false
        private set

    private var from = 0f
    private var springTime = 0f
    private var time = 0f
    private val spring = FrameLoop { dt -> springTime += dt; settle(); s != 0f }
    /** By the real time: a slow first frame must not make search later. */
    private val arrival = FrameLoop(longest = 1f) { dt -> time += dt; arrive() }

    private fun settle() = set(Pull.spring(from / density, 0f, springTime) * density)
    private fun set(px: Float) { if (px != s) { s = px; host.shift(px) } }

    fun hold() { if (!opening) spring.stop() }
    fun pull(px: Float) { if (opening) return; spring.stop(); set(px) }

    /** From rest, on the spring of the lists' ends. */
    fun springBack() {
        if (opening || s == 0f || spring.running) return
        from = s; springTime = 0f
        spring.wake()
    }

    fun open() {
        spring.stop()
        from = s; time = 0f; opening = true; leaving = true
        host.search(0f, OFFSET * density)
        arrival.wake()
    }

    private fun arrive(): Boolean {
        val moved = (time / MOVE).coerceAtMost(1f)
        host.search((time / FADE_IN).coerceAtMost(1f), if (moved == 1f) 0f else OFFSET * density * (1 - moved) * (1 - moved) * (1 - moved))
        if (leaving) {
            set(Pull.spring(from / density, 0f, time) * density)
            val left = (time / FADE_OUT).coerceAtMost(1f)
            if (left < 1f) host.homeAlpha(1f - left) else gone()
        }
        if (moved < 1f) return true
        opening = false
        host.arrived()
        return false
    }

    private fun gone() { leaving = false; set(0f); host.arrived(); host.homeAlpha(1f) }

    /** The opening ends at once, with search in its place. */
    fun finish() {
        if (!opening) return
        arrival.stop(); opening = false
        if (leaving) gone()
        host.search(1f, 0f)
    }

    /** Search closes on its way in: Home is whole, and search stays as far as it has come, to fade from there. */
    fun turnBack() {
        if (!opening) return
        arrival.stop(); opening = false; leaving = false
        set(0f); host.homeAlpha(1f)
    }

    /** Home is in its place at once. */
    fun drop() { spring.stop(); if (!opening) set(0f) }

    companion object {
        /** D: how far outside its place search begins, dp. */
        const val OFFSET = 24f
        /** Seconds. */
        const val FADE_OUT = 0.1f
        const val FADE_IN = 0.1f
        const val MOVE = 0.18f
    }
}
