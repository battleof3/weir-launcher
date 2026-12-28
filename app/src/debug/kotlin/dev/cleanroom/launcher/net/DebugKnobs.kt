package dev.cleanroom.launcher.net

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.weather.WeatherEndpoints

/**
 * Task 005 B4 testing aids, debug builds only (release builds have the constant object of src/release). Accepted from the
 * shell only: the sender must hold android.permission.DUMP (task 011 C2).
 *
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es base http://127.0.0.1:8765 \
 *       --el media_grace_ms 20000 (task 006: the media element's pause grace)
 *       --el refresh_ms 60000 --el fresh_ms 30000 --el hide_ms 90000 --el manual_ms 20000
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --ez manual true   # a manual refresh (task 006), as the card's control
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es base real     # back to the real services
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es theme test       # task 007: switch the theme setting
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --el steps_fake 4200  # task 008: a step counter reading (-1: the sensor)
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es wallpapers 390x844  # task 012: render the matching wallpapers
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --ez reset true    # everything back to normal
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es slow 2000,0,0     # task 021: contacts, settings and messages answer that many ms later (0 to 5000)
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --ez old_keyboard true # task 021: the keyboard's movement is not followed, as before Android 11
 * A value of 0 (or a missing extra) leaves that knob unchanged; `reset` clears all of them.
 */
object DebugKnobs {
    const val ACTION = "dev.cleanroom.launcher.DEBUG_WEATHER"
    private const val PREFS = "debug_knobs"
    @Volatile private var base = ""
    @Volatile private var refreshMs = 0L
    @Volatile private var freshMs = 0L
    @Volatile private var hideMs = 0L
    @Volatile private var manualMs = 0L
    @Volatile private var mediaGraceMs = 0L
    /** Called after a knob changed (the weather code re-evaluates its schedule and display). */
    @Volatile private var onChanged: (() -> Unit)? = null
    /** Task 006 test aid: `--ez manual true` asks for a manual refresh as the weather card's control does. */
    @Volatile private var onManual: (() -> Unit)? = null

    /** The thread of [init]; a request's address is not taken before it has read the stored one. */
    @Volatile private var reading: Thread? = null

    fun hook(changed: () -> Unit, manual: () -> Unit) { onChanged = changed; onManual = manual }

    fun endpoints(): WeatherEndpoints {
        reading?.join()
        return if (base.isNotEmpty()) WeatherEndpoints.standIn(base) else WeatherEndpoints.REAL
    }

    /** Overrides in ms, or 0 for "use the normal value". */
    fun refreshOverride() = refreshMs
    fun freshOverride() = freshMs
    fun hideOverride() = hideMs
    /** Task 006 B1: how long the media element stays after a pause (normally 10 minutes). */
    fun mediaGraceOverride() = mediaGraceMs
    /** Task 006: the manual-refresh limit (normally 5 minutes). */
    fun manualOverride() = manualMs

    /** Task 021 F, not kept over a restart. By section: contacts, settings, messages. */
    @Volatile private var slow = LongArray(3)
    @Volatile private var oldKeyboard = false
    fun sourceDelay(section: Int) = slow.getOrElse(section) { 0L }
    fun oldKeyboardPath() = oldKeyboard

    /** Reads its small prefs file on a spare thread, so the start-up path never waits for it. */
    fun init(c: Context) {
        reading = Thread({ initNow(c) }, "debug-knobs").apply { start() }
    }

    private fun initNow(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun load() {
            base = p.getString("base", "") ?: ""
            refreshMs = p.getLong("refresh_ms", 0); freshMs = p.getLong("fresh_ms", 0); hideMs = p.getLong("hide_ms", 0); manualMs = p.getLong("manual_ms", 0); mediaGraceMs = p.getLong("media_grace_ms", 0)
        }
        load()
        DebugAids.stepsFake = p.getLong("steps_fake", -1L)
        DebugAids.netOff = p.getBoolean("net_off", false) // set by the DEBUG_LOOK command's weather place
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                // Task 007 test aid: `--es theme default|test` changes the theme setting as the settings screen does (live switching checks).
                i.getStringExtra("theme")?.let { id -> (c.applicationContext as LauncherApp).settings.update { dev.cleanroom.launcher.theme.Variants.choose(it, id, true) } }
                i.getStringExtra("wallpapers")?.let { dev.cleanroom.launcher.theme.WallpaperDump.run(c, it) }
                if (i.hasExtra("steps_fake")) { val v = i.getLongExtra("steps_fake", -1L); DebugAids.stepsFake = v; p.edit().putLong("steps_fake", v).commit() }
                i.getStringExtra("slow")?.let { v -> slow = LongArray(3) { k -> v.split(',').getOrNull(k)?.toLongOrNull()?.coerceIn(0, 5000) ?: 0L } }
                if (i.hasExtra("old_keyboard")) oldKeyboard = i.getBooleanExtra("old_keyboard", false)
                val e = p.edit()
                if (i.getBooleanExtra("reset", false)) { e.clear(); slow = LongArray(3); oldKeyboard = false }
                i.getStringExtra("base")?.let { e.putString("base", if (it == "real") "" else it.trimEnd('/')) }
                for (k in listOf("refresh_ms", "fresh_ms", "hide_ms", "manual_ms", "media_grace_ms")) i.getLongExtra(k, 0L).takeIf { it > 0 }?.let { e.putLong(k, it) }
                e.commit()
                load()
                Log.i("WeirNet", "knobs base=${if (base.isEmpty()) "real" else LogSafe.host(base)} refresh=$refreshMs fresh=$freshMs hide=$hideMs manual=$manualMs")
                if (i.getBooleanExtra("manual", false)) onManual?.invoke() else onChanged?.invoke()
            }
        }
        ContextCompat.registerReceiver(c, r, IntentFilter(ACTION), Manifest.permission.DUMP, null, ContextCompat.RECEIVER_EXPORTED)
    }
}
