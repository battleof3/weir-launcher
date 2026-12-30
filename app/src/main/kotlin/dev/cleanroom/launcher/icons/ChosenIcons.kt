package dev.cleanroom.launcher.icons

import dev.cleanroom.launcher.data.Listed
import dev.cleanroom.launcher.data.stillKept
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

/**
 * Answer 021: an entry without an icon of its own shows the one chosen for [from], an entry of the same app that isn't listed since about
 * [since], because it is the only one left. [open]: it goes back when that entry returns; false: it is this entry's own by now, by the
 * user's hand or after 14 days, and is not lent again until then.
 */
data class IconLoan(val from: String, val since: Long, val open: Boolean = true)

/** Every chosen icon by entry id, those lent included, and the loans by the id of the entry that has one. */
data class ChosenIcons(val picks: Map<String, IconPick> = emptyMap(), val loans: Map<String, IconLoan> = emptyMap()) {
    /** How many icons the user chose. */
    val count get() = picks.size - loans.count { it.value.open && it.key in picks }
    /** The user's choice for one entry; null: none. */
    fun with(id: String, pick: IconPick?) = ChosenIcons(if (pick == null) picks - id else picks + (id to pick), loans[id]?.let { loans + (id to it.copy(open = false)) } ?: loans)
}

/** The file with the chosen icons: one line per entry (entry id, pack, name, kind), then one per loan. Read and written on the icon thread only. */
class ChosenIconStore(private val file: File) {
    @Volatile var now = ChosenIcons()
        private set
    val picks get() = now.picks

    fun load() { now = try { if (file.exists()) decode(file.readLines()) else ChosenIcons() } catch (e: Exception) { ChosenIcons() } }

    /** Returns whether anything changed. */
    fun set(next: ChosenIcons): Boolean {
        if (next == now) return false
        now = next
        try {
            if (next.picks.isEmpty()) file.delete() else {
                val tmp = File(file.path + ".tmp")
                tmp.writeText(encode(next))
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            }
        } catch (e: Exception) { android.util.Log.w(PackIndex.TAG, "chosen icons not saved: ${e.javaClass.simpleName}") }
        return true
    }

    companion object {
        private const val LOAN = "loan"
        fun encode(m: ChosenIcons): String = m.picks.entries.joinToString("") { (id, p) -> "$id\t${p.pkg}\t${p.name}\t${if (p.calendar) "c" else "d"}\n" } +
            m.loans.entries.joinToString("") { (id, l) -> "$LOAN\t$id\t${l.from}\t${l.since}\t${if (l.open) 1 else 0}\n" } // five parts: a build from before leaves the line out
        fun decode(lines: List<String>): ChosenIcons {
            val out = LinkedHashMap<String, IconPick>(); val loans = LinkedHashMap<String, IconLoan>()
            for (l in lines) {
                val p = l.split('\t')
                if (p.size == 5 && p[0] == LOAN && '/' in p[1] && '/' in p[2]) { p[3].toLongOrNull()?.let { loans[p[1]] = IconLoan(p[2], it, p[4] == "1") }; continue }
                if (p.size != 4 || '/' !in p[0]) continue
                if (p[1].isNotEmpty() && !AppFilter.validName(p[2])) continue
                out[p[0]] = if (p[1].isEmpty()) IconPick.OWN else IconPick(p[1], p[2], p[3] == "c")
            }
            return ChosenIcons(out, loans)
        }

        private fun key(id: String): EntryKey? { val s = id.indexOf('/'); return id.substring(0, s).toLongOrNull()?.let { EntryKey(id.substring(s + 1), it) } }

        /**
         * A3 with answer 021: the choice of an app that is definitely no longer installed goes, also when that happened while the launcher
         * was not running, and so do those of a removed profile. An entry that isn't listed keeps its choice for as long as its app is
         * installed. Meanwhile the app's only entry left shows it, if it has none of its own; [cameFrom]: the entry that the
         * favorite standing there came from, whose icon is preferred.
         */
        fun reconcile(
            was: ChosenIcons, entries: List<AppEntry>, okSerials: Set<Long>, now: Long,
            profileGone: (Long) -> Boolean, packageGone: (String, Long) -> Boolean, cameFrom: (EntryKey) -> EntryKey? = { null },
        ): ChosenIcons {
            if (was.picks.isEmpty()) return if (was.loans.isEmpty()) was else ChosenIcons()
            val listed = Listed(entries)
            val picks = LinkedHashMap(was.picks); val loans = LinkedHashMap(was.loans)
            for ((id, l) in was.loans) {
                val from = key(l.from) ?: continue
                if (from.serial !in okSerials) continue
                val kept = l.open && stillKept(l.since, now)
                if (from in listed) { loans.remove(id); if (kept) picks.remove(id) } else if (l.open && !kept) loans[id] = l.copy(open = false)
            }
            val waiting = LinkedHashMap<EntryKey, ArrayList<EntryKey>>() // the only entry left -> those whose icon it could show
            for (id in picks.keys.toList()) {
                val k = key(id)
                if (k == null) { picks.remove(id); continue }
                if (k in listed) continue
                if (k.serial !in okSerials) { if (profileGone(k.serial)) picks.remove(id); continue }
                val pkg = k.component.substringBefore('/')
                if (!listed.anyOf(pkg, k.serial)) { if (packageGone(pkg, k.serial)) picks.remove(id); continue }
                if (loans[id]?.open != true) listed.only(pkg, k.serial)?.let { waiting.getOrPut(it) { ArrayList() }.add(k) }
            }
            for ((only, from) in waiting) {
                if (only.id in picks || only.id in loans) continue
                val lender = cameFrom(only)?.takeIf { it in from } ?: from.first()
                for ((id, l) in loans.entries.toList().map { it.toPair() }) if (l.open && l.from == lender.id) { loans.remove(id); picks.remove(id) }
                picks[only.id] = picks.getValue(lender.id); loans[only.id] = IconLoan(lender.id, now)
            }
            loans.values.removeAll { it.from !in picks }
            return ChosenIcons(picks, loans)
        }
    }
}
