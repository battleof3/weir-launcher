package dev.cleanroom.launcher.net

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.weather.WeatherEndpoints

/**
 * Task 005 B4 testing aids, debug builds only. Release builds ignore all of this ([BuildConfig.DEBUG] is false there):
 * they always use the real services and the real durations.
 *
 * Set from the host with a broadcast (the receiver is registered only in debug builds):
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es base http://127.0.0.1:8765 \
 *       --el media_grace_ms 20000 (task 006: the media element's pause grace)
 *       --el refresh_ms 60000 --el fresh_ms 30000 --el hide_ms 90000 --el manual_ms 20000
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --ez manual true   # a manual refresh (task 006), as the card's control
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es base real     # back to the real services
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es theme test       # task 007: switch the theme setting (debug aid)
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --el steps_fake 4200  # task 008: a step counter reading (-1: the sensor)
 *   adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --ez reset true    # everything back to normal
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
    @Volatile var onChanged: (() -> Unit)? = null

    fun endpoints(): WeatherEndpoints =
        if (BuildConfig.DEBUG && base.isNotEmpty()) WeatherEndpoints.standIn(base) else WeatherEndpoints.REAL

    /** Debug overrides in ms, or 0 for "use the normal value". Always 0 in release builds. */
    fun refreshOverride() = if (BuildConfig.DEBUG) refreshMs else 0L
    fun freshOverride() = if (BuildConfig.DEBUG) freshMs else 0L
    fun hideOverride() = if (BuildConfig.DEBUG) hideMs else 0L
    /** Task 006 B1: how long the media element stays after a pause (normally 10 minutes). */
    fun mediaGraceOverride() = if (BuildConfig.DEBUG) mediaGraceMs else 0L
    /** Task 006: the manual-refresh limit (normally 5 minutes). */
    fun manualOverride() = if (BuildConfig.DEBUG) manualMs else 0L
    /** Task 006 test aid: `--ez manual true` asks for a manual refresh as the weather card's control does. */
    @Volatile var onManual: (() -> Unit)? = null

    /** Debug builds only; reads its small prefs file on a spare thread, so the start-up path never waits for it. */
    fun init(c: Context) {
        if (!BuildConfig.DEBUG) return
        Thread({ initNow(c) }, "debug-knobs").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    private fun initNow(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        base = p.getString("base", "") ?: ""
        refreshMs = p.getLong("refresh_ms", 0); freshMs = p.getLong("fresh_ms", 0); hideMs = p.getLong("hide_ms", 0); manualMs = p.getLong("manual_ms", 0); mediaGraceMs = p.getLong("media_grace_ms", 0)
        dev.cleanroom.launcher.ui.clock.StepSource.fake = p.getLong("steps_fake", -1L)
        NetGate.debugOff = p.getBoolean("net_off", false) // set by the DEBUG_LOOK command's weather place
        Http.onRequest = { purpose, url -> Log.i("WeirNet", "request $purpose $url") }
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                // Task 007 test aid: `--es theme default|test` changes the theme setting as the settings screen does (live switching checks).
                i.getStringExtra("theme")?.let { id -> (c.applicationContext as dev.cleanroom.launcher.LauncherApp).settings.update { dev.cleanroom.launcher.theme.Variants.choose(it, id, true) } }
                // Task 012 test aid: `--es wallpapers 390x844` renders the matching wallpapers into files/wallpapers.
                i.getStringExtra("wallpapers")?.let { dev.cleanroom.launcher.theme.WallpaperDump.run(c, it) }
                // Task 008 test aid: `--el steps_fake N` stands in a step counter reading (the emulator image has no step sensor); -1 = the sensor.
                if (i.hasExtra("steps_fake")) { val v = i.getLongExtra("steps_fake", -1L); dev.cleanroom.launcher.ui.clock.StepSource.fake = v; p.edit().putLong("steps_fake", v).commit() }
                val e = p.edit()
                if (i.getBooleanExtra("reset", false)) e.clear()
                i.getStringExtra("base")?.let { e.putString("base", if (it == "real") "" else it.trimEnd('/')) }
                for (k in listOf("refresh_ms", "fresh_ms", "hide_ms", "manual_ms", "media_grace_ms")) i.getLongExtra(k, 0L).takeIf { it > 0 }?.let { e.putLong(k, it) }
                e.commit()
                base = p.getString("base", "") ?: ""
                refreshMs = p.getLong("refresh_ms", 0); freshMs = p.getLong("fresh_ms", 0); hideMs = p.getLong("hide_ms", 0); manualMs = p.getLong("manual_ms", 0); mediaGraceMs = p.getLong("media_grace_ms", 0)
                Log.i("WeirNet", "knobs base=${base.ifEmpty { "real" }} refresh=$refreshMs fresh=$freshMs hide=$hideMs manual=$manualMs")
                if (i.getBooleanExtra("manual", false)) onManual?.invoke() else onChanged?.invoke()
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(c, r, IntentFilter(ACTION), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
    }
}
