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
import dev.cleanroom.launcher.data.stringsOr
import dev.cleanroom.launcher.data.longOr
import dev.cleanroom.launcher.data.stringOr
import dev.cleanroom.launcher.data.intOr
import dev.cleanroom.launcher.net.Identity
import dev.cleanroom.launcher.net.LogSafe
import kotlinx.coroutines.flow.MutableStateFlow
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
 * has finished, failed or been canceled. Every file passes D3 before the platform's package installer session sees it; the
 * file is deleted as soon as the session holds its copy, and on every other way out. One transfer thread owns a job from the
 * first byte to the commit, so a cancel is always answered by that thread and never races the checks.
 */
class ArcticonsInstaller(private val app: LauncherApp) : PackInstaller {
    private val prefs = app.getSharedPreferences("pack_installer", Context.MODE_PRIVATE)
    private val dir = File(app.cacheDir, "packdl")
    private val MAX_RECORD = 64L * 1024
    private val recordFile = File(dir, "job.json")
    private val _listing = MutableStateFlow<ListingState>(ListingState.Idle)
    override val listing: StateFlow<ListingState> = _listing
    private val _job = MutableStateFlow<InstallJob?>(null)
    override val job: StateFlow<InstallJob?> = _job
    private val _event = MutableStateFlow<InstallEvent?>(null)
    override val event: StateFlow<InstallEvent?> = _event
    private val lock = Object()
    @Volatile private var listingThread: Thread? = null
    @Volatile private var transfer: Thread? = null
    @Volatile private var cancelRequested = false
    @Volatile private var connection: HttpURLConnection? = null
    /** Set once a download left over from an earlier process has been looked for. */
    private val initDone = java.util.concurrent.CountDownLatch(1)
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
                    o.getString("version"), o.getBoolean("update"), o.optString("standIn", "").ifEmpty { null }).takeIf { it.size > 0 }
            } catch (e: Exception) { null } catch (e: StackOverflowError) { null } // the JSON reader recurses
        }
    }
    @Volatile private var record: Record? = null

    init {
        // A download interrupted by the end of the process: shown as stopped, continued on the Icons screen (D4).
        Thread({
            try {
                prefs.intOr(K_SESSION, -1).takeIf { it >= 0 }?.let { abandon(it) } // a session the process died in while filling it
                val r = try { if (recordFile.length() in 1..MAX_RECORD) Record.decode(recordFile.readText()) else null } catch (e: Exception) { null }
                val part = r?.let { partFile(it) }
                synchronized(lock) {
                    if (r != null && part != null && part.exists() && r.standIn == IconDebug.standIn()) {
                        record = r; _job.value = InstallJob.Paused(r.key, part.length(), r.size)
                    } else dir.deleteRecursively()
                }
            } finally { initDone.countDown() }
        }, "pack-installer-init").apply { priority = Thread.MIN_PRIORITY }.start()
        // Install results arrive as a broadcast to this process only (the session's status receiver).
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { onInstallStatus(i) }
        }, IntentFilter(ACTION_STATUS), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun variants(): List<Variant> = if (IconDebug.standIn() != null) TestFamily.VARIANTS else Families.ARCTICONS

    override fun takeEvent(): InstallEvent? = _event.value.also { _event.value = null }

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
                } catch (e: Exception) { Log.i(TAG, "listing failed: ${e.javaClass.simpleName}"); null }
                synchronized(lock) { listingThread = null }
                if (l != null) {
                    prefs.edit().putString(K_LISTING_VERSION, l.version).putString(K_LISTING_FOR, standIn ?: "")
                        .putStringSet(K_LISTING_KEYS, l.assets.keys.toSet()).apply()
                    _listing.value = ListingState.Ready(l)
                    noticeUpdates(l)
                } else if (!background || _listing.value !is ListingState.Ready) _listing.value = ListingState.Failed
                then?.invoke(l)
            }, "pack-listing").apply { start() }
        }
    }

    /** D5: one message per newer version, the next time settings are opened. */
    private fun noticeUpdates(l: Listing) {
        val v = variants().firstOrNull { it.key in l.assets && updateFor(it, l.version) }
        if (v == null) { main.post { if (app.iconPacks.ready) app.iconPacks.clearNotice(IconNotice.Kind.UPDATE) }; return } // updated or gone meanwhile
        val stamp = l.version + "|" + v.pkg
        if (prefs.stringOr(K_NOTIFIED, null) == stamp) return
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
            if (!ReleaseRules.allowed(u, standIn)) throw IOException("address not allowed")
            Log.i(TAG, "request to ${LogSafe.host(u)}" + if (from > 0) " from $from" else "")
            val c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = 15_000; c.readTimeout = 20_000
            // D2: a User-Agent that names the app and nothing about the user or the device; no cookies, no other identifiers.
            c.setRequestProperty("User-Agent", Identity.USER_AGENT)
            c.setRequestProperty("Accept", accept)
            c.setRequestProperty("Accept-Encoding", "identity") // lengths are compared with the listing's size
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

    /** A file that is not what the listing promised (D3): deleted at once, the safety message is shown. */
    private class UnsafeFile(val why: String) : Exception(why)
    /** The file is not there any more: deleted, "did not finish"; continuing would not help. */
    private class GoneFile(val why: String) : Exception(why)

    private fun info(pkg: String, flags: Int = 0): PackageInfo? = try { app.packageManager.getPackageInfo(pkg, flags) } catch (e: Exception) { null }

    @Suppress("DEPRECATION")
    private fun certs(pi: PackageInfo?): Set<String> {
        if (pi == null) return emptySet()
        val si = if (Build.VERSION.SDK_INT >= 28) pi.signingInfo else null
        val sigs = if (Build.VERSION.SDK_INT >= 28 && si != null) {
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
        // The listing speaks only for the variants it is asked about: a test pack in a debug build that reads the real release has no
        // update there (QA r21 p3), nor has Arcticons in the stand-in's listing.
        if (variants().none { it.pkg == v.pkg }) return false
        val pi = info(v.pkg) ?: return false
        return ReleaseRules.isNewer(version, pi.versionName) && updatable(v.pkg)
    }

    override fun updateFor(v: Variant): ReleaseAsset? {
        val l = (_listing.value as? ListingState.Ready)?.listing ?: return null
        val a = l.assets[v.key] ?: return null
        return if (updateFor(v, l.version)) a else null
    }

    override fun anyUpdateKnown(): Boolean {
        val l = (_listing.value as? ListingState.Ready)?.listing
        val version = l?.version ?: prefs.stringOr(K_LISTING_VERSION, null)?.takeIf { prefs.stringOr(K_LISTING_FOR, "") == (IconDebug.standIn() ?: "") } ?: return false
        val keys = l?.assets?.keys ?: prefs.stringsOr(K_LISTING_KEYS)
        return variants().any { it.key in keys && updateFor(it, version) }
    }

    // ------------------------------------------------------------------ the weekly check (D5)

    override fun onHomeResumed() {
        val packs = app.iconPacks
        if (!packs.ready || !packs.settings.current.checkUpdates || _job.value != null) return
        val interval = IconDebug.checkIntervalOverride().takeIf { it > 0 } ?: ReleaseRules.WEEK_MS
        val now = System.currentTimeMillis()
        if (lastCheck in 1..now && now - lastCheck < interval) return // the usual case: nothing to do, no thread
        Thread({
            synchronized(checkLock) {
                val last = prefs.longOr(K_LAST_CHECK, 0); lastCheck = last
                if (last in 1..now && now - last < interval) return@Thread
                val anyUpdatable = variants().any { info(it.pkg) != null && updatable(it.pkg) }
                if (!ReleaseRules.weeklyCheckDue(true, anyUpdatable, isMetered(), connected(), now, last, interval)) return@Thread
                prefs.edit().putLong(K_LAST_CHECK, now).apply(); lastCheck = now
            }
            Log.i(TAG, "weekly check")
            readListing(background = true)
        }, "pack-check").apply { priority = Thread.MIN_PRIORITY }.start()
    }
    private val checkLock = Object()
    @Volatile private var lastCheck = 0L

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
            if (transfer != null || installing != null) return
            _event.value = null
            val cur = _job.value
            if (cur != null && cur !is InstallJob.Paused) return
            val l = (_listing.value as? ListingState.Ready)?.listing ?: return
            val a = l.assets[v.key] ?: return
            val update = info(v.pkg) != null
            val r = Record(v.key, v.pkg, a.name, a.size, a.url, a.sha256, l.version, update, IconDebug.standIn())
            val old = record
            if (old != null && (old.name != r.name || old.sha256 != r.sha256 || old.size != r.size)) partFile(old).delete()
            record = r
            dir.mkdirs()
            try { recordFile.writeText(r.encode()) } catch (e: Exception) { }
            runTransfer(r)
        }
    }

    override fun resume() {
        Thread({
            initDone.await()
            synchronized(lock) {
                val r = record ?: return@Thread
                if (transfer != null || installing != null || _job.value !is InstallJob.Paused) return@Thread
                runTransfer(r)
            }
        }, "pack-resume").start()
    }

    override fun cancel() {
        synchronized(lock) {
            val ins = installing
            if (ins == null && transfer != null) { // the transfer thread stops, deletes the file and reports
                cancelRequested = true
                val c = connection
                Thread({ try { c?.disconnect() } catch (e: Exception) { } }, "pack-cancel").start() // ends a read that waits for the network
                return
            }
            if (ins != null) { installing = null; confirm = null; Thread({ abandon(ins.first) }, "pack-cancel").start() }
            if (ins == null && record == null) return
            clear(); _event.value = InstallEvent.Canceled
        }
    }

    /** Forgets the job and deletes everything it left on disk. */
    private fun clear() {
        record?.let { partFile(it).delete() }
        record = null; recordFile.delete(); _job.value = null
    }

    /** Called with [lock] held. */
    private fun runTransfer(r: Record) {
        cancelRequested = false
        val part = partFile(r)
        _job.value = InstallJob.Downloading(r.key, part.length(), r.size)
        transfer = Thread({
            var end: InstallEvent? = null
            var paused = false
            try {
                paused = !download(r, part)
                if (!paused && !cancelRequested) {
                    _job.value = InstallJob.Verifying(r.key)
                    check(r, part)?.let { throw UnsafeFile(it) }
                    if (!cancelRequested) install(r, part)
                }
            } catch (e: UnsafeFile) {
                Log.w(TAG, "safety check failed for the ${r.key} variant: ${e.why}"); end = InstallEvent.SafetyFailed(r.key)
            } catch (e: GoneFile) {
                Log.w(TAG, "download failed: ${e.why}"); end = InstallEvent.Failed(r.key)
            } catch (e: IOException) {
                Log.i(TAG, "download stopped: ${e.javaClass.simpleName}")
                // A network failure can be continued; a failure once the file was complete (writing the session) cannot.
                if (_job.value is InstallJob.Downloading) paused = true else end = InstallEvent.Failed(r.key)
            } catch (e: Exception) { Log.w(TAG, "install failed: ${e.javaClass.simpleName}"); end = InstallEvent.Failed(r.key) }
            synchronized(lock) {
                transfer = null; connection = null
                when {
                    record !== r -> Unit // canceled at the moment of the commit: already cleaned up
                    cancelRequested && installing == null -> { clear(); _event.value = InstallEvent.Canceled }
                    end != null -> { clear(); _event.value = end }
                    paused -> _job.value = InstallJob.Paused(r.key, part.length(), r.size) // continued by the user, never by itself
                }
            }
        }, "pack-download").apply { start() }
    }

    /** Downloads into [part] from its current length. True when the file has its listed size, false when canceled. */
    private fun download(r: Record, part: File): Boolean {
        var from = part.length()
        if (from > r.size) { part.delete(); from = 0 }
        if (from == r.size) return true
        val c = open(r.url, r.standIn, accept = "application/octet-stream", from = from)
        connection = c
        try {
            when (val code = c.responseCode) {
                200 -> from = 0 // the whole file: start over
                206 -> {
                    val range = ReleaseRules.contentRange(c.getHeaderField("Content-Range"))
                    if (range == null || range.first != from) { part.delete(); throw IOException("answer for another range") }
                    if (range.second >= 0 && range.second != r.size) throw UnsafeFile("size ${range.second} != ${r.size}")
                }
                416 -> { part.delete(); throw IOException("range not available") }
                404, 410 -> throw GoneFile("download answered $code")
                else -> throw IOException("download answered $code")
            }
            val length = c.contentLengthLong
            if (length >= 0 && from + length != r.size) throw UnsafeFile("size ${from + length} != ${r.size}")
            RandomAccessFile(part, "rw").use { f ->
                f.setLength(from); f.seek(from)
                val buf = ByteArray(32 * 1024)
                var done = from
                var lastPost = 0L
                c.inputStream.use { s ->
                    while (true) {
                        if (cancelRequested) return false
                        val n = s.read(buf); if (n < 0) break
                        if (done + n > r.size) throw UnsafeFile("more data than listed")
                        f.write(buf, 0, n); done += n
                        val now = SystemClock.uptimeMillis()
                        if (now - lastPost > 150 || done == r.size) { lastPost = now; _job.value = InstallJob.Downloading(r.key, done, r.size) }
                    }
                }
                if (done != r.size) throw IOException("the answer ended early at $done")
                return true
            }
        } finally { c.disconnect() }
    }

    // ------------------------------------------------------------------ checks (D3) and install

    /** D3: null when every check passes, else the failed check (logged; the user sees one safety message). */
    private fun check(r: Record, f: File): String? {
        if (f.length() != r.size) return "size ${f.length()} != ${r.size}"
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(65536); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (hex != r.sha256) return "digest"
        val expected = variants().firstOrNull { it.key == r.key }?.pkg ?: return "unknown variant"
        @Suppress("DEPRECATION")
        var pi = app.packageManager.getPackageArchiveInfo(f.path, certFlags) ?: return "not an Android package"
        @Suppress("DEPRECATION")
        if (certs(pi).isEmpty()) pi = app.packageManager.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNATURES) ?: pi // Android 9 leaves signingInfo out for files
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

    /** The committed session and its job, until the platform reports the result. */
    @Volatile private var installing: Pair<Int, Record>? = null
    /** The system's confirmation screen, while it waits for an answer. */
    @Volatile private var confirm: Intent? = null

    private fun abandon(id: Int) {
        try { app.packageManager.packageInstaller.abandonSession(id) } catch (e: Exception) { /* finished or gone */ }
        prefs.edit().remove(K_SESSION).apply()
    }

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
        prefs.edit().putInt(K_SESSION, id).commit()
        try {
            pi.openSession(id).use { s ->
                s.openWrite("base.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
                val intent = Intent(ACTION_STATUS).setPackage(app.packageName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                synchronized(lock) {
                    if (cancelRequested) { s.abandon(); prefs.edit().remove(K_SESSION).apply(); return }
                    installing = id to r; ownPkg = r.pkg
                    _job.value = InstallJob.Installing(r.key, false)
                }
                s.commit(PendingIntent.getBroadcast(app, id, intent, flags).intentSender)
            }
        } catch (e: Exception) { synchronized(lock) { installing = null }; abandon(id); throw e }
        prefs.edit().remove(K_SESSION).apply()
        // The session holds its own copy: the downloaded file is not needed any more, whatever the user answers (D4).
        partFile(r).delete(); recordFile.delete()
    }

    @Volatile private var ownPkg: String? = null
    override fun ownInstall(pkg: String) = ownPkg == pkg

    override fun confirmInstall() {
        val c = confirm ?: return
        // CLEAR_TASK: a confirmation the user left earlier (for another session) must not come back instead of this one.
        try { app.startActivity(Intent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) } catch (e: Exception) { cancel() }
    }

    private fun onInstallStatus(i: Intent) {
        val (id, r) = installing ?: return
        if (i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != id) return
        when (val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val c = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return finishInstall(InstallEvent.Failed(r.key))
                // Where the system does not let the launcher open it now (another app is in front), the Icons screen offers it.
                confirm = c
                _job.value = InstallJob.Installing(r.key, true)
                confirmInstall()
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "installed ${r.pkg} ${r.version}")
                if (!r.update) {
                    // D4: a first install switches the Icons setting to the new pack, with a message that offers to undo.
                    val previous = app.iconPacks.chosen.takeIf { it != r.pkg && !app.iconPacks.unavailable.value } ?: "" // what was shown until now
                    finishInstall(null)
                    app.iconPacks.choose(r.pkg) { ok -> if (ok) _event.value = InstallEvent.Installed(r.pkg, true, previous) }
                } else finishInstall(InstallEvent.Installed(r.pkg, false, ""))
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> finishInstall(InstallEvent.Declined)
            else -> { Log.w(TAG, "install failed: status $status"); finishInstall(InstallEvent.Failed(r.key)) }
        }
    }

    /** D4: nothing of the job is left after a success, a failure or a declined confirmation. */
    private fun finishInstall(e: InstallEvent?) {
        if (e != null) ownPkg = null
        synchronized(lock) { installing = null; confirm = null; clear() }
        if (e != null) _event.value = e
        app.iconPacks.refreshPacks()
    }

    private companion object {
        const val TAG = "WeirIcons"
        const val ACTION_STATUS = "dev.cleanroom.launcher.PACK_INSTALL_STATUS"
        const val K_LISTING_VERSION = "listing_version"
        const val K_LISTING_FOR = "listing_for"
        const val K_LISTING_KEYS = "listing_keys"
        const val K_SESSION = "open_session"
        const val K_LAST_CHECK = "last_check"
        const val K_NOTIFIED = "notified"
    }
}
