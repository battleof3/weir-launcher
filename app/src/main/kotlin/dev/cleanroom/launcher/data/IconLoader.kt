package dev.cleanroom.launcher.data

import android.graphics.Bitmap
import android.util.LruCache
import dev.cleanroom.launcher.model.AppEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asynchronous icon loading with an in-memory cache; rows draw a placeholder until the bitmap arrives. */
@OptIn(ExperimentalCoroutinesApi::class)
class IconLoader(private val repo: AppRepository, private val scope: CoroutineScope, val sizePx: Int) {
    private val cache = LruCache<String, Bitmap>(400)
    private val dispatcher = Dispatchers.IO.limitedParallelism(3)
    private val pending = HashMap<String, MutableList<() -> Unit>>() // main thread only

    fun cached(e: AppEntry): Bitmap? = cache.get(e.key.id)

    /** Loads the icon; [done] runs on the main thread after the bitmap is in the cache. */
    fun load(e: AppEntry, done: () -> Unit) {
        val id = e.key.id
        val waiting = pending[id]
        if (waiting != null) { waiting.add(done); return }
        pending[id] = mutableListOf(done)
        scope.launch {
            val bmp = withContext(dispatcher) { try { repo.loadIcon(e, sizePx) } catch (ex: Exception) { null } }
            if (bmp != null) cache.put(id, bmp)
            pending.remove(id)?.forEach { it() }
        }
    }

    fun evict(pkg: String) {
        if (pkg == "*") { cache.evictAll(); return }
        for (k in cache.snapshot().keys) if (k.contains("/$pkg/")) cache.remove(k)
    }
}
