package dev.cleanroom.launcher.data

import android.content.Context
import android.content.SharedPreferences
import dev.cleanroom.launcher.list.DAY_MS
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.SearchLaunch
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.clipped
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Favorites: in-memory state is the truth for the UI; every change is written promptly on the IO thread. */
class FavoritesStore(private val db: Db, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    private val _state = MutableStateFlow<List<Fav>?>(null)
    /** null until loaded from disk. */
    val state: StateFlow<List<Fav>?> = _state

    fun load() {
        scope.launch(io) { _state.update { it ?: db.readFavorites() }; dev.cleanroom.launcher.Perf.once("favsRead") }
    }

    private fun persist() {
        scope.launch(io) { _state.value?.let { db.replaceFavorites(it) } }
    }

    private fun change(f: (List<Fav>) -> List<Fav>) {
        _state.update { f(it ?: return) }
        persist()
    }

    fun contains(key: EntryKey) = _state.value?.any { it.key == key } == true
    val count get() = _state.value?.count { it.missingSince == null } ?: 0

    fun add(e: AppEntry) = change { l -> if (l.any { it.key == e.key }) l else l + Fav(e.key, e.packageName) }
    fun remove(key: EntryKey) = change { FavoritesLogic.remove(it, key) }

    /** Reorders the favorites that are currently visible; unavailable ones stay behind the one they followed (024 A3). */
    fun reorder(visibleOrder: List<EntryKey>) = change { FavoritesLogic.reorder(it, visibleOrder) }
    /** Puts [e] right behind [after] (null: first), where it was before it was removed by mistake (024 A1). */
    fun putBack(e: AppEntry, after: EntryKey?) = change { l ->
        if (l.any { it.key == e.key }) l else ArrayList(l).apply { add(if (after == null) 0 else indexOfFirst { it.key == after } + 1, Fav(e.key, e.packageName)) }
    }

    fun reconcile(
        entries: List<AppEntry>, okSerials: Set<Long>, now: Long,
        definitelyGone: (String, Long) -> Boolean = { _, _ -> false },
    ) {
        val cur = _state.value ?: return
        // Asked once each: the user may change the favorites meanwhile, and the rules are then applied again to what is there.
        val gone = HashMap<Pair<String, Long>, Boolean>()
        fun apply(l: List<Fav>) = FavoritesLogic.reconcile(l, entries, okSerials, now) { p, s -> gone.getOrPut(p to s) { definitelyGone(p, s) } }
        if (apply(cur) != cur) change(::apply)
    }
}

/** Launch history: usage counts for ordering/ranking, and search launches for suggestions. */
class UsageStore(private val db: Db, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    private val lock = Any()
    private val launches = HashMap<EntryKey, ArrayList<Long>>()
    private val searchLaunches = ArrayList<SearchLaunch>()
    /** Bumps whenever something was recorded. */
    val version = MutableStateFlow(0)

    fun load(now: Long) {
        scope.launch(io) {
            db.prune(now - 30 * DAY_MS)
            val l = db.readLaunches("launches", now - USAGE_DAYS * DAY_MS)
            val s = db.readLaunches("search_launches", now - 14 * DAY_MS)
            synchronized(lock) {
                for (x in l) launches.getOrPut(x.key) { ArrayList() }.add(x.time)
                searchLaunches.addAll(s)
            }
            version.update { it + 1 }
        }
    }

    /** Records a launch (spec 01 §3). A launch within 60 s of the previous recorded one is ignored. */
    fun record(key: EntryKey, now: Long, fromSearch: Boolean) {
        var write = false
        synchronized(lock) {
            val list = launches.getOrPut(key) { ArrayList() }
            val last = list.lastOrNull()
            if (last == null || now - last >= MIN_GAP_MS) { list.add(now); write = true }
            if (fromSearch) searchLaunches.add(SearchLaunch(key, now))
        }
        scope.launch(io) {
            if (write) db.insertLaunch("launches", key, now)
            if (fromSearch) db.insertLaunch("search_launches", key, now)
        }
        version.update { it + 1 }
    }

    fun counts(now: Long): Map<EntryKey, Int> = synchronized(lock) {
        val since = now - USAGE_DAYS * DAY_MS
        val out = HashMap<EntryKey, Int>()
        for ((k, v) in launches) { val n = v.count { it >= since }; if (n > 0) out[k] = n }
        out
    }

    fun searchHistory(): List<SearchLaunch> = synchronized(lock) { searchLaunches.toList() }

    companion object {
        const val USAGE_DAYS = 28L
        const val MIN_GAP_MS = 60_000L
    }
}

enum class SwipeDown { SEARCH, SHADE }

/** Task 003 B06.2: how an app-list row shows its notification preview. */
enum class AppListPreview(val id: String) { FULL("full"), INDICATOR("indicator");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: FULL } }

/** Task 003 B06.4: which text a group's preview shows. */
enum class GroupPreview(val id: String) { SUMMARY("summary"), NEWEST("newest"), OLDEST("oldest");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: SUMMARY } }

/** Task 012 G: the dot button's bottom corner; right and left are the screen's own edges. */
enum class DotPosition(val id: String) { RIGHT("right"), LEFT("left"), STRIP("strip");
    companion object {
        /** [old]: the value of the setting this one replaces ("move the dot button with the letter strip"), used until a position is stored. */
        fun fromId(s: String?, old: Boolean) = entries.firstOrNull { it.id == s } ?: if (old) STRIP else RIGHT
    } }

/** Task 003 C07.2: where web searches go. GOOGLE is only honored while the Google app is usable. */
enum class WebTarget(val id: String) { BROWSER("browser"), GOOGLE("google");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: BROWSER } }

