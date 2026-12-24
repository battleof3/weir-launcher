package dev.cleanroom.launcher.icons

import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.Themes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.Executors

/** A short message for the next time settings are opened (B1, B4, D5). */
data class IconNotice(val kind: Kind, val label: String) {
    enum class Kind { PACK_LOST, HARD_TO_SEE, UPDATE }
    fun encode() = "${kind.name}|$label"
    companion object {
        fun decode(s: String): IconNotice? = try { IconNotice(Kind.valueOf(s.substringBefore('|')), s.substringAfter('|')) } catch (e: Exception) { null }
    }
}

/**
 * Task 010: the chosen pack, its state and the current [IconStyle]. Owns the reading of packs (E1), follows the theme's dark
 * value and icon color (C2, C4), the system palette (C3), the date (C5) and package changes of packs (B1), and hands every
 * new style to [onStyle] (the icon cache redraws every surface from it, E3).
 */
class IconPackManager(private val app: LauncherApp, private val scope: CoroutineScope) {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "icon-packs").apply { priority = Thread.NORM_PRIORITY - 1 } }.asCoroutineDispatcher()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var store: IconSettingsStore? = null
    val settings: IconSettingsStore get() = store!!
    val source = PackIconSource(app) { app.repo.entries.value?.map { it.key.component } ?: emptyList() }

    /** The chosen pack as read: version and profile; null while System icons are chosen or the pack is unavailable. */
    private class PackState(val pkg: String, val version: PackVersion, val profile: PackProfile)
    @Volatile private var packState: PackState? = null

    private val _style = MutableStateFlow<IconStyle?>(null)
    /** Task 013 A3: the icons chosen for single apps. */
    private val chosenStore = ChosenIconStore(java.io.File(app.filesDir, "chosen-icons.tsv"))
    @Volatile private var pickSet = PickSet.NONE
    private val _pickCount = MutableStateFlow(0)
    /** How many apps have a chosen icon (the Icons screen). */
    val pickCount: StateFlow<Int> = _pickCount

    /** null until known at start (the icon settings and, with a pack, the theme). */
    val style: StateFlow<IconStyle?> = _style
    private val _preparing = MutableStateFlow<String?>(null)
    /** B1: the pack being read for the first time (the Icons screen says it is being prepared). */
    val preparing: StateFlow<String?> = _preparing
    private val _packs = MutableStateFlow<List<PackInfo>>(emptyList())
    val packs: StateFlow<List<PackInfo>> = _packs
    private val _unavailable = MutableStateFlow(false)
    /** The chosen pack is not available now (icons are the system's until it returns). */
    val unavailable: StateFlow<Boolean> = _unavailable
    private val _notices = MutableStateFlow<List<IconNotice>>(emptyList())
    val notices: StateFlow<List<IconNotice>> = _notices
    /** Bumps on any package change of a pack or a known variant (the Icons screen and the installer look again). */
    val packagesTick = MutableStateFlow(0)
    private val _failed = MutableStateFlow<String?>(null)
    /** A pack that could not be read (no appfilter): the Icons screen says so. */
    val failed: StateFlow<String?> = _failed

    /** Called on the main thread with every new style; the first call may come from the start-up thread (see [start]). */
    var onStyle: ((IconStyle) -> Unit)? = null
    /** The key that was known first, from the start-up thread (the icon cache accepts its persisted favourites with it). */
    var onFirstKey: ((String) -> Unit)? = null

    private var lastHard = false
    private var chooseSeq = 0

    /** Process start: reads the icon settings and the chosen pack's stored profile on the worker, never on the main thread. */
    fun start() {
        scope.launch(worker) {
            store = IconSettingsStore(app)
            _notices.value = readNotices()
            val pkg = settings.current.pack
            chosenStore.load(); usePicks()
            if (pkg.isEmpty()) publishFirstSystem() else loadPackState(pkg, start = true)
            withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() } // the theme may be there already
            listen()
        }
    }

    val ready get() = store != null

    /** System icons at a start: known at once, unless chosen icons follow the theme, which [recompute] waits for. */
    private fun publishFirstSystem() { if (pickSet.picks.isEmpty()) publishFirst(IconStyle.SYSTEM) }

    private fun publishFirst(s: IconStyle) {
        source.style = s
        _style.value = s
        onFirstKey?.invoke(s.fullKey)
    }

    /** Reads (or re-reads after a version change) the chosen pack. Worker thread. */
    private fun loadPackState(pkg: String, start: Boolean = false) {
        val v = PackIndex.version(app, pkg)
        // At a process start only "installed and enabled" is asked (one call): Home's first frame waits for the answer.
        val available = v != null && (if (start) IconPacks.isEnabled(app, pkg) else IconPacks.isAvailable(app, pkg))
        if (v == null || !available) {
            val had = packState != null || start
            if (v == null) PackIndex.delete(app, pkg)
            packState = null
            if (had && !_unavailable.value) {
                _unavailable.value = true
                if (!start || settings.str(K_LOST_FOR) != pkg) addNotice(IconNotice(IconNotice.Kind.PACK_LOST, label(pkg)))
                settings.putStr(K_LOST_FOR, pkg)
            }
            if (start) publishFirstSystem()
            return
        }
        _unavailable.value = false
        if (settings.str(K_LOST_FOR) != null) { settings.putStr(K_LOST_FOR, null); clearNotice(IconNotice.Kind.PACK_LOST) }
        val stored = PackIndex.storedProfile(app, pkg, v)
        val prof = stored ?: run { _preparing.value = pkg; PackIndex.read(app, pkg, v) }
        if (prof == null) { packState = null; _preparing.value = null; _failed.value = pkg; if (start) publishFirstSystem(); return }
        packState = PackState(pkg, v, prof)
    }

    // ------------------------------------------------------------------ icons chosen for one app (task 013 A3)

    /** Takes the stored choices over, with the state of the packs they come from. Worker thread. */
    private fun usePicks() {
        val p = chosenStore.picks
        val src = HashMap<String, PickSource>()
        for (pkg in p.values.mapTo(HashSet()) { it.pkg }) if (pkg.isNotEmpty()) sourceOf(pkg)?.let { src[pkg] = it }
        pickSet = PickSet(p, src)
        _pickCount.value = p.size
    }

    /** Null when [pkg] is not installed or disabled. Reads the pack when that has not been done for this version. Worker or IO thread. */
    fun sourceOf(pkg: String): PickSource? {
        val v = PackIndex.version(app, pkg) ?: return null
        if (!IconPacks.isEnabled(app, pkg)) return null
        val prof = PackIndex.storedProfile(app, pkg, v) ?: synchronized(PackIndex) { PackIndex.storedProfile(app, pkg, v) ?: PackIndex.read(app, pkg, v) }
        return PickSource(pkg, v.stamp, prof?.singleColor ?: (Families.variant(pkg)?.singleColor == true))
    }

    /** Reads packs for the chooser, in line with everything else that does. */
    suspend fun <T> work(f: () -> T): T = withContext(worker) { f() }

    private fun changePicks(change: (Map<String, IconPick>) -> Map<String, IconPick>) {
        scope.launch(worker) {
            if (!chosenStore.set(change(chosenStore.picks))) return@launch
            usePicks()
            withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() }
        }
    }

    /** Chooses [pick] for one entry; null clears its choice. Every surface shows it as soon as it is drawn (E3). */
    fun choosePick(key: dev.cleanroom.launcher.model.EntryKey, pick: IconPick?) = changePicks { if (pick == null) it - key.id else it + (key.id to pick) }

    fun resetPicks() = changePicks { emptyMap() }

    /** The choice in effect for an entry: its pack and drawable are there. Not on the main thread. */
    fun pickInEffect(key: dev.cleanroom.launcher.model.EntryKey): IconPick? {
        val s = previewStyle().copy(picked = pickSet)
        return s.pickFor(key)?.takeIf { it.own || source.exists(s.picked.sources.getValue(it.pkg), it, s) }
    }

    /** After each read of the installed apps (IO thread): choices of apps that are gone go too. */
    fun reconcilePicks(entries: List<dev.cleanroom.launcher.model.AppEntry>, ok: Set<Long>) {
        scope.launch(worker) {
            val next = ChosenIconStore.reconcile(chosenStore.picks, entries, ok, { app.repo.userFor(it) == null }, app.repo::packageGone)
            if (next != chosenStore.picks) changePicks { ChosenIconStore.reconcile(it, entries, ok, { s -> app.repo.userFor(s) == null }, app.repo::packageGone) }
        }
    }

    /** The pack's own label; for a pack that is gone, the label it had when it was chosen. */
    fun label(pkg: String): String {
        val l = IconPacks.label(app, pkg)
        return if (l != pkg || !ready) l else settings.str(K_LABEL + pkg) ?: pkg
    }

    /** Broadcast receivers and flows; called on the worker (registering is a call to the system), callbacks run on the main thread. */

    private fun listen() {
        // B1/E1: packs installed, updated, removed, disabled or enabled.
        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED); addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED); addDataScheme("package")
        }
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                // An update sends "removed" with this flag before "added" and "replaced": the pack is not gone.
                if (i.getBooleanExtra(Intent.EXTRA_REPLACING, false) && i.action == Intent.ACTION_PACKAGE_REMOVED) return
                val pkg = i.data?.schemeSpecificPart ?: return
                onPackageEvent(pkg)
            }
        }, pkgFilter, ContextCompat.RECEIVER_EXPORTED)
        // C5: calendar icons change at midnight and when the date, time or time zone is changed (no polling).
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { recompute() }
        }, IntentFilter().apply { addAction(Intent.ACTION_DATE_CHANGED); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) },
            ContextCompat.RECEIVER_EXPORTED)
        // C3: the system palette (Android 12 and later) arrives as a configuration change.
        app.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(c: Configuration) { main.post { recompute() } }
            @Deprecated("Deprecated in Java") override fun onLowMemory() {}
        })
        scope.launch { app.themes.theme.collect { recompute() } }
        scope.launch { app.settings.state.collect { recompute() } }
    }

    private fun onPackageEvent(pkg: String) {
        if (!ready) return
        scope.launch(worker) {
            val installed = IconPacks.installed(app)
            val relevant = pkg == settings.current.pack || Families.variant(pkg) != null || _packs.value.any { it.pkg == pkg } || installed.any { it.pkg == pkg }
            val picked = chosenStore.picks.values.any { it.pkg == pkg }
            if (!relevant && !picked) return@launch
            if (picked) { usePicks(); withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() } }
            listed = true; _packs.value = installed
            if (pkg == settings.current.pack) {
                val before = packState
                loadPackState(pkg)
                val after = packState
                if (before?.version != after?.version || (before == null) != (after == null)) Log.i(PackIndex.TAG, "pack $pkg changed: ${before?.version} -> ${after?.version}")
                withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() }
                if (after == null) _preparing.value = null // else cleared once the new icons are on every surface (styleApplied)
            } else if (PackIndex.version(app, pkg) == null) PackIndex.delete(app, pkg)
            packagesTick.value++
        }
    }

    /** Re-reads the list of installed packs (the Icons screen, on open). */
    fun refreshPacks() { scope.launch(worker) { val l = IconPacks.installed(app); listed = true; _packs.value = l; packagesTick.value++ } }
    /** Whether [packs] has been read in this process. */
    @Volatile var listed = false
        private set

    // ------------------------------------------------------------------ choices (Icons screen, Appearance rows)

    /** B1: System icons (null) or a pack. A pack read for the first time is prepared first; the current icons stay meanwhile. */
    fun choose(pkg: String?, done: ((Boolean) -> Unit)? = null) {
        if (!ready) return
        val seq = ++chooseSeq // a later choice wins over a pack still being read
        if (pkg == null) { _preparing.value = null; _failed.value = null; clearNotice(IconNotice.Kind.PACK_LOST); clearNotice(IconNotice.Kind.HARD_TO_SEE); settings.update { it.copy(pack = "") }; packState = null; _unavailable.value = false; recompute(); done?.invoke(true); return }
        _failed.value = null
        scope.launch(worker) {
            val v = PackIndex.version(app, pkg)
            val prof = v?.takeIf { IconPacks.isAvailable(app, pkg) }?.let { PackIndex.storedProfile(app, pkg, it) ?: run { _preparing.value = pkg; PackIndex.read(app, pkg, it) } }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (seq != chooseSeq) { done?.invoke(false); return@withContext }
                if (v == null || prof == null) { _preparing.value = null; _failed.value = pkg; done?.invoke(false); return@withContext }
                packState = PackState(pkg, v, prof)
                _unavailable.value = false
                settings.update { it.copy(pack = pkg) }
                settings.putStr(K_LABEL + pkg, IconPacks.label(app, pkg)); settings.putStr(K_LOST_FOR, null)
                clearNotice(IconNotice.Kind.PACK_LOST); clearNotice(IconNotice.Kind.HARD_TO_SEE)
                lastHard = hardToSee() // choosing a pack shows the note on the Icons screen, not as a message
                recompute(fromChoice = true)
                if (_style.value?.pack == pkg && app.icons.styleKey == _style.value?.fullKey) _preparing.value = null // nothing changed
                done?.invoke(true)
            }
        }
    }

    fun setMatchTheme(on: Boolean) { settings.update { it.copy(matchTheme = on) }; lastHard = hardToSee(); recompute(fromChoice = true) }
    fun setUncovered(u: Uncovered) { settings.update { it.copy(uncovered = u) }; recompute() }
    /**
     * Task 012 E: whether the launcher entries of [pkg] are left out of the app list (the Arcticons variants, whoever signed them;
     * debug builds: the test packs too). Any thread; the list may be built before the icon settings have been read here.
     */
    fun hidesEntries(pkg: String): Boolean = Families.variant(pkg) != null && !(store ?: IconSettingsStore(app)).current.showArcticons
    /** Bumps when [hidesEntries] changed its answer: the lists are built again. */
    val hiddenTick = MutableStateFlow(0)
    fun setShowArcticons(on: Boolean) { settings.update { it.copy(showArcticons = on) }; hiddenTick.value++ }
    fun setCheckUpdates(on: Boolean) { settings.update { it.copy(checkUpdates = on) } }

    /** The chosen pack's profile (null with System icons or while unavailable). */
    val profile: PackProfile? get() = packState?.profile
    val chosen: String get() = if (ready) settings.current.pack else ""
    /** The pack whose icons are shown now (null: system icons). */
    val activePack: String? get() = packState?.pkg?.takeIf { it == chosen }

    /** B4: the chosen pack draws single-color icons the theme makes hard to see, with Icon color "as the pack draws it". */
    fun hardToSee(themeDark: Boolean = ThemeManager.current.dark): Boolean {
        val ps = packState ?: return false
        if (!ready || settings.current.matchTheme || ps.pkg != settings.current.pack) return false
        return Families.hardToSee(ps.profile.tone, themeDark)
    }

    // ------------------------------------------------------------------ style

    private fun themeReady(): Boolean {
        val s = app.settings.state.value ?: return false
        return ThemeManager.current.id == Themes.byId(s.themeId, BuildConfig.DEBUG).id
    }

    private fun palette(): String {
        if (Build.VERSION.SDK_INT < 31) return ""
        return try {
            listOf(android.R.color.system_accent1_100, android.R.color.system_accent1_800, android.R.color.system_neutral1_50) // theme-ok: read only to notice palette changes (010 C3)
                .joinToString("") { Integer.toHexString(app.getColor(it)) }
        } catch (e: Exception) { "" }
    }

    private fun today(): Int { val c = Calendar.getInstance(); return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH) }

    /** Main thread: makes the style from the current inputs and hands it on when anything changed. */
    fun recompute(fromChoice: Boolean = false) {
        if (!ready) return
        val s = settings.current
        val plain = packState?.pkg != s.pack && pickSet.picks.isEmpty()
        if (!plain && !themeReady()) return
        val style = if (plain) IconStyle.SYSTEM else previewStyle().copy(picked = pickSet)
        // B4: the theme changed into the hard-to-see state: one message, the next time settings are opened.
        val hard = hardToSee()
        val firstStyle = _style.value == null // process start: the state is the one of the last run, not a change
        if (hard && !lastHard && !fromChoice && !firstStyle) addNotice(IconNotice(IconNotice.Kind.HARD_TO_SEE, label(s.pack)))
        if (!hard && lastHard) clearNotice(IconNotice.Kind.HARD_TO_SEE) // the theme changed back before anyone saw it
        lastHard = hard
        val prev = _style.value
        if (prev != null && prev.fullKey == style.fullKey && prev.tint == style.tint) return
        source.style = style
        _style.value = style
        onStyle?.invoke(style)
    }

    /** The look of icons with the current theme and settings, without the chosen icons (the chooser draws its previews with it). */
    fun previewStyle(): IconStyle {
        val s = settings.current
        val ps = packState?.takeIf { it.pkg == s.pack }
        val t = ThemeManager.current
        return IconStyle(ps?.pkg, ps?.version?.stamp ?: "", ps?.profile, t.dark,
            tint = if (s.matchTheme && ps?.profile?.singleColor == true) t.colors.iconColor else null,
            uncovered = s.uncovered, iconColor = t.colors.iconColor, shadow = t.colors.homeShadow, palette = palette(), day = today())
    }

    /** Called by the icon cache once a new style is on every surface. */
    fun styleApplied() { _preparing.value = null }

    // ------------------------------------------------------------------ notices

    private fun readNotices(): List<IconNotice> = settings.str(K_NOTICES).orEmpty().split('\n').filter { it.isNotEmpty() }.mapNotNull { IconNotice.decode(it) }

    @Synchronized fun addNotice(n: IconNotice) {
        val cur = _notices.value.filter { it.kind != n.kind } + n
        _notices.value = cur
        settings.putStr(K_NOTICES, cur.joinToString("\n") { it.encode() })
    }

    /**
     * The settings screen shows these once and clears them: every kind when it is opened ([opening]), and only the loss of the
     * chosen pack while it is open (B1: "at once if settings are open"; B4 and D5: "the next time settings are opened").
     */
    @Synchronized fun takeNotices(opening: Boolean): List<IconNotice> {
        val (take, keep) = _notices.value.partition { opening || it.kind == IconNotice.Kind.PACK_LOST }
        if (take.isEmpty()) return take
        _notices.value = keep
        settings.putStr(K_NOTICES, keep.joinToString("\n") { it.encode() }.ifEmpty { null })
        return take
    }

    @Synchronized fun clearNotice(kind: IconNotice.Kind) {
        val cur = _notices.value.filter { it.kind != kind }
        if (cur.size == _notices.value.size) return
        _notices.value = cur
        settings.putStr(K_NOTICES, cur.joinToString("\n") { it.encode() })
    }

    private companion object {
        const val K_NOTICES = "notices"
        const val K_LOST_FOR = "lost_for"
        const val K_LABEL = "label:"
    }
}
