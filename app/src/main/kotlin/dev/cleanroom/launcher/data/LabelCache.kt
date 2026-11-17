package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.text.NormalizedLabel
import java.io.File

/**
 * On-disk memory of activity labels, so a cold start does not ask the platform to load ~1,000 labels again (resource loading was
 * about two thirds of the entry load time). It never decides which entries exist: the entry list always comes from the live
 * launcher-apps query; this only replaces the label lookup of an entry that is in it.
 *
 * Staleness: an entry is [get]-able only with the same stamp that was stored with it. The stamp is made by the caller from what
 * changes when an app's resources change (APK path, modification time, size, split count) and is prefixed once per file by the
 * header (locales + launcher build). Packages the platform reports as touched are dropped ([dropPackage]); a locale change clears all.
 */
class LabelCache(private val file: File, private val header: String) {
    class Cached(val label: String, val norm: NormalizedLabel?)
    private class Item(val stamp: String, val label: String, val norm: NormalizedLabel?)
    private val items = java.util.concurrent.ConcurrentHashMap<String, Item>()
    private var dirty = false
    private var loaded = false

    @Synchronized
    fun load() {
        if (loaded) return
        loaded = true
        try {
            if (!file.exists()) return
            file.bufferedReader().use { r ->
                if (r.readLine() != header) return
                while (true) {
                    val l = r.readLine() ?: break
                    val p = l.split('\t')
                    if (p.size >= 3) items[p[0]] = Item(p[1], p[2], if (p.size == 8 && p[7].length == 1) NormalizedLabel(p[3], p[4], p[5], parseStarts(p[6]), p[7][0]) else null)
                }
            }
        } catch (e: Exception) { items.clear() }
    }

    fun get(component: String, stamp: String): Cached? = items[component]?.takeIf { it.stamp == stamp }?.let { Cached(it.label, it.norm) }

    /** [norm] is remembered with the label (not for labels with line breaks, which the file cannot hold unchanged). */
    @Synchronized
    fun put(component: String, stamp: String, label: String, norm: NormalizedLabel?) {
        val old = items[component]
        val n = norm?.takeIf { label.none { c -> c == '\t' || c == '\n' || c == '\r' } }
        if (old != null && old.stamp == stamp && old.label == label && (old.norm != null || n == null)) return
        items[component] = Item(stamp, label, n); dirty = true
    }

    private fun parseStarts(s: String): IntArray = if (s.isEmpty()) IntArray(0) else s.split(',').map { it.toInt() }.toIntArray()

    @Synchronized
    fun dropPackage(pkg: String) {
        if (pkg == "*") { if (items.isNotEmpty()) { items.clear(); dirty = true }; return }
        val prefix = "$pkg/"
        if (items.keys.removeAll { it.startsWith(prefix) }) dirty = true
    }

    /** Keeps only the components in [present] (uninstalled apps do not pile up). */
    @Synchronized
    fun retainOnly(present: Set<String>) {
        if (items.keys.retainAll(present)) dirty = true
    }

    @Synchronized
    fun save() {
        if (!dirty) return
        dirty = false
        try {
            val tmp = File(file.path + ".tmp")
            tmp.bufferedWriter().use { w ->
                w.write(header); w.write("\n")
                for ((k, v) in items) { w.write(k); w.write("\t"); w.write(v.stamp); w.write("\t"); w.write(v.label.replace('\t', ' ').replace('\n', ' ').replace('\r', ' '))
                    val n = v.norm
                    if (n != null) { w.write("\t"); w.write(n.sortKey); w.write("\t"); w.write(n.matchKey); w.write("\t"); w.write(n.rawKey); w.write("\t"); w.write(n.wordStarts.joinToString(",")); w.write("\t"); w.write(n.indexLetter.toString()) }
                    w.write("\n")
                }
            }
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        } catch (e: Exception) { dirty = true }
    }
}
