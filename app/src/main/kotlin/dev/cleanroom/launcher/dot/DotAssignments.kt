package dev.cleanroom.launcher.dot

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.cleanroom.launcher.data.TableSpec
import dev.cleanroom.launcher.data.eachRow
import dev.cleanroom.launcher.data.safely
import dev.cleanroom.launcher.data.Listed
import dev.cleanroom.launcher.data.WayBack
import dev.cleanroom.launcher.data.stillKept
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a gesture runs (spec 05 §2). */
sealed class DotAction {
    /** Stable id of the identity, for caches. */
    abstract val id: String

    /** An app activity in one profile (profile = per-device user serial number). */
    data class App(val component: String, val serial: Long) : DotAction() {
        val packageName: String get() = component.substringBefore('/')
        override val id get() = "app:$serial/$component"
    }

    data class Shortcut(val packageName: String, val shortcutId: String, val serial: Long) : DotAction() {
        override val id get() = "shortcut:$serial/$packageName/$shortcutId"
    }

    /** One of the launcher's own actions; [id] is one of [Builtin] constants and never changes between versions. */
    data class Builtin(val builtinId: String) : DotAction() {
        override val id get() = "builtin:$builtinId"

        companion object {
            const val SEARCH = "open_search"
            const val APP_LIST = "open_app_list"
            const val SHADE = "pull_down_shade"
            const val CAMERA = "launch_camera"
            const val SETTINGS = "open_settings"
            const val QUICK_SETTINGS = "open_quick_settings"
            const val FLASHLIGHT = "toggle_flashlight"
            const val LOCK_SCREEN = "lock_screen"
            const val WORK_PROFILE = "toggle_work_profile"
            /** Task 005 C1: the built-in agenda sheet. */
            const val AGENDA = "open_agenda"
            /** Task 014 B2. */
            const val FLIP_LIGHT_DARK = "flip_light_dark"
            /** The picker lists them in this order (the last three only where the device offers them, see [DotBuiltins.available]). */
            val ALL = listOf(SEARCH, APP_LIST, AGENDA, SHADE, CAMERA, QUICK_SETTINGS, SETTINGS, FLIP_LIGHT_DARK, FLASHLIGHT, LOCK_SCREEN, WORK_PROFILE)
        }
    }
}

/** A stored assignment. [missingSince] is set while its entry isn't listed (spec 05 §10). [way]: it moved here from the entry the user chose. */
data class DotAssignment(val action: DotAction, val missingSince: Long? = null, val way: WayBack? = null)

typealias DotMap = Map<Gesture, DotAssignment>

object DotLogic {
    /**
     * Applies spec 05 §10 after the app list changed. Only profiles in [okSerials] are touched. An app's entry that isn't listed is
     * treated as a favorite's is ([dev.cleanroom.launcher.data.FavoritesLogic], answer 021), whatever else uses the entry it moves to.
     * [packageGone]: the package is definitely not installed there. [shortcutGone]: the shortcut was seen to be removed
     * (null/false when unknown).
     */
    fun reconcile(
        map: DotMap, entries: List<AppEntry>, okSerials: Set<Long>, now: Long,
        /** Serials of every profile that exists now (null: unknown, nothing is cleared for a missing profile). */
        existing: Set<Long>? = null,
        packageGone: (String, Long) -> Boolean = { _, _ -> false },
        shortcutGone: (String, String, Long) -> Boolean = { _, _, _ -> false },
    ): DotMap {
        val listed = Listed(entries)
        val out = LinkedHashMap<Gesture, DotAssignment>()
        for ((g, a) in map) {
            when (val act = a.action) {
                is DotAction.Builtin -> out[g] = a
                is DotAction.App -> {
                    if (existing != null && act.serial !in existing) continue // the profile is gone: cleared at once (05 §10)
                    if (act.serial !in okSerials) { out[g] = a; continue }
                    val way = a.way?.takeIf { stillKept(it.since, now) }
                    val since = a.missingSince ?: now
                    if (way != null && EntryKey(way.chose, act.serial) in listed) { out[g] = DotAssignment(DotAction.App(way.chose, act.serial)); continue }
                    if (EntryKey(act.component, act.serial) in listed) { out[g] = a.copy(missingSince = null, way = way); continue }
                    val other = listed.only(act.packageName, act.serial)
                    if (other != null && stillKept(since, now)) out[g] = DotAssignment(DotAction.App(other.component, act.serial), null, way ?: WayBack(act.component, since))
                    else keepOrDrop(out, g, a.copy(way = way), now, !listed.anyOf(act.packageName, act.serial) && packageGone(act.packageName, act.serial))
                }
                is DotAction.Shortcut -> {
                    if (existing != null && act.serial !in existing) continue
                    if (act.serial !in okSerials) { out[g] = a; continue }
                    if (listed.anyOf(act.packageName, act.serial)) {
                        if (shortcutGone(act.packageName, act.shortcutId, act.serial)) continue
                        out[g] = if (a.missingSince != null) a.copy(missingSince = null) else a
                    } else keepOrDrop(out, g, a, now, packageGone(act.packageName, act.serial))
                }
            }
        }
        return out
    }

