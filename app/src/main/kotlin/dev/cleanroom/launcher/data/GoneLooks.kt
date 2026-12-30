package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.model.AppEntry

/** An app counts as uninstalled once it was found missing twice, at least [apartMs] apart, and not seen in between. Any thread. */
class GoneLooks(private val apartMs: Long) {
    private val first = HashMap<Pair<String, Long>, Long>()

    /** [missing]: what a look at [now] found. True: gone; false: installed; null: missing for the first time, or not long enough: look again. */
    @Synchronized fun look(pkg: String, serial: Long, missing: Boolean, now: Long): Boolean? {
        if (!missing) { first.remove(pkg to serial); return false }
        return if (now - first.getOrPut(pkg to serial) { now } >= apartMs) true else null
    }

    /** These apps are listed: an earlier look at one of them no longer counts. */
    @Synchronized fun here(entries: List<AppEntry>) { if (first.isNotEmpty()) for (e in entries) first.remove(e.packageName to e.key.serial) }
}
