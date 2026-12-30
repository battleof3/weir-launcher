package dev.cleanroom.launcher.data

/**
 * Task 025 B1: Simple or Advanced, decided once, at the first start of a build that has the switch: Simple for a new install, Advanced after an
 * update from a build without it. What is stored and can't be read counts as Advanced.
 */
object SettingsMode {
    const val SIMPLE = "simple"
    const val ADVANCED = "advanced"

    /** The mode to store now, or null: one is stored already. [updated]: the app was updated since it was installed; [used]: an earlier build left settings. */
    fun decide(stored: Boolean, updated: () -> Boolean, used: Boolean): String? = if (stored) null else if (used || updated()) ADVANCED else SIMPLE

    fun advanced(stored: String?) = stored != SIMPLE
}
