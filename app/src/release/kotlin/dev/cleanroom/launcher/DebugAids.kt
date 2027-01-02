package dev.cleanroom.launcher

import android.content.Context
import java.time.ZonedDateTime

/** Task 011 C4: release builds have no debug aids. Every value is "not set" and every call is empty (see src/debug). */
@Suppress("UNUSED_PARAMETER", "MayBeConstant")
object DebugAids {
    val clock: (() -> ZonedDateTime)? get() = null
    val wallpaperColors: List<Int>? get() = null
    val noWallpaperColors: Boolean get() = false
    val stepsFake: Long get() = -1L
    val quickRouteFails: String? get() = null
    val quickLate: Long get() = 0L
    val quickFallbackLate: Long get() = 0L
    val lockStop: Float get() = -1f
    val lockBlock: Long get() = 0L
    val lockFails: String? get() = null
    val lockTableThrows: String? get() = null
    fun locking(p: dev.cleanroom.launcher.lock.LockPlayer) {}
    val netOff: Boolean get() = false
    inline fun log(tag: String, message: () -> String) {}
    fun request(purpose: Any, url: String) {}
    fun cleartext(protocol: String) = false
    fun loadDelay(context: Context) {}
    fun livePage(l: dev.cleanroom.launcher.preview.LivePreview) {}
    fun settingsOpened(a: SettingsActivity) {}
    fun reportAddress(c: Context, url: String) = false
    fun reportPage(a: dev.cleanroom.launcher.report.ReportActivity) {}
    fun crashNow(base: Context) {}
}
