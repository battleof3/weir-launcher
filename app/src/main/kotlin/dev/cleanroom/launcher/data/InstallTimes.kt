package dev.cleanroom.launcher.data

import java.io.File

/**
 * "First installed" time of one entry in one profile (spec 01 §3 "newly installed", 01 §6), one rule for every profile.
 *
 * The platform's [android.content.pm.LauncherActivityInfo.getFirstInstallTime] is the time of the package as the calling (personal)
 * user's package manager knows it; the per-profile time is not readable by a normal app. So the platform time is the base for
 * every entry of every profile, and the launcher decides for itself in the cases where that base is wrong or where 01 §6 says
 * the app counts as newly installed again:
 *
 *  - **Became available** (01 §6 "App installed (new package, or a package became available)"): a package that appears in a
 *    profile's list although the previous live list of that profile did not hold it (installed, enabled again, unsuspended,
 *    installed into the work profile later than into the personal one, ...) is new at that moment, in either profile, whatever
 *    the platform time says. The moment is the install callback's time when one was seen shortly before, else the time of the
 *    read; a platform time that is just as recent (a real fresh install) is used as it is, so packages installed into both profiles
 *    at once keep the same time and sort as personal/work pairs. The decision is remembered here and replaces an older one.
 *  - **Not installed for the personal user at all** (a work-only app): the platform answers 0. Such an entry keeps 0 (old) when
 *    it is met on the very first live read of a profile ([markRead]); it is new when it appears later (the rule above).
 *
 * Callback times are only used while they are fresh ([FRESH_MS]): a callback seen long ago (an earlier install into the work profile)
 * must not become the time of a later re-enable, which is what made the work and personal copies differ after a disable/enable.
 * A remembered decision is only forgotten when the package is really gone from the profile ([forgetGone]).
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
     * Time of the entry [id] (profile serial + component). [platform] is the platform's time; [addedAt] is the time of the latest install
     * callback for its package in this profile, if any; [becameAvailable] says the package was not in the profile's previous live list
     * (see the class comment); [now] is the time of this read (one value for the whole pass, so entries read together tie).
     * With [remember] false nothing is decided or stored (quick paths): remembered decisions still apply.
     */
    @Synchronized
    fun timeFor(id: String, platform: Long, addedAt: Long?, becameAvailable: Boolean, remember: Boolean = true, now: Long = 0L): Long {
        load()
        if (becameAvailable && remember) {
            val t = newTime(platform, addedAt, now)
            decided[id] = t; dirty = true
            return t
        }
        decided[id]?.let { return it }
        if (platform <= 0L) {
            if (!remember) return 0L
            decided[id] = 0L; dirty = true // met on the first live read of the profile (or without a baseline): old
            return 0L
        }
        return platform
    }

    private fun newTime(platform: Long, addedAt: Long?, now: Long): Long {
        val base = addedAt?.takeIf { now - it in 0..FRESH_MS } ?: now
        return if (platform > 0L && platform in (base - LATE_MS)..(base + LATE_MS)) platform else base
    }

    /** The profile [serial] has now been read live once: entries that first show up later are installs the launcher witnessed. */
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
        /** A platform time within this much of the moment the launcher saw the package appear is a fresh install (installs into both profiles are seconds apart). */
        const val LATE_MS = 60_000L
        /** An install callback older than this is not the reason a package appears now. */
        const val FRESH_MS = 120_000L
        /** More packages than this appearing in one read is a bulk change (profile became available, restore): not "newly installed". */
        const val BULK_PACKAGES = 30

        fun id(serial: Long, component: String) = "$serial|$component"
    }
}
