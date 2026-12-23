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

    /** Process start: reads the icon settings and the chosen pack's stored profile on the worker, never on the main thread. */
    fun start() {
        scope.launch(worker) {
            store = IconSettingsStore(app)
            _notices.value = readNotices()
            val pkg = settings.current.pack
            if (pkg.isEmpty()) { publishFirst(IconStyle.SYSTEM) } else loadPackState(pkg, start = true)
            withContext(kotlinx.coroutines.Dispatchers.Main) { listen(); recompute() }
            _packs.value = IconPacks.installed(app)
        }
    }

    val ready get() = store != null

    private fun publishFirst(s: IconStyle) {
        if (_style.value != null) return
        source.style = s
        onFirstKey?.invoke(s.fullKey)
    }

    /** Reads (or re-reads after a version change) the chosen pack. Worker thread. */
    private fun loadPackState(pkg: String, start: Boolean = false) {
        val v = PackIndex.version(app, pkg)
        if (v == null || !IconPacks.isAvailable(app, pkg)) {
            val had = packState != null || start
            packState = null
            if (had && !_unavailable.value) {
                _unavailable.value = true
                if (!start || settings.str(K_LOST_FOR) != pkg) addNotice(IconNotice(IconNotice.Kind.PACK_LOST, IconPacks.label(app, pkg)))
                settings.putStr(K_LOST_FOR, pkg)
            }
            if (start) publishFirst(IconStyle.SYSTEM)
            return
        }
        _unavailable.value = false
        settings.putStr(K_LOST_FOR, null)
        val stored = PackIndex.storedProfile(app, pkg, v)
        val prof = stored ?: run { _preparing.value = pkg; PackIndex.read(app, pkg, v) }
        if (prof == null) { packState = null; _preparing.value = null; return }
        packState = PackState(pkg, v, prof)
    }

    private fun listen() {
        // B1/E1: packs installed, updated, removed, disabled or enabled.
        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED); addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED); addDataScheme("package")
        }
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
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
        val chosen = if (ready) settings.current.pack else ""
        val relevant = pkg == chosen || Families.variant(pkg) != null || _packs.value.any { it.pkg == pkg } || IconPacks.isAvailable(app, pkg)
        if (!relevant) return
        scope.launch(worker) {
            _packs.value = IconPacks.installed(app)
            if (pkg == settings.current.pack) {
                val before = packState
                loadPackState(pkg)
                val after = packState
                if (before?.version != after?.version || (before == null) != (after == null)) Log.i(PackIndex.TAG, "pack $pkg changed: ${before?.version} -> ${after?.version}")
                withContext(kotlinx.coroutines.Dispatchers.Main) { recompute() }
                _preparing.value = null
            }
            packagesTick.value++
        }
    }

    /** Re-reads the list of installed packs (the Icons screen, on open). */
    fun refreshPacks() { scope.launch(worker) { _packs.value = IconPacks.installed(app); packagesTick.value++ } }

    // ------------------------------------------------------------------ choices (Icons screen, Appearance rows)

    /** B1: System icons (null) or a pack. A pack read for the first time is prepared first; the current icons stay meanwhile. */
    fun choose(pkg: String?, done: ((Boolean) -> Unit)? = null) {
        if (!ready) return
        if (pkg == null) { settings.update { it.copy(pack = "") }; packState = null; _unavailable.value = false; recompute(); done?.invoke(true); return }
        _failed.value = null
        scope.launch(worker) {
            val v = PackIndex.version(app, pkg)
            val prof = v?.let { PackIndex.storedProfile(app, pkg, it) ?: run { _preparing.value = pkg; PackIndex.read(app, pkg, it) } }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (v == null || prof == null) { _preparing.value = null; _failed.value = pkg; done?.invoke(false); return@withContext }
                packState = PackState(pkg, v, prof)
                _unavailable.value = false
                settings.update { it.copy(pack = pkg) }
                lastHard = hardToSee() // choosing a pack shows the note on the Icons screen, not as a message
                recompute(fromChoice = true)
                done?.invoke(true)
            }
        }
    }

    fun setMatchTheme(on: Boolean) { settings.update { it.copy(matchTheme = on) }; lastHard = hardToSee(); recompute(fromChoice = true) }
    fun setUncovered(u: Uncovered) { settings.update { it.copy(uncovered = u) }; recompute() }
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
        val ps = packState?.takeIf { it.pkg == s.pack }
        val style = if (ps == null) IconStyle.SYSTEM else {
            if (!themeReady()) return
            val t = ThemeManager.current
            IconStyle(ps.pkg, ps.version.stamp, ps.profile, t.dark,
                tint = if (s.matchTheme && ps.profile.singleColor) t.colors.iconColor else null,
                uncovered = s.uncovered, iconColor = t.colors.iconColor, shadow = t.colors.homeShadow, palette = palette(), day = today())
        }
        // B4: the theme changed into the hard-to-see state: one message, the next time settings are opened.
        val hard = hardToSee()
        if (hard && !lastHard && !fromChoice) addNotice(IconNotice(IconNotice.Kind.HARD_TO_SEE, IconPacks.label(app, s.pack)))
        lastHard = hard
        val prev = _style.value
        if (prev != null && prev.fullKey == style.fullKey && prev.tint == style.tint) return
        source.style = style
        _style.value = style
        onStyle?.invoke(style)
    }

    /** Called by the icon cache once a new style is on every surface. */
    fun styleApplied() { _preparing.value = null }

    // ------------------------------------------------------------------ notices

    private fun readNotices(): List<IconNotice> = settings.str(K_NOTICES).orEmpty().split('\n').filter { it.isNotEmpty() }.mapNotNull { IconNotice.decode(it) }

    fun addNotice(n: IconNotice) {
        val cur = _notices.value.filter { it.kind != n.kind } + n
        _notices.value = cur
        settings.putStr(K_NOTICES, cur.joinToString("\n") { it.encode() })
    }

    /** The settings screen shows these once and clears them. */
    fun takeNotices(): List<IconNotice> {
        val cur = _notices.value
        if (cur.isEmpty()) return cur
        _notices.value = emptyList()
        settings.putStr(K_NOTICES, null)
        return cur
    }

    fun clearNotice(kind: IconNotice.Kind) {
        val cur = _notices.value.filter { it.kind != kind }
        if (cur.size == _notices.value.size) return
        _notices.value = cur
        settings.putStr(K_NOTICES, cur.joinToString("\n") { it.encode() })
    }

    private companion object {
        const val K_NOTICES = "notices"
        const val K_LOST_FOR = "lost_for"
    }
}
