package dev.cleanroom.launcher.data

import android.graphics.Bitmap
import android.util.LruCache
import dev.cleanroom.launcher.model.AppEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Asynchronous icon loading with an in-memory cache; rows draw a placeholder until the bitmap arrives.
 * Rows ask again whenever they draw without an icon, so an existing row never stays on a placeholder:
 * a failed attempt is only repeated after [retryFailed] (called when a fresh app list was published).
 */
class IconLoader(private val repo: AppRepository, private val scope: CoroutineScope, val sizePx: Int) {
    // Bounded by bytes, not by count: the list has ~1,000 rows and the icons are 48 dp bitmaps.
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val pinned = java.util.concurrent.ConcurrentHashMap<String, Bitmap>() // the favourites' icons never leave memory
    private val pending = HashMap<String, MutableList<() -> Unit>>() // main thread only
    private val failed = HashSet<String>() // main thread only
    @Volatile private var generation = 0

    // ---- task 010 E3: the icon style ("" = System icons). Every bitmap held here was drawn in [styleKey]; a new style
    // replaces them all at once (see [restyle]). Until the first key is known the persisted favourites are not served.
    @Volatile var styleKey: String? = null
        private set
    /** Style of the bitmaps in [pinned] (the favourites, persisted on disk with their style). */
    @Volatile private var pinnedKey: String? = null
    /** Icons of the previous style, shown only until each one's new icon is ready (never a blank frame). Main thread only. */
    private val stale = HashMap<String, Bitmap>()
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
    private class Result(val id: String, val bmp: Bitmap?, val gen: Int)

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
            results.add(Result(id, bmp, gen))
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
            if (r.bmp != null) { cache.put(r.id, r.bmp); stale.remove(r.id) } else if (callbacks != null) { failed.add(r.id); scheduleRetry() }
            callbacks?.forEach { it() }
        }
    }

    // Icons of the favourites are kept on disk (PNG, the same bitmaps the rows draw), so a cold start can draw Home with real
    // icons at once instead of after the platform has been asked for each one.
    private var diskDir: java.io.File? = null
    private fun diskFile(id: String) = java.io.File(diskDir, android.util.Base64.encodeToString(id.toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING) + ".png")

    /** Reads the persisted favourite icons into the cache. IO thread, once, right at process start. */
    fun preloadPersisted(dir: java.io.File) {
        diskDir = dir
        // Task 010: the style the files were drawn in (none written before task 010: System icons).
        pinnedKey = try { java.io.File(dir, STYLE_FILE).takeIf { it.exists() }?.readText() ?: "" } catch (e: Exception) { "" }
        for (f in dir.listFiles().orEmpty()) {
            if (!f.name.endsWith(".png")) continue
            val id = try { String(android.util.Base64.decode(f.name.removeSuffix(".png"), android.util.Base64.URL_SAFE)) } catch (e: Exception) { continue }
            val bmp = android.graphics.BitmapFactory.decodeFile(f.path) ?: continue
            pinned[id] = bmp
        }
    }

    /** The style of the persisted favourites (the dot button's saved faces use it until the current style is known). */
    val persistedKey: String? get() = pinnedKey

    /** Task 010: the first style key of this process (any thread). Persisted favourites drawn in another style are not used. */
    fun setFirstKey(key: String) {
        if (styleKey != null) return
        styleKey = key
        firstKey.countDown()
        mainHandler.post { onFirstKey?.invoke() }
    }

    private val firstKey = java.util.concurrent.CountDownLatch(1)
    /** Off the main thread: waits (at process start only) until the style is known, so no icon is drawn, saved or swept in the wrong one. */
    fun awaitFirstKey() { if (styleKey == null) try { firstKey.await(3, java.util.concurrent.TimeUnit.SECONDS) } catch (e: InterruptedException) { } }

    /** Called on the main thread once the style is known: the persisted favourites can be served, so Home looks again. */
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
        if (pinnedKey != key) { pinned.clear(); pinnedKey = key; val d = dir; scope.launch(Dispatchers.IO) { writeStyle(d, key) } }
        val keep = list.map { diskFile(it.key.id).name }.toSet() + STYLE_FILE
        pinned.keys.retainAll(list.mapTo(HashSet()) { it.key.id })
        for (e in list) cache.get(e.key.id)?.let { pinned[e.key.id] = it }
        scope.launch(Dispatchers.IO) { dir.listFiles().orEmpty().filter { it.name !in keep }.forEach { it.delete() } }
        for (e in list) {
            val id = e.key.id
            val file = diskFile(id)
            val cached = (if (pinnedKey == key) pinned[id] else null) ?: cache.get(id)
            if (cached == null) { load(e) { cache.get(id)?.let { b -> pinned[id] = b; scope.launch(Dispatchers.IO) { writePng(file, b) } } }; continue }
            if (verified.add(id)) {
                val gen = generation
                scope.launch {
                    val fresh = withContext(Dispatchers.IO) { try { repo.loadIcon(e, sizePx) } catch (ex: Exception) { null } }
                    if (fresh != null && gen == generation && !fresh.sameAs(cached)) {
                        cache.put(id, fresh); pinned[id] = fresh; withContext(Dispatchers.IO) { writePng(file, fresh) }
                        onChanged?.invoke()
                    } else if (fresh != null && !file.exists()) withContext(Dispatchers.IO) { writePng(file, cached) }
                }
            }
        }
    }

    /** Called on the main thread when a verified icon replaced a different cached one: rows should draw again. */
    var onChanged: (() -> Unit)? = null

    private fun writePng(f: java.io.File, b: Bitmap) {
        try { f.parentFile?.mkdirs(); java.io.FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (e: Exception) { }
    }

    fun cached(e: AppEntry): Bitmap? {
        val id = e.key.id
        val key = styleKey
        val p = if (key != null && pinnedKey == key) pinned[id] else null
        val b = p ?: cache.get(id)
        if (android.os.Looper.myLooper() === android.os.Looper.getMainLooper()) {
            recent[id] = e to android.os.SystemClock.uptimeMillis()
            if (recent.size > 200) recent.remove(recent.keys.first())
            if (b == null) stale[id]?.let { old -> load(e) { replacedStale() }; return old }
        }
        return b
    }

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
     * Task 010 B1/E3: a new icon style. The icons on screen now (the favourites and the rows drawn in the last moments) are
     * drawn in the new style off the main thread first; then every surface switches at once. Icons not drawn yet keep their
     * old look until their new one is ready, so no frame is blank. [done] runs on the main thread after the switch.
     */
    fun restyle(key: String, done: () -> Unit = {}) {
        if (styleKey == null) { setFirstKey(key); done(); return }
        if (key == styleKey && pinnedKey == key) { done(); return }
        val seq = ++restyleSeq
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
                styleKey = key
                for ((k, v) in fresh) cache.put(k, v)
                pinned.clear()
                pinnedKey = key
                for (e in favEntries) fresh[e.key.id]?.let { pinned[e.key.id] = it }
                diskDir?.let { dir ->
                    val favs = favEntries.mapNotNull { e -> fresh[e.key.id]?.let { e.key.id to it } }
                    scope.launch(Dispatchers.IO) {
                        dir.listFiles().orEmpty().forEach { it.delete() }
                        writeStyle(dir, key) // first: a crash before the icons are written leaves fewer files, never wrong ones
                        for ((id, b) in favs) writePng(diskFile(id), b)
                    }
                }
                onRetry?.invoke(); onChanged?.invoke()
                restyleListeners.forEach { it() }
                done()
                // Old icons nobody asked for are let go after a while; a row drawn later asks for its icon as usual.
                mainHandler.postDelayed({ if (seq == restyleSeq) stale.clear() }, STALE_MS)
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

    /** Warms the cache in the background, in the order given, as far as the cache has room (the rows ask for their own first). */
    fun prefetch(list: List<AppEntry>) {
        var room = (cache.maxSize() - cache.size()) / (sizePx * sizePx * 4).coerceAtLeast(1)
        for (e in list) {
            if (room <= 0) break
            if (cached(e) == null) { enqueue(e, urgent = false); room-- }
        }
    }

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
        const val CACHE_BYTES = 40 * 1024 * 1024
        const val WORKERS = 3
        const val STYLE_FILE = "style.txt"
        const val RECENT_MS = 1500L
        const val STALE_MS = 15_000L
    }
}
