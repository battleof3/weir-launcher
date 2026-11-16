package dev.cleanroom.launcher

import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/** Cold-start markers (logcat tag LauncherPerf); each name is logged once per process. Cheap enough to stay in. */
object Perf {
    private val seen = ConcurrentHashMap.newKeySet<String>()
    fun once(name: String) {
        if (seen.add(name)) Log.i("LauncherPerf", name)
    }

    /** Logs a duration once per name and process, e.g. "loadList 3120 ms"; the first word is the marker name. */
    fun span(name: String, startNanos: Long) {
        if (seen.add("span:$name")) Log.i("LauncherPerf", "$name span ${(System.nanoTime() - startNanos) / 1_000_000} ms")
    }
}
