package dev.cleanroom.launcher.icons

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.net.Identity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Task 010 D: downloads and installs the four Arcticons variants (A2) from the latest GitHub release, and nothing else.
 *
 * The transfer runs on one thread of the launcher's own process (DECISIONS): it keeps going while settings is left or Home is
 * shown, for as long as the system keeps the process; the partial file and a small record survive the process, and the next
 * visit to the Icons screen (or "Continue") goes on from the last byte with a range request. Nothing runs once the download
 * has finished, failed or been canceled. Every file passes D3 before the platform's package installer session sees it.
 */
class ArcticonsInstaller(private val app: LauncherApp) : PackInstaller {
    private val prefs = app.getSharedPreferences("pack_installer", Context.MODE_PRIVATE)
    private val dir = File(app.cacheDir, "packdl")
    private val recordFile = File(dir, "job.json")
    private val _listing = MutableStateFlow<ListingState>(ListingState.Idle)
    override val listing: StateFlow<ListingState> = _listing
    private val _job = MutableStateFlow<InstallJob?>(null)
    override val job: StateFlow<InstallJob?> = _job
    private val _events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<InstallEvent> = _events
    private val lock = Object()
    @Volatile private var listingThread: Thread? = null
    @Volatile private var transfer: Thread? = null
    @Volatile private var cancelRequested = false
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** The job being worked on (also stored in [recordFile], so a download continues after the process ended). */
    private data class Record(val key: String, val pkg: String, val name: String, val size: Long, val url: String, val sha256: String,
                              val version: String, val update: Boolean, val standIn: String?) {
        fun encode(): String = JSONObject().put("key", key).put("pkg", pkg).put("name", name).put("size", size).put("url", url)
            .put("sha256", sha256).put("version", version).put("update", update).put("standIn", standIn ?: "").toString()
        companion object {
            fun decode(s: String): Record? = try {
                val o = JSONObject(s)
                Record(o.getString("key"), o.getString("pkg"), o.getString("name"), o.getLong("size"), o.getString("url"), o.getString("sha256"),
                    o.getString("version"), o.getBoolean("update"), o.optString("standIn", "").ifEmpty { null })
            } catch (e: Exception) { null }
        }
    }
    @Volatile private var record: Record? = null

    init {
        // A download interrupted by the end of the process: shown as stopped, continued on the Icons screen (D4).
        Thread({
            val r = try { if (recordFile.exists()) Record.decode(recordFile.readText()) else null } catch (e: Exception) { null }
            val part = r?.let { partFile(it) }
            if (r != null && part != null && part.exists() && r.standIn == IconDebug.standIn()) {
                record = r; _job.value = InstallJob.Paused(r.key, part.length(), r.size)
            } else { dir.deleteRecursively() }
        }, "pack-installer-init").apply { priority = Thread.MIN_PRIORITY }.start()
        // Install results arrive as a broadcast to this process only (the session's status receiver).
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { onInstallStatus(i) }
        }, IntentFilter(ACTION_STATUS), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun variants(): List<Variant> = if (IconDebug.standIn() != null) Families.TEST else Families.ARCTICONS

    private fun partFile(r: Record) = File(dir, r.name + ".part")

    // ------------------------------------------------------------------ the listing (D2)

    override fun readListing() { readListing(background = false) }

    private fun readListing(background: Boolean, then: ((Listing?) -> Unit)? = null) {
        synchronized(lock) {
            if (listingThread != null) return // one request at a time, never in a loop
            if (!background || _listing.value !is ListingState.Ready) _listing.value = ListingState.Loading
            val standIn = IconDebug.standIn()
            listingThread = Thread({
                val l = try {
                    val (code, body) = getText(ReleaseRules.listingUrl(standIn), standIn)
                    if (code == 200) ReleaseRules.parse(body, variants().map { it.key }, standIn) else { Log.i(TAG, "listing answered $code"); null }
                } catch (e: Exception) { Log.i(TAG, "listing failed: $e"); null }
                synchronized(lock) { listingThread = null }
                if (l != null) {
                    prefs.edit().putString(K_LISTING_VERSION, l.version).putString(K_LISTING_FOR, standIn ?: "").apply()
                    _listing.value = ListingState.Ready(l)
                    noticeUpdates(l)
                } else if (!background || _listing.value !is ListingState.Ready) _listing.value = ListingState.Failed
                then?.invoke(l)
            }, "pack-listing").apply { start() }
        }
    }