    private fun keepOrDrop(out: MutableMap<Gesture, DotAssignment>, g: Gesture, a: DotAssignment, now: Long, gone: Boolean) {
        if (gone) return // uninstalled: cleared at once
        val since = a.missingSince ?: now
        if (stillKept(since, now)) out[g] = a.copy(missingSince = since)
    }
}

/** Disk access for the assignments, in its own small database so that the favorites database is untouched. IO thread only. */
class DotDb(private val context: Context) : SQLiteOpenHelper(context, FILE, null, 3) {
    override fun onCreate(db: SQLiteDatabase) = TABLES.forEach { db.execSQL(it.create) }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { if (oldVersion < 2) db.execSQL(META.create); if (oldVersion < 3) db.execSQL(WAYS.create) }

    /** Going back from a later build: what it left is kept as far as this build can use it (see [safely]). */
    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun <T> safe(fallback: T, op: () -> T): T = safely(context, FILE, TABLES, fallback, op)

    /** The button icon choice (003 A05.4): a symbol id, or null for "follow the tap action". */
    fun readIcon(): String? = safe(null) {
        readableDatabase.rawQuery("SELECT v FROM meta WHERE k = 'icon'", null).use { c ->
            var v: String? = null
            if (c.moveToFirst()) v = try { c.getString(0) } catch (e: RuntimeException) { null }
            v
        }
    }

