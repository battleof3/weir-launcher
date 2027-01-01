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
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.theme.PlateKind
import dev.cleanroom.launcher.theme.Plates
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

/** A short message for the next time settings are opened (B1, D5). */
data class IconNotice(val kind: Kind, val label: String) {
    enum class Kind { PACK_LOST, UPDATE }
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
    private class PackState(val pkg: String, val version: PackVersion, val profile: PackProfile, val source: PickSource)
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
    /** The key that was known first, from the start-up thread (the icon cache accepts its persisted favorites with it). */
    var onFirstKey: ((IconStyle) -> Unit)? = null

    private var chooseSeq = 0

    /** Process start: reads the icon settings and the chosen pack's stored profile on the worker, never on the main thread. */
    fun start() {
        scope.launch(worker) {
            store = IconSettingsStore(app)
            _notices.value = readNotices()
            val pkg = settings.current.pack
            chosenStore.load(); usePicks()
            if (pkg.isEmpty()) publishFirstSystem() else loadPackState(pkg, start = true)
            loaded.countDown()
            withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() } // the theme may be there already
            listen()
        }
    }

    val ready get() = store != null
    private val loaded = java.util.concurrent.CountDownLatch(1)
    /** Main thread, on the way to Home's first frame (011 A1): the style is known when this returns, unless the pack takes longer than [ms]. */
    fun awaitStyle(ms: Long) {
        try { loaded.await(ms, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { return }
        if (loaded.count == 0L) recompute()
    }

    /** System icons at a start: known at once, unless chosen icons or a plate follow the theme, which [recompute] waits for. */
    private fun publishFirstSystem() { if (pickSet.picks.isEmpty() && noPlate(app.settings.current())) publishFirst(IconStyle.SYSTEM) }

    /** Whether there is no plate, without resolving the theme: only Default (and the test theme) has none of its own. */
    private fun noPlate(s: dev.cleanroom.launcher.data.Settings): Boolean =
        (PlateKind.fromId(s.iconPlate) ?: if (s.themeId == Themes.DEFAULT_ID || s.themeId == Themes.TEST_ID) PlateKind.NONE else null) == PlateKind.NONE

    private fun publishFirst(s: IconStyle) {
        source.style = s
        _style.value = s
        onFirstKey?.invoke(s)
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
        packState = PackState(pkg, v, prof, withSiblings(pkg, v, prof))
        if (prof.doubtful && Families.variant(pkg) == null) judgeAgain(pkg, v, prof)
    }

    /** Once after an update of the launcher, when Home is there: the pack is read again, and the icons change only if it is judged differently. */
    private fun judgeAgain(pkg: String, v: PackVersion, was: PackProfile) {
        scope.launch(worker) {
            kotlinx.coroutines.delay(4000)
            if (packState?.pkg != pkg) return@launch
            val now = synchronized(PackIndex) { PackIndex.read(app, pkg, v) } ?: return@launch
            if (now.tone == was.tone || packState?.pkg != pkg) return@launch
            packState = PackState(pkg, v, now, withSiblings(pkg, v, now))
            withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() }
        }
    }

    // ------------------------------------------------------------------ icons chosen for one app (task 013 A3)

    /** Takes the stored choices over, with the state of the packs they come from. Worker thread. */
    private fun usePicks() {
        val p = chosenStore.picks
        val src = HashMap<String, PickSource>()
        for (pkg in p.values.mapTo(HashSet()) { it.pkg }) if (pkg.isNotEmpty()) sourceOf(pkg)?.let { src[pkg] = it }
        pickSet = PickSet(p, src)
        _pickCount.value = chosenStore.now.count
    }

    /** Null when [pkg] is not installed or disabled. Reads the pack when that has not been done for this version. Worker or IO thread. */
    fun sourceOf(pkg: String): PickSource? {
        val v = PackIndex.version(app, pkg) ?: return null
        if (!IconPacks.isEnabled(app, pkg)) return null
        fun known() = PackIndex.storedProfile(app, pkg, v)?.takeIf { !it.doubtful || Families.variant(pkg) != null }
        val prof = known() ?: synchronized(PackIndex) { known() ?: PackIndex.read(app, pkg, v) }
        return withSiblings(pkg, v, prof)
    }

    /**
     * 015 C1: [pkg] with the installed single-color variants of its family. Where two of them could have the lines wanted, their
     * line colors are read too, to compare them. Worker or IO thread.
     */
    private fun withSiblings(pkg: String, v: PackVersion, prof: PackProfile?): PickSource {
        val tone = prof?.tone ?: Families.variant(pkg)?.tone ?: Tone.MULTI
        val single = tone != Tone.MULTI
        val others = if (!single || tone == Tone.FOLLOWS_NIGHT) emptyList() else Families.familyOf(pkg).orEmpty().filter { it.pkg != pkg && it.singleColor && it.tone != tone }
            .mapNotNull { o -> PackIndex.version(app, o.pkg)?.takeIf { IconPacks.isEnabled(app, o.pkg) }?.let { PickSource(o.pkg, it.stamp, true, o.tone) } }
        return PickSource(pkg, v.stamp, single, tone, if (others.size < 2) others else others.map { it.copy(art = PackArt.of(app, it.pkg, it.stamp)) })
    }

    private fun sameFamily(a: String, b: String) = Families.familyOf(a)?.any { it.pkg == b } == true

    /** Reads packs for the chooser, in line with everything else that does. */
    suspend fun <T> work(f: () -> T): T = withContext(worker) { f() }

    private fun changePicks(change: (ChosenIcons) -> ChosenIcons) {
        scope.launch(worker) {
            if (!chosenStore.set(change(chosenStore.now))) return@launch
            usePicks()
            withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() }
        }
    }

    /** Chooses [pick] for one entry; null clears its choice. Every surface shows it as soon as it is drawn (E3). */
    fun choosePick(key: dev.cleanroom.launcher.model.EntryKey, pick: IconPick?) = changePicks { it.with(key.id, pick) }

    fun resetPicks() = changePicks { ChosenIcons() }

    /** The choice in effect for an entry: its pack and drawable are there. Not on the main thread. */
    fun pickInEffect(key: dev.cleanroom.launcher.model.EntryKey): IconPick? {
        val s = previewStyle().copy(picked = pickSet)
        return s.pickFor(key)?.takeIf { it.own || source.exists(s.picked.sources.getValue(it.pkg), it, s) }
    }

    /** After each read of the installed apps (IO thread): choices of apps that are gone go too. */
    fun reconcilePicks(entries: List<dev.cleanroom.launcher.model.AppEntry>, ok: Set<Long>, now: Long) = changePicks { was ->
        ChosenIconStore.reconcile(was, entries, ok, now, { app.repo.userFor(it) == null }, app.repo::packageGone) { k ->
            app.favorites.state.value?.firstOrNull { it.key == k }?.way?.let { dev.cleanroom.launcher.model.EntryKey(it.chose, k.serial) }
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
        }, pkgFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        // C5: calendar icons change at midnight and when the date, time or time zone is changed (no polling).
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { recompute() }
        }, IntentFilter().apply { addAction(Intent.ACTION_DATE_CHANGED); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) },
            ContextCompat.RECEIVER_NOT_EXPORTED)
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
            val picked = chosenStore.picks.values.any { it.pkg == pkg || sameFamily(it.pkg, pkg) }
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
            } else {
                if (PackIndex.version(app, pkg) == null) PackIndex.delete(app, pkg)
                // 015 C1: a variant of the chosen pack's family came or went: its icons may be wanted, or gone.
                val ps = packState
                if (ps != null && sameFamily(ps.pkg, pkg)) {
                    packState = PackState(ps.pkg, ps.version, ps.profile, withSiblings(ps.pkg, ps.version, ps.profile))
                    withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() }
                }
            }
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
        if (pkg == null) { _preparing.value = null; _failed.value = null; clearNotice(IconNotice.Kind.PACK_LOST); settings.update { it.copy(pack = "") }; packState = null; _unavailable.value = false; recompute(); done?.invoke(true); return }
        _failed.value = null
        scope.launch(worker) {
            val v = PackIndex.version(app, pkg)
            val prof = v?.takeIf { IconPacks.isAvailable(app, pkg) }?.let { PackIndex.storedProfile(app, pkg, it) ?: run { _preparing.value = pkg; PackIndex.read(app, pkg, it) } }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (seq != chooseSeq) { done?.invoke(false); return@withContext }
                if (v == null || prof == null) { _preparing.value = null; _failed.value = pkg; done?.invoke(false); return@withContext }
                packState = PackState(pkg, v, prof, withSiblings(pkg, v, prof))
                _unavailable.value = false
                settings.update { it.copy(pack = pkg) }
                settings.putStr(K_LABEL + pkg, IconPacks.label(app, pkg)); settings.putStr(K_LOST_FOR, null)
                clearNotice(IconNotice.Kind.PACK_LOST)
                recompute()
                if (_style.value?.pack == pkg && app.icons.styleKey == _style.value?.fullKey) _preparing.value = null // nothing changed
                done?.invoke(true)
            }
        }
    }

    fun setMatchTheme(on: Boolean) { settings.update { it.copy(matchTheme = on) }; recompute() }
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
    /** Nothing is being read or drawn anew for the icon settings as they are. */
    val drawn: Boolean get() = _preparing.value == null && (_style.value == null || _style.value?.fullKey == app.icons.styleKey)
    /** The pack whose icons are shown now (null: system icons). */
    val activePack: String? get() = packState?.pkg?.takeIf { it == chosen }

    /** 015 C1: what is done about the chosen pack's lines being the wrong ones for the plate; the Icons screen says it. */
    sealed class Lines { object AsDrawn : Lines(); class Sibling(val label: String) : Lines(); object Tinted : Lines() }
    fun lines(): Lines {
        val s = _style.value ?: return Lines.AsDrawn
        val src = s.source ?: return Lines.AsDrawn
        if (!src.singleColor || s.match || Families.suits(src.tone, s.plate.light)) return Lines.AsDrawn
        return s.sibling(src)?.let { Lines.Sibling(label(it.pkg)) } ?: Lines.Tinted
    }

    // ------------------------------------------------------------------ style

    private fun themeReady(): Boolean {
        val s = app.settings.state.value ?: return false
        val sh = app.themes.shown(s) // Daylight and Night are one pair: the variant decides which of them shows
        return ThemeManager.current.let { it.id == sh.spec.id && it.dark == sh.dark }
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
    fun recompute() {
        if (!ready || !themeReady()) return
        val style = styleFor(ThemeManager.current)
        val prev = _style.value
        if (prev != null && prev.fullKey == style.fullKey && prev.plate == style.plate && prev.barePlate == style.barePlate) return
        source.style = style
        _style.value = style
        onStyle?.invoke(style)
        app.themes.keepMemo()
    }

    /** The style of the current theme's other variant; null when its icons are the same. Main thread. */
    fun otherStyle(): IconStyle? {
        val now = _style.value ?: return null
        val sh = app.themes.shown()
        val dark = !sh.dark
        val spec = if (sh.spec.only == null) sh.spec else if (dark) Themes.NIGHT else Themes.DAYLIGHT
        val st = styleFor(app.themes.variant(spec, dark, if (spec.accentRule == dev.cleanroom.launcher.theme.AccentRule.FOLLOWS) app.settings.current().accentId else ""))
        app.themes.keepMemo()
        return st.takeIf { it.fullKey != now.fullKey }
    }

    private fun styleFor(t: dev.cleanroom.launcher.theme.Theme): IconStyle {
        val s = settings.current
        val plain = packState?.pkg != s.pack && pickSet.picks.isEmpty()
        val full = previewStyle(t)
        var style = if (plain) IconStyle.SYSTEM.copy(plate = full.plate, barePlate = full.barePlate) else full.copy(picked = pickSet)
        // Task 017 A: while parallax is on for the theme, a plate is drawn apart from what lies on it, so it can move by itself.
        val k = style.plate.kind
        val st = app.settings.current()
        if (k != PlateKind.NONE && k != PlateKind.NOTE && (st.parallaxTilt || app.themes.shown(st).spec.modeKey in st.parallaxThemes))
            style = style.copy(plate = style.plate.copy(apart = true))
        return style
    }

    /** The look of icons with the current theme and settings, without the chosen icons (the chooser draws its previews with it). */
    fun previewStyle(t: dev.cleanroom.launcher.theme.Theme = ThemeManager.current): IconStyle {
        val s = settings.current
        val ps = packState?.takeIf { it.pkg == s.pack }
        val st = app.settings.state.value ?: app.settings.current()
        return IconStyle(ps?.pkg, ps?.version?.stamp ?: "", ps?.profile, t.dark, match = s.matchTheme && ps?.profile?.singleColor == true,
            uncovered = s.uncovered, shadow = t.colors.homeShadow, palette = palette(), day = today(),
            plate = Plates.of(t, st.iconPlate, st.plateShape, st.noteColor, st.notesRandom, st.noteSeed), barePlate = Plates.none(t),
            source = ps?.source, surface = t.colors.surface or (0xFF shl 24))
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
     * chosen pack while it is open (B1: "at once if settings are open"; D5: "the next time settings are opened").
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
