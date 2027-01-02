package dev.cleanroom.launcher

import android.content.Context
import android.util.Log
import dev.cleanroom.launcher.net.LogSafe
import java.time.ZonedDateTime

/**
 * Task 011 C4: the values and logs of the debug-only aids. This is the debug builds' object; release builds have the one of
 * src/release, where every value is a constant "not set" and every call is empty.
 */
object DebugAids {
    /** DEBUG_LOOK `clock`: the time day and night go by. */
    @Volatile var clock: (() -> ZonedDateTime)? = null
    /** DEBUG_LOOK `colors`: wallpaper colors standing in for the platform's (empty = none reported). */
    @Volatile var wallpaperColors: List<Int>? = null
    /** DEBUG_LOOK `android80`: behave as if the platform reported no wallpaper colors at all. */
    @Volatile var noWallpaperColors = false
    /** DEBUG_WEATHER `steps_fake`: a step counter reading (-1: the sensor). */
    @Volatile var stepsFake = -1L
    /** DEBUG_TOUCH `quick`: the status-bar service's way to the quick settings fails: "error", "silent"; null: as it is. */
    @Volatile var quickRouteFails: String? = null
    /** DEBUG_TOUCH `quick`: the ordinary way, and the fallback, are asked for this many ms late. */
    @Volatile var quickLate = 0L
    @Volatile var quickFallbackLate = 0L
    /** DEBUG_LOCK: the animation stands still at this t; the main thread stops for this many ms after its first frame; the request is "refused" or has no effect ("silent"). */
    @Volatile var lockStop = -1f
    @Volatile var lockBlock = 0L
    @Volatile var lockFails: String? = null
    /** DEBUG_LOCK: the settings table that can't be read. */
    @Volatile var lockTableThrows: String? = null
    @Volatile private var lockRef: java.lang.ref.WeakReference<dev.cleanroom.launcher.lock.LockPlayer>? = null
    val locking: dev.cleanroom.launcher.lock.LockPlayer? get() = lockRef?.get()
    fun locking(p: dev.cleanroom.launcher.lock.LockPlayer) { lockRef = java.lang.ref.WeakReference(p) }
    /** DEBUG_LOOK `place`/`weather`: no request leaves. */
    @Volatile var netOff = false

    /** The settings screen that is open, for DEBUG_SETTINGS. */
    @Volatile private var settingsRef: java.lang.ref.WeakReference<SettingsActivity>? = null
    val settings: SettingsActivity? get() = settingsRef?.get()?.takeIf { !it.isDestroyed }
    fun settingsOpened(a: SettingsActivity) { settingsRef = java.lang.ref.WeakReference(a) }

    /** The live preview of the page in front, for DEBUG_SETTINGS `hold`. */
    @Volatile private var liveRef: java.lang.ref.WeakReference<dev.cleanroom.launcher.preview.LivePreview>? = null
    val live: dev.cleanroom.launcher.preview.LivePreview? get() = liveRef?.get()
    fun livePage(l: dev.cleanroom.launcher.preview.LivePreview) { liveRef = java.lang.ref.WeakReference(l) }

    /** A debug-only log line. The message must follow the rules of every log: no label, name, typed text or full address. */
    inline fun log(tag: String, message: () -> String) { Log.i(tag, message()) }

    /** A weather request is about to go out: purpose and host only. */
    fun request(purpose: Any, url: String) { Log.i("WeirNet", "request $purpose ${LogSafe.host(url)}") }

    /** Plain http to the local stand-in (res/xml/net_debug.xml permits it to the emulator's host addresses only). */
    fun cleartext(protocol: String) = protocol == "http"

    /** Test hook: files/debug-load-delay holds milliseconds to wait before the first publish, to see the loading state. */
    fun loadDelay(context: Context) {
        val ms = try { java.io.File(context.filesDir, "debug-load-delay").readText().trim().toLong() } catch (e: Exception) { 0L }
        if (ms > 0) Thread.sleep(ms)
    }

    /** DEBUG_REPORT `address`: the report's address goes into files/report-address.txt instead of a browser. */
    @Volatile var reportToFile = false
    fun reportAddress(c: Context, url: String): Boolean {
        if (!reportToFile) return false
        java.io.File(c.filesDir, "report-address.txt").writeText(url); return true
    }
    @Volatile private var reportRef: java.lang.ref.WeakReference<dev.cleanroom.launcher.report.ReportActivity>? = null
    val report: dev.cleanroom.launcher.report.ReportActivity? get() = reportRef?.get()?.takeIf { !it.isDestroyed }
    fun reportPage(a: dev.cleanroom.launcher.report.ReportActivity) { reportRef = java.lang.ref.WeakReference(a) }
    /** DEBUG_REPORT `start`: the next start of the process crashes at its very beginning, once. */
    fun crashNow(base: Context) {
        val f = java.io.File(base.applicationInfo.dataDir, "files/debug-crash-at-start")
        if (!f.exists()) return
        val message = f.readText(); f.delete()
        throw IllegalStateException(message)
    }
}