    /** D5: one message per newer version, the next time settings are opened. */
    private fun noticeUpdates(l: Listing) {
        val v = variants().firstOrNull { updateFor(it, l.version) } ?: return
        val stamp = l.version + "|" + v.pkg
        if (prefs.getString(K_NOTIFIED, null) == stamp) return
        prefs.edit().putString(K_NOTIFIED, stamp).apply()
        main.post { if (app.iconPacks.ready) app.iconPacks.addNotice(IconNotice(IconNotice.Kind.UPDATE, IconPacks.label(app, v.pkg))) }
    }

    /** A GET with redirects followed by hand, each hop checked against D2's hosts. Returns the code and the body. */
    private fun getText(url: String, standIn: String?): Pair<Int, String> {
        val c = open(url, standIn, accept = "application/vnd.github+json", from = 0)
        try {
            val code = c.responseCode
            val body = (if (code >= 400) c.errorStream else c.inputStream)?.use { s -> String(readLimited(s, 2 shl 20), Charsets.UTF_8) } ?: ""
            return code to body
        } finally { c.disconnect() }
    }

    private fun readLimited(s: java.io.InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16384)
        while (true) { val n = s.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > max) throw IOException("answer too large") }
        return out.toByteArray()
    }

    /** Opens [url] (following up to five redirects within the allowed hosts); the connection is connected and has a response. */
    private fun open(url: String, standIn: String?, accept: String, from: Long): HttpURLConnection {
        var u = url
        repeat(6) {
            if (!ReleaseRules.allowed(u, standIn)) throw IOException("address not allowed: $u")
            Log.i(TAG, "request $u" + if (from > 0) " from $from" else "")
            val c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = 15_000; c.readTimeout = 20_000
            // D2: a User-Agent that names the app and nothing about the user or the device; no cookies, no other identifiers.
            c.setRequestProperty("User-Agent", Identity.USER_AGENT)
            c.setRequestProperty("Accept", accept)
            if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location"); c.disconnect()
                if (loc.isNullOrEmpty()) throw IOException("redirect without address")
                u = URL(URL(u), loc).toString()
            } else return c
        }
        throw IOException("too many redirects")
    }

    // ------------------------------------------------------------------ installed variants (D5)

    private fun info(pkg: String, flags: Int = 0): PackageInfo? = try { app.packageManager.getPackageInfo(pkg, flags) } catch (e: Exception) { null }

    @Suppress("DEPRECATION")
    private fun certs(pi: PackageInfo?): Set<String> {
        if (pi == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val si = pi.signingInfo ?: return emptySet()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else pi.signatures
        return sigs.orEmpty().map { sha256(it.toByteArray()) }.toSet()
    }

    @Suppress("DEPRECATION")
    private val certFlags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    override fun updatable(pkg: String): Boolean = certs(info(pkg, certFlags)).any { it in Pins.accepted }
    override fun storeSigned(pkg: String): Boolean { val c = certs(info(pkg, certFlags)); return c.isNotEmpty() && c.none { it in Pins.accepted } }

    private fun updateFor(v: Variant, version: String): Boolean {
        val pi = info(v.pkg) ?: return false
        return updatable(v.pkg) && ReleaseRules.compareVersions(version, pi.versionName ?: "0") > 0
    }

    override fun updateFor(v: Variant): ReleaseAsset? {
        val l = (_listing.value as? ListingState.Ready)?.listing ?: return null
        val a = l.assets[v.key] ?: return null
        return if (updateFor(v, l.version)) a else null
    }

    override fun anyUpdateKnown(): Boolean {
        val l = (_listing.value as? ListingState.Ready)?.listing
        val version = l?.version ?: prefs.getString(K_LISTING_VERSION, null)?.takeIf { prefs.getString(K_LISTING_FOR, "") == (IconDebug.standIn() ?: "") } ?: return false
        return variants().any { updateFor(it, version) }
    }

    // ------------------------------------------------------------------ the weekly check (D5)

    override fun onHomeResumed() {
        val packs = app.iconPacks
        if (!packs.ready || !packs.settings.current.checkUpdates || _job.value != null) return
        Thread({
            val anyUpdatable = variants().any { info(it.pkg) != null && updatable(it.pkg) }
            val interval = IconDebug.checkIntervalOverride().takeIf { it > 0 } ?: ReleaseRules.WEEK_MS
            val now = System.currentTimeMillis()
            if (!ReleaseRules.weeklyCheckDue(true, anyUpdatable, isMetered(), connected(), now, prefs.getLong(K_LAST_CHECK, 0), interval)) return@Thread
            prefs.edit().putLong(K_LAST_CHECK, now).apply()
            Log.i(TAG, "weekly check")
            readListing(background = true)
        }, "pack-check").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    private fun connected(): Boolean = try {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (e: Exception) { false }

    override fun isMetered(): Boolean = IconDebug.meteredOverride() ?: try {
        app.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
    } catch (e: Exception) { true }

    // ------------------------------------------------------------------ download (D4)

    override fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()

    override fun spaceNeeded(asset: ReleaseAsset): Long = ReleaseRules.spaceNeeded(asset.size)

    override fun hasSpace(asset: ReleaseAsset): Boolean = try {
        dir.mkdirs(); StatFs(dir.path).availableBytes >= spaceNeeded(asset)
    } catch (e: Exception) { false }

    override fun start(v: Variant) {
        synchronized(lock) {
            if (transfer != null) return
            val cur = _job.value
            if (cur != null && cur !is InstallJob.Paused) return
            val l = (_listing.value as? ListingState.Ready)?.listing ?: return
            val a = l.assets[v.key] ?: return
            val update = info(v.pkg) != null
            val r = Record(v.key, v.pkg, a.name, a.size, a.url, a.sha256, l.version, update, IconDebug.standIn())
            val old = record
            if (old != null && (old.name != r.name || old.sha256 != r.sha256)) { partFile(old).delete() }
            record = r
            dir.mkdirs()
            try { recordFile.writeText(r.encode()) } catch (e: Exception) { }
            runTransfer(r)
        }
    }

    override fun resume() {
        synchronized(lock) {
            val r = record ?: return
            if (transfer != null || _job.value !is InstallJob.Paused) return
            runTransfer(r)
        }
    }

    override fun cancel() {
        cancelRequested = true
        synchronized(lock) {
            if (transfer == null) { // stopped: nothing runs, the partial file goes now
                record?.let { partFile(it).delete() }
                clear(); _events.tryEmit(InstallEvent.Canceled)
            }
        }
    }

    private fun clear() { record = null; recordFile.delete(); _job.value = null }

    private fun runTransfer(r: Record) {
        cancelRequested = false
        val part = partFile(r)
        _job.value = InstallJob.Downloading(r.key, part.length(), r.size)
        transfer = Thread({
            var ok = false
            try { ok = download(r, part) } catch (e: Exception) { Log.i(TAG, "download stopped: $e") }
            synchronized(lock) { transfer = null }
            when {
                cancelRequested -> { part.delete(); clear(); _events.tryEmit(InstallEvent.Canceled) }
                !ok -> _job.value = InstallJob.Paused(r.key, part.length(), r.size) // network lost: continue later, no automatic retries
                else -> verifyAndInstall(r, part)
            }
        }, "pack-download").apply { start() }
    }

    /** Downloads into [part] from its current length. True when the file is complete (its size as listed). */
    private fun download(r: Record, part: File): Boolean {
        var from = part.length()
        if (from > r.size) { part.delete(); from = 0 }
        if (from == r.size) return true
        val c = open(r.url, r.standIn, accept = "application/octet-stream", from = from)
        try {
            val code = c.responseCode
            if (code == 416) { part.delete(); return false }
            if (code != 200 && code != 206) throw IOException("download answered $code")
            if (code == 200 && from > 0) { from = 0 } // the server sent the whole file: start over
            RandomAccessFile(part, "rw").use { f ->
                f.setLength(from); f.seek(from)
                val buf = ByteArray(32 * 1024)
                var done = from
                var lastPost = 0L
                c.inputStream.use { s ->
                    while (true) {
                        if (cancelRequested) return false
                        val n = s.read(buf); if (n < 0) break
                        if (done + n > r.size) throw IOException("more data than listed")
                        f.write(buf, 0, n); done += n
                        val now = SystemClock.uptimeMillis()
                        if (now - lastPost > 150 || done == r.size) { lastPost = now; _job.value = InstallJob.Downloading(r.key, done, r.size) }
                    }
                }
                return done == r.size
            }
        } finally { c.disconnect() }
    }

    // ------------------------------------------------------------------ checks (D3) and install

    private fun verifyAndInstall(r: Record, part: File) {
        _job.value = InstallJob.Verifying(r.key)
        val reason = check(r, part)
        if (reason != null) {
            Log.w(TAG, "safety check failed for ${r.name}: $reason")
            part.delete(); clear(); _events.tryEmit(InstallEvent.SafetyFailed)
            return
        }
        _job.value = InstallJob.Installing(r.key)
        try { install(r, part) } catch (e: Exception) {
            Log.w(TAG, "install session failed: $e"); part.delete(); clear(); _events.tryEmit(InstallEvent.Failed)
        }
    }

    /** D3: null when every check passes, else the failed check (logged; the user sees one safety message). */
    private fun check(r: Record, f: File): String? {
        if (f.length() != r.size) return "size ${f.length()} != ${r.size}"
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(65536); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (hex != r.sha256) return "digest"
        val expected = variants().firstOrNull { it.key == r.key }?.pkg ?: return "unknown variant"
        @Suppress("DEPRECATION")
        val pi = app.packageManager.getPackageArchiveInfo(f.path, certFlags) ?: return "not an Android package"
        if (pi.packageName != expected || r.pkg != expected) return "package ${pi.packageName} != $expected"
        val certs = certs(pi)
        if (certs.isEmpty() || certs.any { it !in Pins.accepted }) return "certificate"
        val installed = info(expected)
        if (installed != null) {
            val newCode = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
            val oldCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else @Suppress("DEPRECATION") installed.versionCode.toLong()
            if (newCode <= oldCode) return "version code $newCode <= $oldCode"
        }
        return null
    }

    @Volatile private var installing: Pair<Int, Record>? = null

    private fun install(r: Record, f: File) {
        val pi = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(r.pkg)
            setSize(f.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // D5: an update of an app this launcher installed may go through without asking again (Android 12 and later, platform
            // rules apply); a first install always shows the system's confirmation.
            if (Build.VERSION.SDK_INT >= 31 && r.update) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        installing = id to r
        pi.openSession(id).use { s ->
            s.openWrite("base.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val intent = Intent(ACTION_STATUS).setPackage(app.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            s.commit(PendingIntent.getBroadcast(app, id, intent, flags).intentSender)
        }
    }

    private fun onInstallStatus(i: Intent) {
        val (id, r) = installing ?: return
        if (i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != id) return
        when (val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                try { app.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { finishInstall(r, InstallEvent.Failed) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "installed ${r.pkg} ${r.version}")
                if (!r.update) {
                    // D4: a first install switches the Icons setting to the new pack, with a message that offers to undo.
                    val previous = app.iconPacks.chosen
                    main.post { app.iconPacks.choose(r.pkg) { ok -> if (ok) _events.tryEmit(InstallEvent.Installed(r.pkg, true, previous)) } }
                    finishInstall(r, null)
                } else finishInstall(r, InstallEvent.Installed(r.pkg, false, ""))
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> finishInstall(r, InstallEvent.Declined)
            else -> { Log.w(TAG, "install failed: $status ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"); finishInstall(r, InstallEvent.Failed) }
        }
    }

    /** D4: the downloaded file is deleted after a success, a failure, a cancel or a declined confirmation. */
    private fun finishInstall(r: Record, e: InstallEvent?) {
        installing = null
        partFile(r).delete()
        clear()
        if (e != null) _events.tryEmit(e)
        app.iconPacks.refreshPacks()
    }

    private companion object {
        const val TAG = "WeirIcons"
        const val ACTION_STATUS = "dev.cleanroom.launcher.PACK_INSTALL_STATUS"
        const val K_LISTING_VERSION = "listing_version"
        const val K_LISTING_FOR = "listing_for"
        const val K_LAST_CHECK = "last_check"
        const val K_NOTIFIED = "notified"
    }
}
