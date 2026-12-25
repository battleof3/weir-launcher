package dev.cleanroom.launcher.icons

import android.content.Context
import android.content.SharedPreferences
import dev.cleanroom.launcher.data.boolOr
import dev.cleanroom.launcher.data.longOr
import dev.cleanroom.launcher.data.stringOr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** B3: how apps the pack does not cover are drawn. */
enum class Uncovered(val id: String) { OWN("own"), MONO("mono"), GRAY("gray"),
    /** Task 013 A5: a generic line icon for the category the app declares. */ CATEGORY("category");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: CATEGORY } }

/**
 * The settings of task 010 (11 §A6 rows: Icons, Icon color, Apps without a pack icon, Check for icon pack updates). Kept in
 * their own small file next to the main settings so the icon code can read them first thing at start.
 */
data class IconSettings(
    /** The chosen pack's package; empty = System icons. Kept while the pack is unavailable (DECISIONS: icons return to it). */
    val pack: String = "",
    /** B2: "match the theme". */
    val matchTheme: Boolean = false,
    /** Answer 013: the category icon unless the user chose otherwise. */
    val uncovered: Uncovered = Uncovered.CATEGORY,
    /** D5 */
    val checkUpdates: Boolean = true,
    /** Task 012 E: the Arcticons packs' own launcher entries are ordinary entries of the app list. */
    val showArcticons: Boolean = false,
)

class IconSettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("icons", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<IconSettings> = _state
    val current get() = _state.value

    /**
     * Answer 013: once, at the update to 0.3.0, the old default (the app's own icon, stored or not) becomes the category icon;
     * another choice stays, and so does everything chosen later.
     */
    private fun convertOnce() {
        if (prefs.contains(K_CONVERTED)) return
        val e = prefs.edit().putBoolean(K_CONVERTED, true)
        if (convert(str(K_UNCOVERED)) == Uncovered.CATEGORY) e.putString(K_UNCOVERED, Uncovered.CATEGORY.id)
        e.apply()
    }

    /** Each value falls back by itself (011 B4): one of the wrong kind leaves the others. */
    private fun read(): IconSettings {
        convertOnce()
        return IconSettings(str(K_PACK) ?: "", prefs.boolOr(K_MATCH, false), Uncovered.fromId(str(K_UNCOVERED)),
            prefs.boolOr(K_CHECK, true), prefs.boolOr(K_SHOW_ARCTICONS, false))
    }

    fun update(f: (IconSettings) -> IconSettings) {
        val n = f(_state.value)
        if (n == _state.value) return
        _state.value = n
        prefs.edit().putString(K_PACK, n.pack).putBoolean(K_MATCH, n.matchTheme).putString(K_UNCOVERED, n.uncovered.id)
            .putBoolean(K_CHECK, n.checkUpdates).putBoolean(K_SHOW_ARCTICONS, n.showArcticons).apply()
    }

    /** Small persistent values of the icon code (profiles, notices, check times). */
    fun str(k: String): String? = prefs.stringOr(k, null)
    fun putStr(k: String, v: String?) { prefs.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply() }
    fun long(k: String): Long = prefs.longOr(k, 0L)
    fun putLong(k: String, v: Long) { prefs.edit().putLong(k, v).apply() }

    companion object {
        /** What the value stored before the update becomes. */
        fun convert(stored: String?): Uncovered = if (stored == null || stored == Uncovered.OWN.id) Uncovered.CATEGORY else Uncovered.fromId(stored)

        private const val K_CONVERTED = "uncovered_converted"
        private const val K_PACK = "pack"
        private const val K_MATCH = "match_theme"
        private const val K_UNCOVERED = "uncovered"
        private const val K_CHECK = "check_updates"
        private const val K_SHOW_ARCTICONS = "show_arcticons"
    }
}
