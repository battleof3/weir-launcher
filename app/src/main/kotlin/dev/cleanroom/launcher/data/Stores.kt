package dev.cleanroom.launcher.data

import android.content.Context
import android.content.SharedPreferences
import dev.cleanroom.launcher.list.DAY_MS
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.SearchLaunch
import dev.cleanroom.launcher.search.WebEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Favourites: in-memory state is the truth for the UI; every change is written promptly on the IO thread. */
class FavouritesStore(private val db: Db, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    private val _state = MutableStateFlow<List<Fav>?>(null)
    /** null until loaded from disk. */
    val state: StateFlow<List<Fav>?> = _state

    fun load() {
        scope.launch(io) { _state.update { it ?: db.readFavourites() } }
    }

    private fun persist() {
        scope.launch(io) { _state.value?.let { db.replaceFavourites(it) } }
    }

    private fun change(f: (List<Fav>) -> List<Fav>) {
        _state.update { f(it ?: return) }
        persist()
    }

    fun contains(key: EntryKey) = _state.value?.any { it.key == key } == true
    val count get() = _state.value?.count { it.missingSince == null } ?: 0

    fun add(e: AppEntry) = change { l -> if (l.any { it.key == e.key }) l else l + Fav(e.key, e.packageName) }
    fun remove(key: EntryKey) = change { l -> l.filter { it.key != key } }
    fun removePackage(pkg: String, serial: Long) =
        change { l -> l.filter { !(it.packageName == pkg && it.key.serial == serial) } }

    /** Reorders the favourites that are currently visible; unavailable ones keep their relative slots at the end. */
    fun reorder(visibleOrder: List<EntryKey>) = change { l ->
        val byKey = l.associateBy { it.key }
        visibleOrder.mapNotNull { byKey[it] } + l.filter { it.key !in visibleOrder }
    }

    fun reconcile(
        entries: List<AppEntry>, okSerials: Set<Long>, now: Long,
        definitelyGone: (String, Long) -> Boolean = { _, _ -> false },
    ) {
        val cur = _state.value ?: return
        val next = FavouritesLogic.reconcile(cur, entries, okSerials, now, definitelyGone)
        if (next != cur) change { next }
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

/** Task 003 C07.2: where web searches go. GOOGLE is only honoured while the Google app is usable. */
enum class WebTarget(val id: String) { BROWSER("browser"), GOOGLE("google");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: BROWSER } }

/** Task 003 C07.6: result density; the caps are fixed by the owner. */
enum class Density(val id: String, val contacts: Int, val settings: Int, val messages: Int) {
    FEWEST("fewest", 2, 3, 2), STANDARD("standard", 3, 5, 4), MOST("most", 5, 8, 6);
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: STANDARD }
}

data class Settings(
    val mostUsedFirst: Boolean = false,
    val stripShownOnHome: Boolean = true,
    val swipeDown: SwipeDown = SwipeDown.SEARCH,
    val stripLeft: Boolean = false,
    // 05
    val dotShown: Boolean = true,
    /** A05.2: the button follows the strip to the left edge. Off: always bottom right. */
    val dotWithStrip: Boolean = false,
    // 06
    val notificationsOn: Boolean = false,
    val hideNotificationText: Boolean = false,
    /** B06.2: app-list rows use the favourites' swipes (right opens the panel, left dismisses). */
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
    /** Search-worker removes this (C07.2: no engine setting); kept only so the old code compiles until then. */
    val webEngine: WebEngine = WebEngine.DUCKDUCKGO,
    /** C07.2 */
    val webSearchRow: Boolean = true,
    val webTarget: WebTarget = WebTarget.BROWSER,
    /** C07.5 */
    val appStoreRow: Boolean = true,
    /** C07.6 */
    val density: Density = Density.STANDARD,
    /** 06 §7 optional extra: last messages of conversations in the panel. Off by default (answer 004 item 3). */
    val showLastMessages: Boolean = false,
)

