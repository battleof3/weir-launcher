package dev.cleanroom.launcher.data

import java.io.File

/**
 * "First installed" time of an app in one profile (01 §3 "newly installed", 01 §6 as read by answers 011 §1 and 012 §1).
 *
 *  - **The launcher's own profile:** always the platform's time ([android.content.pm.LauncherActivityInfo.getFirstInstallTime]).
 *  - **Any other profile:** a normal app can't read that profile's own time (the platform answers with the personal profile's, or
 *    nothing), so the time is the moment the launcher first learned of the package there: the install callback ([installed]), or the
 *    read that found a package not met before ([seen]). A stored record of every package seen in the profile tells a new package from
 *    one that came back (enabled, unsuspended, its profile unpaused). The first read of a profile records what is there as old (0).
 *
 * A package leaves the record when the system reports its removal ([removed]) or a read finds it no longer installed ([seen]).
 */
class InstallTimes(private val file: File, private val legacy: File? = null) {
    /** "serial|package" -> time (0 = old); "serial|" marks a profile that has been read. */
    private val record = HashMap<String, Long>()
    private var dirty = false
    private var loaded = false

    @Synchronized
    private fun load() {
        if (loaded) return
        loaded = true
        try {
            if (file.exists()) { read(file) { k, t -> record[k] = t }; return }
            // The file of builds before answer 012 held a few entries by component. Their times are kept; its profile marks are not, so
            // the next read counts as the profile's first and lists nothing else as new.
            if (legacy != null && legacy.exists()) read(legacy) { k, t ->
                if ('/' in k && !k.startsWith("0|")) { val p = k.substringBefore('/'); record[p] = maxOf(t, record[p] ?: 0L); dirty = true }
            }
        } catch (e: Exception) { /* start empty */ }
    }

    private fun read(f: File, add: (String, Long) -> Unit) = f.readLines().forEach { l ->
        val i = l.lastIndexOf('\t')
        if (i > 0) l.substring(i + 1).toLongOrNull()?.let { add(l.substring(0, i), it) }
    }

    /** Time of [pkg] in profile [serial]; [platform] is the platform's time, [own]: the launcher's own profile. Decides nothing. */
    @Synchronized
    fun timeFor(serial: Long, pkg: String, platform: Long, own: Boolean): Long {
        if (own) return platform
        load()
        return record[id(serial, pkg)] ?: 0L
    }

    /** The system reported an install of [pkg] into another profile at [at]: always new. [platform]: see [tie]. */
    @Synchronized
    fun installed(serial: Long, pkg: String, at: Long, platform: Long) {
        load()
        put(id(serial, pkg), tie(at, platform))
    }

    /**
     * Another profile was read live and lists [present] (package -> platform time; suspended ones too). Packages not in the record are
     * new, except on the profile's first read. Recorded packages that are not listed stay unless [gone] says they are not installed.
     */
    @Synchronized
    fun seen(serial: Long, present: Map<String, Long>, now: Long, gone: (String) -> Boolean) {
        load()
        if (present.isEmpty()) return // no managed profile is without apps: not a usable read
        val prefix = id(serial, "")
        val first = prefix !in record
        for ((pkg, platform) in present) {
            val k = prefix + pkg
            if (k !in record) put(k, if (first) 0L else tie(now, platform))
        }
        if (first) put(prefix, 0L)
        val missing = record.keys.filter { it.startsWith(prefix) && it != prefix && it.substring(prefix.length) !in present }
        for (k in missing) if (gone(k.substring(prefix.length))) { record.remove(k); dirty = true }
    }

    /** The system reported that [pkg] was removed from the profile. */
    @Synchronized
    fun removed(serial: Long, pkg: String) {
        load()
        if (record.remove(id(serial, pkg)) != null) dirty = true
    }

    /** Serial numbers of the other profiles on record. */
    @Synchronized
    fun profiles(): Set<Long> {
        load()
        return record.keys.mapNotNullTo(HashSet()) { it.substringBefore('|').toLongOrNull() }
    }

    /** The profile itself was removed from the device. */
    @Synchronized
    fun forgetProfile(serial: Long) {
        load()
        if (record.keys.removeAll { it.startsWith(id(serial, "")) }) dirty = true
    }

    @Synchronized
    fun save() {
        load()
        if (!dirty) return
        dirty = false
        try { // written aside and renamed: half a record would make the missing packages look new
            val tmp = File(file.path + ".tmp")
            tmp.writeText(record.entries.joinToString("") { it.key + "\t" + it.value + "\n" })
            if (!tmp.renameTo(file)) dirty = true else legacy?.delete()
        } catch (e: Exception) { dirty = true }
    }

    private fun put(k: String, t: Long) { if (record.put(k, t) != t) dirty = true }

    companion object {
        /** A platform time within this much is the same install: installed into both profiles at once, the two copies sort as a pair. */
        const val LATE_MS = 60_000L
        private fun tie(at: Long, platform: Long) = if (platform > 0L && platform in (at - LATE_MS)..(at + LATE_MS)) platform else at
        private fun id(serial: Long, pkg: String) = "$serial|$pkg"
    }
}
