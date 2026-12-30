package dev.cleanroom.launcher.ui

import android.view.Choreographer

/**
 * Tasks 017 and 018: the one way things on Home move by themselves. [step] runs once per screen frame, before that frame is laid
 * out and drawn, and says whether another one is needed; when it returns false nothing is scheduled any more, so at rest there
 * are no frames and no callbacks. Movement goes by the time given, never by the number of frames.
 *
 * Changes made while a touch or a scroll is handled need no loop: they are applied at once and are in the same frame.
 * Main thread only.
 */
class FrameLoop(private val longest: Float = LONGEST, private val step: (dtSeconds: Float) -> Boolean) {
    private var last = 0L
    /** A next frame is asked for. */
    var running = false
        private set
    /** Frames this loop has caused in this process (debug helpers read it). */
    var frames = 0L
        private set

    private val callback = Choreographer.FrameCallback { now ->
        if (!running) return@FrameCallback
        // The first frame after a start counts as one frame's time; a stall longer than [longest] is not made up for in one jump.
        val dt = if (last == 0L) FIRST else ((now - last) / 1e9f).coerceIn(0f, longest)
        last = now
        running = false // [step] may call [wake] or [stop] itself
        frames++
        if (step(dt)) wake() else if (!running) last = 0L
    }

    /** Asks for the next frame, unless that has been done. */
    fun wake() {
        if (running) return
        running = true
        Choreographer.getInstance().postFrameCallback(callback)
    }

    fun stop() {
        if (running) Choreographer.getInstance().removeFrameCallback(callback)
        running = false; last = 0L
    }

    private companion object {
        const val FIRST = 1f / 60f
        const val LONGEST = 0.1f
    }
}