class SettingsStore(context: Context, scope: CoroutineScope, io: CoroutineDispatcher) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<Settings?>(null)
    /** null until loaded. */
    val state: StateFlow<Settings?> = _state

    init {
        scope.launch(io) { _state.value = read() }
    }

    private fun read() = Settings(
        prefs.getBoolean(K_MOST_USED, false),
        prefs.getBoolean(K_STRIP_SHOWN, true),
        if (prefs.getString(K_SWIPE, "search") == "shade") SwipeDown.SHADE else SwipeDown.SEARCH,
        prefs.getBoolean(K_LEFT, false),
        prefs.getBoolean(K_DOT, true),
        prefs.getBoolean(K_DOT_WITH_STRIP, false),
        prefs.getBoolean(K_NOTIF, false),
        prefs.getBoolean(K_NOTIF_HIDE, false),
        prefs.getBoolean(K_APPLIST_SWIPES, false),
        AppListPreview.fromId(prefs.getString(K_APPLIST_PREVIEW, null)),
        GroupPreview.fromId(prefs.getString(K_GROUP_PREVIEW, null)),
        prefs.getBoolean(K_CALL_PROGRESS, false),
        prefs.getBoolean(K_CONTACTS, true),
        prefs.getBoolean(K_SETTINGS_SEARCH, true),
        prefs.getBoolean(K_SMS, false),
        WebEngine.fromId(prefs.getString(K_WEB, null)),
        prefs.getBoolean(K_WEB_ROW, true),
        WebTarget.fromId(prefs.getString(K_WEB_TARGET, null)),
        prefs.getBoolean(K_STORE_ROW, true),
        Density.fromId(prefs.getString(K_DENSITY, null)),
        prefs.getBoolean(K_LAST_MSGS, false),
    )

    /** Synchronous read for the settings screen, which is allowed to wait for its own small prefs file. */
    fun current(): Settings = _state.value ?: read()

    fun update(f: (Settings) -> Settings) {
        val n = f(current())
        _state.value = n
        prefs.edit()
            .putBoolean(K_MOST_USED, n.mostUsedFirst)
            .putBoolean(K_STRIP_SHOWN, n.stripShownOnHome)
            .putString(K_SWIPE, if (n.swipeDown == SwipeDown.SHADE) "shade" else "search")
            .putBoolean(K_LEFT, n.stripLeft)
            .putBoolean(K_DOT, n.dotShown)
            .putBoolean(K_DOT_WITH_STRIP, n.dotWithStrip)
            .putBoolean(K_APPLIST_SWIPES, n.appListSwipes)
            .putString(K_APPLIST_PREVIEW, n.appListPreview.id)
            .putString(K_GROUP_PREVIEW, n.groupPreview.id)
            .putBoolean(K_CALL_PROGRESS, n.showCallProgress)
            .putBoolean(K_WEB_ROW, n.webSearchRow)
            .putString(K_WEB_TARGET, n.webTarget.id)
            .putBoolean(K_STORE_ROW, n.appStoreRow)
            .putString(K_DENSITY, n.density.id)
            .putBoolean(K_NOTIF, n.notificationsOn)
            .putBoolean(K_NOTIF_HIDE, n.hideNotificationText)
            .putBoolean(K_CONTACTS, n.searchContacts)
            .putBoolean(K_SETTINGS_SEARCH, n.searchSettings)
            .putBoolean(K_SMS, n.searchMessages)
            .putString(K_WEB, n.webEngine.id)
            .putBoolean(K_LAST_MSGS, n.showLastMessages)
            .apply()
    }

    /** The one-time hint on Home offering to show notifications (spec 06 §1.4); never returns once set. */
    var notifHintDone: Boolean
        get() = prefs.getBoolean(K_NOTIF_HINT, false)
        set(v) { prefs.edit().putBoolean(K_NOTIF_HINT, v).apply() }

    /** C07.4: the launcher asks for the contacts permission on its own only once (first time a search could show contacts). */
    var contactsPermissionAsked: Boolean
        get() = prefs.getBoolean(K_CONTACTS_ASKED, false)
        set(v) { prefs.edit().putBoolean(K_CONTACTS_ASKED, v).apply() }

    var homePromptShown: Boolean
        get() = prefs.getBoolean(K_PROMPT, false)
        set(v) { prefs.edit().putBoolean(K_PROMPT, v).apply() }

    private companion object {
        const val K_MOST_USED = "most_used_first"
        const val K_STRIP_SHOWN = "strip_shown_on_home"
        const val K_SWIPE = "swipe_down"
        const val K_LEFT = "strip_left"
        const val K_PROMPT = "home_prompt_shown"
        const val K_DOT = "dot_shown"
        const val K_NOTIF = "notifications_on"
        const val K_NOTIF_HINT = "notifications_hint_done"
        const val K_NOTIF_HIDE = "notifications_hide_text"
        // New key: the default changed to on (task 003 C07.4), so earlier stored "off" values (which were only defaults) are not carried over.
        const val K_CONTACTS = "search_contacts_v2"
        const val K_CONTACTS_ASKED = "contacts_permission_asked"
        const val K_DOT_WITH_STRIP = "dot_with_strip"
        const val K_APPLIST_SWIPES = "applist_swipes"
        const val K_APPLIST_PREVIEW = "applist_preview"
        const val K_GROUP_PREVIEW = "group_preview"
        const val K_CALL_PROGRESS = "notif_call_progress"
        const val K_WEB_ROW = "web_search_row"
        const val K_WEB_TARGET = "web_target"
        const val K_STORE_ROW = "store_row"
        const val K_DENSITY = "result_density"
        const val K_SETTINGS_SEARCH = "search_settings"
        const val K_SMS = "search_messages"
        const val K_WEB = "web_engine"
        const val K_LAST_MSGS = "notif_last_messages"
    }
}
