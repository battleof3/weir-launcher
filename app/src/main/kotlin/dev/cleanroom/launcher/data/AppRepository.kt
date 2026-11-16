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

    private val _entries = MutableStateFlow<List<AppEntry>?>(null)
    /** null until the first load finished. */
    val entries: StateFlow<List<AppEntry>?> = _entries

    /** Called (on the main thread) when a package's icon/label may have changed. */
    var onPackageTouched: ((String) -> Unit)? = null

    /** Called on the IO thread after each reload, with the entries, the profiles read successfully and the time (spec 05 §10). */
    var onReconciled: ((List<AppEntry>, Set<Long>, Long) -> Unit)? = null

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
                if (intent.action == Intent.ACTION_LOCALE_CHANGED) onPackageTouched?.invoke("*")
                reload()
            }
        }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        reload(immediate = true)
    }

    private fun touched(pkg: String) { onPackageTouched?.invoke(pkg); reload() }
    private fun touchedAll(pkgs: Array<out String>) { pkgs.forEach { onPackageTouched?.invoke(it) }; reload() }

    /** Debounced full reload (cheap: one launcher-apps query per profile). */
    fun reload(immediate: Boolean = false) {
        reloadJob?.cancel()
        reloadJob = scope.launch(io) {
            if (!immediate) delay(120)
            loadAll()
        }
    }

    private fun loadAll() {
        val okSerials = HashSet<Long>()
        val current = HashSet<Long>()
        for (user in launcherApps.profiles) {
            val serial = userManager.getSerialNumberForUser(user)
            current.add(serial)
            try {
                if (!userManager.isUserUnlocked(user)) {
                    perProfile[serial] = emptyList() // temporarily unavailable
                    okSerials.add(serial)
                    continue
                }
                val dimmed = userManager.isQuietModeEnabled(user)
                val isWork = user != Process.myUserHandle()
                val list = launcherApps.getActivityList(null, user).mapNotNull { info -> toEntry(info, serial, isWork, dimmed) }
                perProfile[serial] = list
                okSerials.add(serial)
            } catch (e: Exception) {
                // Keep what we knew about this profile (spec 01 §6).
            }
        }
        perProfile.keys.retainAll(current)
        val all = perProfile.values.flatten()
        infos.keys.retainAll(all.mapTo(HashSet()) { it.key })
        favourites.reconcile(all, okSerials, System.currentTimeMillis()) { pkg, serial -> packageGone(pkg, serial) }
        onReconciled?.invoke(all, okSerials, System.currentTimeMillis())
        _entries.value = all
    }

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
        if (app.flags and ApplicationInfo.FLAG_SUSPENDED != 0) return null
        if (!app.enabled) return null
        val cn = info.componentName
        if (cn.packageName == context.packageName && cn.className == HomeActivity::class.java.name) return null
        val key = EntryKey(cn.flattenToString(), serial)
        infos[key] = info
        val label = info.label?.toString().orEmpty().ifBlank { cn.packageName }
        return AppEntry(
            key, cn.packageName, label, isWork, info.firstInstallTime, dimmed,
            canUninstall = app.flags and ApplicationInfo.FLAG_SYSTEM == 0,
            norm = normalizer.normalize(label),
        )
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
        val info = infos[e.key] ?: return null
        val d = info.getBadgedIcon(0) ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, sizePx, sizePx)
        d.draw(Canvas(bmp))
        return bmp
    }
}
