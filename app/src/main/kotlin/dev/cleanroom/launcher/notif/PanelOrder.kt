package dev.cleanroom.launcher.notif

/**
 * Order of the entries of an OPEN notification panel (round 6). A fresh open uses the §5 order ([fresh] as given). While the
 * panel stays open, entries that are already shown keep their relative positions when they update, so a tap never lands
 * on another entry because the one under the finger moved (an update or a progress step makes a notification "new" in the
 * §5 order, which would lift it to the top).
 *
 * New arrivals: each is placed directly after its predecessor in the §5 order (so the on-screen positions of the entries
 * above it do not change). One with no predecessor (it would be first) goes to the top: at the scroll top it is seen there
 * (like a fresh open), otherwise it is above the visible part and the list view keeps what the user sees anchored.
 * Entries that are gone disappear; nothing else moves.
 */
fun <T> stableOrder(displayed: List<String>, fresh: List<T>, key: (T) -> String): List<T> {
    if (displayed.isEmpty()) return fresh
    val byKey = fresh.associateBy(key)
    val result = ArrayList<T>()
    for (k in displayed) byKey[k]?.let { result.add(it) }
    val shown = HashSet<String>(displayed)
    val placed = HashSet<String>(result.map(key))
    var prev: String? = null // key of the previous entry in §5 order that is in the result
    for (e in fresh) {
        val k = key(e)
        if (k in shown) { prev = k; continue }
        // a new entry
        val at = if (prev == null) 0 else result.indexOfFirst { key(it) == prev } + 1
        result.add(at, e); placed.add(k)
        prev = k
    }
    return result
}
