package dev.cleanroom.launcher.list

import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey

/** Character by character, digit runs compared as numbers ("App 2" < "App 10"). */
fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca in '0'..'9' && cb in '0'..'9') {
            var ie = i
            while (ie < a.length && a[ie] in '0'..'9') ie++
            var je = j
            while (je < b.length && b[je] in '0'..'9') je++
            val na = a.substring(i, ie).trimStart('0')
            val nb = b.substring(j, je).trimStart('0')
            if (na.length != nb.length) return na.length.compareTo(nb.length)
            val c = na.compareTo(nb)
            if (c != 0) return c
            i = ie
            j = je
        } else {
            if (ca != cb) return ca.compareTo(cb)
            i++
            j++
        }
    }
    return (a.length - i).compareTo(b.length - j)
}

/** Strictly alphabetical, total and stable (spec 01 §3). */
val AlphabeticalOrder: Comparator<AppEntry> = Comparator { x, y ->
    var c = naturalCompare(x.norm.sortKey, y.norm.sortKey)
    if (c == 0) c = x.label.compareTo(y.label)
    if (c == 0) c = x.isWork.compareTo(y.isWork) // personal (false) first
    if (c == 0) c = x.key.component.compareTo(y.key.component)
    if (c == 0) c = x.key.serial.compareTo(y.key.serial)
    c
}

/** Most-used first; equal usage falls back to alphabetical. */
fun mostUsedOrder(usage: Map<EntryKey, Int>): Comparator<AppEntry> = Comparator { x, y ->
    val c = (usage[y.key] ?: 0).compareTo(usage[x.key] ?: 0)
    if (c != 0) c else AlphabeticalOrder.compare(x, y)
}
