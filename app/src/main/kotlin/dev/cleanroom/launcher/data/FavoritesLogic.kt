package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.list.DAY_MS
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey

const val MISSING_KEEP_DAYS = 14L

/** Whether something remembered since [since] is still to be remembered at [now]. */
fun stillKept(since: Long, now: Long) = now - since <= MISSING_KEEP_DAYS * DAY_MS

/**
 * Answer 021, the way back: the entry the user [chose] (a flattened component), for something that moved to another entry of the app
 * because that one left the system's list at [since].
 */
data class WayBack(val chose: String, val since: Long)

/** The installed apps as the system listed them, for the questions the rules below ask. */
class Listed(entries: List<AppEntry>) {
    private val keys = entries.mapTo(HashSet()) { it.key }
    private val byApp = entries.groupBy({ it.packageName to it.key.serial }, { it.key })
    operator fun contains(k: EntryKey) = k in keys
    fun anyOf(pkg: String, serial: Long) = (pkg to serial) in byApp
    /** The app's entry, when it is the only one left. */
    fun only(pkg: String, serial: Long): EntryKey? = byApp[pkg to serial]?.singleOrNull()
}

/**
 * A stored favorite. [missingSince] is set while its entry isn't listed. [way]: it moved here from the entry the user chose. [notTo]: an
 * entry it doesn't move to, because the user removed the favorite that stood there while this one was out of sight.
 */
data class Fav(val key: EntryKey, val packageName: String, val missingSince: Long? = null, val way: WayBack? = null, val notTo: String? = null)

object FavoritesLogic {
    /**
     * Applies spec 01 §6 and 03 §8 with answer 021 after the app list changed. Only profiles in [okSerials] (those whose list was read
     * successfully) are touched. A favorite goes at once only if its app is [definitelyGone]; one whose entry isn't listed moves to
     * the app's only other entry, or is remembered for 14 days; one that moved goes back when the entry the user chose is listed again.
     */
    fun reconcile(
        favs: List<Fav>, entries: List<AppEntry>, okSerials: Set<Long>, now: Long,
        definitelyGone: (packageName: String, serial: Long) -> Boolean = { _, _ -> false },
    ): List<Fav> {
        val listed = Listed(entries)
        val taken = favs.mapTo(HashSet()) { it.key }
        // First everything that is listed, or back: a move must not take a place that belongs to one of these.
        val seen = favs.map { f ->
            if (f.key.serial !in okSerials) return@map f
            val way = f.way?.takeIf { stillKept(it.since, now) }
            val home = way?.let { EntryKey(it.chose, f.key.serial) }
            if (home != null && home in listed && taken.add(home)) { taken.remove(f.key); Fav(home, f.packageName) }
            else if (f.key in listed) f.copy(missingSince = null, way = way, notTo = null)
            else f.copy(way = way)
        }
        return seen.mapNotNull { f ->
            if (f.key.serial !in okSerials || f.key in listed) return@mapNotNull f
            val since = f.missingSince ?: now
            val other = listed.only(f.packageName, f.key.serial)
            when {
                other != null && stillKept(since, now) && other.component != f.notTo && taken.add(other) -> { taken.remove(f.key); Fav(other, f.packageName, null, f.way ?: WayBack(f.key.component, since)) }
                // Answer 001 item 4: a package that is definitely no longer installed in that profile.
                !listed.anyOf(f.packageName, f.key.serial) && definitelyGone(f.packageName, f.key.serial) -> null
                stillKept(since, now) -> f.copy(missingSince = since)
                else -> null
            }
        }
    }

    /** The user removed [key]. Another favorite of the app that is out of sight doesn't take its place: the entry would come right back. */
    fun remove(favs: List<Fav>, key: EntryKey): List<Fav> {
        val pkg = favs.firstOrNull { it.key == key }?.packageName ?: return favs
        return favs.filter { it.key != key }.map { if (it.missingSince != null && it.packageName == pkg && it.key.serial == key.serial) it.copy(notTo = key.component) else it }
    }

    /** The favorites that can be shown now in their [visible] order; the others stay behind the favorite they followed, or first if they followed none. */
    fun reorder(favs: List<Fav>, visible: List<EntryKey>): List<Fav> {
        val shown = visible.toSet()
        val first = favs.takeWhile { it.key !in shown }
        val groups = HashMap<EntryKey, ArrayList<Fav>>()
        var at: ArrayList<Fav>? = null
        for (f in favs.drop(first.size)) { if (f.key in shown) at = ArrayList<Fav>().also { groups[f.key] = it }; at?.add(f) }
        return first + visible.distinct().flatMap { groups[it].orEmpty() }
    }

    /** One hint each time the number of favorites goes past the suggested most (03 §7). */
    fun crosses(before: Int, after: Int) = before <= SUGGESTED && after > SUGGESTED
    const val SUGGESTED = 9
}
