package dev.cleanroom.launcher.icons

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import dev.cleanroom.launcher.BuildConfig

/**
 * Task 010 F2 test aids, debug builds only (the receiver is registered only in debug builds and every value reads as unset
 * in release builds, which always use GitHub and the real 7 days):
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_ICONS --es base http://127.0.0.1:8766   # the release-listing stand-in
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_ICONS --el check_ms 60000               # the weekly check's interval
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_ICONS --es metered yes|no|real          # pretend the network is (not) metered
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_ICONS --ez reset true                   # all back to normal
 */
object IconDebug {
    const val ACTION = "dev.cleanroom.launcher.DEBUG_ICONS"
    @Volatile private var base = ""
    @Volatile private var checkMs = 0L
    @Volatile private var metered = "real"

    /** The stand-in's address, or null for GitHub (always null in release builds). */
    fun standIn(): String? = if (BuildConfig.DEBUG && base.isNotEmpty()) base else null
    fun checkIntervalOverride(): Long = if (BuildConfig.DEBUG) checkMs else 0L
    /** true/false when a debug build pretends, null for the real state. */
    fun meteredOverride(): Boolean? = if (!BuildConfig.DEBUG) null else when (metered) { "yes" -> true; "no" -> false; else -> null }

    fun init(c: Context) {
        if (!BuildConfig.DEBUG) return
        val p = c.getSharedPreferences("debug_icons", Context.MODE_PRIVATE)
        base = p.getString("base", "") ?: ""; checkMs = p.getLong("check_ms", 0); metered = p.getString("metered", "real") ?: "real"
        androidx.core.content.ContextCompat.registerReceiver(c, object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val e = p.edit()
                if (i.getBooleanExtra("reset", false)) e.clear()
                i.getStringExtra("base")?.let { e.putString("base", if (it == "real") "" else it.trimEnd('/')) }
                i.getLongExtra("check_ms", -1L).takeIf { it >= 0 }?.let { e.putLong("check_ms", it) }
                i.getStringExtra("metered")?.let { e.putString("metered", it) }
                e.commit()
                base = p.getString("base", "") ?: ""; checkMs = p.getLong("check_ms", 0); metered = p.getString("metered", "real") ?: "real"
                Log.i(PackIndex.TAG, "debug knobs: base=${base.ifEmpty { "github" }} check_ms=$checkMs metered=$metered")
            }
        }, IntentFilter(ACTION), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
    }
}