/** Task 003 C07.6: result density; the caps are fixed by the owner. */
enum class Density(val id: String, val contacts: Int, val settings: Int, val messages: Int) {
    FEWEST("fewest", 2, 3, 2), STANDARD("standard", 3, 5, 4), MOST("most", 5, 8, 6);
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: STANDARD }
}

/** Task 004 B4 (+ task 005 C2): what the top area of Home holds. The settings list shows them in this order. */
enum class TopContent(val id: String) { NOTHING("nothing"), CLOCK("clock"), CLOCK_AGENDA("clock_agenda"), WIDGET("widget");
    /** Clock and date are shown (with weather when it is on, task 005 B1). */
    val hasClock get() = this == CLOCK || this == CLOCK_AGENDA
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: NOTHING } }

/** Task 008 B: the clock's layout in the top area (content "clock and date" or "clock, date and agenda"). */
enum class ClockLayout(val id: String) { STANDARD("standard"), BIG("big"), ONE_LINE("one_line"), ANALOG("analog"), GLANCE("glance");
    companion object {
        /** The id Glance had until round 22 (answer 010): a stored choice keeps working and is written back under the new name. */
        private const val OLD_GLANCE = "dashboard"
        fun fromId(s: String?) = if (s == OLD_GLANCE) GLANCE else entries.firstOrNull { it.id == s } ?: STANDARD
    } }

/** Task 005 B2: where the weather is for. */
enum class WeatherWhere(val id: String) { PLACE("place"), DEVICE("device");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: PLACE } }

/** Task 014 A5: what Day and night goes by. */
enum class DayTimes(val id: String) { SUN("sun"), FIXED("fixed");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } } }

/** Task 005 B1: temperature unit. AUTO follows the system's preference, else the region's usual unit. */
enum class TempUnit(val id: String) { AUTO("auto"), CELSIUS("c"), FAHRENHEIT("f");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: AUTO } }

/** Task 024 D1: what a tap on the weather does. */
enum class WeatherTapMode(val id: String) { AUTO("auto"), APP("app"), CARD("card");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: AUTO } }

/** Task 024 D1: the app the user picked for a tap on the weather, with its name for while it can't be found. */
data class WeatherApp(val serial: Long, val component: String, val label: String) {
    fun encode() = "$serial;$component;$label"
    companion object {
        fun decode(s: String?): WeatherApp? {
            val p = s?.split(';', limit = 3) ?: return null
            if (p.size < 3) return null
            val serial = p[0].toLongOrNull() ?: return null
            val component = p[1].takeIf { it.length <= 1000 && it.indexOf('/') in 1 until it.length - 1 } ?: return null
            return WeatherApp(serial, component, p[2].clipped(Clip.LABEL))
        }
    }
}

/** Task 005 B2: a place the user chose by name, stored as fixed coordinates (no device location is read for it). */
data class WeatherPlace(val name: String, val lat: Double, val lon: Double) {
    fun encode() = "$lat;$lon;$name"
    companion object {
        fun decode(s: String?): WeatherPlace? {
            if (s.isNullOrEmpty()) return null
            val p = s.split(';', limit = 3)
            if (p.size < 3) return null
            val lat = p[0].toDoubleOrNull() ?: return null; val lon = p[1].toDoubleOrNull() ?: return null
            if (!validPlace(lat, lon)) return null
            return WeatherPlace(p[2].clipped(Clip.LABEL), lat, lon)
        }
    }
}

/** Task 005 C3: agenda range choices in days; 7 is the default. */
object AgendaRange {
    val CHOICES = intArrayOf(1, 3, 7, 14, 30)
    const val DEFAULT = 7
    fun valid(d: Int) = if (d in CHOICES) d else DEFAULT
}

/**
 * Task 005 C3 "calendars shown": the user's explicit choices per calendar id (true = shown). A calendar without an entry
 * follows the system's visible flag, so the default is "all calendars the system marks as visible" and new calendars
 * appear without a step.
 */
data class CalendarChoices(val map: Map<Long, Boolean> = emptyMap()) {
    fun shown(id: Long, systemVisible: Boolean) = map[id] ?: systemVisible
    fun with(id: Long, on: Boolean) = CalendarChoices(map + (id to on))
    fun encode() = map.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${if (it.value) 1 else 0}" }
    companion object {
        fun decode(s: String?): CalendarChoices = CalendarChoices(
            s.orEmpty().split(',').mapNotNull { e ->
                val k = e.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
                k to (e.substringAfter(':', "1") == "1")
            }.toMap())
    }
}

