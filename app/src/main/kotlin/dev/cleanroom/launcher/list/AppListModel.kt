package dev.cleanroom.launcher.list

import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey

const val NEW_APP_DAYS = 3L
const val NEW_APP_LIMIT = 10
const val DAY_MS = 24L * 60 * 60 * 1000

sealed interface Row {
    val id: String
}

/** [marker] is the index letter, set only on the first entry of a section. */
class AppRow(val entry: AppEntry, val marker: String?) : Row {
    override val id get() = "a:" + entry.key.id
}

/** Entry shown in the extra section (also stays in its letter section). */
class NewAppRow(val entry: AppEntry) : Row {
    override val id get() = "n:" + entry.key.id
}

/** The launcher's own settings entry, first row of the extra section. */
object SettingsRow : Row {
    override val id get() = "settings"
}

class Section(val letter: String, val firstRow: Int)

class ListModel(val rows: List<Row>, val sections: List<Section>, val extraRow: Int) {
    /** Strip items: favorites marker, sections, more marker. Index into this list = strip index. */
    val stripItems: List<StripItem> =
        listOf(StripItem.Favorites) + sections.map { StripItem.Letter(it.letter) } + StripItem.More

    /** Row index the list should center for a strip index (not valid for the favorites marker). */
    fun rowForStrip(stripIndex: Int): Int = when {
        stripIndex <= 0 -> 0
        stripIndex >= stripItems.size - 1 -> extraRow
        else -> sections[stripIndex - 1].firstRow
    }

    /** Strip index of the section containing [row]. */
    fun stripForRow(row: Int): Int {
        if (row >= extraRow) return stripItems.size - 1
        var idx = 0
        for (i in sections.indices) if (sections[i].firstRow <= row) idx = i + 1
        return idx.coerceAtLeast(if (sections.isEmpty()) 0 else 1)
    }
}

sealed interface StripItem {
    data object Favorites : StripItem
    /** Top marker of the dot button's action picker: the built-in actions at its head (task 004 A1). */
    data object Actions : StripItem
    data class Letter(val letter: String) : StripItem
    data object More : StripItem
}

object AppListBuilder {
    fun build(
        entries: List<AppEntry>,
        mostUsed: Boolean,
        usage: Map<EntryKey, Int>,
        now: Long,
        /** Task 024 F3: whether the newly installed apps follow the settings entry. */
        recent: Boolean = true,
        /** Task 012 E: entries that are not listed (nor in the strip, the new apps, or the action picker, which reads this model). */
        hidden: (AppEntry) -> Boolean = { false },
    ): ListModel {
        @Suppress("NAME_SHADOWING") val entries = if (entries.any(hidden)) entries.filterNot(hidden) else entries
        val order = if (mostUsed) mostUsedOrder(usage) else AlphabeticalOrder
        val groups = entries.groupBy { it.norm.indexLetter }
        val letters = ('A'..'Z').toList()
        val ordered = listOf('#') + letters
        val rows = ArrayList<Row>(entries.size + 12)
        val sections = ArrayList<Section>()
        for (l in ordered) {
            val g = groups[l] ?: continue
            sections.add(Section(l.toString(), rows.size))
            g.sortedWith(order).forEachIndexed { i, e -> rows.add(AppRow(e, if (i == 0) l.toString() else null)) }
        }
        val extra = rows.size
        rows.add(SettingsRow)
        if (recent) entries.filter { it.firstInstallTime > now - NEW_APP_DAYS * DAY_MS }
            .sortedWith(compareByDescending<AppEntry> { it.firstInstallTime }.then(AlphabeticalOrder))
            .take(NEW_APP_LIMIT)
            .forEach { rows.add(NewAppRow(it)) }
        return ListModel(rows, sections, extra)
    }
}

/** The letters of the strip as last saved: `#` and A-Z, each once; anything else in a damaged file is left out. */
fun cachedStripLetters(text: String): List<String> = text.filter { it == '#' || it in 'A'..'Z' }.toList().distinct().map { it.toString() }

/**
 * Where a strip touch made on a letter that the loaded list does not have leads: the first section after that letter (the strip
 * shown before the list had loaded may carry letters without apps), else the more marker. Strip order is `#`, A-Z.
 */
fun stripIndexAfter(items: List<StripItem>, item: StripItem): Int {
    val order = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    val at = (item as? StripItem.Letter)?.letter?.let { order.indexOf(it) } ?: return items.size - 1
    val i = items.indexOfFirst { it is StripItem.Letter && order.indexOf(it.letter) > at }
    return if (i >= 0) i else items.size - 1
}