    fun writeIcon(id: String?) = safe(Unit) {
        val db = writableDatabase
        if (id == null) db.delete("meta", "k = 'icon'", null)
        else db.insertWithOnConflict("meta", null, ContentValues().apply { put("k", "icon"); put("v", id) }, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    fun read(): DotMap = safe(emptyMap()) {
        readableDatabase.rawQuery(
            // A way back counts only for the entry it was stored with.
            "SELECT a.gesture, kind, a.component, pkg, shortcut_id, serial, builtin, missing_since, chosen, since FROM assignments a " +
                "LEFT JOIN assignment_ways w ON w.gesture = a.gesture AND w.component = a.component", null,
        ).use { c ->
            val m = LinkedHashMap<Gesture, DotAssignment>()
            c.eachRow { r ->
                val g = Gesture.fromId(r.getString(0))
                val action: DotAction? = when (r.getString(1)) {
                    "app" -> DotAction.App(r.getString(2), r.getLong(5))
                    "shortcut" -> DotAction.Shortcut(r.getString(3), r.getString(4), r.getLong(5))
                    "builtin" -> DotAction.Builtin(r.getString(6))
                    else -> null
                }
                if (g != null && action != null) m[g] = DotAssignment(action, if (r.isNull(7)) null else r.getLong(7), if (r.isNull(8)) null else WayBack(r.getString(8), r.getLong(9)))
            }
            m
        }
    }

    fun write(g: Gesture, a: DotAssignment?) = safe(Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try { put(db, g, a); db.setTransactionSuccessful() } finally { db.endTransaction() }
    }

    private fun put(db: SQLiteDatabase, g: Gesture, a: DotAssignment?) {
        db.delete("assignment_ways", "gesture = ?", arrayOf(g.id))
        if (a == null) { db.delete("assignments", "gesture = ?", arrayOf(g.id)); return }
        val way = a.way; val app = a.action as? DotAction.App
        if (way != null && app != null) db.insert("assignment_ways", null, ContentValues().apply {
            put("gesture", g.id); put("component", app.component); put("chosen", way.chose); put("since", way.since)
        })
        val v = ContentValues().apply {
            put("gesture", g.id)
            when (val x = a.action) {
                is DotAction.App -> { put("kind", "app"); put("component", x.component); put("pkg", x.packageName); put("serial", x.serial) }
                is DotAction.Shortcut -> { put("kind", "shortcut"); put("pkg", x.packageName); put("shortcut_id", x.shortcutId); put("serial", x.serial) }
                is DotAction.Builtin -> { put("kind", "builtin"); put("builtin", x.builtinId) }
            }
            if (a.missingSince != null) put("missing_since", a.missingSince) else putNull("missing_since")
        }
        db.insertWithOnConflict("assignments", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun replaceAll(m: DotMap) = safe(Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("assignments", null, null); db.delete("assignment_ways", null, null)
            m.forEach { (g, a) -> put(db, g, a) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    internal companion object {
        const val FILE = "dot.db"
        private val META = TableSpec("meta", "CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY NOT NULL, v TEXT)", listOf("k", "v"), listOf("k"))
        /** Answer 021: the ways back, in a table of their own, so that builds from before read and write the assignments as they always did. */
        private val WAYS = TableSpec("assignment_ways", "CREATE TABLE IF NOT EXISTS assignment_ways (gesture TEXT PRIMARY KEY NOT NULL, component TEXT NOT NULL, chosen TEXT NOT NULL, since INTEGER NOT NULL)",
            listOf("gesture", "component", "chosen", "since"), listOf("gesture"))
        val TABLES = listOf(
            TableSpec("assignments", "CREATE TABLE assignments (gesture TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL, component TEXT, pkg TEXT, " +
                "shortcut_id TEXT, serial INTEGER, builtin TEXT, missing_since INTEGER)",
                listOf("gesture", "kind", "component", "pkg", "shortcut_id", "serial", "builtin", "missing_since"), listOf("gesture")),
            META, WAYS,
        )
    }
}

/** In-memory truth for the UI; every change is written promptly on the IO thread (like favorites, spec 03 §8). */
class DotAssignmentsStore(private val db: DotDb, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    private val _state = MutableStateFlow<DotMap?>(null)
    /** null until loaded from disk. */
    val state: StateFlow<DotMap?> = _state

    /** The chosen button symbol id, or null for "follow the tap action". Meaningful once [state] is non-null. */
    private val _icon = MutableStateFlow<String?>(null)
    val icon: StateFlow<String?> = _icon

    private var lastArgs: Args? = null
    private class Args(val entries: List<AppEntry>, val ok: Set<Long>, val existing: Set<Long>?, val now: Long,
        val gone: (String, Long) -> Boolean, val shortcutGone: (String, String, Long) -> Boolean)

    fun load() {
        scope.launch(io) {
            val i = db.readIcon(); _icon.value = i; _state.update { it ?: db.read() }
            // The first app-list reload may have finished before the assignments were read: apply it now.
            lastArgs?.let { a -> reconcile(a.entries, a.ok, a.now, a.gone, a.shortcutGone, a.existing) }
        }
    }

    fun setIcon(id: String?) {
        _icon.value = id
        scope.launch(io) { db.writeIcon(id) }
    }

    fun get(g: Gesture): DotAction? = _state.value?.get(g)?.action
    fun isAssigned(g: Gesture) = _state.value?.containsKey(g) == true

    fun assign(g: Gesture, a: DotAction) {
        _state.update { (it ?: return) + (g to DotAssignment(a)) }
        scope.launch(io) { db.write(g, DotAssignment(a)) }
    }

    fun clear(g: Gesture) {
        _state.update { (it ?: return) - g }
        scope.launch(io) { db.write(g, null) }
    }

    /** Called on the IO thread after each app-list reload (see AppRepository.onReconciled). */
    fun reconcile(
        entries: List<AppEntry>, okSerials: Set<Long>, now: Long,
        packageGone: (String, Long) -> Boolean, shortcutGone: (String, String, Long) -> Boolean,
        existing: Set<Long>? = null,
    ) {
        lastArgs = Args(entries, okSerials, existing, now, packageGone, shortcutGone)
        val cur = _state.value ?: return
        if (cur.isEmpty()) return
        // Asked once each: the user may assign something meanwhile, and the rules are then applied again to what is there.
        val gone = HashMap<Pair<String, Long>, Boolean>(); val cut = HashMap<Triple<String, String, Long>, Boolean>()
        fun apply(m: DotMap) = DotLogic.reconcile(m, entries, okSerials, now, existing, { p, s -> gone.getOrPut(p to s) { packageGone(p, s) } },
            { p, id, s -> cut.getOrPut(Triple(p, id, s)) { shortcutGone(p, id, s) } })
        if (apply(cur) == cur) return
        _state.update { apply(it ?: return) }
        _state.value?.let(db::replaceAll)
    }
}
