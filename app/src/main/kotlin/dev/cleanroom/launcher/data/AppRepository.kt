package dev.cleanroom.launcher.data

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.ContextCompat
import dev.cleanroom.launcher.HomeActivity
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.LabelNormalizer
import dev.cleanroom.launcher.text.clipped
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Reads apps through the platform's launcher-apps service (all visible profiles) and follows its callbacks. */
class AppRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val normalizer: LabelNormalizer,
    private val favorites: FavoritesStore,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    // Replaced (never mutated) by the publishing step on the IO thread; read by the loaders.
    @Volatile private var perProfile: Map<Long, List<AppEntry>> = emptyMap()
    private val infos = ConcurrentHashMap<EntryKey, LauncherActivityInfo>()
    private var reloadJob: Job? = null
    // Each look at these two asks the file system whether the directory is there: once is enough.
    private val filesDir = context.filesDir
    private val cacheDir = context.cacheDir
    private val installTimes = InstallTimes(java.io.File(filesDir, "profile-packages.tsv"), java.io.File(filesDir, "install-times.tsv"))
    private val labelCache = LabelCache(
        java.io.File(filesDir, "label-cache.tsv"),
        "v1 " + android.os.Build.VERSION.SDK_INT + " " + context.resources.configuration.locales.toLanguageTags() + " " + versionStamp(),
    )
    // Load threads: one coordinator (reloads are serialized), a small pool for the per-profile work and the first queries.
    private val loader = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "launcher-load") }.asCoroutineDispatcher()
    private val pool = java.util.concurrent.Executors.newFixedThreadPool(4) { Thread(it, "launcher-load-w") }
    /**
     * Installs into other profiles the system reported ("serial|package" -> time), until the profile's next read takes them over into
     * [InstallTimes]. The callback comes for real installs only, not for updates or for packages that come back.
     */
    private val addedAt = ConcurrentHashMap<String, Long>()
    /** Queries started at process start, consumed by the first favorites resolution and the first full load. */
    private class Primed(val at: Long, val future: java.util.concurrent.Future<List<LauncherActivityInfo>>)
    private val primed = ConcurrentHashMap<Long, Primed>()

    private fun versionStamp(): String = try {
        @Suppress("DEPRECATION") val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        pi.lastUpdateTime.toString()
    } catch (e: Exception) { "0" }

    private val _entries = MutableStateFlow<List<AppEntry>?>(null)
    /** null until the first load finished. */
    val entries: StateFlow<List<AppEntry>?> = _entries

    /** Called (on the main thread) when a package's icon/label may have changed. */
    /** Called on the main thread for every package a callback named; the flag says whether its icon may have changed (false for availability changes). */
    var onPackageTouched: ((String, Boolean) -> Unit)? = null

    /** Called on the IO thread after each reload, with the entries, the profiles read successfully and the time (spec 05 §10). */
    var onReconciled: ((List<AppEntry>, Set<Long>, Long, Set<Long>) -> Unit)? = null

    /** Platform activity record for an entry (icon layers for the dot button). */
    fun infoFor(key: EntryKey): LauncherActivityInfo? = infos[key]

    private var quickWasSaved = false
    /** Home's first frame is out: the full list may be read now (at a start with the favorites of the last run nothing was asked before). IO thread. */
    fun homeDrawn() { if (quickWasSaved) { quickWasSaved = false; pool.execute { labelCache.load() }; primeQueries() } }

    private val primeStarted = java.util.concurrent.CountDownLatch(1)

    /** Starts the full per-profile queries on pool threads (behind the favorites' queries, which Home waits for). */
    private fun primeQueries() {
        try {
            val now = System.currentTimeMillis()
            for (user in launcherApps.profiles) {
                val serial = userManager.getSerialNumberForUser(user)
                primed[serial] = Primed(now, pool.submit<List<LauncherActivityInfo>> { launcherApps.getActivityList(null, user) })
            }
        } catch (e: Exception) { /* the full load asks again */ }
        primeStarted.countDown()
    }

    fun start() {
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                // An update may also report a removal, and so does an app that is hidden: the reload asks for the app itself (packageGone).
                val serial = userManager.getSerialNumberForUser(user)
                addedAt.remove("$serial|$packageName")
                if (user != Process.myUserHandle()) scope.launch(io) { if (notInstalled(packageName, user)) { installTimes.removed(serial, packageName); installTimes.save() } }
                touched(packageName)
            }
            override fun onPackageAdded(packageName: String, user: UserHandle) {
                if (user != Process.myUserHandle()) addedAt[userManager.getSerialNumberForUser(user).toString() + "|" + packageName] = System.currentTimeMillis()
                touched(packageName)
            }
            override fun onPackageChanged(packageName: String, user: UserHandle) = touched(packageName)
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = if (replacing) touchedAll(packageNames) else availabilityChanged(packageNames)
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = if (replacing) touchedAll(packageNames) else availabilityChanged(packageNames)
            override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) = availabilityChanged(packageNames)
            override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) = availabilityChanged(packageNames)
        }, Handler(Looper.getMainLooper()))

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
        }
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_LOCALE_CHANGED) { synchronized(touchedPkgs) { touchedPkgs.add("*") }; labelCache.dropPackage("*") }
                reload()
            }
        }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        reload(immediate = true)
        scope.launch(io) { favorites.state.collect { _entries.value?.let(::saveHome) } }
    }

    // Icon-cache invalidations are applied together with the next published list, so rows never reload a stale icon
    // from the previous platform snapshot (and never stay on a placeholder afterward).
    private val touchedPkgs = HashSet<String>()
    private fun touched(pkg: String) { synchronized(touchedPkgs) { touchedPkgs.add(pkg) }; labelCache.dropPackage(pkg); reload() }
    /**
     * Availability changes (a work profile paused or resumed, suspend/unsuspend): the packages' icons are the same afterward, so the
     * icon cache stays. Evicting them (the work copies share package names with the personal ones) blanked every row's icon until it
     * was loaded again (QA round 9: gray discs after pausing the work profile).
     */
    private fun touchedAll(pkgs: Array<out String>) { synchronized(touchedPkgs) { touchedPkgs.addAll(pkgs) }; pkgs.forEach(labelCache::dropPackage); reload() }
    private fun availabilityChanged(pkgs: Array<out String>) { synchronized(touchedPkgs) { availPkgs.addAll(pkgs) }; pkgs.forEach(labelCache::dropPackage); reload() }
    private val availPkgs = HashSet<String>()

    /** Debounced full reload (cheap: one launcher-apps query per profile). */
    fun reload(immediate: Boolean = false) {
        reloadJob?.cancel()
        reloadJob = scope.launch(loader) {
            if (!immediate) delay(120)
            loadAll()
        }
    }

    /** What one profile's read produced; [list] null = could not be read, keep what is known (spec 01 §6). */
    private class Read(val serial: Long, val list: List<AppEntry>?)

    private fun queryProfile(user: UserHandle, serial: Long): List<LauncherActivityInfo> {
        val f = primed.remove(serial)?.takeIf { System.currentTimeMillis() - it.at < 10_000 }?.future
        if (f != null) try { return f.get() } catch (e: Exception) { /* ask again below */ }
        return launcherApps.getActivityList(null, user)
    }

    private fun readProfile(user: UserHandle, serial: Long, prev: Map<Long, List<AppEntry>>): Read {
        try {
            val dimmed = userManager.isQuietModeEnabled(user)
            val isWork = user != Process.myUserHandle()
            val before = prev[serial]
            if (dimmed) {
                // Paused profile: entries stay (dimmed). Use the live list when the platform still gives one,
                // otherwise the last known entries (spec 01 §6).
                val live = try { queryProfile(user, serial) } catch (e: Exception) { emptyList() }
                val list = if (live.isNotEmpty()) toEntries(live, serial, isWork, true)
                    else (before ?: readSavedWork(serial)).map { it.withDimmed(true) }
                return Read(serial, list)
            }
            if (!userManager.isUserUnlocked(user)) return Read(serial, emptyList()) // temporarily unavailable
            val tq = System.nanoTime()
            val infosList = queryProfile(user, serial)
            dev.cleanroom.launcher.Perf.span("query$serial", tq)
            val tm = System.nanoTime()
            if (isWork) recordPackages(infosList, serial)
            val list = toEntries(infosList, serial, isWork, false)
            dev.cleanroom.launcher.Perf.span("toEntries$serial", tm)
            return Read(serial, list)
        } catch (e: Exception) {
            return Read(serial, null) // keep what we knew about this profile
        }
    }

    /** Another profile was read live: keeps [InstallTimes] up to date before the entries ask it for their times. */
    private fun recordPackages(list: List<LauncherActivityInfo>, serial: Long) {
        val present = HashMap<String, Long>()
        for (i in list) present[i.componentName.packageName] = i.firstInstallTime
        val prefix = "$serial|"
        for ((k, at) in addedAt) if (k.startsWith(prefix)) {
            val pkg = k.substring(prefix.length)
            val platform = present[pkg] ?: continue // not listed yet: the next read has it
            installTimes.installed(serial, pkg, at, platform)
            addedAt.remove(k, at)
        }
        installTimes.seen(serial, present, System.currentTimeMillis()) { packageGone(it, serial) }
    }

    /**
     * Called on the IO thread while a profile the launcher knew is being removed from the device: when it leaves the list, again a little
     * later, and when the system has finished; also at the start after a removal the launcher was not running for.
     */
    var onProfileRemoved: (() -> Unit)? = null
    private var removalWatch: Job? = null
    /** Profiles whose leaving has been reported, so that the reloads that follow do not report it again. IO thread. */
    private val leftReported = HashSet<Long>()

    /**
     * Follows profiles on record that are no longer listed. The record of one goes only when the system no longer knows it (a profile
     * may just be out of sight); that can come half a minute after it left the list, while the notification listener is cut off within
     * a second (NotificationStore.onProfileRemoved), so leaving is reported at once.
     */
    private fun watchRemovedProfiles(current: Set<Long>) {
        if (removalWatch?.isActive == true || installTimes.profiles().all { it in current }) return
        removalWatch = scope.launch(io) {
            val start = android.os.SystemClock.elapsedRealtime()
            var reports = 0
            var once = false // waited for before: one look
            while (true) {
                val listed = try { launcherApps.profiles.mapTo(HashSet()) { userManager.getSerialNumberForUser(it) } } catch (e: Exception) { return@launch }
                val left = installTimes.profiles() - listed
                leftReported.retainAll(left)
                if (reports == 0) once = leftReported.containsAll(left)
                val gone = left.filter { userManager.getUserForSerialNumber(it) == null }
                val age = android.os.SystemClock.elapsedRealtime() - start
                if (gone.isNotEmpty()) {
                    gone.forEach(installTimes::forgetProfile)
                    onProfileRemoved?.invoke()
                    installTimes.save()
                } else if (reports < LEFT_REPORTS_MS.size && age >= LEFT_REPORTS_MS[reports] && left.any { it !in leftReported }) {
                    reports++
                    if (reports == LEFT_REPORTS_MS.size) leftReported += left
                    onProfileRemoved?.invoke()
                }
                if (left.size == gone.size || once || age > LEFT_WAIT_MS) { leftReported += left; break }
                delay(if (age < 10_000) 500 else 3_000)
            }
        }
    }

    private fun loadAll() {
        val t0 = System.nanoTime()
        if (_entries.value == null) { primeStarted.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS); labelCache.load() }
        val users = launcherApps.profiles
        val prev = perProfile
        // Profiles are read in parallel (the first one on this thread).
        val futures = users.drop(1).map { u -> pool.submit<Read> { readProfile(u, userManager.getSerialNumberForUser(u), prev) } }
        val reads = ArrayList<Read>()
        users.firstOrNull()?.let { reads.add(readProfile(it, userManager.getSerialNumberForUser(it), prev)) }
        futures.forEach { reads.add(try { it.get() } catch (e: Exception) { Read(-1, null) }) }
        val current = users.mapTo(HashSet()) { userManager.getSerialNumberForUser(it) }
        dev.cleanroom.launcher.Perf.span("profilesRead", t0)
        // Publishing runs on the IO thread, after the favorites and the other stores were read from disk (they are queued first).
        if (_entries.value == null) dev.cleanroom.launcher.DebugAids.loadDelay(context) // debug builds only
        publish(reads, current)
    }

    private fun publish(reads: List<Read>, current: Set<Long>) {
        val okSerials = HashSet<Long>()
        val next = HashMap(perProfile)
        for (r in reads) {
            if (r.list == null) continue // keep what we knew about this profile (spec 01 §6)
            next[r.serial] = r.list
            okSerials.add(r.serial)
        }
        next.keys.retainAll(current)
        perProfile = next
        val all = next.values.flatten()
        val keys = all.mapTo(HashSet()) { it.key }
        infos.keys.retainAll(keys)
        stampByKey.keys.retainAll(keys)
        val tr = System.nanoTime()
        val okNow = System.currentTimeMillis()
        // Favorites were read from disk long before this (first thing at start); wait for them if not.
        for (i in 0 until 100) { if (favorites.state.value != null) break; Thread.sleep(10) }
        goneLooks.here(all)
        favorites.reconcile(all, okSerials, okNow) { pkg, serial -> packageGone(pkg, serial) }
        dev.cleanroom.launcher.Perf.span("reconcile", tr)
        val pkgs = synchronized(touchedPkgs) { touchedPkgs.toList().also { touchedPkgs.clear() } }
        val availOnly = synchronized(touchedPkgs) { availPkgs.filter { it !in pkgs }.also { availPkgs.clear() } }
        val built = try { modelBuilder?.invoke(all) } catch (e: Exception) { null }
        scope.launch { // main thread: evict stale icons, then publish
            pkgs.forEach { onPackageTouched?.invoke(it, true) }
            availOnly.forEach { onPackageTouched?.invoke(it, false) }
            prebuilt = built?.let { Pair(all, it) }
            _entries.value = all
        }
        // The dot button's assignments are reconciled on the IO thread, after its store was read.
        scope.launch(io) { onReconciled?.invoke(all, okSerials, okNow, current) }
        // Everything that only writes to disk comes after the entries were handed over.
        installTimes.save()
        watchRemovedProfiles(current)
        saveWork()
        saveHome(all)
        if (reads.all { it.list != null }) labelCache.retainOnly(all.mapTo(HashSet()) { it.key.component })
        labelCache.save()
        if (iconSizePx > 0 && (pkgsTouchedOrFirst())) tidySoon()
    }

    private val snapshotFile = HomeSnapshot(java.io.File(filesDir, "home.bin"))
    private fun locales() = context.resources.configuration.locales.toLanguageTags()
    /** What [saveHome] wrote in an earlier process. IO thread. */
    fun readHome(): HomeSnapshot.Saved? = snapshotFile.read(locales())
    /** Keeps the favorites as they are now for the next start's first frame. IO thread. */
    private fun saveHome(all: List<AppEntry>) {
        val known = favorites.state.value?.mapTo(LinkedHashSet()) { it.key } ?: return
        val shown = all.filter { it.key in known }
        val stamps = HashMap<EntryKey, String>()
        for (e in shown) stampByKey[e.key]?.let { stamps[e.key] = it }
        snapshotFile.write(HomeSnapshot.Saved(known, shown, stamps), locales())
    }

    private var tidyJob: Job? = null
    /** The icon style of the theme's other variant, or null when it is the same (main thread). */
    var otherStyle: (() -> dev.cleanroom.launcher.icons.IconStyle?)? = null
    /**
     * A while after a load or a change of look, once: the favorites' icons are drawn for the theme's other variant too, so that a start
     * after the variant changed has them (011 A1, state 5c), and icon files nothing uses any more are deleted. Main thread or IO thread.
     */
    fun tidySoon() {
        scope.launch {
            tidyJob?.cancel()
            tidyJob = scope.launch {
                delay(TIDY_MS)
                val other = otherStyle?.invoke()
                val snap = HashMap(stampByKey)
                val favs = favorites.state.value.orEmpty().mapTo(HashSet()) { it.key }
                val list = _entries.value.orEmpty().filter { it.key in favs }
                kotlinx.coroutines.withContext(tidy) {
                    if (other != null) for (e in list) try { loadIcon(e, iconSizePx, given = other, keep = false) } catch (ex: Exception) { /* drawn when it is needed */ }
                    sweepIcons(iconSizePx, snap, other, list)
                }
            }
        }
    }
    private val tidy = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1)

    /** Set by Home: builds what it derives from the entries (the app-list model) so that it is ready when they are published. */
    @Volatile var modelBuilder: ((List<AppEntry>) -> Any?)? = null
    /** Result of [modelBuilder] for the list last published (main thread). */
    var prebuilt: Pair<List<AppEntry>, Any>? = null

    private var sweptOnce = false
    private fun pkgsTouchedOrFirst(): Boolean { val r = !sweptOnce || synchronized(touchedPkgs) { touchedPkgs.isNotEmpty() }; sweptOnce = true; return r }
    private val stampByKey = ConcurrentHashMap<EntryKey, String>()
    private val iconDir = java.io.File(cacheDir, "icon-cache")
    private val normMemo = ConcurrentHashMap<String, dev.cleanroom.launcher.text.NormalizedLabel>()

    /** Entries of one profile's query result. Labels come from the cache when the app's resources are unchanged. */
    private fun toEntries(list: List<LauncherActivityInfo>, serial: Long, isWork: Boolean, dimmed: Boolean): List<AppEntry> {
        val stamps = HashMap<String, String>()
        val out = ArrayList<AppEntry>(list.size)
        for (info in list) toEntry(info, serial, isWork, dimmed, stamps)?.let(out::add)
        return out
    }

    private fun stampOf(app: ApplicationInfo, stamps: MutableMap<String, String>): String =
        stamps.getOrPut(app.sourceDir ?: "") {
            val f = java.io.File(app.sourceDir ?: "")
            app.sourceDir + "|" + f.lastModified() + "|" + f.length() + "|" + (app.splitSourceDirs?.size ?: 0)
        }

    private val _quick = MutableStateFlow<List<AppEntry>?>(null)
    /** Entries of the stored favorites only, resolved with a few targeted queries so Home can draw before [entries]. */
    val quickFavorites: StateFlow<List<AppEntry>?> = _quick

    /**
     * Resolves just the favorites, from the first profile queries (shared with the full load: one query per profile instead of one
     * per favorite) so Home can draw before [entries]. IO thread.
     */
    fun loadQuick(favs: List<Fav>, saved: HomeSnapshot.Saved? = null) {
        dev.cleanroom.launcher.Perf.once("quickStart")
        if (saved != null && favs.all { it.key in saved.known }) { // task 011 A1: as they were at the last run, without asking anyone
            for ((k, st) in saved.stamps) stampByKey.putIfAbsent(k, st)
            _quick.value = saved.entries
            quickWasSaved = true
            return
        }
        val stamps = java.util.concurrent.ConcurrentHashMap<String, String>()
        // One query per distinct (profile, package), all at once on the pool threads.
        val jobs = ArrayList<java.util.concurrent.Future<List<AppEntry>>>()
        for ((serial, group) in favs.groupBy { it.key.serial }) {
            val user = try { userFor(serial) } catch (e: Exception) { null } ?: continue
            val isWork = user != Process.myUserHandle()
            val dimmed = try { userManager.isQuietModeEnabled(user) } catch (e: Exception) { false }
            val want = group.mapTo(HashSet()) { it.key.component }
            for (pkg in group.mapNotNull { ComponentName.unflattenFromString(it.key.component)?.packageName }.distinct()) {
                jobs.add(pool.submit<List<AppEntry>> {
                    try {
                        launcherApps.getActivityList(pkg, user).filter { it.componentName.flattenToString() in want }
                            .mapNotNull { toEntry(it, serial, isWork, dimmed, HashMap()) }
                    } catch (e: Exception) { emptyList() } // the full load decides
                })
            }
        }
        primeQueries() // queued behind the favorites' queries
        pool.execute { labelCache.load() }
        val out = ArrayList<AppEntry>()
        for (j in jobs) try { out.addAll(j.get()) } catch (e: Exception) { }
        scope.launch { if (_entries.value == null) _quick.value = out }
    }

    // The platform lists nothing for a paused profile, so work entries are remembered on disk (labels here, icons in
    // IconLoader) to keep them in the list, dimmed, even after a restart while the profile is paused (spec 01 §6).
    private val workFile = java.io.File(filesDir, "work-entries.tsv")
    private var savedWork = ""

    private fun saveWork() {
        val sb = StringBuilder()
        for ((serial, list) in perProfile) {
            if (serial == userManager.getSerialNumberForUser(Process.myUserHandle())) continue
            if (list.isEmpty() || list.first().dimmed) { // keep what an earlier run saved for paused/unavailable profiles
                continue
            }
            for (e in list) sb.append(serial).append('\t').append(e.key.component).append('\t')
                .append(e.label.replace('\t', ' ').replace('\n', ' ')).append('\t').append(e.firstInstallTime).append('\t')
                .append(if (e.canUninstall) 1 else 0).append('\t').append(e.category).append('\n')
        }
        // Merge with saved lines of profiles not (re)loaded now.
        val loaded = perProfile.entries.filter { it.value.isNotEmpty() && !it.value.first().dimmed }.map { it.key }.toSet()
        val old = try { if (workFile.exists()) workFile.readLines() else emptyList() } catch (e: Exception) { emptyList() }
        for (line in old) if (line.substringBefore('\t').toLongOrNull() !in loaded && line.isNotBlank()) sb.append(line).append('\n')
        val text = sb.toString()
        if (text == savedWork) return
        savedWork = text
        try { workFile.writeText(text) } catch (e: Exception) { /* best effort */ }
    }

    private fun readSavedWork(serial: Long): List<AppEntry> = try {
        if (!workFile.exists()) emptyList() else workFile.readLines().mapNotNull { line ->
            val w = WorkLine.parse(line)?.takeIf { it.serial == serial } ?: return@mapNotNull null
            val cn = ComponentName.unflattenFromString(w.component) ?: return@mapNotNull null
            AppEntry(EntryKey(w.component, serial), cn.packageName, w.label, true, installTimes.timeFor(serial, cn.packageName, 0L, false), true, w.canUninstall, normalizer.normalize(w.label), w.category)
        }
    } catch (e: Exception) { emptyList() }

    private val goneLooks = GoneLooks(GONE_AGAIN_MS)
    /**
     * True only when the package is definitely not installed in that (unlocked, running) profile. What was remembered of it is deleted for
     * good then, so one look isn't enough: a moment during an update could look the same (answer 021). A second look follows by itself.
     */
    fun packageGone(pkg: String, serial: Long): Boolean {
        val user = userManager.getUserForSerialNumber(serial) ?: return false
        if (!userManager.isUserUnlocked(user) || userManager.isQuietModeEnabled(user)) return false
        val sure = goneLooks.look(pkg, serial, notInstalled(pkg, user), android.os.SystemClock.elapsedRealtime())
        if (sure == null) scope.launch { delay(GONE_AGAIN_MS + 50); reload() }
        return sure == true
    }

    /** The system says [pkg] is not installed for [user]. Packages it keeps out of reach (disabled, unmounted storage) are still installed. */
    private fun notInstalled(pkg: String, user: UserHandle): Boolean = try {
        val app = launcherApps.getApplicationInfo(pkg, android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES, user)
        app.flags and ApplicationInfo.FLAG_INSTALLED == 0
    } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
        true
    } catch (e: Exception) {
        false
    }

    private fun toEntry(
        info: LauncherActivityInfo, serial: Long, isWork: Boolean, dimmed: Boolean,
        stamps: MutableMap<String, String>,
    ): AppEntry? {
        val app = info.applicationInfo
        // A paused work profile suspends its apps; those stay listed (dimmed). Otherwise suspended apps are hidden.
        if (!dimmed && app.flags and ApplicationInfo.FLAG_SUSPENDED != 0) return null
        if (!app.enabled) return null
        val cn = info.componentName
        if (cn.packageName == context.packageName && cn.className == HomeActivity::class.java.name) return null
        val flat = cn.flattenToString()
        val key = EntryKey(flat, serial)
        infos[key] = info
        val stamp = stampOf(app, stamps)
        stampByKey[key] = stamp
        val cached = labelCache.get(flat, stamp)
        val label = cached?.label ?: (info.label?.clipped(Clip.LABEL).orEmpty().ifBlank { cn.packageName })
        val norm = cached?.norm ?: normMemo.getOrPut(label) { normalizer.normalize(label) }
        if (cached?.norm == null) labelCache.put(flat, stamp, label, norm)
        val time = installTimes.timeFor(serial, cn.packageName, info.firstInstallTime, !isWork)
        return AppEntry(key, cn.packageName, label, isWork, time, dimmed, canUninstall = app.flags and ApplicationInfo.FLAG_SYSTEM == 0, norm = norm, category = app.category)
    }

    /**
     * Resolves one assigned activity without waiting for the full load (dot button, spec 05 §1/§5): a targeted
     * launcher-apps query for its package and profile, or, for a paused profile that lists nothing, the entry
     * remembered on disk. Any thread; null if the app is not there.
     */
    fun resolveDirect(component: String, serial: Long): AppEntry? = try {
        val user = userFor(serial)
        val cn = ComponentName.unflattenFromString(component)
        if (user == null || cn == null) null else {
            val isWork = user != Process.myUserHandle()
            val dimmed = userManager.isQuietModeEnabled(user)
            val live = if (userManager.isUserUnlocked(user) || dimmed) {
                try { launcherApps.getActivityList(cn.packageName, user).firstOrNull { it.componentName == cn } } catch (e: Exception) { null }
            } else null
            if (live != null) directEntry(live, serial, isWork, dimmed)
            else if (isWork) readSavedWork(serial).firstOrNull { it.key.component == component }?.withDimmed(dimmed) else null
        }
    } catch (e: Exception) { null }

    /** The first launcher activity of [pkg] in the profile, resolved directly (icon host of a shortcut assignment). */
    fun resolveHostDirect(pkg: String, serial: Long): AppEntry? = try {
        val user = userFor(serial)
        if (user == null) null else {
            val isWork = user != Process.myUserHandle()
            launcherApps.getActivityList(pkg, user).firstOrNull()?.let { directEntry(it, serial, isWork, userManager.isQuietModeEnabled(user)) }
        }
    } catch (e: Exception) { null }

    /** Like [toEntry], without the caches of a full load. */
    private fun directEntry(info: LauncherActivityInfo, serial: Long, isWork: Boolean, dimmed: Boolean): AppEntry? {
        val app = info.applicationInfo
        if (!dimmed && app.flags and ApplicationInfo.FLAG_SUSPENDED != 0) return null
        if (!app.enabled) return null
        val cn = info.componentName
        val key = EntryKey(cn.flattenToString(), serial)
        infos.putIfAbsent(key, info)
        val label = info.label?.clipped(Clip.LABEL).orEmpty().ifBlank { cn.packageName }
        return AppEntry(key, cn.packageName, label, isWork, installTimes.timeFor(serial, cn.packageName, info.firstInstallTime, !isWork), dimmed,
            canUninstall = app.flags and ApplicationInfo.FLAG_SYSTEM == 0, norm = normalizer.normalize(label), category = app.category)
    }

    fun userFor(serial: Long): UserHandle? = userManager.getUserForSerialNumber(serial)

    fun launch(e: AppEntry, bounds: Rect?, options: Bundle?): Boolean = try {
        val user = userFor(e.key.serial) ?: throw IllegalStateException("no user")
        launcherApps.startMainActivity(ComponentName.unflattenFromString(e.key.component), user, bounds, options)
        true
    } catch (ex: Exception) {
        reload()
        false
    }

    fun showDetails(e: AppEntry, bounds: Rect?, options: Bundle?): Boolean = try {
        val user = userFor(e.key.serial) ?: throw IllegalStateException("no user")
        launcherApps.startAppDetailsActivity(ComponentName.unflattenFromString(e.key.component), user, bounds, options)
        true
    } catch (ex: Exception) {
        reload()
        false
    }

    /** Name of the persisted icon of [key]: changes with the app's resources (stamp) and the bitmap size, so a stale file is never read. */
    private fun iconFile(key: EntryKey, stamp: String, sizePx: Int): java.io.File {
        // 64-bit FNV-1a of the id, stamp and size: a name that changes with any of them.
        var h = -0x340d631b7bdddcdbL
        for (c in key.id) { h = (h xor c.code.toLong()) * 0x100000001b3L }
        for (c in stamp) { h = (h xor c.code.toLong()) * 0x100000001b3L }
        h = (h xor sizePx.toLong()) * 0x100000001b3L
        return java.io.File(iconDir, java.lang.Long.toHexString(h) + ".png")
    }

    /** Deletes persisted icons that no entry can use any more. IO thread; cheap enough to run after each load that changed something. */
    private fun sweepIcons(sizePx: Int, stamps: Map<EntryKey, String>, other: dev.cleanroom.launcher.icons.IconStyle?, favs: List<AppEntry>) {
        val files = iconDir.listFiles() ?: return
        val keep = HashSet<String>()
        for ((k, st) in stamps) keep.add(iconFile(k, st + iconStyleKey(k, false), sizePx).name)
        if (other != null) for (e in favs) stamps[e.key]?.let { keep.add(iconFile(e.key, it + givenKey(e.key, other), sizePx).name) }
        for (f in files) if (f.name !in keep) f.delete()
    }

    var iconSizePx = 0

    /**
     * Task 010: the key of the icon style for one component ("" with System icons, so the cache files keep their names) and
     * the styled icon (pack icon or the uncovered-apps treatment; null = the system icon). Set by LauncherApp.
     */
    @Volatile var iconStyleKey: (EntryKey, Boolean) -> String = { _, _ -> "" }
    /** Whether the chosen pack's rows for a component have been read (a system icon may then be saved as that pack's look of the app). */
    @Volatile var uncoveredKnown: (String) -> Boolean = { true }
    @Volatile var givenKey: (EntryKey, dev.cleanroom.launcher.icons.IconStyle) -> String = { _, _ -> "" }
    @Volatile var styledIcon: ((AppEntry, LauncherActivityInfo?, UserHandle?, Int, Boolean, dev.cleanroom.launcher.icons.IconStyle?) -> dev.cleanroom.launcher.icons.PackIconSource.Styled?)? = null

    /**
     * Badged icon (work badge for work entries) drawn into a bitmap, in the current icon style unless [styled] is false (the
     * system's own icon, for the dot button's gesture previews). [bare]: without a plate (task 015 A2, the dot button's icon). An
     * icon for a sticky note is smaller and has no badge: [workBadge] is drawn upright on top. Call off the main thread.
     * [given]: in this style instead of the current one; [keep] false: only its file is wanted, null when it is there already.
     */
    fun loadIcon(e: AppEntry, sizePx: Int, styled: Boolean = true, bare: Boolean = false, given: dev.cleanroom.launcher.icons.IconStyle? = null, keep: Boolean = true): Bitmap? {
        fun key() = if (given != null) givenKey(e.key, given) else iconStyleKey(e.key, bare)
        val sk = if (styled) key() else ""
        val note = sk.endsWith(dev.cleanroom.launcher.icons.IconStyle.NOTE)
        // The system's icon of a work app, remembered for a paused profile (in every icon style: pack icons are drawn anew).
        val file = if (e.isWork) java.io.File(java.io.File(cacheDir, "work-icons"), e.key.id.replace('/', '_') + ".png") else null
        // The same without the badge, which a sticky note needs apart.
        val plain = file?.let { java.io.File(it.path.removeSuffix(".png") + "~plain.png") }
        val stamp = stampByKey[e.key]
        val cf = if (stamp != null) iconFile(e.key, stamp + sk, sizePx) else null
        if (cf != null && cf.exists()) { if (!keep) return null; IconFiles.read(cf)?.let { return it } }
        val info = infos[e.key] ?: if (_entries.value == null) askInfo(e.key) else null
        if (sk.isNotEmpty()) {
            val drawn = try { styledIcon?.invoke(e, info, if (e.isWork) userFor(e.key.serial) else null, sizePx, bare, given) } catch (ex: Exception) { null }
            if (drawn != null) {
                // Saved under the style it was really drawn in, which may have changed since [sk] was read.
                val target = if (stamp != null && info != null && drawn.key != null) iconFile(e.key, stamp + drawn.key, sizePx) else null
                if (target != null) IconFiles.write(target, drawn.bitmap)
                return drawn.bitmap
            }
        }
        val d = info?.getBadgedIcon(0)
        if (d == null) { // paused profile: use the icon remembered from an earlier run
            val kept = (if (note) plain?.takeIf { it.exists() } ?: file else file)?.takeIf { it.exists() }?.let { IconFiles.read(it) } ?: return null
            return if (note) onNote(android.graphics.drawable.BitmapDrawable(context.resources, kept), sizePx) else kept
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, sizePx, sizePx)
        d.draw(Canvas(bmp))
        if (file != null && plain != null) {
            IconFiles.write(file, bmp)
            info.getIcon(0)?.let { i -> val b = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888); i.setBounds(0, 0, sizePx, sizePx); i.draw(Canvas(b)); IconFiles.write(plain, b) }
        }
        val shown = if (note) onNote(info.getIcon(0) ?: d, sizePx) else bmp
        // Under a pack's key only while that is still the style and the pack's rows are known (else a covered app could stay uncovered).
        val save = cf?.takeIf { sk.isEmpty() || (sk == key() && uncoveredKnown(e.key.component)) }
        if (save != null) IconFiles.write(save, shown)
        return shown
    }

    /** Task 027: the app's own icon without the work badge, as sharp as the app has it; of a paused profile the one remembered. Off the main thread. */
    fun plainIcon(e: AppEntry, sizePx: Int): Bitmap? {
        val kept = if (e.isWork) java.io.File(java.io.File(cacheDir, "work-icons"), e.key.id.replace('/', '_') + "~plain.png") else null
        val d = infoOf(e.key)?.getIcon(android.util.DisplayMetrics.DENSITY_XXXHIGH)
        if (d == null) return kept?.takeIf { it.exists() }?.let { IconFiles.read(it) }
        if (kept != null && !kept.exists()) loadIcon(e, sizePx, styled = false) // keeps it for when the profile is paused
        val b = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, sizePx, sizePx); d.draw(Canvas(b))
        return b
    }
    /** The platform's record of an app, asked for if the list hasn't been read. */
    fun infoOf(key: EntryKey): LauncherActivityInfo? = infos[key] ?: if (_entries.value == null) askInfo(key) else null
    /** What an icon of [key] depends on besides its style: it changes with the app's resources. Null: not known now. */
    fun stampOf(key: EntryKey): String? = stampByKey[key]

    /** The platform's record of one activity while the list has not been read (a start with the favorites of the last run, but not all their icons). */
    private fun askInfo(key: EntryKey): LauncherActivityInfo? = try {
        val cn = ComponentName.unflattenFromString(key.component); val user = userFor(key.serial)
        if (cn == null || user == null) null else launcherApps.getActivityList(cn.packageName, user).firstOrNull { it.componentName == cn }?.also { infos.putIfAbsent(key, it) }
    } catch (ex: Exception) { null }

    /** Task 015 A1: a full-color icon at its size on a note. */
    fun onNote(d: android.graphics.drawable.Drawable, sizePx: Int): Bitmap {
        val b = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val w = Math.round(sizePx * dev.cleanroom.launcher.theme.Plates.FULL_ON_NOTE); val off = (sizePx - w) / 2
        d.setBounds(off, off, off + w, off + w); d.draw(Canvas(b))
        return b
    }

    private val badges = java.util.concurrent.ConcurrentHashMap<Long, Bitmap>()
    /** The system's work badge alone, as it sits on an icon of [sizePx]. */
    fun workBadge(serial: Long, sizePx: Int): Bitmap? = badges[serial] ?: userFor(serial)?.let { u ->
        val empty = android.graphics.drawable.BitmapDrawable(context.resources, Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888))
        val b = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        try { context.packageManager.getUserBadgedIcon(empty, u).apply { setBounds(0, 0, sizePx, sizePx); draw(Canvas(b)) } } catch (e: Exception) { return null }
        b.also { badges[serial] = it }
    }

    private companion object {
        /** When a profile's leaving is reported, counted from its first absence. */
        val LEFT_REPORTS_MS = longArrayOf(0, 2_500, 8_000)
        /** How long the end of a removal is waited for; after that each reload looks once. */
        const val LEFT_WAIT_MS = 180_000L
        const val TIDY_MS = 4_000L
        const val GONE_AGAIN_MS = 1_000L
    }
}