data class Settings(
    val mostUsedFirst: Boolean = false,
    val stripShownOnHome: Boolean = true,
    val swipeDown: SwipeDown = SwipeDown.SHADE,
    val stripLeft: Boolean = false,
    // 05
    val dotShown: Boolean = true,
    /** Task 012 G: the button's bottom corner. */
    val dotPosition: DotPosition = DotPosition.RIGHT,
    // 06
    val notificationsOn: Boolean = false,
    val hideNotificationText: Boolean = false,
    /** B06.2: app-list rows use the favorites' swipes (right opens the panel, left dismisses). */
    val appListSwipes: Boolean = false,
    val appListPreview: AppListPreview = AppListPreview.FULL,
    /** B06.4 */
    val groupPreview: GroupPreview = GroupPreview.SUMMARY,
    /** B06.6: call-style and progress notifications may show. */
    val showCallProgress: Boolean = false,
    // 07
    val searchContacts: Boolean = true,
    val searchSettings: Boolean = true,
    val searchMessages: Boolean = false,
    /** C07.2 */
    val webSearchRow: Boolean = true,
    val webTarget: WebTarget = WebTarget.BROWSER,
    /** C07.5 */
    val appStoreRow: Boolean = true,
    /** C07.6 */
    val density: Density = Density.STANDARD,
    /** 06 §7 optional extra: last messages of conversations in the panel. Off by default (answer 004 item 3). */
    val showLastMessages: Boolean = false,
    // Task 004
    /** B1: the strip can be started from both side edges. */
    val stripBothEdges: Boolean = true,
    /** B4 */
    val topContent: TopContent = TopContent.NOTHING,
    /** B4: top area height in dp; [TOP_HEIGHT_AUTO] = the height the content needs. */
    val topHeightDp: Int = TOP_HEIGHT_AUTO,
    /** B4: the chosen app widget: its provider (flattened ComponentName) and the host's widget id (-1 = none bound). */
    val topWidgetProvider: String = "",
    val topWidgetId: Int = -1,
    /** B5 */
    val homeOpensSearch: Boolean = true,
    /** B6: index into [dev.cleanroom.launcher.ui.UiScale.STEPS]. */
    val sizeStep: Int = dev.cleanroom.launcher.ui.UiScale.DEFAULT_STEP,
    /** Answer 006: while scrubbing, the list (and the action picker) shows only the selected section. Default on. */
    val scrubOnlySection: Boolean = true,
    // Task 005
    /** B1: weather next to the clock. Off by default; while off the launcher makes no network request at all. */
    val weatherOn: Boolean = false,
    /** B2 */
    val weatherWhere: WeatherWhere = WeatherWhere.PLACE,
    /** B2: the named place (kept when weather is turned off, DECISIONS). */
    val weatherPlace: WeatherPlace? = null,
    /** B1 */
    val tempUnit: TempUnit = TempUnit.AUTO,
    val weatherTap: WeatherTapMode = WeatherTapMode.AUTO,
    /** Task 029 D1: how often the weather updates by itself, in minutes; 0 = Off. */
    val weatherEvery: Int = dev.cleanroom.launcher.weather.WeatherSchedule.DEFAULT_MINUTES,
    val weatherApp: WeatherApp? = null,
    /** C3 */
    val agendaRangeDays: Int = AgendaRange.DEFAULT,
    /** C3 */
    val calendars: CalendarChoices = CalendarChoices(),
    // Task 006
    /** B1: slim media controls on Home while something plays (needs notification access). Default on. */
    val mediaOnHome: Boolean = true,
    /** Task 026 D2: swiping the media controls away also pauses. */
    val mediaPauseSwiped: Boolean = true,
    // Task 007
    /** B3: the chosen theme ([dev.cleanroom.launcher.theme.Themes]); unknown or debug-only ids in a release build mean Default. */
    val themeId: String = dev.cleanroom.launcher.theme.Themes.DEFAULT_ID,
    // Task 008
    /** A8: the accent color ([dev.cleanroom.launcher.theme.Accents] id); "" = the theme's own. */
    val accentId: String = "",
    /** Task 028: the last custom color as "#RRGGBB" ("" = none yet); in use while [accentId] is "custom". */
    val accentCustom: String = "",
    /** B: the clock's layout in the top area. */
    val clockLayout: ClockLayout = ClockLayout.STANDARD,
    /** B2: next alarm and battery in the clock. */
    val showAlarm: Boolean = false,
    val showBattery: Boolean = false,
    /** B3: Glance tiles (need access the launcher asks for when they are turned on). */
    val showSteps: Boolean = false,
    val showScreenTime: Boolean = false,
    // Task 014
    /** A4: "Light or dark" per theme ([dev.cleanroom.launcher.theme.ThemeSpec.modeKey]); a theme without an entry has its default. */
    val lightDark: Map<String, dev.cleanroom.launcher.theme.LightDark> = emptyMap(),
    /** A5: null = not chosen (the sun while weather has a place, fixed hours otherwise). */
    val dayTimes: DayTimes? = null,
    /** A5: fixed hours in minutes of the day; never equal. */
    val lightFrom: Int = 7 * 60,
    val darkFrom: Int = 19 * 60,
    /** A5: the last device location the weather feature read (latitude, longitude), for Sunrise and sunset. */
    val devicePlace: Pair<Double, Double>? = null,
    // Task 015 (ids of theme/Plates.kt; "" = the theme's own)
    val iconPlate: String = "",
    val plateShape: String = "",
    val noteColor: String = "",
    /** D2: Mixed notes at random instead of patterned, and the number the colors are drawn from (Shuffle changes it). */
    val notesRandom: Boolean = false,
    val noteSeed: Int = 0,
    // Task 017
    /** A5: "Parallax while scrolling" per theme: the [dev.cleanroom.launcher.theme.ThemeSpec.modeKey]s it is on for (Daylight and Night share one). */
    val parallaxThemes: Set<String> = emptySet(),
    /** B1: lists stretch past their ends and spring back; off = the platform's edge effect. */
    val springyEnds: Boolean = true,
    /** C1 */
    val parallaxTilt: Boolean = false,
    /** C1: Tilt strength Full; false = Subtle. */
    val tiltFull: Boolean = false,
    // Task 018
    /** A: "" = off, [COMPANION_OWN] = the theme's own, else a companion's id. */
    val companion: String = "",
    /** Task 025 D: what [companion] goes back to when it is turned on again, and the one last chosen by name ("": none yet). */
    val companionKept: String = COMPANION_OWN,
    val companionName: String = "",
    val companionAnimate: Boolean = true,
    val companionFollow: Boolean = true,
    // Task 020
    /** B1: the favorites stand in one block with the clock; [topHeightDp] doesn't count then. */
    val favoritesInBlock: Boolean = false,
    /** Task 021 A: search results run upward from the field. */
    val resultsFromBottom: Boolean = false,
    /** Task 024 F3: the newly installed apps follow the settings entry at the end of the app list. */
    val recentApps: Boolean = true,
    /** 020 C1, 026 C4: the larger letter strip; false = the compact one. */
    val stripLarger: Boolean = false,
    /** Task 024 C: how the clock is drawn: weights (0: the theme's own), size in percent, alignment. */
    val clockLook: dev.cleanroom.launcher.theme.ClockLook = dev.cleanroom.launcher.theme.ClockLook(),
    /** Task 024 B2: a swipe down on the strip's side of Home opens the quick settings. */
    val quickSettingsSide: Boolean = true,
    /** Task 024 B3: where a double tap locks the screen. */
    val tapEmpty: Boolean = false,
    val tapStrip: Boolean = false,
    val tapEdge: Boolean = false,
    /** C7: the largest angle of the strip's letters, in degrees. */
    /** Task 032: the animation before the launcher locks the screen ("": none), its length, and whether it plays beside the phone's own. */
    val lockStyle: String = "",
    val lockMs: Int = dev.cleanroom.launcher.lock.LockMath.QUICK,
    val lockAnyway: Boolean = false,
    val letterTilt: Int = dev.cleanroom.launcher.ui.StripTuning.TILT_DEFAULT,
    /** Task 026 C3: how far the strip's letters come out, in percent of the width, and how far beyond the finger they start, in dp. */
    val letterTravel: Int = dev.cleanroom.launcher.ui.StripTuning.TRAVEL_DEFAULT,
    val letterDistance: Int = dev.cleanroom.launcher.ui.StripTuning.DISTANCE_DEFAULT,
) {
    companion object {
        const val TOP_HEIGHT_AUTO = -1
        /** [companion]: the theme's own. */
        const val COMPANION_OWN = "own"
    }
}

