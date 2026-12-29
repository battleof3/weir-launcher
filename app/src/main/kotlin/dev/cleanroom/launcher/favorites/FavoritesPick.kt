package dev.cleanroom.launcher.favorites

import dev.cleanroom.launcher.list.AppRow
import dev.cleanroom.launcher.list.ListModel
import dev.cleanroom.launcher.list.AlphabeticalOrder
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey

/** Task 024 A: what the favorites page shows and remembers, without any view (unit-tested). */
class FavoritesPick {
    enum class Part { FAVORITES, SUGGESTIONS, ALL }

    sealed class Row {
        abstract val id: String
        data class Title(val part: Part) : Row() { override val id get() = "t:$part" }
        /** The favorites part without any. */
        data object None : Row() { override val id get() = "none" }
        /** [place] and [count]: in the favorites part, a checked row's position, else 0. [letter]: the section's letter at its first row. */
        class App(val part: Part, val entry: AppEntry, val on: Boolean, val place: Int, val count: Int, val letter: String?, val handle: Boolean) : Row() {
            override val id get() = "$part:${entry.key.id}"
        }
    }

    /** Every stored favorite in order, those that can't be shown included, and between them the ones unchecked here a moment ago. */
    private var slots: List<EntryKey> = emptyList()
    private val slipped = LinkedHashSet<EntryKey>()
    private var suggested: List<EntryKey>? = null
    private var stored: List<EntryKey> = emptyList()

    fun isOn(k: EntryKey) = k in stored

    /** The stored favorites changed, by this page or by something else. */
    fun stored(now: List<EntryKey>) {
        slipped.removeAll(now.toSet())
        slots = merge(slots, now, slipped)
        stored = now
    }

    /** Right before [k] is taken out of the store: its row stays. */
    fun slip(k: EntryKey) { slipped += k }
    fun slippedNow(k: EntryKey) = k in slipped
    /** The favorite after which a slip of [k] is put back; null: first. */
    fun before(k: EntryKey): EntryKey? = slots.take(slots.indexOf(k)).lastOrNull { it in stored }
    /** The user dragged or typed something: what was unchecked is gone from the favorites part. */
    fun settle() { if (slipped.isNotEmpty()) { slipped.clear(); slots = stored } }

    /** Suggestions are made once, from what was most opened when the page came up. */
    fun suggest(entries: List<AppEntry>, usage: Map<EntryKey, Int>) {
        if (suggested != null) return
        suggested = entries.filter { it.key !in stored && (usage[it.key] ?: 0) > 0 }
            .sortedWith(compareByDescending<AppEntry> { usage[it.key] ?: 0 }.then(AlphabeticalOrder)).take(SUGGESTIONS).map { it.key }
    }

    /** [all]: the app list's model; [entries]: every app that can be shown, those not listed too (a favorite may be one). */
    fun rows(all: ListModel, entries: Map<EntryKey, AppEntry>, matches: ((AppEntry) -> Boolean)?): List<Row> {
        val out = ArrayList<Row>()
        if (matches != null) {
            for (r in all.rows) if (r is AppRow && matches(r.entry)) out += Row.App(Part.ALL, r.entry, isOn(r.entry.key), 0, 0, null, false)
            return out
        }
        out += Row.Title(Part.FAVORITES)
        val shown = slots.mapNotNull { entries[it] }
        val count = shown.count { isOn(it.key) }
        var place = 0
        for (e in shown) { val on = isOn(e.key); out += Row.App(Part.FAVORITES, e, on, if (on) ++place else 0, count, null, on) }
        if (shown.isEmpty()) out += Row.None
        val sug = suggested.orEmpty().mapNotNull { entries[it] }
        if (sug.isNotEmpty()) { out += Row.Title(Part.SUGGESTIONS); for (e in sug) out += Row.App(Part.SUGGESTIONS, e, isOn(e.key), 0, 0, null, false) }
        out += Row.Title(Part.ALL)
        for (r in all.rows) if (r is AppRow) out += Row.App(Part.ALL, r.entry, isOn(r.entry.key), 0, 0, r.marker, false)
        return out
    }

    companion object {
        const val SUGGESTIONS = 5

        /** [now] with each of [kept] that isn't in it put back behind the one it followed in [old]. */
        fun merge(old: List<EntryKey>, now: List<EntryKey>, kept: Set<EntryKey>): List<EntryKey> {
            val out = ArrayList(now)
            for ((i, k) in old.withIndex()) {
                if (k !in kept || k in out) continue
                val after = old.subList(0, i).lastOrNull { it in out }
                out.add(if (after == null) 0 else out.indexOf(after) + 1, k)
            }
            return out
        }
    }
}
