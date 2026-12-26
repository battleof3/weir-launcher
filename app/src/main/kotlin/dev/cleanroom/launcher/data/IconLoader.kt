package dev.cleanroom.launcher.data

import android.graphics.Bitmap
import android.util.LruCache
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.theme.IconPlate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * An icon as it is put on screen: its bitmap and the plate it was made for (task 015). A plain, outlined or frosted plate is part
 * of [bmp]; a sticky note is drawn under it by [dev.cleanroom.launcher.ui.FacePainter], with the work [badge] upright on top.
 */
class IconFace(val bmp: Bitmap, val plate: IconPlate, val badge: Bitmap? = null,
               /** 017 A: the plate to draw under [bmp] when [IconPlate.apart]: the app's own where the fill goes by category. */
               val under: IconPlate = plate)

/**
 * Asynchronous icon loading with an in-memory cache; rows draw a placeholder until the bitmap arrives.
 * Rows ask again whenever they draw without an icon, so an existing row never stays on a placeholder:
 * a failed attempt is only repeated after [retryFailed] (called when a fresh app list was published).
 */
class IconLoader(private val repo: AppRepository, private val scope: CoroutineScope, val sizePx: Int) {
    // Bounded by bytes, not by count: the list has ~1,000 rows and the icons are 48 dp bitmaps.
    private val cache = object : LruCache<String, IconFace>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: IconFace) = value.bmp.allocationByteCount
    }
    private val pinned = java.util.concurrent.ConcurrentHashMap<String, IconFace>() // the favorites' icons never leave memory
    private val pending = HashMap<String, MutableList<() -> Unit>>() // main thread only
    private val failed = HashSet<String>() // main thread only
    @Volatile private var generation = 0

    // ---- task 010 E3: the icon style ("" = System icons). Every bitmap held here was drawn in [styleKey]; a new style
    // replaces them all at once (see [restyle]). Until the first key is known the persisted favorites are not served.
    @Volatile var styleKey: String? = null
        private set
    /** Task 015: the plate the icons are put on. It may change while the icons themselves stay ([restyle]). */
    @Volatile var plate: IconPlate = dev.cleanroom.launcher.icons.IconStyle.SYSTEM.plate
        private set

    /** Any thread. */
    private fun face(e: AppEntry, b: Bitmap) = plate.let { p ->
        IconFace(b, p, if (e.isWork && p.note != null) repo.workBadge(e.key.serial, sizePx) else null, if (p.apart) p.forCategory(e.category) else p)
    }
    /** Style of the bitmaps in [pinned] (the favorites, persisted on disk with their style). */
    @Volatile private var pinnedKey: String? = null
    /** Icons of the previous style, shown only until each one's new icon is ready (never a blank frame). Main thread only. */
    private val stale = HashMap<String, IconFace>()
    /** Entries drawn recently (the rows on screen): drawn first in a new style. Main thread only. */
    private val recent = LinkedHashMap<String, Pair<AppEntry, Long>>()
    private var favEntries: List<AppEntry> = emptyList()
    private var restyleSeq = 0
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    // Work queue: rows ask for their own icon (newest request first: that is what is on screen now), the prefetch fills in behind.
    private val lock = Object()
    private val demand = ArrayDeque<AppEntry>()
    private val background = ArrayDeque<AppEntry>()
    private val demandIds = HashSet<String>()
    private val backgroundIds = HashSet<String>()
    private var workers = 0
    private val results = java.util.concurrent.ConcurrentLinkedQueue<Result>()
    private class Result(val id: String, val face: IconFace?, val gen: Int)

    private fun enqueue(e: AppEntry, urgent: Boolean) {
        synchronized(lock) {
            val id = e.key.id
            if (urgent) { if (!demandIds.add(id)) return; demand.addFirst(e) }
            else { if (id in demandIds || !backgroundIds.add(id)) return; background.addLast(e) }
            if (workers < WORKERS) { workers++; Thread({ work() }, "launcher-icons-$workers").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
            lock.notify()
        }
    }

    private fun work() {
        while (true) {
            var e: AppEntry? = null
            var gen = 0
            var urgent = false
            synchronized(lock) {
                while (demand.isEmpty() && background.isEmpty()) lock.wait()
                if (demand.isNotEmpty()) { e = demand.removeFirst(); demandIds.remove(e!!.key.id); urgent = true }
                else { e = background.removeFirst(); backgroundIds.remove(e!!.key.id) }
                gen = generation
            }
            val entry = e ?: continue
            val id = entry.key.id
            if (!urgent && cache.get(id) != null) continue // served meanwhile
            val bmp = try { repo.loadIcon(entry, sizePx) } catch (ex: Exception) { null }
            results.add(Result(id, bmp?.let { face(entry, it) }, gen))
            if (drainPosted.compareAndSet(false, true)) mainHandler.post { drain() }
        }
    }

    private val drainPosted = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun drain() {
        drainPosted.set(false) // before polling: a result added meanwhile posts a new drain
        while (true) {
            val r = results.poll() ?: break
            val callbacks = pending.remove(r.id)
            if (r.gen != generation) { callbacks?.forEach { it() }; continue } // invalidated while loading: the result may be stale, ask again
            if (r.face != null) { cache.put(r.id, r.face); stale.remove(r.id) } else if (callbacks != null) { failed.add(r.id); scheduleRetry() }
            callbacks?.forEach { it() }
        }
    }

    // Icons of the favorites are kept on disk (PNG, the same bitmaps the rows draw), so a cold start can draw Home with real
    // icons at once instead of after the platform has been asked for each one.
    private var diskDir: java.io.File? = null
    /** One after the other: the style's name and the icons drawn in it belong together. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class) private val disk = Dispatchers.IO.limitedParallelism(1)
    private fun diskFile(id: String) = java.io.File(diskDir, android.util.Base64.encodeToString(id.toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING) + ".png")

    /** Reads the persisted favorite icons into the cache. IO thread, once, right at process start. */
    fun preloadPersisted(dir: java.io.File) {
        diskDir = dir
        // Task 010: the style the files were drawn in (none written before task 010: System icons).
        pinnedKey = try { java.io.File(dir, STYLE_FILE).takeIf { it.exists() }?.readText() ?: "" } catch (e: Exception) { "" }
        for (f in dir.listFiles().orEmpty()) {
            if (!f.name.endsWith(".png")) continue
            val id = try { String(android.util.Base64.decode(f.name.removeSuffix(".png"), android.util.Base64.URL_SAFE)) } catch (e: Exception) { continue }
            val bmp = IconFiles.read(f) ?: continue
            pinned[id] = IconFace(bmp, plate) // its badge is added when it is first asked for
        }
    }

    /** The style of the persisted favorites (the dot button's saved faces use it until the current style is known). */
    val persistedKey: String? get() = pinnedKey

    /** Task 010: the first style key of this process (any thread). Persisted favorites drawn in another style are not used. */
    fun setFirstKey(key: String, p: IconPlate) {
        if (styleKey != null) return
        plate = p
        styleKey = key
        firstKey.countDown()
        mainHandler.post { onFirstKey?.invoke() }
    }

    private val firstKey = java.util.concurrent.CountDownLatch(1)
    /** Off the main thread: waits (at process start only) until the style is known, so no icon is drawn, saved or swept in the wrong one. */
    fun awaitFirstKey() { if (styleKey == null) try { firstKey.await(3, java.util.concurrent.TimeUnit.SECONDS) } catch (e: InterruptedException) { } }

    /** Called on the main thread once the style is known: the persisted favorites can be served, so Home looks again. */
    var onFirstKey: (() -> Unit)? = null

    /**
     * Keeps exactly the icons of [list] on disk (main thread; files are written on the IO dispatcher). The first call per
     * process also reloads each icon from the platform and replaces the persisted one when it differs (app updated while the
     * launcher was not running).
     */
    private var verified = HashSet<String>()
    fun keepOnDisk(list: List<AppEntry>) {
        val dir = diskDir ?: return
        val key = styleKey ?: return
        favEntries = list
        if (pinnedKey != key) {
            pinned.clear(); pinnedKey = key
            // The files there show another style: they go before the new style's name is written, and the icons known already follow it.
            val known = list.mapNotNull { e -> cache.get(e.key.id)?.let { diskFile(e.key.id) to it.bmp } }
            scope.launch(disk) { dir.listFiles().orEmpty().forEach { it.delete() }; writeStyle(dir, key); for ((f, bmp) in known) writePng(f, bmp) }
        }
        val keep = list.map { diskFile(it.key.id).name }.toSet() + STYLE_FILE
        val ids = list.mapTo(HashSet()) { it.key.id }
        // A row that is leaving still draws once: its icon, perhaps known only from the file, stays in memory (QA r28 p4a, a gray disc).
        for ((id, f) in pinned) if (id !in ids && cache.get(id) == null) cache.put(id, f)
        pinned.keys.retainAll(ids)
        for (e in list) cache.get(e.key.id)?.let { pinned[e.key.id] = it }
        scope.launch(disk) { dir.listFiles().orEmpty().filter { it.name !in keep && !it.name.endsWith(".tmp") }.forEach { it.delete() } }
        for (e in list) {
            val id = e.key.id
            val file = diskFile(id)
            val cached = (if (pinnedKey == key) pinned[id] else null) ?: cache.get(id)
            if (cached == null) { load(e) { cache.get(id)?.let { b -> pinned[id] = b; scope.launch(disk) { writePng(file, b.bmp) } } }; continue }
            if (verified.add(id)) {
                val gen = generation
                scope.launch {
                    var same = false; var there = true
                    val fresh = withContext(Dispatchers.IO) {
                        (try { repo.loadIcon(e, sizePx) } catch (ex: Exception) { null })?.also { same = it.sameAs(cached.bmp); there = file.exists() }
                    }
                    if (fresh != null && gen == generation && !same) {
                        val f = face(e, fresh)
                        cache.put(id, f); pinned[id] = f; withContext(disk) { writePng(file, fresh) }
                        onChanged?.invoke()
                    } else if (fresh != null && !there) withContext(disk) { writePng(file, cached.bmp) }
                }
            }
        }
    }

    /** Called on the main thread when a verified icon replaced a different cached one: rows should draw again. */
    var onChanged: (() -> Unit)? = null

    private fun writePng(f: java.io.File, b: Bitmap) = IconFiles.write(f, b)

    fun cached(e: AppEntry): IconFace? {
        val id = e.key.id
        val key = styleKey
        var b = (if (key != null && pinnedKey == key) pinned[id] else null) ?: cache.get(id)
        // The favorites' icons of the last run were read before the plate was known.
        if (b != null && (b.plate !== plate || (b.badge == null && e.isWork && plate.note != null) || (plate.apart && plate.byCategory && b.under === b.plate))) { b = face(e, b.bmp); if (pinned.containsKey(id)) pinned[id] = b else cache.put(id, b) }
        if (android.os.Looper.myLooper() === android.os.Looper.getMainLooper()) {
            recent[id] = e to android.os.SystemClock.uptimeMillis()
            if (recent.size > 200) recent.remove(recent.keys.first())
            if (b == null) stale[id]?.let { old -> load(e) { replacedStale() }; return old }
        }
        return b
    }

    private var ownFace: Pair<Int, IconFace>? = null
    /** Task 015 A2: one of the launcher's own line icons on the plate in use; null without a plate (the row draws it as before). Main thread. */
    fun own(res: Int): IconFace? {
        if (plate.kind == dev.cleanroom.launcher.theme.PlateKind.NONE) return null
        ownFace?.let { if (it.first == res && it.second.plate === plate) return it.second }
        val b = ownIcon?.invoke(res, sizePx) ?: return null
        return IconFace(b, plate).also { ownFace = res to it }
    }
    var ownIcon: ((Int, Int) -> Bitmap?)? = null

    private var staleRefreshPosted = false
    /** A row's icon in the new style arrived: rows draw again (once per frame however many arrived). */
    private fun replacedStale() {
        if (staleRefreshPosted) return
        staleRefreshPosted = true
        mainHandler.post { staleRefreshPosted = false; onRetry?.invoke(); restyleListeners.forEach { it() } }
    }

    /** Surfaces outside Home's lists (options sheet, picker, reorder) register here to draw again after a new style. */
    val restyleListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    /**
     * Task 010 B1/E3: a new icon style. The icons on screen now (the favorites and the rows drawn in the last moments) are
     * drawn in the new style off the main thread first; then every surface switches at once. Icons not drawn yet keep their
     * old look until their new one is ready, so no frame is blank. [done] runs on the main thread after the switch.
     */
    fun restyle(key: String, p: IconPlate, done: () -> Unit = {}) {
        if (styleKey == null) { setFirstKey(key, p); done(); return }
        val seq = ++restyleSeq // also when going back to the style on screen: the one still being drawn must not arrive later
        if (key == styleKey && pinnedKey == key) {
            if (p != plate) { // only what is under the icons changes: they stay, and every surface draws them on the new plate at once
                plate = p
                stale.clear()
                onRetry?.invoke(); onChanged?.invoke()
                restyleListeners.forEach { it() }
            }
            done(); return
        }
        val now = android.os.SystemClock.uptimeMillis()
        val wanted = LinkedHashMap<String, AppEntry>()
        for (e in favEntries) wanted[e.key.id] = e
        for ((id, v) in recent) if (now - v.second < RECENT_MS) wanted[id] = v.first
        val list = wanted.values.toList()
        Thread({
            val fresh = HashMap<String, Bitmap>()
            for (e in list) { if (seq != restyleSeq) return@Thread; try { repo.loadIcon(e, sizePx) } catch (ex: Exception) { null }?.let { fresh[e.key.id] = it } }
            mainHandler.post {
                if (seq != restyleSeq) return@post
                generation++
                stale.clear()
                for ((k, v) in cache.snapshot()) stale[k] = v
                if (pinnedKey == styleKey) for ((k, v) in pinned) stale[k] = v
                cache.evictAll()
                failed.clear(); verified.clear()
                styleKey = key; plate = p
                val faces = list.mapNotNull { e -> fresh[e.key.id]?.let { e.key.id to face(e, it) } }.toMap()
                for ((k, v) in faces) cache.put(k, v)
                pinned.clear()
                pinnedKey = key
                for (e in favEntries) faces[e.key.id]?.let { pinned[e.key.id] = it }
                diskDir?.let { dir ->
                    val favs = favEntries.mapNotNull { e -> fresh[e.key.id]?.let { e.key.id to it } }
                    scope.launch(disk) {
                        dir.listFiles().orEmpty().forEach { it.delete() }
                        writeStyle(dir, key) // first: a crash before the icons are written leaves fewer files, never wrong ones
                        for ((id, b) in favs) writePng(diskFile(id), b)
                    }
                }
                onRetry?.invoke(); onChanged?.invoke()
                restyleListeners.forEach { it() }
                done()
                // Old icons nobody asked for are let go after a while; a row drawn later asks for its icon as usual.
                // The list's icons are then drawn ahead in the new style, as at the start.
                mainHandler.postDelayed({ if (seq == restyleSeq) { stale.clear(); prefetch(ahead); onStaleGone?.invoke() } }, STALE_MS)
            }
        }, "launcher-restyle").apply { priority = Thread.NORM_PRIORITY }.start()
    }

    private fun writeStyle(dir: java.io.File, key: String) {
        try { dir.mkdirs(); java.io.File(dir, STYLE_FILE).writeText(key) } catch (e: Exception) { }
    }

    /** Loads the icon; [done] runs on the main thread after the attempt (successful or not). */
    fun load(e: AppEntry, done: () -> Unit = {}) {
        val id = e.key.id
        if (id in failed) return
        val waiting = pending[id]
        if (waiting != null) { waiting.add(done); enqueue(e, urgent = true); return }
        pending[id] = mutableListOf(done)
        enqueue(e, urgent = true)
    }

    /**
     * Task 011 A1: the icons of [list] that are not in memory are read (or drawn) now, side by side. Main thread, before Home's first
     * frame; what is not there after [ms] is waited for as usual.
     */
    fun loadNow(list: List<AppEntry>, ms: Long) {
        if (styleKey == null) return
        val want = list.filter { cached(it) == null }
        if (want.isEmpty()) return
        val gen = generation
        val got = java.util.concurrent.ConcurrentHashMap<String, IconFace>()
        val left = java.util.concurrent.CountDownLatch(want.size)
        val next = java.util.concurrent.atomic.AtomicInteger()
        repeat(minOf(WORKERS + 1, want.size)) {
            Thread({ while (true) { val e = want.getOrNull(next.getAndIncrement()) ?: break; try { repo.loadIcon(e, sizePx)?.let { got[e.key.id] = face(e, it) } } catch (ex: Exception) { } finally { left.countDown() } } }, "launcher-icons-now").start()
        }
        try { left.await(ms, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { }
        if (gen == generation) for ((k, v) in got) cache.put(k, v)
    }

    /** Warms the cache in the background, in the order given, as far as the cache has room (the rows ask for their own first). */
    fun prefetch(list: List<AppEntry>) {
        ahead = list
        var room = (cache.maxSize() - cache.size()) / (sizePx * sizePx * 4).coerceAtLeast(1)
        for (e in list) {
            if (room <= 0) break
            if (cached(e) == null) { enqueue(e, urgent = false); room-- }
        }
    }

    private var ahead: List<AppEntry> = emptyList()
    /** The previous style's icons are no longer held. Main thread. */
    var onStaleGone: (() -> Unit)? = null

    /** The last attempt failed and none is under way. Main thread. */
    fun failedNow(e: AppEntry) = e.key.id in failed

    /** Forget failures so that rows still showing a placeholder try again on their next draw. */
    fun retryFailed() { failed.clear(); retries = 0 }

    /**
     * A load that failed (the platform could not give the icon for a moment, e.g. while a profile changes state) is tried again by itself
     * after 1, 2 and 3 s, and the rows on screen are asked to draw again, so a row never stays on its placeholder (QA round 9).
     */
    var onRetry: (() -> Unit)? = null
    private var retries = 0
    private var retryScheduled = false
    private fun scheduleRetry() {
        if (retryScheduled || retries >= 3) return
        retryScheduled = true; retries++
        mainHandler.postDelayed({ retryScheduled = false; failed.clear(); onRetry?.invoke() }, 1000L * retries)
    }

    fun evict(pkg: String) {
        generation++
        failed.clear()
        verified.clear()
        if (pkg == "*") { cache.evictAll(); return }
        for (k in cache.snapshot().keys) if (k.contains("/$pkg/")) cache.remove(k)
    }

    private companion object {
        const val CACHE_BYTES = 24 * 1024 * 1024
        const val WORKERS = 3
        const val STYLE_FILE = "style.txt"
        const val RECENT_MS = 1500L
        const val STALE_MS = 15_000L
    }
}
