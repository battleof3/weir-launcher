package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.list.DAY_MS
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey

const val MISSING_KEEP_DAYS = 14L

/** A stored favourite. [missingSince] is set while its app is temporarily unavailable. */
data class Fav(val key: EntryKey, val packageName: String, val missingSince: Long? = null)

object FavouritesLogic {
    /**
     * Applies spec 01 §6 / 03 §8 after the app list changed. Only profiles in [okSerials] (those whose
     * list was read successfully) are touched; others are left as they are.
     */
    fun reconcile(favs: List<Fav>, entries: List<AppEntry>, okSerials: Set<Long>, now: Long): List<Fav> {
        val present = entries.mapTo(HashSet()) { it.key }
        val taken = favs.mapTo(HashSet()) { it.key }
        val out = ArrayList<Fav>(favs.size)
        for (f in favs) {
            if (f.key.serial !in okSerials) { out.add(f); continue }
            if (f.key in present) { out.add(if (f.missingSince != null) f.copy(missingSince = null) else f); continue }
            val sameApp = entries.filter { it.packageName == f.packageName && it.key.serial == f.key.serial }
            if (sameApp.isNotEmpty()) {
                // The app is installed but this activity is gone: follow it only if it has exactly one launcher activity.
                val target = sameApp.singleOrNull()?.key
                if (target != null && target !in taken) {
                    taken.add(target)
                    out.add(Fav(target, f.packageName, null))
                }
                continue
            }
            val since = f.missingSince ?: now
            if (now - since <= MISSING_KEEP_DAYS * DAY_MS) out.add(f.copy(missingSince = since))
        }
        return out
    }
}
