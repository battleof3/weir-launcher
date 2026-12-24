package dev.cleanroom.launcher.model

import dev.cleanroom.launcher.text.NormalizedLabel

/** Identifies one launchable activity in one profile. Profile = per-device user serial number. */
data class EntryKey(val component: String, val serial: Long) {
    val id: String get() = "$serial/$component"
}

/** One row of the system's launcher-apps list (one activity, one profile). Pure data, no framework objects. */
class AppEntry(
    val key: EntryKey,
    val packageName: String,
    val label: String,
    val isWork: Boolean,
    val firstInstallTime: Long,
    val dimmed: Boolean,
    val canUninstall: Boolean,
    val norm: NormalizedLabel,
    /** The category the app declares to the platform (task 013 A5); [NO_CATEGORY] without one. */
    val category: Int = NO_CATEGORY,
) {
    fun sameContent(o: AppEntry) =
        label == o.label && isWork == o.isWork && dimmed == o.dimmed && canUninstall == o.canUninstall && category == o.category

    fun withDimmed(d: Boolean) = if (d == dimmed) this else AppEntry(key, packageName, label, isWork, firstInstallTime, d, canUninstall, norm, category)

    override fun toString() = "AppEntry(${key.id}, $label)"

    companion object { const val NO_CATEGORY = -1 }
}
