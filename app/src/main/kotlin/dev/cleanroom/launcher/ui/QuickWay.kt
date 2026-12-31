package dev.cleanroom.launcher.ui

import android.content.Context
import android.os.Build

/**
 * Answer 022: what is remembered about the ordinary way to the quick settings, the one of the status-bar service. Two counted failures in a row
 * set a mark, stored with its time and the system's [build]; a single one is only kept here. One for the whole process ([of]), because the first
 * request after each start of the process tries the way again. [now]: the wall clock; [read] and [write]: the stored text.
 */
class QuickMemory(private val build: String, private val now: () -> Long, private val read: () -> String?, private val write: (String?) -> Unit) {
    private var failures = 0
    /** Nothing has been counted since the process started, so a mark is from before. */
    private var fresh = true

    private val markedAt: Long? get() = read()?.split(';', limit = 2)?.takeIf { it.size == 2 && it[1] == build }?.get(0)?.toLongOrNull()
    val marked get() = markedAt != null
    /** A mark less than a day old; one dated in the future counts as old. The settings speak of it only then. */
    val recent get() = markedAt?.let { now() - it in 0 until DAY_MS } == true

    /** Whether the next request tries the ordinary way although there is a mark. With the accessibility access on, its action does it. */
    fun retryDue(access: Boolean) = marked && !access && (fresh || !recent)

    /** A counted failure: the second in a row sets the mark, and one of a retry renews it. */
    fun failed() {
        fresh = false
        if (marked || ++failures >= LIMIT) { failures = 0; write("${now()};$build") }
    }
    fun worked() = forget()
    fun forget() { failures = 0; if (read() != null) write(null) }
    /** For tests on a device: the mark becomes [hours] older. */
    fun age(hours: Int) { markedAt?.let { write("${it - hours * 3_600_000L};$build") } }
    override fun toString() = "counted $failures, " + (markedAt?.let { "mark ${(now() - it) / 60_000} min old" } ?: "no mark")

    companion object {
        const val LIMIT = 2
        const val DAY_MS = 24 * 3_600_000L
        private const val KEY = "quick_settings_mark"
        /** Up to 0.10.0's version code 16: a count that lasted until the system's update. Dropped, never read. */
        private const val OLD_KEY = "quick_settings"
        private var one: QuickMemory? = null

        /** Main thread only. */
        fun of(c: Context): QuickMemory = one ?: run {
            val p = c.applicationContext.getSharedPreferences("routes", Context.MODE_PRIVATE)
            if (p.contains(OLD_KEY)) p.edit().remove(OLD_KEY).apply()
            QuickMemory(Build.FINGERPRINT, System::currentTimeMillis, { try { p.getString(KEY, null) } catch (e: ClassCastException) { null } },
                { v -> p.edit().putString(KEY, v).apply() }).also { one = it }
        }
    }
}

/**
 * Task 024 B2 and answer 022: opens the quick settings by the ordinary way, and by the fallback where that opens nothing. A call without an
 * error may still open nothing, so Home has to lose the window focus. Main thread only; no Android classes, so that every order of events can be tested.
 */
class QuickWay(private val host: Host, private val memory: QuickMemory) {
    interface Host {
        /** Milliseconds that never go back. */
        fun now(): Long
        fun after(ms: Long, run: () -> Unit)
        /** Runs once Home has taken in what had already arrived, a change of the focus above all. */
        fun settled(run: () -> Unit)
        /** Asks the status-bar service. [failed]: the call ended with an error. */
        fun ordinary(failed: () -> Unit)
        /** The accessibility service's action if it is on, otherwise the notifications. */
        fun fallback()
        val access: Boolean
        val resumed: Boolean
        val focused: Boolean
        /** What the user has opened in or from Home, one bit each. */
        val opened: Int
        fun log(text: String)
    }

    private enum class Phase { IDLE, ORDINARY, FALLBACK }
    private var phase = Phase.IDLE
    /** Tells this request's timers from those of an earlier one. */
    private var turn = 0
    private var retry = false
    private var hadFocus = false
    private var seen = 0
    private var fallbackAt = 0L

    fun request() {
        look()
        if (phase != Phase.IDLE) return host.log("asked again during the wait: nothing new")
        val access = host.access
        retry = memory.retryDue(access)
        if (memory.marked && !retry) { host.log("marked${if (access) ", access on" else ""}: the fallback at once; not a retry"); return host.fallback() }
        val mine = ++turn
        phase = Phase.ORDINARY
        hadFocus = host.focused
        seen = host.opened
        host.log("the ordinary way${if (retry) ", a retry" else ""}")
        host.ordinary {
            if (phase == Phase.ORDINARY && turn == mine) { count("an error"); host.fallback() }
        }
        if (phase != Phase.ORDINARY) return
        if (!host.resumed) return end("not counted: Home isn't in front")
        host.after(WAIT_MS) { if (turn == mine && phase == Phase.ORDINARY) host.settled { if (turn == mine) waited() } }
    }

    private fun waited() {
        look()
        if (phase != Phase.ORDINARY) return
        if (!host.focused) return if (hadFocus) worked() else end("not counted: Home had no focus to lose")
        phase = Phase.FALLBACK
        fallbackAt = host.now()
        val mine = turn
        host.fallback()
        // It stays the same request until the fallback is there, so that one asked for meanwhile can't bring a second panel.
        host.after(WAIT_MS) { if (turn == mine && phase == Phase.FALLBACK) end("not counted: the fallback took nothing from Home either") }
    }

    fun focusChanged(has: Boolean) {
        if (phase == Phase.IDLE) return
        if (has) { hadFocus = true; return }
        look()
        if (phase == Phase.IDLE || !hadFocus || !host.resumed) return
        if (phase == Phase.ORDINARY) return worked()
        val took = host.now() - fallbackAt
        if (took > BUSY_MS) end("not counted: busy, the fallback took $took ms") else count("silent, the fallback took $took ms")
    }

    /** Ends the wait if something is open that wasn't. What has been closed since the request counts as new when it opens again. */
    fun look() {
        if (phase == Phase.IDLE) return
        val now = host.opened
        if (now and seen.inv() != 0) end("not counted: something else opened") else seen = seen and now
    }

    /** The user opened something that [Host.opened] can't tell: the notifications, another activity. */
    fun elseOpened() { if (phase != Phase.IDLE) end("not counted: something else opened") }
    fun paused() { if (phase != Phase.IDLE) end("not counted: Home was paused") }

    private fun worked() { memory.worked(); end("worked") }
    private fun count(why: String) { memory.failed(); end("counted: $why") }
    private fun end(what: String) {
        phase = Phase.IDLE
        host.log("$what; ${if (retry) "a retry" else "not a retry"}; $memory")
    }

    companion object {
        /** Home keeps the window focus this long: nothing opened. */
        const val WAIT_MS = 1500L
        /** A fallback that takes longer than this to take the focus says that the phone is busy, not that the way fails. */
        const val BUSY_MS = 500L

        /** Task 025 M3: how far in from the screen's edge on the strip's side a swipe down opens the quick settings. */
        const val ZONE_DP = 24f

        /** Whether a swipe down from [x] starts in that zone, [zone] px wide. */
        fun inZone(x: Float, width: Int, left: Boolean, zone: Float) = if (left) x < zone else x >= width - zone
    }
}
