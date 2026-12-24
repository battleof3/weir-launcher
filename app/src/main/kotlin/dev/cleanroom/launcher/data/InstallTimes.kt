package dev.cleanroom.launcher.data

import java.io.File

/**
 * "First installed" time of one entry in one profile (01 §3 "newly installed", 01 §6 as read by answer 011 §1): the time the package
 * was first installed in that profile, as the system reports it. A package that only comes back (enabled again, unsuspended, its
 * profile unpaused, its storage mounted again) keeps the time it had; one that is uninstalled and installed again gets a new one.
 *
 *  - **Personal profile:** always the platform's time ([android.content.pm.LauncherActivityInfo.getFirstInstallTime]).
 *  - **Work profile:** a normal app can't read that profile's own time; the platform answers with the personal profile's, or 0 when the
 *    app isn't installed there. So an install into the work profile is dated by the platform's install callback, which is remembered
 *    here. Without one the platform's time counts, and an app with none is old when it is met on the profile's first read
 *    ([markRead]) and new when it shows up for the first time later. Installed into both profiles at once, both copies keep the
 *    platform's time, so they sort as a pair.
 *
 * A remembered time is forgotten when the package is really gone from the profile ([forgetGone]).
 */
class InstallTimes(private val file: File) {
    private val decided = HashMap<String, Long>()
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
                if (i > 0) l.substring(i + 1).toLongOrNull()?.let { decided[l.substring(0, i)] = it }
            }
        } catch (e: Exception) { /* start empty */ }
    }

    /**
     * Time of the entry [id] (profile serial + component). [platform] is the platform's time; [work]: the entry is in the work profile;
     * [addedAt] is the time of the latest install callback for its package in this profile, if any; [appeared] says the package was not
     * in the profile's previous live list; [now] is the time of this read (one value for the whole pass, so entries read together tie).
     * With [remember] false nothing is decided or stored (quick paths): remembered decisions still apply.
     */
    @Synchronized
    fun timeFor(id: String, platform: Long, work: Boolean, addedAt: Long?, appeared: Boolean, remember: Boolean = true, now: Long = 0L): Long {
        if (!work && platform > 0L) return platform
        load()
        if (remember && addedAt != null && now - addedAt in 0..FRESH_MS) { // installed just now; an older callback was used when it came
            val t = if (platform > 0L && platform in (addedAt - LATE_MS)..(addedAt + LATE_MS)) platform else addedAt
            if (decided.put(id, t) != t) dirty = true
            return t
        }
        decided[id]?.let { return it }
        if (platform > 0L) return platform
        if (!remember) return 0L
        val t = if (appeared) now else 0L // never seen in this profile before, or met on its first live read: old
        decided[id] = t; dirty = true
        return t
    }

    /** The profile [serial] has now been read live once. */
    @Synchronized
    fun markRead(serial: Long) {
        load()
        if (decided.putIfAbsent("$serial|", 0L) == null) dirty = true
    }

    /** Drops decisions of profile [serial] whose package [gone] reports as not installed any more (reinstalling then starts afresh). */
    @Synchronized
    fun forgetGone(serial: Long, present: Set<String>, gone: (String) -> Boolean) {
        load()
        val prefix = "$serial|"
        val it = decided.keys.iterator()
        while (it.hasNext()) {
            val k = it.next()
            if (!k.startsWith(prefix) || k == prefix || k in present) continue
            val pkg = k.substring(prefix.length).substringBefore('/')
            if (gone(pkg)) { it.remove(); dirty = true }
        }
    }

    @Synchronized
    fun save() {
        load()
        if (!dirty) return
        dirty = false
        try { file.writeText(decided.entries.joinToString("") { it.key + "\t" + it.value + "\n" }) } catch (e: Exception) { dirty = true }
    }

    companion object {
        /** A platform time within this much of the install callback is the same install (installs into both profiles are seconds apart). */
        const val LATE_MS = 60_000L
        /** An install callback counts this long: the reads right after it have used it by then. */
        const val FRESH_MS = 120_000L
        /** More packages than this appearing in one read is a bulk change (profile became available, restore): not "newly installed". */
        const val BULK_PACKAGES = 30

        fun id(serial: Long, component: String) = "$serial|$component"
    }
}
