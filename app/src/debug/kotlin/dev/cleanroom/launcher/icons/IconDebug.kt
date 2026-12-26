package dev.cleanroom.launcher.icons

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.net.LogSafe
import java.net.URL

/**
 * Task 010 F2 test aids, debug builds only (release builds have the constant object of src/release, which always uses GitHub
 * and the real 7 days). Accepted from the shell only: the sender must hold android.permission.DUMP (task 011 C2).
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
    /** The thread that reads the stored values at the start; whoever asks for one before it is done waits for it. */
    @Volatile private var reading: Thread? = null

    private fun read() { reading?.join() }

    /** The stand-in's address, or null for GitHub. */
    fun standIn(): String? { read(); return base.ifEmpty { null } }
    /** The line under "Get Arcticons" while the variants come from the stand-in. */
    fun standInNote(): Int? = if (standIn() != null) R.string.icons_get_test else null
    fun checkIntervalOverride(): Long { read(); return checkMs }
    /** true/false when pretending, null for the real state. */
    fun meteredOverride(): Boolean? { read(); return when (metered) { "yes" -> true; "no" -> false; else -> null } }

    /** F2: with a stand-in, requests go to its own host and port only, and it must be the local host; plain HTTP is allowed. */
    fun allowedStandIn(url: String, standIn: String): Boolean {
        val u = try { URL(url) } catch (e: Exception) { return false }
        val s = try { URL(standIn) } catch (e: Exception) { return false }
        if (u.userInfo != null) return false
        if (s.host != "127.0.0.1" && s.host != "localhost" && s.host != "10.0.2.2") return false
        fun port(x: URL) = if (x.port != -1) x.port else x.defaultPort
        return (u.protocol == "http" || u.protocol == "https") && u.host == s.host && port(u) == port(s)
    }

    /** Reads its small prefs file on a spare thread, so the main thread does no disk read (task 011 T11). */
    fun init(c: Context) {
        reading = Thread({ initNow(c) }, "debug-icons").apply { start() }
    }

    private fun initNow(c: Context) {
        val p = c.getSharedPreferences("debug_icons", Context.MODE_PRIVATE)
        fun load() { base = p.getString("base", "") ?: ""; checkMs = p.getLong("check_ms", 0); metered = p.getString("metered", "real") ?: "real" }
        load()
        ContextCompat.registerReceiver(c, object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val e = p.edit()
                if (i.getBooleanExtra("reset", false)) e.clear()
                i.getStringExtra("base")?.let { e.putString("base", if (it == "real") "" else it.trimEnd('/')) }
                i.getLongExtra("check_ms", -1L).takeIf { it >= 0 }?.let { e.putLong("check_ms", it) }
                i.getStringExtra("metered")?.let { e.putString("metered", it) }
                e.commit()
                load()
                Log.i(PackIndex.TAG, "debug knobs: base=${if (base.isEmpty()) "github" else LogSafe.host(base)} check_ms=$checkMs metered=$metered")
            }
        }, IntentFilter(ACTION), Manifest.permission.DUMP, null, ContextCompat.RECEIVER_EXPORTED)
    }
}
