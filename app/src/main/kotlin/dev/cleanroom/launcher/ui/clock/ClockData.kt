package dev.cleanroom.launcher.ui.clock

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import dev.cleanroom.launcher.data.stringOr
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.DebugAids
import java.util.Calendar

/**
 * Task 008 B2/B3: what the clock's extras and Glance tiles show. Everything is read only while Home is showing and the
 * matching setting is on ([update]); nothing is logged; only today's step baseline is stored (one value, [StepSource]).
 */
class ClockData(private val context: Context, private val onChange: () -> Unit) {
    /** Next alarm's trigger time (ms), null = none or not wanted. */
    var alarmAt: Long? = null; private set
    /** Battery level 0-100 and whether it is charging; level -1 = not wanted. */
    var batteryLevel = -1; private set
    var charging = false; private set
    /** Today's steps / today's screen time in ms; null = not wanted, no access or not available. */
    var steps: Long? = null; private set
    var screenMs: Long? = null; private set

    private var wantAlarm = false
    private var wantBattery = false
    private var wantSteps = false
    private var wantScreen = false
    private var running = false
    private val main = Handler(Looper.getMainLooper())

    private val alarmReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { readAlarm(); onChange() }
    }
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (readBattery(i)) onChange() }
    }
    private var alarmOn = false
    private var batteryOn = false

    /** Which parts are wanted (settings and layout) and whether Home is showing. Registers and unregisters as needed. */
    fun update(alarm: Boolean, battery: Boolean, stepsTile: Boolean, screenTile: Boolean, showing: Boolean) {
        wantAlarm = alarm; wantBattery = battery; wantSteps = stepsTile; wantScreen = screenTile; running = showing
        val a = alarm && showing
        if (a && !alarmOn) {
            alarmOn = true
            context.registerReceiver(alarmReceiver, IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED), Context.RECEIVER_NOT_EXPORTED)
            readAlarm()
        } else if (!a && alarmOn) { alarmOn = false; try { context.unregisterReceiver(alarmReceiver) } catch (_: Exception) { } }
        if (!alarm) alarmAt = null
        val b = battery && showing
        if (b && !batteryOn) {
            batteryOn = true
            // The battery broadcast is sticky: registering returns the current state; later changes arrive as the system sends them.
            context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)?.let { readBattery(it) }
        } else if (!b && batteryOn) { batteryOn = false; try { context.unregisterReceiver(batteryReceiver) } catch (_: Exception) { } }
        if (!battery) batteryLevel = -1
        if (!stepsTile) steps = null
        if (!screenTile) screenMs = null
        main.removeCallbacks(minute)
        if (showing && (stepsTile || screenTile)) { refreshTiles(); main.postDelayed(minute, 60_000L) }
    }

    /** B3: the tiles refresh when Home comes to the front and at most once a minute while it shows; never while it does not. */
    private val minute = object : Runnable {
        override fun run() { if (!running) return; refreshTiles(); main.postDelayed(this, 60_000L) }
    }

    private fun refreshTiles() {
        if (wantScreen) {
            // The last reading at once, the new one from another thread (011 B3): the query goes through a day's events.
            val app = context.applicationContext
            if (screenMs != ScreenTime.last) { screenMs = ScreenTime.last; onChange() }
            Thread({
                ScreenTime.read(app)
                main.post { if (wantScreen && screenMs != ScreenTime.last) { screenMs = ScreenTime.last; onChange() } }
            }, "screen-time").start()
        }
        if (wantSteps) StepSource.read(context) { v -> if (steps != v) { steps = v; onChange() } }
    }

    /** One reading of what is wanted, without listening: for measuring a layout that is not on the screen (the height's snap point). */
    fun readOnce() {
        if (wantAlarm) readAlarm()
        if (wantBattery) context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)?.let { readBattery(it) }
        if (wantScreen && ScreenTime.state(context) == ScreenTime.State.OK) screenMs = ScreenTime.last ?: 0L // the tile's height does not depend on it
        if (wantSteps && StepSource.state(context) == StepSource.State.OK) steps = 0 // the tile's height does not depend on the count
        onChange()
    }

    /** Task 029 A2: values to lay a clock out with that is on no screen: everything that is wanted is there, the next alarm only if [alarm]. */
    fun pretend(alarm: Boolean) {
        alarmAt = if (wantAlarm && alarm) startOfToday() + 2 * 86_400_000L - 72 * 60_000L else null
        if (wantBattery) { batteryLevel = 100; charging = true }
        if (wantSteps && StepSource.state(context) == StepSource.State.OK) steps = 12_345
        if (wantScreen && ScreenTime.state(context) == ScreenTime.State.OK) screenMs = 12 * 3_600_000L
    }

    fun stop() = update(wantAlarm, wantBattery, wantSteps, wantScreen, false)

    private fun readAlarm() {
        alarmAt = try { context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime } catch (_: Exception) { null }
    }

    private fun readBattery(i: Intent): Boolean {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val pct = if (level < 0 || scale <= 0) -1 else Math.round(level * 100f / scale)
        // Power is connected and the battery takes it (or is full); some devices keep reporting "charging" for a moment after unplugging.
        val ch = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0 && (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
        val changed = pct != batteryLevel || ch != charging
        batteryLevel = pct; charging = ch
        return changed
    }
}

