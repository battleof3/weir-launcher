package dev.cleanroom.launcher.companion

import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.theme.Themes

/**
 * Task 018: the ten companions. [units] is the side of the drawing's frame, [fullDp] the width it is drawn at (E1), [restDp] at
 * rest at the strip (B3). [mirrors]: it faces the letter and is mirrored for a strip on the left (B6).
 */
enum class CompanionKind(val id: String, val nameRes: Int, val units: Float = 48f, val fullDp: Float = 56f, val restDp: Float = 32f, val mirrors: Boolean = false) {
    BEE("bee", R.string.companion_bee, mirrors = true),
    PENCIL("pencil", R.string.companion_pencil, restDp = 36f, mirrors = true),
    BUBBLE("bubble", R.string.companion_bubble),
    NEEDLE("needle", R.string.companion_needle, mirrors = true),
    PAW("paw", R.string.companion_paw),
    SUN("sun", R.string.companion_sun, mirrors = true),
    CAT("cat", R.string.companion_cat, units = 32f, fullDp = 48f),
    MOON("moon", R.string.companion_moon),
    KITE("kite", R.string.companion_kite),
    SPARK("spark", R.string.companion_spark);

    companion object {
        fun byId(id: String?) = entries.firstOrNull { it.id == id }

        /** Whether the stored value [setting] names a companion. An unknown one, as after damage or from a later build, means off (011 B4). */
        fun known(setting: String) = setting == Settings.COMPANION_OWN || byId(setting) != null

        /** A's table: each theme's own companion. */
        fun ofTheme(themeId: String): CompanionKind = when (themeId) {
            Themes.HIVE_ID -> BEE
            Themes.PAPER_ID -> PENCIL
            Themes.AERO_ID, Themes.FROSTED_GLASS_ID -> BUBBLE
            Themes.SKEUOMORPHIC_ID -> NEEDLE
            Themes.GLASS_ID -> SUN
            Themes.CAT_CAFE_ID -> CAT
            Themes.NIGHT_ID -> MOON
            Themes.DAYLIGHT_ID -> KITE
            else -> SPARK
        }

        /** The companion the stored value [setting] means in the theme [themeId]; null = none. */
        fun of(setting: String, themeId: String): CompanionKind? = when (setting) {
            "" -> null
            Settings.COMPANION_OWN -> ofTheme(themeId)
            else -> byId(setting)
        }
    }
}
