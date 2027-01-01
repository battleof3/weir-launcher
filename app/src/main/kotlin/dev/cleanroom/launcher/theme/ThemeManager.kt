package dev.cleanroom.launcher.theme

import android.app.Activity
import android.app.Application
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/**
 * Task 007 B, 014: holds the current [Theme] and re-resolves it when the settings, the system's light/dark mode, the time of day
 * or the wallpaper colors ask for another one. Surfaces read [current] when they draw or build and collect [theme] to re-apply
 * live (no restart, no recreation of Home).
 *
 * Nothing runs in the background: the clock and the wallpaper are followed only while one of the launcher's screens is started, and
 * looked at once when the first of them starts, before its first frame. The one exception is Default's dark variant, whose Home
 * listens to the wallpaper as it always did (014 D3).
 */
class ThemeManager(private val app: Application, scope: CoroutineScope, private val store: SettingsStore) {
    private val _theme = MutableStateFlow(Themes.defaultResolved)
    val theme: StateFlow<Theme> = _theme

    /** The wallpaper colors reported last (Home's veil follows them). */
    private val _colors = MutableStateFlow<WallpaperTones?>(null)
    val colors: StateFlow<WallpaperTones?> = _colors

    private var s: Settings? = null
    private var systemDark = isDark(app.resources.configuration)
    private val main = Handler(Looper.getMainLooper())
    private var started = 0
    private val onScreen get() = started > 0
    private var homeExists = false

    /** What the current theme was made of; the same again is not resolved again. */
    private data class Inputs(val spec: ThemeSpec, val dark: Boolean, val accent: Int?, val checked: Boolean, val wallpaper: WallpaperTones?)
    private var made: Inputs? = null

