package dev.cleanroom.launcher.dot

import kotlin.math.abs
import kotlin.math.hypot

/** The seven gestures of the dot button, in the order the options menu lists them (spec 05 §6). */
enum class Gesture(val id: String) {
    TAP("tap"),
    SWIPE_UP("swipe_up"),
    SWIPE_DOWN("swipe_down"),
    SWIPE_LEFT("swipe_left"),
    SWIPE_RIGHT("swipe_right"),
    DOUBLE_TAP("double_tap"),
    LONG_PRESS("long_press");

    val isSwipe get() = this == SWIPE_UP || this == SWIPE_DOWN || this == SWIPE_LEFT || this == SWIPE_RIGHT

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id }

        /** Direction of a displacement: the dominant axis wins, an exact tie counts as vertical (spec 05 §4). */
        fun swipeFor(dx: Float, dy: Float): Gesture = when {
            abs(dx) > abs(dy) -> if (dx > 0) SWIPE_RIGHT else SWIPE_LEFT
            else -> if (dy > 0) SWIPE_DOWN else SWIPE_UP
        }
    }
}

/** Functional thresholds of spec 05 §3-§8. Changing any of them changes which gesture the user gets. */
object DotTiming {
    /** Long-press action assigned: a release before this is a tap (§5). */
    const val TAP_CUTOFF_MS = 150L
    /** Long-press action assigned: the long press registers here (§6). */
    const val LONG_PRESS_REGISTERED_MS = 300L
    /** Long-press action assigned: hold for menu (1000 ms after registration) (§6). */
    const val HOLD_FOR_MENU_MS = 1300L
    /** Swipe commit by slow drag: displacement beyond this many slops (§4). */
    const val COMMIT_SLOPS = 3f
    /** Icon preview appears beyond this many slops of displacement, and goes below [PREVIEW_OFF_SLOPS] (§8). */
    const val PREVIEW_ON_SLOPS = 1.5f
    const val PREVIEW_OFF_SLOPS = 1f
    /** Preview of a drag / long press stays this long after release (§8). */
    const val PREVIEW_HOLD_AFTER_RELEASE_MS = 350L
    /** Flash of the action icon for tap, double tap and early long press (§8). */
    const val FLASH_MS = 450L
    /** A tap reported within this long after a swipe ran is ignored (§3). */
    const val SWIPE_TAP_SUPPRESS_MS = 400L
}

/**
 * Release speed over the final window of a gesture (spec 05 §4): the average speed between the oldest sample no more
 * than [windowMs] before the last one and the last sample, so earlier slow movement does not dilute a flick.
 */
class ReleaseSpeed(private val windowMs: Long = 100L) {
    private val t = LongArray(CAP); private val x = FloatArray(CAP); private val y = FloatArray(CAP)
    private var n = 0

    fun clear() { n = 0 }

    fun add(time: Long, px: Float, py: Float) {
        if (n == CAP) { System.arraycopy(t, 1, t, 0, CAP - 1); System.arraycopy(x, 1, x, 0, CAP - 1); System.arraycopy(y, 1, y, 0, CAP - 1); n-- }
        t[n] = time; x[n] = px; y[n] = py; n++
    }

    /** Speed in px/s; 0 with fewer than two samples. */
    fun speed(): Float {
        if (n < 2) return 0f
        val last = n - 1
        var first = last - 1
        while (first > 0 && t[last] - t[first - 1] <= windowMs) first--
        val dt = (t[last] - t[first]).coerceAtLeast(1L)
        return hypot(x[last] - x[first], y[last] - y[first]) * 1000f / dt
    }

    private companion object { const val CAP = 64 }
}

/** Platform values the recogniser needs; injected so that the state machine is a pure, testable class. */
class DotConfig(
    val slop: Float,
    val minFlingVelocity: Float,
    val longPressTimeoutMs: Long,
    val doubleTapTimeoutMs: Long,
)

/** Time source and one-shot timers (a Handler in the app, a fake clock in tests). */
interface DotScheduler {
    fun now(): Long
    fun post(delayMs: Long, task: Runnable): Any
    fun cancel(token: Any)
    /**
     * Runs [task] once the input that is already waiting has been delivered (on a device: the next frame, after its input
     * phase). Timer decisions go through it, so a timer that fires while a stalled main thread still holds the touch's moves
     * in the input queue cannot win over them (QA r14 005 T11). Tests run it at once.
     */
    fun afterInput(task: Runnable) { task.run() }
}

/** What the recogniser asks the button to do. All calls happen on the UI thread. */
interface DotOutput {
    /** Run the action assigned to [gesture]. Called for swipes only when assigned; always for taps (host opens the picker). */
    fun run(gesture: Gesture)
    fun openMenu()
    /** Haptic tick (the host respects the system haptics setting). */
    fun tick()
    fun halo(bright: Boolean)
    fun shake()
    /** Show the icon of [gesture]'s action instead of the normal icon, or the normal icon when null. */
    fun preview(gesture: Gesture?)
}

