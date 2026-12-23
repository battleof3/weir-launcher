package dev.cleanroom.launcher.settings

import android.view.View
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.theme.AccentRule
import dev.cleanroom.launcher.theme.Accents
import dev.cleanroom.launcher.theme.ThemePreview
import dev.cleanroom.launcher.theme.ThemeSpec
import dev.cleanroom.launcher.theme.Themes

/** Task 008 A8: texts, previews and swatches of the Theme and Accent color rows (Appearance). */
object ThemeSettings {
    private fun spec(s: Settings) = Themes.byId(s.themeId, BuildConfig.DEBUG)
    private fun themes(ctx: SettingsContext) = (ctx.activity.application as LauncherApp).themes

    fun description(id: String): Int = when (id) {
        Themes.DAYLIGHT_ID -> R.string.theme_desc_daylight
        Themes.NIGHT_ID -> R.string.theme_desc_night
        Themes.PURE_BLACK_ID -> R.string.theme_desc_pure_black
        Themes.WALLPAPER_TINT_ID -> R.string.theme_desc_wallpaper_tint
        Themes.PAPER_ID -> R.string.theme_desc_paper
        Themes.GLASS_ID -> R.string.theme_desc_glass
        Themes.TEST_ID -> R.string.theme_desc_test
        else -> R.string.theme_desc_default
    }

    /** The Theme row's note: the usual one, or for Wallpaper tint where its colors come from (A5). */
    fun note(s: Settings): Int = if (spec(s).id == Themes.WALLPAPER_TINT_ID) R.string.theme_desc_wallpaper_tint else R.string.setting_theme_note

    fun preview(ctx: SettingsContext, spec: ThemeSpec): View = ThemePreview(ctx.activity,
        themes(ctx).preview(spec, Accents.byId(ctx.settings.accentId)?.color), ctx.str(R.string.theme_preview_label), ctx.str(R.string.theme_preview_line))

    fun accentName(id: String): Int = when (id) {
        "blue" -> R.string.accent_blue
        "teal" -> R.string.accent_teal
        "green" -> R.string.accent_green
        "amber" -> R.string.accent_amber
        "orange" -> R.string.accent_orange
        "red" -> R.string.accent_red
        "pink" -> R.string.accent_pink
        else -> R.string.accent_purple
    }

    /** The Accent color row's note: what it colors, or that it has no effect with the theme chosen now. */
    fun accentNote(s: Settings): Int {
        val t = spec(s)
        return when {
            t.accentRule == AccentRule.FOLLOWS -> R.string.setting_accent_note
            t.id == Themes.PAPER_ID -> R.string.setting_accent_paper_note
            t.id == Themes.WALLPAPER_TINT_ID -> R.string.setting_accent_tint_note
            else -> R.string.setting_accent_default_note
        }
    }

    /** The color the theme chosen now would really use for [c] (null: its own accent), adjusted where contrast needs it. */
    private fun shown(ctx: SettingsContext, c: Accents.Choice?): Int {
        val t = spec(ctx.settings)
        if (c != null && t.accentRule != AccentRule.FOLLOWS) return c.color
        return themes(ctx).preview(t, c?.color).colors.accent
    }

    /** Says beside each color when the theme chosen now needs it lighter or darker. */
    fun accentNotes(ctx: SettingsContext): List<CharSequence> = listOf("") + Accents.PALETTE.map { if (shown(ctx, it) != it.color) ctx.str(R.string.accent_adjusted) else "" }

    fun swatch(ctx: SettingsContext, c: Accents.Choice?): View = Swatch(ctx.activity, shown(ctx, c))
}