    init {
        scope.launch { store.state.filterNotNull().collect { take(it) } }
        app.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(c: Configuration) = onSystemDark(isDark(c))
            @Deprecated("Deprecated in Java") override fun onLowMemory() {}
        })
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { if (started++ == 0) onFront(a) }
            override fun onActivityStopped(a: Activity) { started = (started - 1).coerceAtLeast(0); if (started == 0) { touching = false; follow() } }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    private fun onSystemDark(d: Boolean) { if (d != systemDark) { systemDark = d; resolve() } }

    private fun take(n: Settings) {
        if (n === s) return
        s = n
        restoreColors()
        resolve()
        follow()
    }

    /** Home is being created: the settings are read now, so that its first frame has the right look (the file is in memory already). */
    fun homeCreated() {
        homeExists = true
        if (s == null) take(store.current()) else follow()
    }

    /** The first of the launcher's screens comes to the front: the variant is worked out before its first frame (A5). */
    private fun onFront(a: Activity) {
        systemDark = isDark(a.resources.configuration)
        resolve()
        follow(cameBack = true)
    }

    // ------------------------------------------------------------------ the theme

    /** The time A5 goes by; debug builds can set another one. */
    fun now(): ZonedDateTime = DebugAids.clock?.invoke() ?: ZonedDateTime.now()
    /** The time, or a value standing in for it, changed (the debug commands). */
    fun timeChanged() { main.post { resolve(); follow() } }

    fun shown(st: Settings = store.current()): Variants.Shown = Variants.shown(st, BuildConfig.DEBUG, systemDark, now())

    /** The color of the accent setting's value [id]; [custom] is the stored custom color (task 028: unreadable = the theme's own). */
    private fun accentFor(id: String, custom: String, dark: Boolean): Int? {
        if (id == CustomAccent.ID) return CustomAccent.parse(custom)
        val place = WallpaperAccent.place(id)
        return if (place >= 0) WallpaperAccent.color(_colors.value, dark, place) else if (id.isEmpty()) null else Accents.byId(id)?.color
    }

    private fun resolve() {
        val st = s ?: return
        val sh = shown(st)
        val accent = if (sh.spec.accentRule == AccentRule.FOLLOWS) accentFor(st.accentId, st.accentCustom, sh.dark) else null
        val checked = accent != null && PickedAccent.appliesTo(st.accentId)
        val inputs = Inputs(sh.spec, sh.dark, accent, checked, if (sh.spec.usesWallpaper) _colors.value else null)
        if (inputs == made) return
        made = inputs
        val t = sh.spec.resolve(sh.dark, inputs.wallpaper, accent, checked)
        current = t
        _theme.value = t
        ThemeKit.dropUnused(t)
        if (sh.spec !== Themes.DEFAULT || !sh.dark) keepMemo()
    }

    private val saveMemo = Runnable { if (ColorMemo.dirty) store.saveColorMemo(ColorMemo.save()) }
    /** Stores what was worked out, a moment later (never on the way to a frame). */
    fun keepMemo() { if (ColorMemo.dirty) { main.removeCallbacks(saveMemo); main.postDelayed(saveMemo, 1500) } }

    /** Tasks 008 A8, 014 A4: [spec] as it would look if chosen now (previews in settings), with the accent setting's value [accentId]. */
    fun preview(spec: ThemeSpec, accentId: String): Theme {
        val st = store.current()
        val dark = spec.only ?: Variants.dark(Variants.mode(st, spec), st, systemDark, now())
        return variant(spec, dark, accentId)
    }

    /** One variant of [spec] with the accent [accentId], over the current wallpaper. */
    fun variant(spec: ThemeSpec, dark: Boolean, accentId: String): Theme {
        val place = WallpaperAccent.place(accentId)
        val wp = if (spec.usesWallpaper || place >= 0) known() else null
        val custom = if (accentId == CustomAccent.ID) store.current().accentCustom else ""
        return spec.resolve(dark, if (spec.usesWallpaper) wp else null, accentFor(accentId, custom, dark), PickedAccent.appliesTo(accentId))
    }

    /**
     * Task 028: [spec] with the picked [color] while a finger still drags: nothing of it is kept, and it may be asked off the
     * main thread. [wallpaper] is [colors]'s value, read on the main thread.
     */
    fun picking(spec: ThemeSpec, dark: Boolean, color: Int, wallpaper: WallpaperTones?): Theme =
        ColorMemo.passing { spec.resolve(dark, if (spec.usesWallpaper) wallpaper else null, color, checked = true) }

    /** Task 025 G4: what is shown now, as it would look over a wallpaper with the colors [c]. */
    fun over(c: WallpaperTones?): Theme {
        val st = store.current(); val sh = shown(st); val place = WallpaperAccent.place(st.accentId)
        val accent = if (sh.spec.accentRule != AccentRule.FOLLOWS) null else if (place >= 0) WallpaperAccent.color(c, sh.dark, place) else accentFor(st.accentId, st.accentCustom, sh.dark)
        return sh.spec.resolve(sh.dark, if (sh.spec.usesWallpaper) c else null, accent, accent != null && PickedAccent.appliesTo(st.accentId))
    }

    /** The colors the platform will report for [b] as a wallpaper. Not on the main thread. */
    fun tonesOf(b: android.graphics.Bitmap): WallpaperTones? = if (Build.VERSION.SDK_INT < 27 || !colorsSupported) null else try { tones(android.app.WallpaperColors.fromBitmap(b)) } catch (_: Exception) { null }

    /** B1: the theme's other variant, stored as Light or Dark. Returns the value it replaced. */
    fun flip(): LightDark {
        val st = store.current()
        val before = Variants.mode(st, Themes.byId(st.themeId, BuildConfig.DEBUG))
        store.update { Variants.flip(it, BuildConfig.DEBUG, systemDark, now()) }
        return before
    }

    // ------------------------------------------------------------------ day and night

    /** A finger is on one of the launcher's screens: a change by the clock waits until it is lifted (A5). */
    var touching = false
        set(v) { field = v; if (!v && clockDue) { clockDue = false; main.post(byClock) } }
    fun onTouch(ev: android.view.MotionEvent) { touching = ev.actionMasked != android.view.MotionEvent.ACTION_UP && ev.actionMasked != android.view.MotionEvent.ACTION_CANCEL }
    private var clockDue = false
    private val byClock = Runnable { if (touching) clockDue = true else { resolve(); followClock() } }
    private var clockReceiver: BroadcastReceiver? = null

    private fun followClock() {
        main.removeCallbacks(byClock)
        val st = s
        val on = onScreen && st != null && Variants.mode(st, Themes.byId(st.themeId, BuildConfig.DEBUG)) == LightDark.DAY_NIGHT
        if (on) {
            // The next change, and a look at least every quarter of an hour: the delay does not count time spent asleep.
            main.postDelayed(byClock, DayNight.untilChange(st!!, now()).coerceIn(20, 900_000L))
            if (clockReceiver == null) clockReceiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) { main.removeCallbacks(byClock); byClock.run() }
            }.also { app.registerReceiver(it, IntentFilter().apply { addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_DATE_CHANGED) }, Context.RECEIVER_NOT_EXPORTED) }
        } else clockReceiver?.let { app.unregisterReceiver(it); clockReceiver = null }
    }

    private fun follow(cameBack: Boolean = false) { followClock(); followWallpaper(cameBack) }

    // ------------------------------------------------------------------ the wallpaper's colors (D3)

    /** The accent section of settings is open (D3 case 4). */
    var accentOpen = false
        set(v) { if (field != v) { field = v; followWallpaper(false) } }
    private var listening = false
    /** Colors were read or restored at least once in this process. */
    private var haveColors = false
    private var firstCheck = true

    /** The colors the platform reports, or what stands in for them, changed (the debug commands). */
    fun colorsChanged() { if (haveColors) report(read(), true); followWallpaper(false) }
    /** Whether the platform reports wallpaper colors at all (Android 8.1). */
    val colorsSupported get() = Build.VERSION.SDK_INT >= 27 && !DebugAids.noWallpaperColors

    /** Why the launcher listens now, in D3's words; empty = it has no reason. */
    fun reasons(): List<String> {
        val st = s ?: return emptyList()
        val t = _theme.value
        val out = ArrayList<String>()
        if (isDefaultDark(t)) { if (homeExists) out += "Default's dark variant: as before" }
        else if (!onScreen) return out
        val spec = Themes.byId(st.themeId, BuildConfig.DEBUG)
        if (onScreen) {
            if (WallpaperAccent.place(st.accentId) >= 0 && spec.accentRule == AccentRule.FOLLOWS) out += "1 the accent is from the wallpaper"
            if (spec.usesWallpaper) out += "2 the theme takes its colors from the wallpaper"
            if (!isDefaultDark(t) && t.look.cover == null && t.look.veilOnDark != t.look.veilOnLight) out += "3 the veil's strength follows the wallpaper"
            if (accentOpen) out += "4 the accent section is open"
        }
        return out
    }
    val isListening get() = listening

    private fun isDefaultDark(t: Theme) = t.id == Themes.DEFAULT_ID && t.dark

    private fun followWallpaper(cameBack: Boolean) {
        if (Build.VERSION.SDK_INT < 27 || s == null) return
        val want = !DebugAids.noWallpaperColors && reasons().isNotEmpty()
        val wm = WallpaperManager.getInstance(app)
        try {
            if (want && !listening) {
                listening = true
                wm.addOnColorsChangedListener(listener, main)
                if (!haveColors) report(read(), false) else check()
            } else if (!want && listening) {
                listening = false
                wm.removeOnColorsChangedListener(listener)
            } else if (want && cameBack && !isDefaultDark(_theme.value)) check()
        } catch (_: Exception) { /* without colors every theme has its fallback */ }
    }

    /** Asks the platform once, off the main thread; at a process start the answer is used right after Home's first frame, ahead of the start's other work. */
    private fun check() {
        val first = firstCheck
        firstCheck = false
        val st = s; val sh = st?.let { shown(it) }
        Thread({
            val c = read()
            // The new look is worked out here, so that the main thread, busy at a start, only has to put it on (QA r25 p2, 014 T18).
            if (c != _colors.value && st != null && sh != null) try {
                val place = WallpaperAccent.place(st.accentId)
                val accent = if (sh.spec.accentRule != AccentRule.FOLLOWS) null else if (place >= 0) WallpaperAccent.color(c, sh.dark, place) else accentFor(st.accentId, st.accentCustom, sh.dark)
                val t = sh.spec.resolve(sh.dark, if (sh.spec.usesWallpaper) c else null, accent, accent != null && PickedAccent.appliesTo(st.accentId))
                Plates.of(t, st.iconPlate, st.plateShape, st.noteColor, st.notesRandom, st.noteSeed)
            } catch (_: Exception) { }
            val use = Runnable { if (listening) { dev.cleanroom.launcher.Perf.once("wallpaperChecked"); report(c, true) } }
            main.postAtFrontOfQueue { if (first && !homeSeen) { afterHome = use; main.postDelayed(::homeDrawn, FIRST_CHECK_MS) } else use.run() }
        }, "wallpaper-colors").start()
    }

    /** At a process start: the first look at the wallpaper is answered early, but waits here until Home has been drawn with the kept colors. */
    private var afterHome: Runnable? = null
    private var homeSeen = false
    /** Home's content has been on the screen for a frame. */
    fun homeDrawn() { homeSeen = true; afterHome?.let { afterHome = null; it.run() } }

    /** Made when first needed: Android 8.0 doesn't have this interface. */
    private val listener by lazy(LazyThreadSafetyMode.NONE) {
        WallpaperManager.OnColorsChangedListener { c, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0 && DebugAids.wallpaperColors == null) report(tones(c), true)
        }
    }

    private fun read(): WallpaperTones? {
        if (Build.VERSION.SDK_INT < 27 || DebugAids.noWallpaperColors) return null
        DebugAids.wallpaperColors?.let { l -> return if (l.isEmpty()) null else WallpaperTones(l[0], l.getOrNull(1), l.getOrNull(2), false) }
        return try { tones(WallpaperManager.getInstance(app).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)) } catch (_: Exception) { null }
    }

    /** The colors as they are now, for previews: what the launcher follows, else asked once. */
    private fun known(): WallpaperTones? { if (!listening) report(read(), false); return _colors.value }

    /** The wallpaper's colors are [c]: the veil and every color over it follow at once, or by a short cross-fade ([fade]). */
    private fun report(c: WallpaperTones?, fade: Boolean) {
        val first = !haveColors
        haveColors = true
        if (c == _colors.value) { if (first) keepColors(c); return }
        val apply = Runnable { _colors.value = c; resolve() }
        if (!isDefaultDark(_theme.value)) keepColors(c)
        if (fade && onScreen && !isDefaultDark(_theme.value)) LookFade.around(apply) else apply.run()
    }

    private fun keepColors(c: WallpaperTones?) {
        if (DebugAids.wallpaperColors != null || DebugAids.noWallpaperColors) return
        val text = if (c == null) "-" else listOfNotNull(c.primary, c.secondary, c.tertiary).joinToString(",") { Integer.toHexString(it) } + (if (c.darkText) "!" else "")
        if (store.wallpaperColors != text) store.wallpaperColors = text
    }

    /** The colors of the last run, so that the first frame is right without asking the platform (not for Default's dark variant, which asks as before). */
    private fun restoreColors() {
        if (haveColors) return
        val st = s ?: return
        if (st.themeId == Themes.DEFAULT_ID && shown(st).dark) return
        val text = store.wallpaperColors ?: return
        haveColors = true
        if (text == "-") return
        val l = text.removeSuffix("!").split(',').mapNotNull { try { Integer.parseUnsignedInt(it, 16) } catch (_: NumberFormatException) { null } }
        if (l.isNotEmpty()) _colors.value = WallpaperTones(l[0], l.getOrNull(1), l.getOrNull(2), false, text.endsWith("!"))
    }

    private fun tones(c: android.app.WallpaperColors?): WallpaperTones? {
        if (c == null || Build.VERSION.SDK_INT < 27) return null
        val darkText = Build.VERSION.SDK_INT >= 31 && c.colorHints and android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
        return WallpaperTones(c.primaryColor.toArgb(), c.secondaryColor?.toArgb(), c.tertiaryColor?.toArgb(), false, darkText)
    }

    companion object {
        /** The longest a changed wallpaper's color waits for Home's first frame (none comes while settings are in front). */
        private const val FIRST_CHECK_MS = 700L

        /** The current theme for code that draws or builds views. Default until the settings have been read. */
        @Volatile var current: Theme = Themes.defaultResolved
            private set

        fun isDark(c: Configuration) = (c.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}
