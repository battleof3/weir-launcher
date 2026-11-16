package dev.cleanroom.launcher.data

import java.io.File

/**
 * Install time of work-profile apps (spec 01 §3/§6 "first installed within the last 3 days" is per entry).
 *
 * The platform's [android.content.pm.LauncherActivityInfo.getFirstInstallTime] reads the package manager of the calling
 * user, so for a work copy it returns the personal copy's time, and the per-user time is not readable by a normal app.
 * Instead the launcher remembers, per work entry, when it first saw it: that is the moment the callbacks reported the
 * install (the launcher is the always-running home app). Entries met before the first live read of their profile has been
 * completed are given time 0 (old), because nothing says when they were installed. An entry that disappears from a live profile read
 * is forgotten, so a reinstall counts as new again.
 */
class FirstSeenStore(private val file: File) {
    private val times = HashMap<String, Long>()
    private var dirty = false
    private var loaded = false

    @Synchronized
    private fun load() {
        if (loaded) return
        loaded = true
        if (!file.exists()) return
        try {
            file.readLines().forEach { l ->
                val i = l.lastIndexOf('\t')
                if (i > 0) l.substring(i + 1).toLongOrNull()?.let { times[l.substring(0, i)] = it }
            }
        } catch (e: Exception) { /* start empty */ }
    }

    /** Time for the entry [id] (component + profile serial). Unknown entries get [now], or 0 while the profile has not been read live yet. */
    @Synchronized
    fun timeFor(id: String, now: Long): Long {
        load()
        times[id]?.let { return it }
        val t = if (times.containsKey(id.substringBefore('|') + "|")) now else 0L // marker: profile read live before
        times[id] = t; dirty = true
        return t
    }

    /** After a live read of a profile: forget its entries that are no longer there. */
    @Synchronized
    fun retainOnly(serial: Long, present: Set<String>) {
        load()
        val prefix = "$serial|"
        if (times.put(prefix, 0L) == null) dirty = true // from now on, entries new to us in this profile are new installs
        val it = times.keys.iterator()
        while (it.hasNext()) { val k = it.next(); if (k != prefix && k.startsWith(prefix) && k !in present) { it.remove(); dirty = true } }
    }

    @Synchronized
    fun save() {
        load()
        if (!dirty) return
        dirty = false
        try { file.writeText(times.entries.joinToString("") { it.key + "\t" + it.value + "\n" }) } catch (e: Exception) { dirty = true }
    }
}
