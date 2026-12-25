package dev.cleanroom.launcher.theme

/** Release builds have no test theme (task 011 C4). */
object TestThemes {
    val ALL: List<ThemeSpec> = emptyList()
    @Suppress("UNUSED_PARAMETER")
    fun description(id: String): Int? = null
}