/**
 * The dot button's gesture state machine (spec 05 §3 to §8). Feed it down/move/up/cancel events with the
 * pointer's raw coordinates; it reports through [DotOutput]. [assigned] tells which gestures hold an action.
 */
class DotGestureRecognizer(
    private val cfg: DotConfig,
    private val env: DotScheduler,
    private val assigned: (Gesture) -> Boolean,
    private val out: DotOutput,
) {
    private var active = false
    private var ended = false          // something already ran (swipe, long press, menu): the touch has no more meaning
    private var dragging = false
    private var moves = 0              // moves seen since the down
    private var registered = false     // long press registered (long-press action assigned)
    private var lpAssigned = false
    private var downT = 0L
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var previewing = false     // a non-normal icon is shown
    private var previewG: Gesture? = null
    private var pendingTap = false     // first tap released, waiting for a second one
    private var lastSwipeAt = Long.MIN_VALUE / 2

    private var touchId = 0
    private var tLongPress: Any? = null
    private var tRegister: Any? = null
    private var tMenu: Any? = null
    private var tTapWait: Any? = null
    private var tPreviewReset: Any? = null

    val isActive get() = active

    /** True when a click the platform reports now should be dropped (a swipe ran within 400 ms; §3). */
    fun shouldIgnorePlatformTap(): Boolean = env.now() - lastSwipeAt < DotTiming.SWIPE_TAP_SUPPRESS_MS

    /**
     * [time] is the event's own time stamp (uptime base). All decisions that compare "how long was it held" use event
     * times, never the moment the main thread got round to the event: a stall at start-up (class loading, JIT, first
     * layout) must not turn a 60 ms tap into an early long press (QA r5, criterion 16).
     */
    fun onDown(x: Float, y: Float, time: Long = env.now()) {
        cancelTimers()
        cancel(::tPreviewReset)
        if (previewing) { previewing = false; previewG = null; out.preview(null) }
        active = true; ended = false; dragging = false; registered = false; moves = 0
        downT = time; downX = x; downY = y; lastX = x; lastY = y
        lpAssigned = assigned(Gesture.LONG_PRESS)
        val id = ++touchId
        // When a timer fires, its decision waits until the input already queued has been seen (a late-delivered swipe's moves
        // come first), and only applies to the touch it was set for. Timers count from when the down was handled, so a down
        // delivered late (stalled start-up) leaves room for the rest of the touch to arrive; the release still judges by the
        // events' own times.
        fun timer(ms: Long, f: () -> Unit): Any = env.post(ms) { env.afterInput { if (id == touchId) f() } }
        if (lpAssigned) {
            tRegister = timer(DotTiming.LONG_PRESS_REGISTERED_MS) { onRegister() }
            tMenu = timer(DotTiming.HOLD_FOR_MENU_MS) { onHoldForMenu() }
        } else {
            tLongPress = timer(cfg.longPressTimeoutMs) { onPlainLongPress() }
        }
    }

    fun onMove(x: Float, y: Float, time: Long = env.now()) {
        if (!active || ended) return
        moves++
        lastX = x; lastY = y
        val dx = x - downX; val dy = y - downY
        val d = hypot(dx, dy)
        if (registered && time - downT >= DotTiming.LONG_PRESS_REGISTERED_MS) {
            // Registered: the touch is a long press whatever the finger does now (§6, criterion 21).
            setPreview(Gesture.LONG_PRESS)
            return
        }
        if (!dragging && d > cfg.slop) {
            dragging = true
            if (registered) { registered = false; setPreview(null) } // the timer was late: this movement came before 300 ms
            cancel(::tLongPress); cancel(::tRegister); cancel(::tMenu)
            dropPendingTap()
        }
        if (dragging) {
            if (d <= cfg.slop * DotTiming.PREVIEW_OFF_SLOPS) setPreview(null)
            else if (d > cfg.slop * DotTiming.PREVIEW_ON_SLOPS) {
                val g = Gesture.swipeFor(dx, dy)
                setPreview(if (assigned(g)) g else null)
            }
        }
    }

    /** [speed]: release speed in px/s (magnitude of the velocity vector). */
    fun onUp(x: Float, y: Float, speed: Float, time: Long = env.now()) {
        if (!active) return
        active = false
        cancelTimers()
        if (ended) { schedulePreviewReset(); return }
        lastX = x; lastY = y
        val now = env.now()
        val held = time - downT
        // A stalled main thread (start-up) can deliver the release without the movement before it: the release point itself
        // shows that the finger travelled, so it is a swipe, not a tap (QA r12 T11).
        // A release far from the down with no move at all in between is a swipe whatever the times say: a finger cannot jump,
        // only the delivery was held up (QA r14 005 T11: the down handled about 1 s late, then the release alone).
        if (!dragging && hypot(x - downX, y - downY) > cfg.slop &&
            (moves == 0 || (!registered && held < (if (lpAssigned) DotTiming.LONG_PRESS_REGISTERED_MS else cfg.longPressTimeoutMs)))) {
            registered = false
            dragging = true
            if (previewing) { previewing = false; previewG = null; out.preview(null) }
            dropPendingTap()
        }
        if (!dragging) {
            // Timers may have run late (main thread busy) or not yet: the event times decide, not the timers.
            if (lpAssigned) {
                if (registered && held < DotTiming.TAP_CUTOFF_MS) { registered = false; setPreview(null) }
                else if (!registered && held >= DotTiming.LONG_PRESS_REGISTERED_MS) registered = true
            } else if (held >= cfg.longPressTimeoutMs) { // the long-press timer had not run yet
                ended = true; dropPendingTap(); out.tick(); out.shake(); out.halo(true); out.openMenu(); return
            }
        }
        when {
            dragging -> {
                val dx = x - downX; val dy = y - downY
                val commit = speed > cfg.minFlingVelocity || hypot(dx, dy) > cfg.slop * DotTiming.COMMIT_SLOPS
                if (commit) {
                    val g = Gesture.swipeFor(dx, dy)
                    lastSwipeAt = now
                    if (assigned(g)) out.run(g)
                }
            }
            registered -> out.run(Gesture.LONG_PRESS)
            lpAssigned && held >= DotTiming.TAP_CUTOFF_MS -> {
                // Early long press, decided on release (150..300 ms).
                dropPendingTap()
                out.tick(); out.halo(false)
                setPreview(Gesture.LONG_PRESS, flash = true)
                out.run(Gesture.LONG_PRESS) // at the release, no added wait (004 A3)
                return
            }
            else -> { onTap(); return }
        }
        schedulePreviewReset()
    }

    /** The system took the touch away: nothing runs, no feedback, the icon goes back at once (§3). */
    fun onCancel() {
        if (!active) return
        active = false; ended = true
        cancelTimers()
        cancel(::tPreviewReset)
        if (previewing) { previewing = false; previewG = null; out.preview(null) }
    }

    /** Drops timers and any pending state (view detached or button hidden). */
    fun reset() {
        cancelTimers(); cancel(::tTapWait); cancel(::tPreviewReset)
        pendingTap = false; active = false
        if (previewing) { previewing = false; previewG = null; out.preview(null) }
    }

    // ---- taps

    private fun onTap() {
        if (pendingTap) {
            cancel(::tTapWait); pendingTap = false
            if (assigned(Gesture.DOUBLE_TAP)) runWithFlash(Gesture.DOUBLE_TAP) else runWithFlash(Gesture.TAP)
            return
        }
        if (assigned(Gesture.DOUBLE_TAP)) {
            pendingTap = true
            tTapWait = env.post(cfg.doubleTapTimeoutMs) { pendingTap = false; tTapWait = null; runWithFlash(Gesture.TAP) }
        } else runWithFlash(Gesture.TAP)
    }

    private fun runWithFlash(g: Gesture) {
        if (assigned(g)) setPreview(g, flash = true)
        out.run(g)
    }

    private fun dropPendingTap() {
        if (pendingTap) { pendingTap = false; cancel(::tTapWait) }
    }

    // ---- timers

    private fun onPlainLongPress() {
        tLongPress = null
        if (!active || dragging || ended) return
        ended = true
        dropPendingTap()
        // 003 A05.7: the plain long press plays the same feedback as hold for menu.
        out.tick(); out.shake(); out.halo(true)
        out.openMenu()
    }

    private fun onRegister() {
        tRegister = null
        if (!active || dragging || ended) return
        registered = true
        dropPendingTap()
        out.tick(); out.halo(false)
        setPreview(Gesture.LONG_PRESS)
    }

    private fun onHoldForMenu() {
        tMenu = null
        if (!active || !registered || ended) return
        ended = true
        out.tick()
        setPreview(null)
        out.shake(); out.halo(true)
        out.openMenu()
    }

    // ---- preview

    private fun setPreview(g: Gesture?, flash: Boolean = false) {
        cancel(::tPreviewReset)
        if (g == null) {
            if (previewing) { previewing = false; previewG = null; out.preview(null) }
            return
        }
        if (previewing && previewG == g && !flash) return
        previewing = true; previewG = g
        out.preview(g)
        if (flash) tPreviewReset = env.post(DotTiming.FLASH_MS) { tPreviewReset = null; clearPreview() }
    }

    private fun schedulePreviewReset() {
        if (!previewing) return
        cancel(::tPreviewReset)
        tPreviewReset = env.post(DotTiming.PREVIEW_HOLD_AFTER_RELEASE_MS) { tPreviewReset = null; clearPreview() }
    }

    private fun clearPreview() { if (previewing) { previewing = false; previewG = null; out.preview(null) } }

    private fun cancelTimers() { cancel(::tLongPress); cancel(::tRegister); cancel(::tMenu) }

    private fun cancel(ref: kotlin.reflect.KMutableProperty0<Any?>) {
        ref.get()?.let { env.cancel(it) }
        ref.set(null)
    }
}
