package dev.cleanroom.launcher

import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/** Cold-start markers (logcat tag LauncherPerf); each name is logged once per process. Cheap enough to stay in. */
object Perf {
    private val seen = ConcurrentHashMap.newKeySet<String>()
    fun once(name: String) {
        if (seen.add(name)) Log.i("LauncherPerf", name)
    }
}
