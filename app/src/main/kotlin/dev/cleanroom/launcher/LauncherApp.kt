package dev.cleanroom.launcher

import android.app.Application
import android.os.Build
import androidx.annotation.RequiresApi
import dev.cleanroom.launcher.data.AppRepository
import dev.cleanroom.launcher.data.Db
import dev.cleanroom.launcher.data.FavoritesStore
import dev.cleanroom.launcher.data.IconLoader
import dev.cleanroom.launcher.data.SettingsStore
import dev.cleanroom.launcher.data.UsageStore
import dev.cleanroom.launcher.dot.DotAssignmentsStore
import dev.cleanroom.launcher.dot.DotDb
import dev.cleanroom.launcher.dot.DotResolver
import dev.cleanroom.launcher.dot.DotShortcuts
import dev.cleanroom.launcher.search.SearchEngine
import dev.cleanroom.launcher.text.LabelNormalizer
import dev.cleanroom.launcher.text.Transliterator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/** Process-wide singletons. Everything that touches disk or the package manager runs on [io]. */
class LauncherApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val io = Executors.newSingleThreadExecutor { Thread(it, "launcher-io") }.asCoroutineDispatcher()

    lateinit var settings: SettingsStore
    /** Task 007 B: the current theme; every surface reads it. */
    lateinit var themes: dev.cleanroom.launcher.theme.ThemeManager
    /** Width in px Home gives the top area (screen minus the side reserves); settings measures the snap point with it (QA r12 T14). */
    @Volatile var topAreaWidthPx = 0
    lateinit var favorites: FavoritesStore
    lateinit var usage: UsageStore
    lateinit var repo: AppRepository
    lateinit var icons: IconLoader
    /** Task 010: icon packs (the chosen pack, its style, the Icons screen's state). */
    lateinit var iconPacks: dev.cleanroom.launcher.icons.IconPackManager
    /** Task 010 D: the Arcticons installer; null in the build without it (-PnoInstaller). Made on first use, never on the way to Home's first frame. */
    val packInstaller: dev.cleanroom.launcher.icons.PackInstaller? by lazy { dev.cleanroom.launcher.icons.InstallerFactory.create(this) }
    lateinit var normalizer: LabelNormalizer
    lateinit var search: SearchEngine
    lateinit var dot: DotAssignmentsStore
    lateinit var dotShortcuts: DotShortcuts
    lateinit var dotResolver: DotResolver
    lateinit var notifications: dev.cleanroom.launcher.notif.NotificationStore
    /** Task 005 B and C. Created at start but idle until their features are used (no network, no calendar reads). */
    lateinit var weather: dev.cleanroom.launcher.weather.WeatherRepository
    lateinit var agenda: dev.cleanroom.launcher.agenda.AgendaRepository
    /** Task 035: the stored crash and what was written on the report page; neither is looked at on the way to Home. */
    val crashes by lazy { dev.cleanroom.launcher.report.CrashStore(this, scope, io) }
    val report = dev.cleanroom.launcher.report.ReportDraft()

    override fun attachBaseContext(base: android.content.Context) {
        dev.cleanroom.launcher.report.CrashCatcher.start(base)
        dev.cleanroom.launcher.ui.RenderWarmUp.start()
        super.attachBaseContext(base)
        DebugAids.crashNow(base)
    }

    /**
     * Task 011 B1: pictures that are no longer used are native memory, which the runtime only gives back when it collects, and an idle
     * Home gives it no reason to. So it is asked once, off the main thread, a few seconds after a screen was left,
     * the strip was used or the icons changed.
     */
    fun tidyMemory() { tidier.removeCallbacksAndMessages(null); tidier.postDelayed({ Thread({ Runtime.getRuntime().gc() }, "launcher-tidy").start() }, TIDY_MS) }
    private val tidier by lazy { android.os.Handler(mainLooper) }
    private val leaving = object : ActivityLifecycleCallbacks {
        override fun onActivityStopped(a: android.app.Activity) { if (a !is HomeActivity) tidyMemory() }
        override fun onActivityDestroyed(a: android.app.Activity) { tidyMemory() }
        override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) { }
        override fun onActivityStarted(a: android.app.Activity) { }
        override fun onActivityResumed(a: android.app.Activity) { }
        override fun onActivityPaused(a: android.app.Activity) { }
        override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) { }
    }

    override fun onCreate() {
        super.onCreate()
        Perf.once("appCreate")
        StrictChecks.start()
        val db = Db(this)
        settings = SettingsStore(this, scope, io)
        themes = dev.cleanroom.launcher.theme.ThemeManager(this, scope, settings)
        favorites = FavoritesStore(db, scope, io)
        usage = UsageStore(db, scope, io)
        normalizer = LabelNormalizer(if (Build.VERSION.SDK_INT >= 29) icuTransliterator() else null)
        search = SearchEngine(normalizer)
        repo = AppRepository(this, scope, io, normalizer, favorites)
        icons = IconLoader(repo, scope, (resources.displayMetrics.density * 48).toInt())
        repo.iconSizePx = icons.sizePx
        iconPacks = dev.cleanroom.launcher.icons.IconPackManager(this, scope)
        repo.iconStyleKey = { k, bare -> icons.awaitFirstKey(); iconPacks.source.entryKey(k, bare) }
        repo.styledIcon = iconPacks.source::render
        repo.givenKey = iconPacks.source::entryKey
        repo.otherStyle = iconPacks::otherStyle
        repo.uncoveredKnown = iconPacks.source::known
        icons.ownIcon = { res, size -> getDrawable(res)?.let { iconPacks.source.own(it, dev.cleanroom.launcher.icons.CategoryIcons.EXTENT, iconPacks.source.style, size) } }
        iconPacks.onFirstKey = { icons.setFirstKey(it.fullKey, it.plate) }
        iconPacks.onStyle = { st ->
            val first = icons.styleKey == null // process start: nothing has been drawn in another style
            icons.restyle(st.fullKey, st.plate) { iconPacks.styleApplied(); tidyMemory(); if (!first) { dotResolver.invalidate("*"); onDotPackageTouched?.invoke("*") } }
            if (!first) repo.tidySoon()
        }
        icons.onStaleGone = { tidyMemory() }
        iconPacks.start()
        dev.cleanroom.launcher.icons.IconDebug.init(this)
        // What Home's first frame shows (task 011 A1), in one go and before everything else on this thread; see [prepareHome].
        var saved: dev.cleanroom.launcher.data.HomeSnapshot.Saved? = null
        scope.launch(io) {
            saved = repo.readHome()
            stripLetters = try { if (stripFile.length() < 10_000) stripFile.readText().trim() else "" } catch (e: Exception) { "" }
            gpuPrograms = dev.cleanroom.launcher.ui.RenderWarmUp.hasPrograms(this@LauncherApp)
            topHeight = try { if (topFile.length() < 1000) topFile.readText() else "" } catch (e: Exception) { "" }
            java.io.File(filesDir, "arrow-places.txt").delete() // found with the order of corners before answer 025
            arrowPlaces = try { if (arrowFile.length() < 20_000) arrowFile.readText() else "" } catch (e: Exception) { "" }
            icons.preloadPersisted(java.io.File(filesDir, "fav-icons")); Perf.once("iconsPreloaded")
        }
        dot = DotAssignmentsStore(DotDb(this), scope, io)
        dotShortcuts = DotShortcuts(this)
        dotResolver = DotResolver(this, this, dotShortcuts)
        repo.onPackageTouched = { pkg, iconChanged -> if (iconChanged) icons.evict(pkg); dotResolver.invalidate(pkg); onDotPackageTouched?.invoke(pkg) }
        repo.onReconciled = { entries, ok, now, existing ->
            iconPacks.reconcilePicks(entries, ok, now) // task 013 A3
            dot.reconcile(entries, ok, now, repo::packageGone, dotShortcuts::isGone, existing)
        }
        favorites.load()
        scope.launch(io) { favorites.state.value?.let { repo.loadQuick(it, saved) } }
        dot.load()
        scope.launch(io) {
            dot.get(dev.cleanroom.launcher.dot.Gesture.TAP)?.let { dotResolver.cached(it) } // its saved face
            settings.state.value?.let { if (it.topContent.hasClock && it.showScreenTime) dev.cleanroom.launcher.ui.clock.ScreenTime.read(this@LauncherApp) // on its first frame too
                if (it.topContent.hasClock && it.weatherOn) dev.cleanroom.launcher.weather.WeatherRepository.readAhead(this@LauncherApp) }
            homeRead.countDown(); Perf.once("homeRead")
        }
        notifications = dev.cleanroom.launcher.notif.NotificationStore(this)
        repo.onProfileRemoved = { scope.launch { notifications.onProfileRemoved() } }
        scope.launch { settings.state.filterNotNull().collect { notifications.setOptions(it.showCallProgress, it.groupPreview); notifications.setEnabled(it.notificationsOn) } }
        dev.cleanroom.launcher.net.DebugKnobs.init(this)
        weather = dev.cleanroom.launcher.weather.WeatherRepository(this, scope, io)
        agenda = dev.cleanroom.launcher.agenda.AgendaRepository(this, scope, io)
        scope.launch { settings.state.filterNotNull().collect { weather.onSettings(it); agenda.onSettings(it); dev.cleanroom.launcher.ui.Springy.on = it.springyEnds } }
        // Nothing below is part of Home's first frame, and it would take processor time from it (011 A1).
        android.os.Handler(mainLooper).postDelayed({ homeDrawn() }, HOME_WAIT_MS * 3) // a process started without Home (the tile, the listener)
        Perf.once("appCreated")
    }

    private var started = false
    /** Home's first frame is out, or there is no Home: the rest of the start. Main thread. */
    fun homeDrawn() {
        if (started) return
        started = true
        dev.cleanroom.launcher.ui.RenderWarmUp.done()
        registerActivityLifecycleCallbacks(leaving)
        warmIcu?.start(); warmIcu = null
        scope.launch(io) { repo.homeDrawn() }
        usage.load(System.currentTimeMillis())
        repo.start()
    }

    private val homeRead = java.util.concurrent.CountDownLatch(1)
    private val stripFile by lazy { java.io.File(filesDir, "strip-letters.txt") }
    private val topFile by lazy { java.io.File(filesDir, "top-height.txt") }
    /** The strip's letters of the last run ("" = none). */
    @Volatile var stripLetters = ""
        private set
    fun saveStrip(letters: String) { stripLetters = letters; scope.launch(io) { try { stripFile.writeText(letters) } catch (e: Exception) { /* best effort */ } } }
    @Volatile var gpuPrograms = true
        private set
    /** How high the top area last was with everything in it, and what for (its layout, width and text size): "<what>\t<px>". */
    private val arrowFile by lazy { java.io.File(filesDir, "arrow-corners.txt") }
    /** Task 029 A2: for the last looks of the clock, a line each, newest first: what the look is, a tab, and where the refresh arrow stands ("-": nowhere). */
    @Volatile private var arrowPlaces = ""
    fun arrowPlace(look: String): String? = arrowPlaces.lineSequence().firstOrNull { it.startsWith("$look\t") }?.substringAfter('\t')
    fun saveArrowPlace(look: String, place: String) {
        arrowPlaces = (listOf("$look\t$place") + arrowPlaces.lines().filter { it.isNotEmpty() && !it.startsWith("$look\t") }).take(12).joinToString("\n")
        val text = arrowPlaces
        scope.launch(io) { try { arrowFile.writeText(text) } catch (e: Exception) { /* worked out again */ } }
    }

    @Volatile var topHeight = ""
        private set
    fun saveTopHeight(v: String) { if (v != topHeight) { topHeight = v; scope.launch(io) { try { topFile.writeText(v) } catch (e: Exception) { /* best effort */ } } } }

    /**
     * Task 011 A1: Home's first frame is Home as the user left it. Called on the main thread once Home's views are built: what it shows
     * was being read meanwhile, so there is next to nothing to wait for; the limits are for a device whose storage does not answer.
     */
    fun prepareHome() {
        try { homeRead.await(HOME_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { return }
        iconPacks.awaitStyle(HOME_WAIT_MS)
        repo.quickFavorites.value?.let { q ->
            val byKey = q.associateBy { it.key }
            icons.loadNow(favorites.state.value.orEmpty().mapNotNull { byKey[it.key] }, HOME_WAIT_MS)
        }
        settings.state.value?.let { weather.showAhead(it) }
        Perf.once("homePrepared")
    }

    /**
     * Uptime when the settings screen last finished itself (Back or its arrow). Its task has Home's activity type (see
     * Intents.settings), so the system resumes Home with a HOME intent; Home must not take that for a Home press
     * (QA r10 part 4 obs. 1: search, opened before settings, was closed on return).
     */
    @Volatile var settingsFinishedAt = 0L

    /**
     * Settings → Home: open the dot button's menu once Home shows (spec 05 §9). Kept in the process instead of an extra of Home's
     * intent, which any app could send (task 011 C2).
     */
    private var dotMenuAskedAt = 0L
    fun askDotMenu() { dotMenuAskedAt = android.os.SystemClock.uptimeMillis() }
    /** Whether settings asked for the menu a moment ago; says so once. */
    fun takeDotMenuAsk(): Boolean {
        val asked = dotMenuAskedAt != 0L && android.os.SystemClock.uptimeMillis() - dotMenuAskedAt < 15_000
        dotMenuAskedAt = 0L
        return asked
    }

    /** Set by Home while it exists, so that the dot button can refresh icons after package changes. */
    var onDotPackageTouched: ((String) -> Unit)? = null

    private companion object { const val HOME_WAIT_MS = 500L; const val TIDY_MS = 4000L }

    /** ICU "Any-Latin", created lazily on first use (which happens on the IO thread while labels load). */
    private var warmIcu: Thread? = null
    @RequiresApi(29)
    private fun icuTransliterator(): Transliterator? {
        val icu: android.icu.text.Transliterator? by lazy {
            try { android.icu.text.Transliterator.getInstance("Any-Latin") } catch (e: Exception) { null }
        }
        // Created on a spare thread right after Home's first frame: the first non-Latin label would otherwise wait for it on the label-loading thread.
        warmIcu = Thread({ try { icu } catch (e: Exception) { } }, "icu-warm")
        // ICU transliterators are not thread safe; labels (IO thread) and queries (main thread) share this one.
        return Transliterator { s ->
            val t = icu ?: throw IllegalStateException("transliteration unavailable")
            synchronized(t) { t.transliterate(s) }
        }
    }
}