/** Start of today (local time) in ms. */
internal fun startOfToday(now: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
    timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/**
 * Task 008 B3 steps: the device's step counter sensor (steps since the device started), with the activity recognition
 * permission on Android 10+. Today's count = the counter now minus its value at the start of the day, the one value stored
 * (`steps_base` = "day:counter"). Limits (DECISIONS): steps walked after midnight but before the first reading of the day
 * are not counted, nor those before the tile was first shown (unless the device was started today); a restart sets the counter
 * back to 0, so that day's steps before it are lost.
 * Debug builds can stand in a simulated counter (the emulator has no step sensor): DEBUG_WEATHER --el steps_fake N.
 */
object StepSource {
    enum class State { OK, LEFT_OUT, NO_SENSOR, NO_ACCESS }

    fun state(c: Context): State = when {
        !BuildConfig.STEPS -> State.LEFT_OUT
        !hasSensor(c) -> State.NO_SENSOR
        !hasAccess(c) -> State.NO_ACCESS
        else -> State.OK
    }

    fun hasSensor(c: Context) = DebugAids.stepsFake >= 0 ||
        c.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    const val PERMISSION = Manifest.permission.ACTIVITY_RECOGNITION

    fun needsPermission() = Build.VERSION.SDK_INT >= 29

    fun hasAccess(c: Context) = !needsPermission() || c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Reads the counter once (the sensor delivers its current value right after registering) and calls [done] with today's steps or null. */
    fun read(c: Context, done: (Long?) -> Unit) {
        if (state(c) != State.OK) { done(null); return }
        if (DebugAids.stepsFake >= 0) { done(today(c, DebugAids.stepsFake)); return }
        val sm = c.getSystemService(SensorManager::class.java) ?: return done(null)
        val s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return done(null)
        val h = Handler(Looper.getMainLooper())
        val l = object : SensorEventListener {
            var finished = false
            override fun onSensorChanged(e: SensorEvent) {
                // An empty or impossible reading is no reading; the timeout below answers then.
                if (finished || e.values.isEmpty() || !(e.values[0] >= 0f && e.values[0] < 1e9f)) return
                finished = true; sm.unregisterListener(this); h.removeCallbacksAndMessages(null)
                done(today(c, e.values[0].toLong()))
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        val on = try { sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL) } catch (e: RuntimeException) { false }
        if (!on) return done(null)
        h.postDelayed({ if (!l.finished) { l.finished = true; sm.unregisterListener(l); done(null) } }, 3000)
    }

    /** Today's steps from the counter value [counter], keeping the one stored value (the counter at the start of today). */
    private fun today(c: Context, counter: Long): Long {
        val p = c.getSharedPreferences("steps", Context.MODE_PRIVATE)
        val day = (startOfToday() / 86_400_000L).toString()
        val stored = p.stringOr("steps_base", null)?.split(':')
        val base = stored?.getOrNull(1)?.toLongOrNull()?.takeIf { it >= 0 }
        // The counter runs from the device's start: when that was today, everything it counted is today's.
        val bootedToday = System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime() >= startOfToday()
        val (keep, b) = baseFor(day, stored?.getOrNull(0), base, counter, bootedToday && DebugAids.stepsFake < 0)
        if (!keep) p.edit().putString("steps_base", "$day:$b").apply()
        return (counter - b).coerceAtLeast(0)
    }

    /**
     * Pure rule for tests: (whether the stored base stays, the base to use). A device started today has base 0; otherwise a new
     * day starts at the counter's value now, and a counter below the base (a restart) starts again from 0.
     */
    fun baseFor(day: String, storedDay: String?, storedBase: Long?, counter: Long, bootedToday: Boolean = false): Pair<Boolean, Long> = when {
        bootedToday -> (storedDay == day && storedBase == 0L) to 0L
        storedDay != day || storedBase == null -> false to counter
        counter < storedBase -> false to 0L
        else -> true to storedBase
    }
}

/**
 * Task 008 B3 screen time: today's time with the screen on and unlocked, from the platform's usage events (screen on/off,
 * keyguard shown/hidden; Android 9+). Needs usage access, granted by the user in system settings. Only today's total is
 * kept, in memory; the events are dropped as they are counted.
 */
object ScreenTime {
    enum class State { OK, LEFT_OUT, TOO_OLD, NO_ACCESS }

    fun state(c: Context): State = when {
        !BuildConfig.SCREEN_TIME -> State.LEFT_OUT
        Build.VERSION.SDK_INT < 28 -> State.TOO_OLD
        !hasAccess(c) -> State.NO_ACCESS
        else -> State.OK
    }

    fun hasAccess(c: Context): Boolean {
        val ops = c.getSystemService(AppOpsManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
            else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT) c.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
            else mode == AppOpsManager.MODE_ALLOWED
    }

    /** The last reading of this process; null before one, and without access. */
    @Volatile var last: Long? = null
        private set
    /** Reads today's time into [last]. Not on the main thread. */
    fun read(c: Context) { last = todayMs(c) }

    /** Today's screen-on-and-unlocked time in ms, or null without access. */
    fun todayMs(c: Context): Long? {
        if (state(c) != State.OK) return null
        val um = c.getSystemService(UsageStatsManager::class.java) ?: return null
        val now = System.currentTimeMillis()
        val start = startOfToday(now)
        val events = try { um.queryEvents(start, now) } catch (_: Exception) { return null }
        val e = UsageEvents.Event()
        val list = ArrayList<Pair<Long, Int>>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE, UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN, UsageEvents.Event.KEYGUARD_HIDDEN -> list += e.timeStamp to e.eventType
            }
        }
        val pm = c.getSystemService(android.os.PowerManager::class.java)
        val km = c.getSystemService(android.app.KeyguardManager::class.java)
        return total(list, start, now, pm?.isInteractive == true, km?.isKeyguardLocked == true)
    }

    /**
     * Pure rule (unit-tested): sums the time between [start] and [now] when the screen was interactive and the keyguard
     * hidden. The state at [start] is worked out from the first event of each kind (a "screen off" first means it was on).
     */
    fun total(events: List<Pair<Long, Int>>, start: Long, now: Long, interactiveNow: Boolean, lockedNow: Boolean): Long {
        val firstScreen = events.firstOrNull { it.second == UsageEvents.Event.SCREEN_INTERACTIVE || it.second == UsageEvents.Event.SCREEN_NON_INTERACTIVE }
        val firstLock = events.firstOrNull { it.second == UsageEvents.Event.KEYGUARD_SHOWN || it.second == UsageEvents.Event.KEYGUARD_HIDDEN }
        var on = firstScreen?.let { it.second == UsageEvents.Event.SCREEN_NON_INTERACTIVE } ?: interactiveNow
        var locked = firstLock?.let { it.second == UsageEvents.Event.KEYGUARD_HIDDEN } ?: lockedNow
        var since = start
        var sum = 0L
        for ((t, type) in events.sortedBy { it.first }) {
            val was = on && !locked
            when (type) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> on = true
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> on = false
                UsageEvents.Event.KEYGUARD_SHOWN -> locked = true
                UsageEvents.Event.KEYGUARD_HIDDEN -> locked = false
            }
            val now2 = on && !locked
            if (was && !now2) sum += t - since
            if (!was && now2) since = t
        }
        if (on && !locked) sum += now - since
        return sum.coerceAtLeast(0)
    }
}
