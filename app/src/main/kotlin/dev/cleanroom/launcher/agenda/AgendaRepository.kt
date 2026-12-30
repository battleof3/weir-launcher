package dev.cleanroom.launcher.agenda

import android.Manifest
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.data.CalendarChoices
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.data.boolOr
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.clipped
import dev.cleanroom.launcher.dot.DotAction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Task 005 C: the agenda data, kept ready in memory so the sheet and the top area never wait (C1).
 *
 * Runs only while the agenda is in use (an "open agenda" dot assignment exists, or the top area shows clock, date and
 * agenda) and the calendar permission is granted. It reads CalendarContract.Instances for [today's start of the minute,
 * the end of the last day of the range) on [io], once shortly after start-up (never on the start-up path) and then only on
 * a change: the provider's change notification (debounced), a date, time or zone change, a settings change, and two
 * timers (the next midnight, the end of the earliest shown event). No polling. Nothing here uses the network.
 */
class AgendaRepository(private val context: Context, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    private val _state = MutableStateFlow(AgendaState.INITIAL)
    val state: StateFlow<AgendaState> = _state

    private val main = Handler(Looper.getMainLooper())
    private val born = android.os.SystemClock.elapsedRealtime()
    private var settings: Settings? = null
    private var hasAgendaAction: Boolean? = null // null: assignments not loaded yet

    private var live = false
    private var alarmSet = false
    private var readJob: Job? = null
    private var firstReadDone = false
    private val alarms = context.getSystemService(AlarmManager::class.java)

    init {
        // The assignments decide whether the agenda is in use; their changes are rare.
        val app = context as? LauncherApp
        if (app != null) scope.launch { app.dot.state.collect { m ->
            hasAgendaAction = m?.values?.any { (it.action as? DotAction.Builtin)?.builtinId == DotAction.Builtin.AGENDA }
            evaluate()
        } }
    }

    private fun granted() = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private fun inUse(): Boolean? {
        val s = settings ?: return null
        if (s.topContent == TopContent.CLOCK_AGENDA) return true
        return hasAgendaAction
    }

    /** Whether an agenda can be seen anywhere: on Home, or by a gesture of the dot button (task 025 B3). */
    fun isUsed(s: Settings): Boolean = s.topContent == TopContent.CLOCK_AGENDA || hasAgendaAction == true

    /** Range or calendars-shown changed (or first settings delivery). */
    fun onSettings(s: Settings) {
        val old = settings
        settings = s
        if (old == null || old.topContent != s.topContent) { evaluate(); return }
        if (old.agendaRangeDays != s.agendaRangeDays || old.calendars != s.calendars) if (live) reload(0) else evaluate()
    }

    /** The calendar permission may have changed (granted from a prompt, or revoked in system settings). */
    fun permissionChanged() {
        if (granted()) { if (_state.value.status == AgendaState.Status.NO_PERMISSION) _state.value = AgendaState.INITIAL; evaluate(force = true) }
        else { askedBefore = true; stopLive(); _state.value = AgendaState(AgendaState.Status.NO_PERMISSION) }
    }

    /** Remembered across starts: the platform's "rationale" flag is false both before the first ask and after a permanent refusal. */
    private var askedBefore: Boolean
        get() = context.getSharedPreferences("agenda", Context.MODE_PRIVATE).boolOr("asked_refused", false)
        set(v) { context.getSharedPreferences("agenda", Context.MODE_PRIVATE).edit().putBoolean("asked_refused", v).apply() }

    /** The permission was refused and the system will not ask again (the user must use the app's system settings). */
    fun blockedForever(activity: android.app.Activity?): Boolean =
        !granted() && askedBefore && activity != null && !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)

    /** Granted from the system's settings while running (no callback arrives): noticed when the sheet is about to open. */
    fun recheckPermission() { if (_state.value.status == AgendaState.Status.NO_PERMISSION && granted()) permissionChanged() }

    /** 011 T6a: while Home is out of sight, and with the screen off, no timer of the agenda is set; what passed meanwhile is read on the return. */
    private var homeShown = false
    private var nextAt = 0L
    fun onHomeStarted() {
        homeShown = true
        recheckPermission() // given in the system's settings meanwhile
        if (live && nextAt > 0) { if (System.currentTimeMillis() >= nextAt) reload(0) else setAlarm() }
    }
    fun onHomeStopped() { homeShown = false; dropAlarm() }

    /** The sheet is about to open with the state not ready: read now (also when the agenda was not otherwise in use). */
    fun ensureReady() {
        if (_state.value.status != AgendaState.Status.LOADING) return
        if (!granted()) { _state.value = AgendaState(AgendaState.Status.NO_PERMISSION); return }
        startLive(); reload(0)
    }

    private fun evaluate(force: Boolean = false) {
        val use = inUse() ?: return
        if (!use) { stopLive(); return }
        if (!granted()) { stopLive(); _state.value = AgendaState(AgendaState.Status.NO_PERMISSION); return }
        if (!live || force) {
            startLive()
            // Shortly after start-up, not on the start-up path (cold start must not get slower).
            val wait = if (firstReadDone) 0L else (START_DELAY_MS - (android.os.SystemClock.elapsedRealtime() - born)).coerceAtLeast(0L)
            reload(wait)
        }
    }

    // ------------------------------------------------------------------ live updates

    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) { reload(DEBOUNCE_MS) }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { reload(0) }
    }
    private val alarmListener = AlarmManager.OnAlarmListener { reload(0) }

    private fun startLive() {
        if (live) return
        live = true
        // Refused when the permission was taken away this very moment: the next change of the permission looks again.
        try { context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) } catch (e: SecurityException) { }
        context.registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }, Context.RECEIVER_NOT_EXPORTED)
    }

    private fun stopLive() {
        readJob?.cancel(); readJob = null
        if (!live) return
        live = false
        context.contentResolver.unregisterContentObserver(observer)
        try { context.unregisterReceiver(receiver) } catch (e: Exception) { }
        dropAlarm(); nextAt = 0L
        _state.value = AgendaState.INITIAL
    }

    /** Reads after [delayMs] (a newer request replaces an older one, which makes a burst of notifications one read). */
    private fun reload(delayMs: Long) {
        readJob?.cancel()
        readJob = scope.launch {
            if (delayMs > 0) delay(delayMs)
            val s = settings ?: return@launch
            if (!granted()) { permissionChanged(); return@launch }
            val now = System.currentTimeMillis()
            val st = try { withContext(io) { read(now, s.agendaRangeDays, s.calendars) } } catch (e: SecurityException) {
                _state.value = AgendaState(AgendaState.Status.NO_PERMISSION); return@launch
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { // a provider that is busy or gone: the previous data stays; with none, no events rather than "loading" for good
                if (_state.value.status == AgendaState.Status.LOADING) _state.value = AgendaState(AgendaState.Status.READY)
                return@launch
            }
            firstReadDone = true
            _state.value = st
            scheduleNext(st, now)
        }
    }

    /** The next moment the data changes by itself: midnight, or the end of the earliest shown event. */
    private fun scheduleNext(st: AgendaState, now: Long) {
        var t = AgendaFormat.dayStart(now, 1)
        for (e in st.events) { val end = AgendaFormat.endLocal(e); if (end > now && end < t) t = end }
        nextAt = t + 1000
        if (homeShown) setAlarm()
    }

    private fun setAlarm() {
        dropAlarm()
        alarmSet = true
        // Non-waking and inexact: a late timer is caught by the next read.
        alarms.set(AlarmManager.RTC, nextAt, "weir.agenda", alarmListener, main)
    }
    private fun dropAlarm() { if (alarmSet) { alarms.cancel(alarmListener); alarmSet = false } }

    // ------------------------------------------------------------------ provider

    private fun read(now: Long, rangeDays: Int, choices: CalendarChoices): AgendaState {
        val begin = AgendaFormat.minuteStart(now)
        val end = AgendaFormat.dayStart(now, rangeDays)
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, begin); ContentUris.appendId(it, end) }.build()
        val out = ArrayList<AgendaEvent>()
        context.contentResolver.query(uri, arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.TITLE, CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.CALENDAR_COLOR, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.VISIBLE,
        ), null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext()) {
                val cal = c.getLong(5)
                if (!choices.shown(cal, c.getInt(8) != 0)) continue
                val e = AgendaEvent(
                    eventId = c.getLong(0), begin = c.getLong(1), end = c.getLong(2), allDay = c.getInt(3) != 0,
                    title = c.getString(4).orEmpty().clipped(Clip.TITLE), calendarId = cal, color = c.getInt(6).takeIf { it != 0 } ?: Color.WHITE, // theme-ok: fallback for an event color the calendar does not give
                    location = c.getString(7).orEmpty().clipped(Clip.TITLE).trim(),
                )
                if (AgendaFormat.isCurrent(e, now)) out.add(e)
            }
        }
        // By day (a running event counts as today); within a day all-day first, then by start.
        out.sortWith(compareBy<AgendaEvent>({ AgendaFormat.listDay(it, now) }, { !it.allDay }, { AgendaFormat.startLocal(it) }, { it.title }))
        return AgendaState(AgendaState.Status.READY, out, end)
    }

    /** The device's calendars for the "calendars shown" setting. Call off the main thread. */
    fun calendars(): List<CalendarInfo> {
        if (!granted()) return emptyList()
        val out = ArrayList<CalendarInfo>()
        try {
            context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, arrayOf(
                CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.CALENDAR_COLOR, CalendarContract.Calendars.VISIBLE,
            ), null, null, "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC")?.use { c ->
                while (c.moveToNext()) out.add(CalendarInfo(c.getLong(0), c.getString(1).orEmpty().clipped(Clip.LABEL), c.getString(2).orEmpty().clipped(Clip.LABEL), c.getInt(3), c.getInt(4) != 0))
            }
        } catch (e: Exception) { }
        return out
    }

    companion object {
        const val START_DELAY_MS = 500L
        const val DEBOUNCE_MS = 300L
    }
}
