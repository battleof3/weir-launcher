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
        if (pkg == "*") { cache.evictAll(); return }
        for (k in cache.snapshot().keys) if (k.contains("/$pkg/")) cache.remove(k)
    }
}
