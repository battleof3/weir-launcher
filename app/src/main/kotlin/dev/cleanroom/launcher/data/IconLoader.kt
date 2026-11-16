package dev.cleanroom.launcher.data

import android.graphics.Bitmap
import android.util.LruCache
import dev.cleanroom.launcher.model.AppEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Asynchronous icon loading with an in-memory cache; rows draw a placeholder until the bitmap arrives.
 * Rows ask again whenever they draw without an icon, so an existing row never stays on a placeholder:
 * a failed attempt is only repeated after [retryFailed] (called when a fresh app list was published).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class IconLoader(private val repo: AppRepository, private val scope: CoroutineScope, val sizePx: Int) {
    private val cache = LruCache<String, Bitmap>(600)
    private val dispatcher = Dispatchers.IO.limitedParallelism(3)
    private val pending = HashMap<String, MutableList<() -> Unit>>() // main thread only
    private val failed = HashSet<String>() // main thread only
    private var generation = 0

    // Icons of the favourites are kept on disk (PNG, the same bitmaps the rows draw), so a cold start can draw Home with real
    // icons at once instead of after the platform has been asked for each one.
    private var diskDir: java.io.File? = null
    private fun diskFile(id: String) = java.io.File(diskDir, android.util.Base64.encodeToString(id.toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING) + ".png")

    /** Reads the persisted favourite icons into the cache. IO thread, once, right at process start. */
    fun preloadPersisted(dir: java.io.File) {
        diskDir = dir
        for (f in dir.listFiles().orEmpty()) {
            val id = try { String(android.util.Base64.decode(f.name.removeSuffix(".png"), android.util.Base64.URL_SAFE)) } catch (e: Exception) { continue }
            val bmp = android.graphics.BitmapFactory.decodeFile(f.path) ?: continue
            if (cache.get(id) == null) cache.put(id, bmp)
        }
    }

    /**
     * Keeps exactly the icons of [list] on disk (main thread; files are written on the IO dispatcher). The first call per
     * process also reloads each icon from the platform and replaces the persisted one when it differs (app updated while the
     * launcher was not running).
     */
    private var verified = HashSet<String>()
    fun keepOnDisk(list: List<AppEntry>) {
        val dir = diskDir ?: return
        val keep = list.map { diskFile(it.key.id).name }.toSet()
        scope.launch(dispatcher) { dir.listFiles().orEmpty().filter { it.name !in keep }.forEach { it.delete() } }
        for (e in list) {
            val id = e.key.id
            val file = diskFile(id)
            val cached = cache.get(id)
            if (cached == null) { load(e) { cache.get(id)?.let { b -> scope.launch(dispatcher) { writePng(file, b) } } }; continue }
            if (verified.add(id)) {
                val gen = generation
                scope.launch {
                    val fresh = withContext(dispatcher) { try { repo.loadIcon(e, sizePx) } catch (ex: Exception) { null } }
                    if (fresh != null && gen == generation && !fresh.sameAs(cached)) {
                        cache.put(id, fresh); withContext(dispatcher) { writePng(file, fresh) }
                        onChanged?.invoke()
                    } else if (fresh != null && !file.exists()) withContext(dispatcher) { writePng(file, cached) }
                }
            }
        }
    }

    /** Called on the main thread when a verified icon replaced a different cached one: rows should draw again. */
    var onChanged: (() -> Unit)? = null

    private fun writePng(f: java.io.File, b: Bitmap) {
        try { f.parentFile?.mkdirs(); java.io.FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (e: Exception) { }
    }

    fun cached(e: AppEntry): Bitmap? = cache.get(e.key.id)

    /** Loads the icon; [done] runs on the main thread after the attempt (successful or not). */
    fun load(e: AppEntry, done: () -> Unit = {}) {
        val id = e.key.id
        if (id in failed) return
        val waiting = pending[id]
        if (waiting != null) { waiting.add(done); return }
        pending[id] = mutableListOf(done)
        val gen = generation
        scope.launch {
            val bmp = withContext(dispatcher) { try { repo.loadIcon(e, sizePx) } catch (ex: Exception) { null } }
            val callbacks = pending.remove(id)
            if (gen != generation) { // invalidated while loading: the result may be stale, ask again
                callbacks?.forEach { it() }
                return@launch
            }
            if (bmp != null) cache.put(id, bmp) else failed.add(id)
            callbacks?.forEach { it() }
        }
    }

    /** Warms the cache in the background (list order), a few at a time. */
    fun prefetch(list: List<AppEntry>) {
        for (e in list) if (cached(e) == null) load(e)
    }

    /** Forget failures so that rows still showing a placeholder try again on their next draw. */
    fun retryFailed() { failed.clear() }

    fun evict(pkg: String) {
        generation++
        failed.clear()
        verified.clear()
        if (pkg == "*") { cache.evictAll(); return }
        for (k in cache.snapshot().keys) if (k.contains("/$pkg/")) cache.remove(k)
    }
}
