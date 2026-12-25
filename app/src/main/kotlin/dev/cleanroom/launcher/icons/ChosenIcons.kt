package dev.cleanroom.launcher.icons

import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.theme.Contrast
import java.io.File

/**
 * Task 013 A3: the icon chosen for one launcher entry: a drawable of a pack, or the app's own icon ([pkg] empty). [calendar]:
 * [name] is the prefix of a pack's calendar row, so the icon goes on following the date.
 */
data class IconPick(val pkg: String, val name: String, val calendar: Boolean = false) {
    val own get() = pkg.isEmpty()
    companion object { val OWN = IconPick("", "") }
}

/**
 * What drawing from a pack needs to know; there is none while the pack is not installed or is disabled. [siblings]: the installed
 * single-color variants of the same family, in the family table's order (015 C1), with their line colors in [art] where two of
 * them have to be compared.
 */
data class PickSource(
    val pkg: String, val stamp: String, val singleColor: Boolean, val tone: Tone = if (singleColor) Tone.LIGHT else Tone.MULTI,
    val siblings: List<PickSource> = emptyList(), val art: PackArt? = null,
) {
    /** The color of its light (or dark) lines. */
    fun lines(light: Boolean): Int = art?.let { if (light) it.night else it.day } ?: if (light) Contrast.OPAQUE_WHITE else Contrast.OPAQUE_BLACK
}

/** Every chosen icon with the packs they come from, as part of an [IconStyle]. */
data class PickSet(val picks: Map<String, IconPick> = emptyMap(), val sources: Map<String, PickSource> = emptyMap()) {
    /** Names this state in the key of the icons on screen: any choice, or any change of a pack that is used, is a new look. */
    val key: String = if (picks.isEmpty()) "" else {
        var h = -0x340d631b7bdddcdbL // FNV-1a, 64 bits
        fun add(s: String) { for (c in s) h = (h xor c.code.toLong()) * 0x100000001b3L; h = (h xor 1L) * 0x100000001b3L }
        for (id in picks.keys.sorted()) { val p = picks.getValue(id); add(id); add(p.pkg); add(p.name); add(p.calendar.toString()); sources[p.pkg].let { v -> add(v?.stamp ?: "-"); v?.siblings?.forEach { add(it.pkg + it.stamp) } } }
        java.lang.Long.toHexString(h)
    }
    val calendar: Boolean = picks.values.any { it.calendar }
    companion object { val NONE = PickSet() }
}

/** The file with the chosen icons: one line per entry (entry id, pack, name, kind). Read and written on the icon thread only. */
class ChosenIconStore(private val file: File) {
    @Volatile var picks: Map<String, IconPick> = emptyMap()
        private set

    fun load() { picks = try { if (file.exists()) decode(file.readLines()) else emptyMap() } catch (e: Exception) { emptyMap() } }

    /** Returns whether anything changed. */
    fun set(next: Map<String, IconPick>): Boolean {
        if (next == picks) return false
        picks = next
        try {
            if (next.isEmpty()) file.delete() else {
                val tmp = File(file.path + ".tmp")
                tmp.writeText(encode(next))
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            }
        } catch (e: Exception) { android.util.Log.w(PackIndex.TAG, "chosen icons not saved: ${e.javaClass.simpleName}") }
        return true
    }

    companion object {
        fun encode(m: Map<String, IconPick>): String = m.entries.joinToString("") { (id, p) -> "$id\t${p.pkg}\t${p.name}\t${if (p.calendar) "c" else "d"}\n" }
        fun decode(lines: List<String>): Map<String, IconPick> {
            val out = LinkedHashMap<String, IconPick>()
            for (l in lines) {
                val p = l.split('\t')
                if (p.size != 4 || '/' !in p[0]) continue
                if (p[1].isNotEmpty() && !AppFilter.validName(p[2])) continue
                out[p[0]] = if (p[1].isEmpty()) IconPick.OWN else IconPick(p[1], p[2], p[3] == "c")
            }
            return out
        }

        private fun key(id: String): EntryKey? { val s = id.indexOf('/'); return id.substring(0, s).toLongOrNull()?.let { EntryKey(id.substring(s + 1), it) } }

        /**
         * A3, with the favorites' rules (01 §6): the choice of an app that is definitely no longer installed goes, also when that
         * happened while the launcher was not running, and so do those of a removed profile. An app that is only out of reach
         * (disabled, suspended, its storage unmounted) keeps its choice for as long as that lasts. An update that renamed the app's only activity takes it along.
         */
        fun reconcile(
            picks: Map<String, IconPick>, entries: List<AppEntry>, okSerials: Set<Long>,
            profileGone: (Long) -> Boolean, packageGone: (String, Long) -> Boolean,
        ): Map<String, IconPick> {
            if (picks.isEmpty()) return picks
            val present = entries.mapTo(HashSet()) { it.key.id }
            val out = LinkedHashMap<String, IconPick>()
            for ((id, p) in picks) {
                val k = key(id) ?: continue
                if (id in present) { out[id] = p; continue }
                if (k.serial !in okSerials) { if (!profileGone(k.serial)) out[id] = p; continue }
                val pkg = k.component.substringBefore('/')
                val same = entries.filter { it.packageName == pkg && it.key.serial == k.serial }
                if (same.isNotEmpty()) {
                    val target = same.singleOrNull()?.key?.id
                    if (target != null && target !in picks) out[target] = p
                    // Several activities, and this one is not among them now: it may be switched off for a while.
                    else out[id] = p
                    continue
                }
                if (!packageGone(pkg, k.serial)) out[id] = p
            }
            return out
        }
    }
}
