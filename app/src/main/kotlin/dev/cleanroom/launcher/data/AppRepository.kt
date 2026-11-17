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
import dev.cleanroom.launcher.text.LabelNormalizer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    private val favourites: FavouritesStore,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    // Touched only from the IO thread.
    private val perProfile = HashMap<Long, List<AppEntry>>()
    private val infos = ConcurrentHashMap<EntryKey, LauncherActivityInfo>()
    private var reloadJob: Job? = null
    private val firstSeen = FirstSeenStore(java.io.File(context.filesDir, "work-first-seen.tsv"))

    private val _entries = MutableStateFlow<List<AppEntry>?>(null)
    /** null until the first load finished. */
    val entries: StateFlow<List<AppEntry>?> = _entries

    /** Called (on the main thread) when a package's icon/label may have changed. */
    var onPackageTouched: ((String) -> Unit)? = null

    /** Called on the IO thread after each reload, with the entries, the profiles read successfully and the time (spec 05 §10). */
    var onReconciled: ((List<AppEntry>, Set<Long>, Long, Set<Long>) -> Unit)? = null

    /** Platform activity record for an entry (icon layers for the dot button). */
    fun infoFor(key: EntryKey): LauncherActivityInfo? = infos[key]

    fun start() {
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                // An update may also report a removal; only forget the favourite if the app is really gone.
                val serial = userManager.getSerialNumberForUser(user)
                scope.launch(io) {
                    delay(2500)
                    val gone = try { launcherApps.getActivityList(packageName, user).isEmpty() } catch (e: Exception) { false }
                    if (gone) favourites.removePackage(packageName, serial)
                }
                touched(packageName)
            }
            override fun onPackageAdded(packageName: String, user: UserHandle) = touched(packageName)
            override fun onPackageChanged(packageName: String, user: UserHandle) = touched(packageName)
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = touchedAll(packageNames)
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = touchedAll(packageNames)
            override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) = touchedAll(packageNames)
            override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) = touchedAll(packageNames)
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
                if (intent.action == Intent.ACTION_LOCALE_CHANGED) synchronized(touchedPkgs) { touchedPkgs.add("*") }
                reload()
            }
        }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        reload(immediate = true)
    }

    // Icon-cache invalidations are applied together with the next published list, so rows never reload a stale icon
    // from the previous platform snapshot (and never stay on a placeholder afterwards).
    private val touchedPkgs = HashSet<String>()
    private fun touched(pkg: String) { synchronized(touchedPkgs) { touchedPkgs.add(pkg) }; reload() }
    private fun touchedAll(pkgs: Array<out String>) { synchronized(touchedPkgs) { touchedPkgs.addAll(pkgs) }; reload() }

    /** Debounced full reload (cheap: one launcher-apps query per profile). */
    fun reload(immediate: Boolean = false) {
        reloadJob?.cancel()
        reloadJob = scope.launch(io) {
            if (!immediate) delay(120)
            loadAll()
        }
    }

    private fun loadAll() {
        val t0 = System.nanoTime()
        val okSerials = HashSet<Long>()
        val current = HashSet<Long>()
        for (user in launcherApps.profiles) {
            val serial = userManager.getSerialNumberForUser(user)
            current.add(serial)
            try {
                val dimmed = userManager.isQuietModeEnabled(user)
                val isWork = user != Process.myUserHandle()
                if (dimmed) {
                    // Paused profile: entries stay (dimmed). Use the live list when the platform still gives one,
                    // otherwise the last known entries (spec 01 §6).
                    val live = try { launcherApps.getActivityList(null, user) } catch (e: Exception) { emptyList() }
                    perProfile[serial] =
                        if (live.isNotEmpty()) live.mapNotNull { toEntry(it, serial, isWork, true) }
                        else (perProfile[serial] ?: readSavedWork(serial)).map { it.withDimmed(true) }
                    okSerials.add(serial)
                    continue
                }
                if (!userManager.isUserUnlocked(user)) {
                    perProfile[serial] = emptyList() // temporarily unavailable
                    okSerials.add(serial)
                    continue
                }
                val tq = System.nanoTime()
                val infosList = launcherApps.getActivityList(null, user)
                dev.cleanroom.launcher.Perf.span("query$serial", tq)
                val tm = System.nanoTime()
                val list = infosList.mapNotNull { info -> toEntry(info, serial, isWork, false) }
                dev.cleanroom.launcher.Perf.span("toEntries$serial", tm)
                perProfile[serial] = list
                if (isWork) firstSeen.retainOnly(serial, list.mapTo(HashSet()) { serial.toString() + "|" + it.key.component })
                okSerials.add(serial)
            } catch (e: Exception) {
                // Keep what we knew about this profile (spec 01 §6).
            }
        }
        perProfile.keys.retainAll(current)
        firstSeen.save()
        saveWork()
        val all = perProfile.values.flatten()
        infos.keys.retainAll(all.mapTo(HashSet()) { it.key })
        dev.cleanroom.launcher.Perf.span("profilesRead", t0)
        dev.cleanroom.launcher.Perf.span("labels", System.nanoTime() - labelNs)
        dev.cleanroom.launcher.Perf.span("normalize", System.nanoTime() - normNs)
        val tr = System.nanoTime()
        favourites.reconcile(all, okSerials, System.currentTimeMillis()) { pkg, serial -> packageGone(pkg, serial) }
        onReconciled?.invoke(all, okSerials, System.currentTimeMillis(), current)
        dev.cleanroom.launcher.Perf.span("reconcile", tr)
        val pkgs = synchronized(touchedPkgs) { touchedPkgs.toList().also { touchedPkgs.clear() } }
        scope.launch { // main thread: evict stale icons, then publish
            pkgs.forEach { onPackageTouched?.invoke(it) }
            _entries.value = all
        }
    }

    private val _quick = MutableStateFlow<List<AppEntry>?>(null)
    /** Entries of the stored favourites only, resolved with a few targeted queries so Home can draw before [entries]. */
    val quickFavourites: StateFlow<List<AppEntry>?> = _quick

    /** Resolves just the favourites' packages (one query each); cheap compared to the full load. IO thread. */
    fun loadQuick(favs: List<Fav>) {
        val out = ArrayList<AppEntry>()
        for (f in favs) {
            try {
                val user = userFor(f.key.serial) ?: continue
                val isWork = user != Process.myUserHandle()
                val dimmed = userManager.isQuietModeEnabled(user)
                val cn = ComponentName.unflattenFromString(f.key.component) ?: continue
                launcherApps.getActivityList(cn.packageName, user).firstOrNull { it.componentName == cn }
                    ?.let { toEntry(it, f.key.serial, isWork, dimmed) }?.let(out::add)
            } catch (e: Exception) { /* the full load decides */ }
        }
        scope.launch { if (_entries.value == null) _quick.value = out }
    }

    // The platform lists nothing for a paused profile, so work entries are remembered on disk (labels here, icons in
    // IconLoader) to keep them in the list, dimmed, even after a restart while the profile is paused (spec 01 §6).
    private val workFile = java.io.File(context.filesDir, "work-entries.tsv")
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
                .append(if (e.canUninstall) 1 else 0).append('\n')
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
            val p = line.split('\t')
            if (p.size < 5 || p[0].toLongOrNull() != serial) return@mapNotNull null
            val cn = ComponentName.unflattenFromString(p[1]) ?: return@mapNotNull null
            AppEntry(EntryKey(p[1], serial), cn.packageName, p[2], true, p[3].toLongOrNull() ?: 0L, true, p[4] == "1", normalizer.normalize(p[2]))
        }
    } catch (e: Exception) { emptyList() }

    /** True only when the package is definitely not installed in that (unlocked, running) profile. */
    fun packageGone(pkg: String, serial: Long): Boolean {
        val user = userManager.getUserForSerialNumber(serial) ?: return false
        if (!userManager.isUserUnlocked(user) || userManager.isQuietModeEnabled(user)) return false
        return try {
            launcherApps.getApplicationInfo(pkg, 0, user)
            false
        } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun toEntry(info: LauncherActivityInfo, serial: Long, isWork: Boolean, dimmed: Boolean): AppEntry? {
        val app = info.applicationInfo
        // A paused work profile suspends its apps; those stay listed (dimmed). Otherwise suspended apps are hidden.
        if (!dimmed && app.flags and ApplicationInfo.FLAG_SUSPENDED != 0) return null
        if (!app.enabled) return null
        val cn = info.componentName
        if (cn.packageName == context.packageName && cn.className == HomeActivity::class.java.name) return null
        val key = EntryKey(cn.flattenToString(), serial)
        infos[key] = info
        val tl = System.nanoTime()
        val label = info.label?.toString().orEmpty().ifBlank { cn.packageName }
        labelNs += System.nanoTime() - tl
        val tn = System.nanoTime()
        val norm = normalizer.normalize(label)
        normNs += System.nanoTime() - tn
        return AppEntry(
            key, cn.packageName, label, isWork,
            // Work copies: the platform value is the personal copy's (see FirstSeenStore); personal ones are exact.
            if (isWork) firstSeen.timeFor(serial.toString() + "|" + cn.flattenToString(), System.currentTimeMillis()) else info.firstInstallTime,
            dimmed,
            canUninstall = app.flags and ApplicationInfo.FLAG_SYSTEM == 0,
            norm = norm,
        )
    }

    private var labelNs = 0L
    private var normNs = 0L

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

    /** Like [toEntry] but without touching the list's first-seen bookkeeping (work copies get the platform time). */
    private fun directEntry(info: LauncherActivityInfo, serial: Long, isWork: Boolean, dimmed: Boolean): AppEntry? {
        val app = info.applicationInfo
        if (!dimmed && app.flags and ApplicationInfo.FLAG_SUSPENDED != 0) return null
        if (!app.enabled) return null
        val cn = info.componentName
        val key = EntryKey(cn.flattenToString(), serial)
        infos.putIfAbsent(key, info)
        val label = info.label?.toString().orEmpty().ifBlank { cn.packageName }
        return AppEntry(key, cn.packageName, label, isWork, info.firstInstallTime, dimmed,
            canUninstall = app.flags and ApplicationInfo.FLAG_SYSTEM == 0, norm = normalizer.normalize(label))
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

    /** Badged icon (work badge for work entries) drawn into a bitmap. Call off the main thread. */
    fun loadIcon(e: AppEntry, sizePx: Int): Bitmap? {
        val file = if (e.isWork) java.io.File(java.io.File(context.cacheDir, "work-icons"), e.key.id.replace('/', '_') + ".png") else null
        val info = infos[e.key]
        val d = info?.getBadgedIcon(0)
        if (d == null) { // paused profile: use the icon remembered from an earlier run
            return file?.takeIf { it.exists() }?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, sizePx, sizePx)
        d.draw(Canvas(bmp))
        if (file != null) try {
            file.parentFile?.mkdirs()
            java.io.FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (ex: Exception) { /* best effort */ }
        return bmp
    }
}