/** State logic of the one-time Home hint (06 §1.5): once the feature has been on, by whatever route, the hint never returns. */
object NotifHint {
    fun doneAfter(done: Boolean, notificationsOn: Boolean) = done || notificationsOn
}

class SettingsStore(private val context: Context, scope: CoroutineScope, io: CoroutineDispatcher) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<Settings?>(null)
    /** null until loaded. */
    val state: StateFlow<Settings?> = _state

    /**
     * Task 025 B1: whether settings show everything. Not a part of [Settings]: Home doesn't look at it. Decided at the first start of a build that
     * has the switch, before anything else is stored ([decideMode]).
     */
    private val _advanced by lazy { decideMode(); MutableStateFlow(SettingsMode.advanced(str(K_MODE, null))) }
    val advanced: StateFlow<Boolean> get() = _advanced
    fun setAdvanced(on: Boolean) { _advanced.value = on; edit().putString(K_MODE, if (on) SettingsMode.ADVANCED else SettingsMode.SIMPLE).apply() }

    private var modeDecided = false
    /** Every write comes after the mode's decision: a new install is told by its empty file. */
    private fun edit(): SharedPreferences.Editor { decideMode(); return prefs.edit() }
    private fun decideMode() = synchronized(this) {
        if (modeDecided) return@synchronized
        modeDecided = true
        SettingsMode.decide(prefs.contains(K_MODE), updated = {
            try { context.packageManager.getPackageInfo(context.packageName, 0).let { it.lastUpdateTime != it.firstInstallTime } } catch (e: Exception) { true }
        }, used = prefs.all.isNotEmpty())?.let { prefs.edit().putString(K_MODE, it).apply() }
    }

    init {
        scope.launch(io) {
            val s = read()
            if (_state.value == null) _state.value = s // [current] or [update] may have been first
            dev.cleanroom.launcher.Perf.once("settingsRead")
        }
    }

    // QA r14 part 1: a stored value of the wrong type (hand-edited file, old build) falls back to the default instead of a crash loop.
    private fun bool(k: String, d: Boolean) = prefs.boolOr(k, d)
    private fun int(k: String, d: Int) = prefs.intOr(k, d)
    private fun str(k: String, d: String?) = prefs.stringOr(k, d)

    /** A5: fixed hours in minutes of the day. Out of range or equal (no day, or no night): the defaults. */
    private fun fixedHours(): Pair<Int, Int> {
        val day = 24 * 60
        val light = int(K_LIGHT_FROM, LIGHT_FROM).takeIf { it in 0 until day } ?: LIGHT_FROM
        val dark = int(K_DARK_FROM, DARK_FROM).takeIf { it in 0 until day } ?: DARK_FROM
        return if (light == dark) LIGHT_FROM to DARK_FROM else light to dark
    }


    /** The position stored; the setting it replaced counts only while no position has ever been stored (012 G). */
    private fun dotPosition() = DotPosition.fromId(str(K_DOT_POSITION, null), !prefs.contains(K_DOT_POSITION) && bool(K_DOT_WITH_STRIP, false))

    private var memoLoaded = false
    /** Task 014 D3: the worked-out colors the first frame needs come with the settings, before anyone sees them. A start with Default has none. */
    private fun read(): Settings {
        decideMode()
        synchronized(this) { if (!memoLoaded) { memoLoaded = true; str(K_COLOR_MEMO, null)?.let { dev.cleanroom.launcher.theme.ColorMemo.load(it) } } }
        return readSettings()
    }

    private fun readSettings(): Settings {
        val (lightFrom, darkFrom) = fixedHours()
        return Settings(
        bool(K_MOST_USED, false),
        bool(K_STRIP_SHOWN, true),
        if (str(K_SWIPE, "shade") == "search") SwipeDown.SEARCH else SwipeDown.SHADE,
        bool(K_LEFT, false),
        bool(K_DOT, true),
        dotPosition(),
        bool(K_NOTIF, false),
        bool(K_NOTIF_HIDE, false),
        bool(K_APPLIST_SWIPES, false),
        AppListPreview.fromId(str(K_APPLIST_PREVIEW, null)),
        GroupPreview.fromId(str(K_GROUP_PREVIEW, null)),
        bool(K_CALL_PROGRESS, false),
        bool(K_CONTACTS, true),
        bool(K_SETTINGS_SEARCH, true),
        bool(K_SMS, false),
        bool(K_WEB_ROW, true),
        WebTarget.fromId(str(K_WEB_TARGET, null)),
        bool(K_STORE_ROW, true),
        Density.fromId(str(K_DENSITY, null)),
        bool(K_LAST_MSGS, false),
        bool(K_BOTH_EDGES, true),
        TopContent.fromId(str(K_TOP_CONTENT, null)),
        int(K_TOP_HEIGHT, Settings.TOP_HEIGHT_AUTO).takeIf { it in 0..MAX_TOP_HEIGHT_DP } ?: Settings.TOP_HEIGHT_AUTO,
        str(K_TOP_WIDGET_PROVIDER, "") ?: "",
        int(K_TOP_WIDGET_ID, -1).coerceAtLeast(-1),
        bool(K_HOME_SEARCH, true),
        sizeStepNow(),
        bool(K_SCRUB_ONLY, true),
        weatherOn = bool(K_WEATHER, false),
        weatherWhere = WeatherWhere.fromId(str(K_WEATHER_WHERE, null)),
        weatherPlace = WeatherPlace.decode(str(K_WEATHER_PLACE, null)),
        tempUnit = TempUnit.fromId(str(K_TEMP_UNIT, null)),
        weatherTap = WeatherTapMode.fromId(str(K_WEATHER_TAP, null)),
        weatherEvery = dev.cleanroom.launcher.weather.WeatherSchedule.valid(int(K_WEATHER_EVERY, dev.cleanroom.launcher.weather.WeatherSchedule.DEFAULT_MINUTES)),
        weatherApp = WeatherApp.decode(str(K_WEATHER_APP, null)),
        agendaRangeDays = AgendaRange.valid(int(K_AGENDA_RANGE, AgendaRange.DEFAULT)),
        calendars = CalendarChoices.decode(str(K_CALENDARS, null)),
        mediaOnHome = bool(K_MEDIA, true),
        mediaPauseSwiped = bool(K_MEDIA_PAUSE, true),
        themeId = str(K_THEME, null) ?: dev.cleanroom.launcher.theme.Themes.DEFAULT_ID,
        accentId = str(K_ACCENT, "") ?: "",
        accentCustom = str(K_ACCENT_CUSTOM, "") ?: "",
        clockLayout = ClockLayout.fromId(str(K_CLOCK_LAYOUT, null)),
        showAlarm = bool(K_SHOW_ALARM, false),
        showBattery = bool(K_SHOW_BATTERY, false),
        showSteps = bool(K_SHOW_STEPS, false),
        showScreenTime = bool(K_SHOW_SCREEN_TIME, false),
        lightDark = dev.cleanroom.launcher.theme.Variants.decode(str(K_LIGHT_DARK, null)),
        dayTimes = DayTimes.fromId(str(K_DAY_TIMES, null)),
        lightFrom = lightFrom,
        darkFrom = darkFrom,
        devicePlace = DevicePlace.decode(str(K_DEVICE_PLACE, null)),
        iconPlate = str(K_PLATE, "") ?: "", plateShape = str(K_PLATE_SHAPE, "") ?: "", noteColor = str(K_NOTE_COLOR, "") ?: "",
        notesRandom = bool(K_NOTES_RANDOM, false), noteSeed = int(K_NOTE_SEED, 0),
        parallaxThemes = (str(K_PARALLAX, "") ?: "").split(',').filter { it.isNotEmpty() }.toSet(),
        springyEnds = bool(K_SPRINGY, true), parallaxTilt = bool(K_TILT, false), tiltFull = bool(K_TILT_FULL, false),
        companion = (str(K_COMPANION, "") ?: "").takeIf { it.isEmpty() || dev.cleanroom.launcher.companion.CompanionKind.known(it) } ?: "",
        companionKept = str(K_COMPANION_KEPT, null)?.takeIf { it.isNotEmpty() && dev.cleanroom.launcher.companion.CompanionKind.known(it) } ?: Settings.COMPANION_OWN,
        companionName = str(K_COMPANION_NAME, null)?.takeIf { it != Settings.COMPANION_OWN && dev.cleanroom.launcher.companion.CompanionKind.known(it) } ?: "",
        companionAnimate = bool(K_COMPANION_ANIMATE, true), companionFollow = bool(K_COMPANION_FOLLOW, true),
        favoritesInBlock = bool(K_BLOCK, false), resultsFromBottom = bool(K_FROM_BOTTOM, false), recentApps = bool(K_RECENT_APPS, true), stripLarger = bool(K_STRIP_LARGER, false),
        clockLook = clockLook(),
        quickSettingsSide = bool(K_QUICK_SIDE, true), tapEmpty = bool(K_TAP_EMPTY, false), tapStrip = bool(K_TAP_STRIP, false), tapEdge = bool(K_TAP_EDGE, false),
        lockStyle = str(K_LOCK_STYLE, "")!!.let { if (it.isEmpty()) it else dev.cleanroom.launcher.lock.LockStyle.fromId(it).id },
        lockMs = int(K_LOCK_MS, dev.cleanroom.launcher.lock.LockMath.QUICK).let { if (it == dev.cleanroom.launcher.lock.LockMath.QUICK) it else dev.cleanroom.launcher.lock.LockMath.length(it) },
        lockAnyway = bool(K_LOCK_ANYWAY, false),
        letterTilt = int(K_LETTER_TILT, dev.cleanroom.launcher.ui.StripTuning.TILT_DEFAULT).coerceIn(0, dev.cleanroom.launcher.ui.StripTuning.TILT_TO),
        letterTravel = int(K_LETTER_TRAVEL, dev.cleanroom.launcher.ui.StripTuning.TRAVEL_DEFAULT).coerceIn(dev.cleanroom.launcher.ui.StripTuning.TRAVEL_FROM, dev.cleanroom.launcher.ui.StripTuning.TRAVEL_TO),
        letterDistance = int(K_LETTER_DISTANCE, dev.cleanroom.launcher.ui.StripTuning.DISTANCE_DEFAULT).coerceIn(dev.cleanroom.launcher.ui.StripTuning.DISTANCE_FROM, dev.cleanroom.launcher.ui.StripTuning.DISTANCE_TO),
        )
    }

    private fun clockLook(): dev.cleanroom.launcher.theme.ClockLook {
        fun weight(key: String) = int(key, 0).takeIf { it in dev.cleanroom.launcher.theme.ClockLook.WEIGHTS } ?: 0
        val size = int(K_CLOCK_SIZE, 100).coerceIn(dev.cleanroom.launcher.theme.ClockLook.SIZE_FROM, dev.cleanroom.launcher.theme.ClockLook.SIZE_TO)
        return dev.cleanroom.launcher.theme.ClockLook(weight(K_CLOCK_WEIGHT), weight(K_DATE_WEIGHT), size, dev.cleanroom.launcher.theme.ClockAlign.fromId(str(K_CLOCK_ALIGN, null)))
    }

    /** The size step, read straight from the prefs file: Home needs it to build its rows before the settings flow has delivered. */
    fun sizeStepNow(): Int = int(K_SIZE, dev.cleanroom.launcher.ui.UiScale.DEFAULT_STEP)
        .takeIf { it in dev.cleanroom.launcher.ui.UiScale.STEPS.indices } ?: dev.cleanroom.launcher.ui.UiScale.DEFAULT_STEP

    /** Task 024 F3, read straight from the prefs file like [sizeStepNow]: the list's model is also built before the settings have arrived. */
    fun recentAppsNow(): Boolean = bool(K_RECENT_APPS, true)

    /** Synchronous read for the settings screen, which is allowed to wait for its own small prefs file. */
    fun current(): Settings = _state.value ?: read()

    fun update(f: (Settings) -> Settings) {
        val n = f(current())
        _state.value = n
        edit()
            .putBoolean(K_MOST_USED, n.mostUsedFirst)
            .putBoolean(K_STRIP_SHOWN, n.stripShownOnHome)
            .putString(K_SWIPE, if (n.swipeDown == SwipeDown.SHADE) "shade" else "search")
            .putBoolean(K_LEFT, n.stripLeft)
            .putBoolean(K_DOT, n.dotShown)
            .putString(K_DOT_POSITION, n.dotPosition.id)
            .putBoolean(K_APPLIST_SWIPES, n.appListSwipes)
            .putString(K_APPLIST_PREVIEW, n.appListPreview.id)
            .putString(K_GROUP_PREVIEW, n.groupPreview.id)
            .putBoolean(K_CALL_PROGRESS, n.showCallProgress)
            .putBoolean(K_WEB_ROW, n.webSearchRow)
            .putString(K_WEB_TARGET, n.webTarget.id)
            .putBoolean(K_STORE_ROW, n.appStoreRow)
            .putString(K_DENSITY, n.density.id)
            .putBoolean(K_FROM_BOTTOM, n.resultsFromBottom)
            .putBoolean(K_RECENT_APPS, n.recentApps)
            .putBoolean(K_NOTIF, n.notificationsOn)
            .putBoolean(K_NOTIF_HIDE, n.hideNotificationText)
            .putBoolean(K_CONTACTS, n.searchContacts)
            .putBoolean(K_SETTINGS_SEARCH, n.searchSettings)
            .putBoolean(K_SMS, n.searchMessages)
            .putBoolean(K_LAST_MSGS, n.showLastMessages)
            .putBoolean(K_BOTH_EDGES, n.stripBothEdges)
            .putString(K_TOP_CONTENT, n.topContent.id)
            .putInt(K_TOP_HEIGHT, n.topHeightDp)
            .putString(K_TOP_WIDGET_PROVIDER, n.topWidgetProvider)
            .putInt(K_TOP_WIDGET_ID, n.topWidgetId)
            .putBoolean(K_HOME_SEARCH, n.homeOpensSearch)
            .putInt(K_SIZE, n.sizeStep)
            .putBoolean(K_NOTIF_HINT, NotifHint.doneAfter(bool(K_NOTIF_HINT, false), n.notificationsOn))
            .putBoolean(K_SCRUB_ONLY, n.scrubOnlySection)
            .putBoolean(K_WEATHER, n.weatherOn)
            .putString(K_WEATHER_WHERE, n.weatherWhere.id)
            .putString(K_WEATHER_PLACE, n.weatherPlace?.encode() ?: "")
            .putString(K_TEMP_UNIT, n.tempUnit.id)
            .putString(K_WEATHER_TAP, n.weatherTap.id)
            .putInt(K_WEATHER_EVERY, n.weatherEvery)
            .putString(K_WEATHER_APP, n.weatherApp?.encode() ?: "")
            .putInt(K_AGENDA_RANGE, n.agendaRangeDays)
            .putString(K_CALENDARS, n.calendars.encode())
            .putBoolean(K_MEDIA, n.mediaOnHome).putBoolean(K_MEDIA_PAUSE, n.mediaPauseSwiped)
            .putBoolean(K_BLOCK, n.favoritesInBlock)
            .putBoolean(K_STRIP_LARGER, n.stripLarger)
            .putInt(K_CLOCK_WEIGHT, n.clockLook.timeWeight).putInt(K_DATE_WEIGHT, n.clockLook.textWeight).putInt(K_CLOCK_SIZE, n.clockLook.size).putString(K_CLOCK_ALIGN, n.clockLook.align.id)
            .putBoolean(K_QUICK_SIDE, n.quickSettingsSide)
            .putBoolean(K_TAP_EMPTY, n.tapEmpty).putBoolean(K_TAP_STRIP, n.tapStrip).putBoolean(K_TAP_EDGE, n.tapEdge)
            .putString(K_LOCK_STYLE, n.lockStyle).putInt(K_LOCK_MS, n.lockMs).putBoolean(K_LOCK_ANYWAY, n.lockAnyway)
            .putInt(K_LETTER_TILT, n.letterTilt).putInt(K_LETTER_TRAVEL, n.letterTravel).putInt(K_LETTER_DISTANCE, n.letterDistance)
            .also { e -> DROPPED.forEach { e.remove(it) } }
            .putString(K_THEME, n.themeId)
            .putString(K_ACCENT, n.accentId)
            .putString(K_ACCENT_CUSTOM, n.accentCustom)
            .putString(K_CLOCK_LAYOUT, n.clockLayout.id)
            .putBoolean(K_SHOW_ALARM, n.showAlarm)
            .putBoolean(K_SHOW_BATTERY, n.showBattery)
            .putBoolean(K_SHOW_STEPS, n.showSteps)
            .putBoolean(K_SHOW_SCREEN_TIME, n.showScreenTime)
            .putString(K_LIGHT_DARK, dev.cleanroom.launcher.theme.Variants.encode(n.lightDark))
            .putString(K_DAY_TIMES, n.dayTimes?.id)
            .putInt(K_LIGHT_FROM, n.lightFrom)
            .putInt(K_DARK_FROM, n.darkFrom)
            .putString(K_DEVICE_PLACE, n.devicePlace?.let(DevicePlace::encode))
            .putString(K_PLATE, n.iconPlate)
            .putString(K_PLATE_SHAPE, n.plateShape)
            .putString(K_NOTE_COLOR, n.noteColor)
            .putBoolean(K_NOTES_RANDOM, n.notesRandom)
            .putInt(K_NOTE_SEED, n.noteSeed)
            .putString(K_PARALLAX, n.parallaxThemes.sorted().joinToString(","))
            .putBoolean(K_SPRINGY, n.springyEnds)
            .putBoolean(K_TILT, n.parallaxTilt)
            .putBoolean(K_TILT_FULL, n.tiltFull)
            .putString(K_COMPANION, n.companion).putString(K_COMPANION_KEPT, n.companionKept).putString(K_COMPANION_NAME, n.companionName)
            .putBoolean(K_COMPANION_ANIMATE, n.companionAnimate)
            .putBoolean(K_COMPANION_FOLLOW, n.companionFollow)
            .apply()
    }

    /** Waits until everything written so far is on disk (the tile: the process may be killed right after its tap). */
    fun flush() { edit().commit() }

    /** Task 014 D3: the wallpaper colors the platform reported last (hex, main one first), kept so that a start needs no answer from it. */
    var wallpaperColors: String?
        get() = str(K_WALLPAPER_COLORS, null)
        set(v) { edit().putString(K_WALLPAPER_COLORS, v).apply() }

    /** Worked-out colors ([dev.cleanroom.launcher.theme.ColorMemo]). */
    fun saveColorMemo(s: String) = edit().putString(K_COLOR_MEMO, s).apply()

    /** The one-time hint on Home offering to show notifications (spec 06 §1.4); never returns once set. */
    var notifHintDone: Boolean
        get() = bool(K_NOTIF_HINT, false)
        set(v) { edit().putBoolean(K_NOTIF_HINT, v).apply() }

    /** Task 025 I: the theme page's companion card was drawn once, or the Companion switch was used; it never comes again then. */
    var companionOffered: Boolean
        get() = bool(K_COMPANION_OFFERED, false)
        set(v) { edit().putBoolean(K_COMPANION_OFFERED, v).apply() }

    /** C07.4: the launcher asks for the contacts permission on its own only once (first time a search could show contacts). */
    var contactsPermissionAsked: Boolean
        get() = bool(K_CONTACTS_ASKED, false)
        set(v) { edit().putBoolean(K_CONTACTS_ASKED, v).apply() }

    var homePromptShown: Boolean
        get() = bool(K_PROMPT, false)
        set(v) { edit().putBoolean(K_PROMPT, v).apply() }

    private companion object {
        const val LIGHT_FROM = 7 * 60
        const val DARK_FROM = 19 * 60
        const val MAX_TOP_HEIGHT_DP = 4000
        const val K_MOST_USED = "most_used_first"
        const val K_SCRUB_ONLY = "scrub_only_section"
        const val K_STRIP_SHOWN = "strip_shown_on_home"
        /** Builds up to 0.8.0 stored "swipe_down" for everyone, chosen or not: it isn't read any more (024 B1). */
        const val K_SWIPE = "swipe_down_v2"
        const val K_LEFT = "strip_left"
        const val K_MODE = "settings_mode"
        const val K_PROMPT = "home_prompt_shown"
        const val K_DOT = "dot_shown"
        const val K_NOTIF = "notifications_on"
        const val K_NOTIF_HINT = "notifications_hint_done"
        const val K_NOTIF_HIDE = "notifications_hide_text"
        // New key: the default changed to on (task 003 C07.4), so earlier stored "off" values (which were only defaults) are not carried over.
        const val K_CONTACTS = "search_contacts_v2"
        const val K_CONTACTS_ASKED = "contacts_permission_asked"
        const val K_DOT_WITH_STRIP = "dot_with_strip" // read only: replaced by K_DOT_POSITION (task 012 G)
        const val K_DOT_POSITION = "dot_position"
        const val K_APPLIST_SWIPES = "applist_swipes"
        const val K_APPLIST_PREVIEW = "applist_preview"
        const val K_GROUP_PREVIEW = "group_preview"
        const val K_CALL_PROGRESS = "notif_call_progress"
        const val K_WEB_ROW = "web_search_row"
        const val K_WEB_TARGET = "web_target"
        const val K_STORE_ROW = "store_row"
        const val K_DENSITY = "result_density"
        const val K_FROM_BOTTOM = "results_from_bottom"
        const val K_RECENT_APPS = "recent_apps_at_end"
        const val K_SETTINGS_SEARCH = "search_settings"
        const val K_SMS = "search_messages"
        const val K_LAST_MSGS = "notif_last_messages"
        const val K_BOTH_EDGES = "strip_both_edges"
        const val K_TOP_CONTENT = "top_content"
        const val K_TOP_HEIGHT = "top_height_dp"
        const val K_TOP_WIDGET_PROVIDER = "top_widget_provider"
        const val K_TOP_WIDGET_ID = "top_widget_id"
        const val K_HOME_SEARCH = "home_opens_search"
        const val K_SIZE = "size_step"
        const val K_WEATHER = "weather_on"
        const val K_WEATHER_WHERE = "weather_where"
        const val K_WEATHER_PLACE = "weather_place"
        const val K_TEMP_UNIT = "temp_unit"
        const val K_WEATHER_TAP = "weather_tap"
        const val K_WEATHER_EVERY = "weather_every"
        const val K_WEATHER_APP = "weather_tap_app"
        const val K_AGENDA_RANGE = "agenda_range_days"
        const val K_CALENDARS = "calendars_shown"
        const val K_MEDIA = "media_on_home"
        const val K_MEDIA_PAUSE = "media_pause_swiped"
        const val K_THEME = "theme"
        const val K_ACCENT = "accent"
        const val K_ACCENT_CUSTOM = "accent_custom"
        const val K_CLOCK_LAYOUT = "clock_layout"
        const val K_SHOW_ALARM = "clock_show_alarm"
        const val K_SHOW_BATTERY = "clock_show_battery"
        const val K_SHOW_STEPS = "clock_show_steps"
        const val K_SHOW_SCREEN_TIME = "clock_show_screen_time"
        const val K_LIGHT_DARK = "light_dark"
        const val K_DAY_TIMES = "day_times"
        const val K_LIGHT_FROM = "light_from"
        const val K_DARK_FROM = "dark_from"
        const val K_DEVICE_PLACE = "device_place"
        const val K_WALLPAPER_COLORS = "wallpaper_colors"
        const val K_COLOR_MEMO = "color_memo"
        const val K_PLATE = "icon_plate"
        const val K_PLATE_SHAPE = "icon_plate_shape"
        const val K_NOTE_COLOR = "note_color"
        const val K_NOTES_RANDOM = "notes_random"
        const val K_NOTE_SEED = "note_seed"
        const val K_PARALLAX = "parallax_scroll_themes"
        const val K_SPRINGY = "springy_list_ends"
        const val K_TILT = "parallax_tilt"
        const val K_TILT_FULL = "parallax_tilt_full"
        const val K_COMPANION_OFFERED = "companion_offered"
        const val K_COMPANION = "strip_companion"
        const val K_COMPANION_KEPT = "strip_companion_kept"
        const val K_COMPANION_NAME = "strip_companion_name"
        const val K_COMPANION_ANIMATE = "strip_companion_animate"
        const val K_COMPANION_FOLLOW = "strip_companion_follow"
        const val K_BLOCK = "favorites_in_block"
        const val K_STRIP_LARGER = "strip_letters_larger"
        const val K_CLOCK_WEIGHT = "clock_weight"
        const val K_DATE_WEIGHT = "clock_date_weight"
        const val K_CLOCK_SIZE = "clock_size"
        const val K_CLOCK_ALIGN = "clock_align"
        const val K_QUICK_SIDE = "quick_settings_side"
        const val K_TAP_EMPTY = "double_tap_empty"
        const val K_TAP_STRIP = "double_tap_strip"
        const val K_TAP_EDGE = "double_tap_edge"
        const val K_LOCK_STYLE = "lock_animation"
        const val K_LOCK_MS = "lock_animation_ms"
        const val K_LOCK_ANYWAY = "lock_animation_anyway"
        const val K_LETTER_TILT = "letter_lean"
        const val K_LETTER_TRAVEL = "letter_limit"
        const val K_LETTER_DISTANCE = "letter_distance"
        /**
         * Task 026 C4: what earlier builds stored for the strip belongs to another curve, and the letters' size may have been written without
         * a choice. These names aren't read any more, so everyone starts from the new defaults once; they go with the next change of a setting.
         */
        val DROPPED = listOf("strip_larger", "letter_tilt", "letter_tilt_most", "letter_travel", "letter_spread")
    }
}
