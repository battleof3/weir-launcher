package dev.cleanroom.launcher.data

import java.io.File

/**
 * "First installed" time of one entry in one profile (spec 01 §3 "newly installed", 01 §6), the same rule for every profile.
 *
 * The platform's [android.content.pm.LauncherActivityInfo.getFirstInstallTime] is the time of the package as the calling (personal)
 * user's package manager knows it; the per-profile time is not readable by a normal app. So the platform time is the base for
 * every entry of every profile. One correction exists, because the base is wrong in exactly one case: a package that was already
 * installed (in the other profile) long before it was installed into this profile. When the launcher itself saw such an install
 * (an "added" callback for a package that was not in the profile's list before and was not just removed, which is what an update
 * looks like) more than [LATE_MS] after the platform time, that callback's time is used and remembered here.
 *
 * Never derived from availability events: disabling and enabling an app (or pausing a profile) neither creates nor drops a
 * decision. A remembered decision is only forgotten when the package is really gone from the profile ([forgetGone]).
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
     * Time of the entry [id] (profile serial + component). [platform] is the platform's time; [addedAt] is the time of an install
     * callback for its package in this profile if one was seen after the last read, and [newToProfile] says the package was not in the profile's
     * previous list. Remembered decisions win.
     */
    @Synchronized
    fun timeFor(id: String, platform: Long, addedAt: Long?, newToProfile: Boolean, remember: Boolean = true): Long {
        load()
        decided[id]?.let { return it }
        if (addedAt != null && newToProfile && addedAt - platform > LATE_MS) {
            if (remember) { decided[id] = addedAt; dirty = true }
            return addedAt
        }
        return platform
    }

    /** Drops decisions of profile [serial] whose package [gone] reports as not installed any more (reinstalling then starts afresh). */
    @Synchronized
    fun forgetGone(serial: Long, present: Set<String>, gone: (String) -> Boolean) {
        load()
        val prefix = "$serial|"
        val it = decided.keys.iterator()
        while (it.hasNext()) {
            val k = it.next()
            if (!k.startsWith(prefix) || k in present) continue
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
        /** An install callback must be this much later than the platform time to count (installs into both profiles are seconds apart). */
        const val LATE_MS = 60_000L

        fun id(serial: Long, component: String) = "$serial|$component"
    }
}
