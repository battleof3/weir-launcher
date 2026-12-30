package dev.cleanroom.launcher.weather

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.DevicePlace
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.WeatherWhere
import dev.cleanroom.launcher.data.validPlace
import dev.cleanroom.launcher.net.DebugKnobs
import dev.cleanroom.launcher.net.Http
import dev.cleanroom.launcher.net.Identity
import dev.cleanroom.launcher.net.NetGate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Task 005 B: weather state, refresh schedule and storage. The display is always served from the stored response.
 *
 * Requests (B3, 029 D): an automatic attempt only while Home is started and the screen is interactive, when the interval that is set has passed
 * ([WeatherSchedule]; none with Off), plus one when weather is turned on and one when the user chooses another place. The phone's location is
 * read for an attempt and at no other time; a phone that has moved makes none. Each attempt is one Open-Meteo request, plus at most one MET
 * Norway request if that failed or had no data. No service, alarm or WorkManager: a Handler timer runs only while Home is started. All state is touched on the main
 * thread; the network runs on Dispatchers.IO (never the app's single io executor).
 *
 * With weather off nothing is read, scheduled or registered at start-up. Turning it off deletes the stored data.
 */
class WeatherRepository(private val context: Context, private val scope: CoroutineScope, @Suppress("unused") private val io: CoroutineDispatcher) {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val file = File(app.filesDir, FILE)
    private val fileLock = Any()
    @Volatile private var writeAllowed = false

    private val _display = MutableStateFlow<WeatherDisplay?>(null)
    /** What the top area shows: with weather on and a place always something, if only a dash (029 D3); null: nothing. */
    val display: StateFlow<WeatherDisplay?> = _display

    /**
     * Task 006 A: what a manual refresh request does, for the weather on Home: [ManualEvent.Started] when a request goes out (the
     * quiet "working" sign), then [ManualEvent.Finished] with the outcome; a request within the 5-minute limit gives Finished
     * with [ManualOutcome.LIMITED] at once. Automatic refreshes emit nothing.
     */
    private val _manual = MutableSharedFlow<ManualEvent>(extraBufferCapacity = 8)
    val manual: SharedFlow<ManualEvent> = _manual

    private val _refreshing = MutableStateFlow(false)
    /** Task 029 C: whether a refresh that the user asked for is under way. */
    val refreshing: StateFlow<Boolean> = _refreshing

    /** What weather.json holds; [devLat] and [devLon] are kept in the settings only ([DevicePlace]). */
    internal class Stored(
        var obs: WeatherObs? = null, var met: MetNo.Cache? = null, var lastAttempt: Long = 0L, var lastManual: Long = 0L,
        /** The last attempt brought nothing, or was cut off: the next automatic one may come sooner. */ var failed: Boolean = false,
        var devLat: Double = Double.NaN, var devLon: Double = Double.NaN, var key: String = "",
    ) {
        val hasDev get() = !devLat.isNaN() && !devLon.isNaN()
    }

    private var s: Settings? = null
    private var data = Stored()
    private var loaded = false
    private var started = false
    private var inFlight = false
    private var reading = false
    private var gen = 0
    private var screenReceiverOn = false
    private var localeReceiverOn = false

    private val openMeteo = OpenMeteo { DebugKnobs.endpoints() }
    private val metNo = MetNo { DebugKnobs.endpoints() }

    private val refreshTimer = Runnable { run("timer", false); scheduleNext() }
    private val displayTimer = Runnable { publish(); scheduleDisplay() }
    private val screenReceiver = object : BroadcastReceiver() {
        /** The screen came on, or the clock was changed. */
        override fun onReceive(c: Context, i: Intent) { publish(); run("screen_on", false); scheduleNext(); scheduleDisplay() }
    }
    private val localeReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { publish() }
    }

    init {
        // Debug builds only; empty in release builds.
        DebugKnobs.hook({ handler.post { publish(); if (started) run("debug", false); scheduleNext(); scheduleDisplay() } }, { handler.post { requestManual() } })
    }

    // ---- settings ----

    fun onSettings(st: Settings) {
        val prev = s
        s = st
        NetGate.weatherOn = st.weatherOn
        if (!st.weatherOn) {
            if (prev?.weatherOn == true) turnOff()
            return
        }
        if (prev == null || !prev.weatherOn) {
            registerLocale()
            if (prev == null) { loadStored(); return } // start-up with weather on: read the stored data after start, Home never waits
            // Turned on by the user: nothing stored yet; one event attempt.
            data = Stored(key = placeKey(st)); loaded = true; writeAllowed = true
            publish()
            run("enabled", true)
            if (started) { registerScreen(); scheduleNext(); scheduleDisplay() }
        } else if (placeKey(prev) != placeKey(st)) {
            gen++; inFlight = false; reading = false
            data = Stored(met = null, key = placeKey(st), devLat = data.devLat, devLon = data.devLon, lastAttempt = data.lastAttempt, lastManual = data.lastManual, failed = data.failed)
            persist(); publish()
            run("place", true)
            if (!busy) finishManual(ManualOutcome.FAILED) // else the new place's answer is the one the user waits for
            scheduleNext()
        } else if (prev.weatherEvery != st.weatherEvery) {
            publish()
            if (started && loaded) run("interval", false)
            scheduleNext(); scheduleDisplay()
        } else if (prev.tempUnit != st.tempUnit) publish()
    }

    private fun placeKey(st: Settings) =
        if (st.weatherWhere == WeatherWhere.DEVICE) "device" else st.weatherPlace?.let { "p:${coord(it.lat, 4)},${coord(it.lon, 4)}" } ?: "none"

    private fun turnOff() {
        gen++; inFlight = false; reading = false
        manualPending = false; _refreshing.value = false
        handler.removeCallbacks(refreshTimer); handler.removeCallbacks(displayTimer)
        unregisterScreen(); unregisterLocale()
        data = Stored(); loaded = false
        _display.value = null
        writeAllowed = false
        if (s?.devicePlace != null) handler.post { (app as dev.cleanroom.launcher.LauncherApp).settings.update { if (it.weatherOn) it else it.copy(devicePlace = null) } } // the location goes with the rest
        scope.launch(Dispatchers.IO) { synchronized(fileLock) { file.delete(); File(file.path + ".tmp").delete() } }
        dbg { "weather off: stored data deleted" }
    }

    // ---- Home lifecycle ----

    /** Home came to the front (screen on) / left it. */
    fun onHomeStarted() {
        started = true
        if (s?.weatherOn != true || !loaded) return
        startedWork()
    }

    fun onHomeStopped() {
        started = false
        if (manualPending && !inFlight) { gen++; reading = false; finishManual(ManualOutcome.FAILED) } // no request once Home has gone
        handler.removeCallbacks(refreshTimer); handler.removeCallbacks(displayTimer)
        unregisterScreen()
    }

    private fun startedWork() {
        registerScreen()
        publish() // also picks up a changed unit or language
        run("home", false)
        scheduleNext(); scheduleDisplay()
    }

    private fun scheduleNext() {
        handler.removeCallbacks(refreshTimer)
        val st = s
        if (!started || st?.weatherOn != true || !loaded || busy) return // an attempt under way goes on from here itself
        if (!interactive()) return // the screen-on receiver restarts it
        val wait = WeatherSchedule.wait(st.weatherEvery, data.failed, speed()) ?: return
        val left = data.lastAttempt + wait - System.currentTimeMillis()
        // Due and still here: nothing could be asked (no access to the location). Not again before the shortest interval has passed.
        handler.postDelayed(refreshTimer, if (due(st)) WeatherSchedule.RETRY_MS / speed() else left.coerceIn(0, wait + WeatherSchedule.AHEAD_MS))
    }

    /** Shows the value anew when its look changes, and each full hour while its age is spoken (no request). */
    private fun scheduleDisplay() {
        handler.removeCallbacks(displayTimer)
        val o = data.obs ?: return
        val st = s
        if (!started || st?.weatherOn != true) return
        handler.postDelayed(displayTimer, WeatherSchedule.nextLook(System.currentTimeMillis() - o.fetchedAt, st.weatherEvery, speed()) + 20)
    }

    private fun due(st: Settings) = WeatherSchedule.due(System.currentTimeMillis(), data.lastAttempt, data.failed, st.weatherEvery, speed())
    private fun speed() = DebugKnobs.weatherSpeed()
    /** An attempt is under way, its request or the reading of the location before it. */
    private val busy get() = inFlight || reading
    private fun interactive() = (app.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    private fun registerScreen() {
        if (screenReceiverOn) return
        androidx.core.content.ContextCompat.registerReceiver(app, screenReceiver, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_TIME_CHANGED) }, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiverOn = true
    }
    private fun unregisterScreen() { if (screenReceiverOn) { try { app.unregisterReceiver(screenReceiver) } catch (e: Exception) { }; screenReceiverOn = false } }
    private fun registerLocale() {
        if (localeReceiverOn) return
        androidx.core.content.ContextCompat.registerReceiver(app, localeReceiver, IntentFilter(Intent.ACTION_LOCALE_CHANGED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        localeReceiverOn = true
    }
    private fun unregisterLocale() { if (localeReceiverOn) { try { app.unregisterReceiver(localeReceiver) } catch (e: Exception) { }; localeReceiverOn = false } }

    // ---- manual refresh (task 006 A1) ----

    private var manualPending = false

    /**
     * A refresh the user asks for. At most one attempt per [WeatherSchedule.MANUAL_LIMIT_MS] that didn't fail: one request to the primary only
     * (never the fallback). Within the limit no request: [ManualOutcome.LIMITED] at once, so the weather still answers with its animation over the
     * stored value. While an automatic attempt runs, its answer is this one's. It counts as the schedule's last attempt too.
     */
    fun requestManual() {
        val st = s
        if (st == null || !st.weatherOn || !loaded) return
        val now = System.currentTimeMillis()
        if (manualPending) return // one at a time; the running one will answer
        if (!WeatherSchedule.manualAllowed(now, data.lastManual, speed())) {
            dbg { "manual: within the limit, no request" }
            _manual.tryEmit(ManualEvent.Finished(ManualOutcome.LIMITED)); return
        }
        manualBefore = data.lastManual
        manualPending = true; _refreshing.value = true
        data.lastManual = now
        _manual.tryEmit(ManualEvent.Started)
        if (busy) { persist(); return }
        run("manual", true)
        if (!busy) finishManual(ManualOutcome.FAILED) // nothing could be asked (no access to the location and no earlier reading, screen off)
    }

    /** The last manual time before the running manual attempt: a failed attempt does not start the 5-minute window (QA r15 part 1). */
    private var manualBefore = 0L

    private fun finishManual(o: ManualOutcome) {
        if (!manualPending) return
        manualPending = false; _refreshing.value = false
        if (o == ManualOutcome.FAILED) { data.lastManual = manualBefore; persist() }
        dbg { "manual: finished $o" }
        _manual.tryEmit(ManualEvent.Finished(o))
    }

    // ---- attempts ----

    /**
     * The one way to an attempt, automatic or not ([force]: whatever the interval). For the device's place its location is read first, for this
     * attempt alone (029 D2); without a new reading the last one is used.
     */
    private fun run(reason: String, force: Boolean) {
        val st = s ?: return
        if (!st.weatherOn || !loaded || busy || !interactive()) return
        if (!force && !due(st)) return
        if (st.weatherWhere != WeatherWhere.DEVICE) { attempt(reason); return }
        if (!WeatherLocation.granted(app)) {
            if (reason == "manual") attempt(reason) // the user asks: the last place, if there is one
            return
        }
        reading = true
        val g = gen
        WeatherLocation.read(app) { loc ->
            if (g != gen) return@read // turned off, another place, or Home has gone
            reading = false
            if (!force && !started) return@read // an automatic attempt is Home's alone
            dbg { "location read: ${if (loc == null) "none" else "got a reading"}" }
            if (loc != null) {
                // Only the rounded reading is ever kept or sent (task 005 B2).
                val la = roundForPrivacy(loc.first); val lo = roundForPrivacy(loc.second)
                if (!data.hasDev || data.devLat != la || data.devLon != lo) { data.devLat = la; data.devLon = lo; persist(); storeDevicePlace(la to lo) }
            }
            attempt(reason)
            if (!inFlight) finishManual(ManualOutcome.FAILED)
            scheduleNext()
        }
    }

    private fun attempt(reason: String) {
        val st = s ?: return
        val now = System.currentTimeMillis()
        // Until there is an answer it counts as failed, also when the process ends before that.
        val lat: Double; val lon: Double
        if (st.weatherWhere == WeatherWhere.DEVICE) {
            if (!data.hasDev) { data.lastAttempt = now; data.failed = true; persist(); return }
            lat = data.devLat; lon = data.devLon
        } else { val p = st.weatherPlace ?: return; lat = p.lat; lon = p.lon }
        inFlight = true
        data.lastAttempt = now; data.failed = true
        data.key = placeKey(st)
        persist()
        dbg { "attempt reason=$reason where=${st.weatherWhere} every=${st.weatherEvery}" }
        val g = gen; val cache = data.met
        // A manual attempt asks the primary only (task 006 A1); one that rides on a running automatic attempt takes its answer.
        val primaryOnly = reason == "manual"
        scope.launch {
            val out = withContext(Dispatchers.IO) { fetch(lat, lon, now, cache, primaryOnly) }
            if (g != gen) return@launch // place changed or weather turned off meanwhile
            inFlight = false
            if (s?.weatherOn != true) return@launch
            if (out != null) {
                data.obs = out.obs; if (out.met != null) data.met = out.met
                data.failed = false
                dbg { "result ok source=${out.obs.source} tempC=${out.obs.tempC} condition=${out.obs.condition}" }
                persist(); publish(); scheduleDisplay()
                finishManual(ManualOutcome.NEW)
            } else { dbg { "result failed: showing the stored value" }; finishManual(ManualOutcome.FAILED) }
            scheduleNext()
        }
    }

    private class Outcome(val obs: WeatherObs, val met: MetNo.Cache?)

    /** Runs on Dispatchers.IO: the primary, then at most one request to the fallback. Never throws. */
    private fun fetch(lat: Double, lon: Double, now: Long, cache: MetNo.Cache?, primaryOnly: Boolean = false): Outcome? {
        val daily = s?.clockLayout == dev.cleanroom.launcher.data.ClockLayout.GLANCE && s?.topContent?.hasClock == true
        try { openMeteo.forecast(lat, lon, now, primaryOnly, daily)?.let { return Outcome(it, null) } }
        catch (e: Exception) { dbg { "open-meteo failed: ${e.javaClass.simpleName}" } }
        if (primaryOnly) { dbg { "manual: no fallback for a manual refresh" }; return null }
        if (!Identity.fallbackAllowed(BuildConfig.PROJECT_URL, BuildConfig.DEBUG, DebugKnobs.endpoints().metNo != WeatherEndpoints.REAL.metNo)) {
            dbg { "met.no unavailable: no project address set at build time" }; return null
        }
        try {
            val r = metNo.forecast(lat, lon, now, cache)
            return r.obs?.let { Outcome(it, r.cache) }
        } catch (e: Exception) { dbg { "met.no failed: ${e.javaClass.simpleName}" } }
        return null
    }

    // ---- display ----

    /** Rebuilds [display] from the stored observation, the current unit and language. Cheap; no request. */
    fun publish() {
        val st = s; val o = data.obs
        if (st == null || !st.weatherOn || st.weatherWhere == WeatherWhere.PLACE && st.weatherPlace == null) { _display.value = null; return }
        val locale = Locale.getDefault()
        val f = WeatherFormat.fahrenheit(st.tempUnit, locale, platformUnit())
        if (o == null) {
            _display.value = WeatherDisplay(WeatherFormat.text(NO_VALUE_C, f, locale), WeatherCondition.UNKNOWN, true, true, app.getString(R.string.wx_none_yet), dash = true); return
        }
        val age = System.currentTimeMillis() - o.fetchedAt
        val look = WeatherSchedule.look(age, st.weatherEvery, speed())
        val text = WeatherFormat.text(o.tempC, f, locale)
        if (look == WeatherSchedule.Look.GONE) {
            _display.value = WeatherDisplay(text, WeatherCondition.UNKNOWN, true, true, app.getString(R.string.wx_gone, ago(age)), dash = true); return
        }
        val faded = look == WeatherSchedule.Look.FADED
        val cond = app.getString(conditionName(o.condition))
        var desc = app.getString(if (f) R.string.wx_desc_f else R.string.wx_desc_c, WeatherFormat.number(o.tempC, f, locale), cond)
        if (faded) desc += ", " + if (age < 0) app.getString(R.string.wx_stale) else ago(age)
        // Task 008 B: today's high and low for the Glance layout, where the source gave them for today.
        val hiLo = if (o.hiC != null && o.loC != null && sameDay(o.fetchedAt, System.currentTimeMillis()))
            app.getString(R.string.clock_hi_lo, WeatherFormat.text(o.hiC, f, locale), WeatherFormat.text(o.loC, f, locale)) else null
        _display.value = WeatherDisplay(text, o.condition, o.isDay, faded, desc, hiLo)
    }

    /** The age of an old value for a screen reader, in whole hours, or days from two on. */
    private fun ago(age: Long): String {
        val hours = (age * speed() / 3_600_000L).toInt().coerceAtLeast(1)
        return if (hours < 48) app.resources.getQuantityString(R.plurals.wx_updated_hours, hours, hours)
            else (hours / 24).let { app.resources.getQuantityString(R.plurals.wx_updated_days, it, it) }
    }

    private fun platformUnit(): String? = try { androidx.core.text.util.LocalePreferences.getTemperatureUnit() } catch (e: Throwable) { null }

    /** For the weather card: where, when (0: not yet) and from which service (null: nothing shown). */
    class Info(val placeName: String?, val fetchedAt: Long, val source: WeatherSource, val old: Boolean = false)

    fun info(): Info? {
        val st = s ?: return null; val d = _display.value ?: return null
        val o = data.obs
        return Info(if (st.weatherWhere == WeatherWhere.DEVICE) null else st.weatherPlace?.name, o?.fetchedAt ?: 0L, o?.source ?: WeatherSource.OPEN_METEO, d.faded)
    }

    // ---- storage ----

    /** Main thread, before Home's first frame: the weather is there at once if [readAhead] has it, so the clock doesn't move aside later (QA r28 p4b). */
    fun showAhead(st: Settings) {
        val a = ahead ?: return
        // The settings may have come here first, before the file was read: then a second reading of it is under way, which finds this one done.
        if (s == null) onSettings(st) else if (!loaded) { ahead = null; adopt(a.stored, s?.let { placeKey(it) } ?: "") }
    }

    private fun loadStored() {
        val key = s?.let { placeKey(it) } ?: ""
        ahead?.let { ahead = null; adopt(it.stored, key); return }
        scope.launch { adopt(withContext(Dispatchers.IO) { synchronized(fileLock) { read() } }, key) }
    }

    /** What was stored for the place with this [key], or nothing. */
    private fun adopt(st: Stored?, key: String) {
        if (s?.weatherOn != true || loaded) return
        writeAllowed = true
        // The device reading's one stored copy is the settings' (task 011 C3); a file of an earlier version has one too, which is
        // carried over and then taken out of the file.
        val legacy = st?.let { DevicePlace.of(it.devLat, it.devLon) }
        val place = s?.devicePlace ?: legacy
        data = if (st != null && st.key == key) st else Stored(key = key)
        data.devLat = place?.first ?: Double.NaN; data.devLon = place?.second ?: Double.NaN
        data.met = data.met?.let { if (it.lat.isEmpty() && data.hasDev) it.copy(lat = coord(data.devLat, 4), lon = coord(data.devLon, 4)) else it }
        loaded = true
        if (legacy != null) {
            if (s?.devicePlace == null) storeDevicePlace(legacy)
            persist() // written again without it
        }
        publish()
        if (started) startedWork()
    }

    /**
     * Keeps a device reading: in the settings and nowhere else. Sunrise and sunset goes by it too (task 014 A5) and never reads
     * a location itself.
     */
    private fun storeDevicePlace(p: Pair<Double, Double>) {
        (app as dev.cleanroom.launcher.LauncherApp).settings.update { if (it.devicePlace == p) it else it.copy(devicePlace = p) }
    }

    private fun persist() {
        if (!writeAllowed) return
        val json = toJson(data).toString()
        scope.launch(Dispatchers.IO) {
            synchronized(fileLock) {
                if (!writeAllowed) return@synchronized
                try { val t = File(file.path + ".tmp"); t.writeText(json); t.renameTo(file) } catch (e: Exception) { }
            }
        }
    }

    private fun read() = read(file)

    companion object {
        private const val FILE = "weather.json"
        private fun read(file: File): Stored? = try {
            if (!file.exists() || file.length() > Http.MAX_BODY_BYTES) null else parseStored(file.readText())
        } catch (e: Exception) { null }

        private class Ahead(val stored: Stored?)
        @Volatile private var ahead: Ahead? = null

        /** Any thread but the main one, at the start of the process, when there may be no repository yet: reads what the first frame shows (task 011 A1). */
        fun readAhead(c: Context) { ahead = Ahead(read(File(c.filesDir, FILE))) }

        /** The number whose place the dash takes while there is none yet. */
        private const val NO_VALUE_C = 12.0

        /** The stored record; a damaged part is left out and the others stay (011 B4). Null when it is not a record at all. */
        internal fun parseStored(text: String): Stored? = try {
            val j = JSONObject(text)
            val st = Stored(lastAttempt = j.optLong("last"), lastManual = j.optLong("manual"), failed = j.optBoolean("failed"), key = j.optString("key"))
            j.optJSONObject("dev")?.let {
                val lat = it.optDouble("lat"); val lon = it.optDouble("lon")
                if (validPlace(lat, lon)) { st.devLat = lat; st.devLon = lon }
            }
            st.obs = j.optJSONObject("obs")?.let { obsFrom(it) }
            st.met = j.optJSONObject("met")?.let { m ->
                runCatching { MetNo.Cache(m.getString("lat"), m.getString("lon"), m.getLong("expires"), m.optString("lm"), m.optJSONObject("obs")?.let { obsFrom(it) }) }.getOrNull()
            }
            st
        } catch (e: Exception) { null } catch (e: StackOverflowError) { null }

        /**
         * The coordinates the fallback's cache is stored with. For the device's place (key "device") they would be a second copy
         * of the location, so they are left empty (and filled in again from the one copy), or, when the cache is of another
         * place than that copy, the cache is not stored (null).
         */
        internal fun storedMetPlace(key: String, lat: String, lon: String, device: Pair<Double, Double>?): Pair<String, String>? = when {
            key != "device" -> lat to lon
            device != null && lat == coord(device.first, 4) && lon == coord(device.second, 4) -> "" to ""
            else -> null
        }

        private fun obsTo(o: WeatherObs) = JSONObject().put("t", o.tempC).put("c", o.condition.name).put("d", o.isDay).put("at", o.fetchedAt).put("src", o.source.name)
            .apply { o.hiC?.let { put("hi", it) }; o.loC?.let { put("lo", it) } }
        private fun obsFrom(j: JSONObject): WeatherObs? {
            val t = j.optDouble("t"); val at = j.optLong("at")
            if (!validTemp(t) || at <= 0) return null
            return WeatherObs(
                t, runCatching { WeatherCondition.valueOf(j.getString("c")) }.getOrDefault(WeatherCondition.UNKNOWN),
                j.optBoolean("d", true), at, runCatching { WeatherSource.valueOf(j.getString("src")) }.getOrDefault(WeatherSource.OPEN_METEO),
                j.optDouble("hi").takeIf(::validTemp), j.optDouble("lo").takeIf(::validTemp),
            )
        }

        private fun sameDay(a: Long, b: Long): Boolean {
            val ca = java.util.Calendar.getInstance().apply { timeInMillis = a }; val cb = java.util.Calendar.getInstance().apply { timeInMillis = b }
            return ca.get(java.util.Calendar.YEAR) == cb.get(java.util.Calendar.YEAR) && ca.get(java.util.Calendar.DAY_OF_YEAR) == cb.get(java.util.Calendar.DAY_OF_YEAR)
        }

        private fun toJson(d: Stored): JSONObject {
            val j = JSONObject().put("last", d.lastAttempt).put("manual", d.lastManual).put("failed", d.failed).put("key", d.key)
            d.obs?.let { j.put("obs", obsTo(it)) }
            d.met?.let { m ->
                val at = storedMetPlace(d.key, m.lat, m.lon, DevicePlace.of(d.devLat, d.devLon)) ?: return@let
                j.put("met", JSONObject().put("lat", at.first).put("lon", at.second).put("expires", m.expires).put("lm", m.lastModified).apply { m.obs?.let { put("obs", obsTo(it)) } })
            }
            return j
        }

        fun conditionName(c: WeatherCondition): Int = when (c) {
            WeatherCondition.CLEAR -> R.string.wx_clear
            WeatherCondition.PARTLY_CLOUDY -> R.string.wx_partly
            WeatherCondition.CLOUDY -> R.string.wx_cloudy
            WeatherCondition.FOG -> R.string.wx_fog
            WeatherCondition.DRIZZLE -> R.string.wx_drizzle
            WeatherCondition.RAIN -> R.string.wx_rain
            WeatherCondition.SNOW -> R.string.wx_snow
            WeatherCondition.THUNDER -> R.string.wx_thunder
            WeatherCondition.UNKNOWN -> R.string.wx_unknown
        }
    }

    private inline fun dbg(message: () -> String) = DebugAids.log("WeirNet", message)
}
