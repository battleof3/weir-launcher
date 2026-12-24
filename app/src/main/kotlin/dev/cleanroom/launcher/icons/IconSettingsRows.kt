package dev.cleanroom.launcher.icons

import android.os.Build
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.settings.PageBuilder
import dev.cleanroom.launcher.settings.SettingsContext

/** Task 010's rows in Appearance (11 §A6 table of the task) and its lines in About (D6). */
object IconSettingsRows {
    fun appearance(b: PageBuilder, ctx: SettingsContext) {
        val app = ctx.activity.application as LauncherApp
        val packs = app.iconPacks
        if (!packs.ready) return
        val s = packs.settings.current
        b.section("icons", ctx.str(R.string.sec_icons)) {
            action("icons", ctx.str(R.string.setting_icons), currentValue(ctx), ctx.str(R.string.setting_icons_note),
                keywords = listOf("icon pack", "Arcticons", "pack")) { IconsActivity.open(ctx.activity) }
            dev.cleanroom.launcher.settings.PlateSettings.rows(this, ctx) // task 015 B, D2
            searchOnly("show_arcticons", ctx.str(R.string.setting_show_arcticons), if (s.showArcticons) ctx.str(R.string.setting_on) else null,
                keywords = listOf("hidden", "icon pack")) { IconsActivity.open(ctx.activity, IconsActivity.AT_LIST) }
            val n = packs.pickCount.value
            searchOnly("picks_reset", ctx.str(R.string.picks_reset), if (n == 0) null else ctx.activity.resources.getQuantityString(R.plurals.picks_count, n, n),
                keywords = listOf("chosen icon", "custom icon", "change icon")) { IconsActivity.open(ctx.activity, IconsActivity.AT_PICKS) }
            val active = packs.activePack
            if (active != null && packs.profile?.singleColor == true) {
                choice("icon_color", ctx.str(R.string.setting_icon_color), ctx.str(R.string.setting_icon_color_note),
                    listOf(ctx.str(R.string.setting_icon_color_pack), ctx.str(R.string.setting_icon_color_theme)), if (s.matchTheme) 1 else 0,
                    keywords = listOf("tint", "tinted")) { i -> packs.setMatchTheme(i == 1) }
            }
            if (s.pack.isNotEmpty()) {
                choice("icons_uncovered", ctx.str(R.string.setting_uncovered),
                    if (s.uncovered == Uncovered.MONO) ctx.str(if (Build.VERSION.SDK_INT >= 33) R.string.setting_uncovered_mono_note else R.string.setting_uncovered_mono_old) else null,
                    listOf(ctx.str(R.string.setting_uncovered_own), ctx.str(R.string.setting_uncovered_mono), ctx.str(R.string.setting_uncovered_gray), ctx.str(R.string.setting_uncovered_category)),
                    s.uncovered.ordinal, keywords = listOf("missing", "uncovered", "monochrome", "category")) { i -> packs.setUncovered(Uncovered.entries[i]) }
            }
            if (BuildConfig.INSTALLER && app.packInstaller != null) {
                toggle("icons_updates", ctx.str(R.string.setting_check_updates), ctx.str(R.string.setting_check_updates_note), s.checkUpdates,
                    keywords = listOf("Arcticons")) { on -> packs.setCheckUpdates(on); true }
            }
        }
    }

    /** B1: the row shows the current value (and D5: "Update available"). */
    fun currentValue(ctx: SettingsContext): String {
        val app = ctx.activity.application as LauncherApp
        val packs = app.iconPacks
        val chosen = packs.chosen
        val label = if (chosen.isEmpty()) ctx.str(R.string.setting_icons_system) else packs.label(chosen)
        if (chosen.isNotEmpty() && packs.unavailable.value) return ctx.str(R.string.setting_icons_unavailable, label)
        return if (app.packInstaller?.anyUpdateKnown() == true) ctx.str(R.string.setting_icons_update, label) else label
    }

    /** The label of the pack whose icons are shown; null with System icons, also while the chosen pack is not available. */
    fun packInUse(ctx: SettingsContext): String? {
        val packs = (ctx.activity.application as LauncherApp).iconPacks
        return packs.chosen.takeIf { it.isNotEmpty() && !packs.unavailable.value }?.let { packs.label(it) }
    }

    /** D6/T23: About lists the network uses with their hosts, and credits Arcticons with a link. */
    fun about(b: PageBuilder, ctx: SettingsContext) {
        val installer = BuildConfig.INSTALLER
        b.section("network", ctx.str(R.string.about_network)) {
            info("about_network", ctx.str(R.string.about_network), ctx.str(if (installer) R.string.about_network_installer else R.string.about_network_plain),
                keywords = listOf("privacy", "internet", "GitHub"))
            info("about_arcticons", ctx.str(R.string.about_arcticons), ctx.str(if (installer) R.string.about_arcticons_installer else R.string.about_arcticons_plain),
                keywords = listOf("icons", "credits"))
            action("about_arcticons_link", ctx.str(R.string.about_arcticons_link), null, ctx.str(R.string.weather_link_note), link = true) {
                dev.cleanroom.launcher.weather.WeatherLinks.open(ctx.activity, ARCTICONS_URL) { ctx.message(R.string.about_link_none) }
            }
        }
    }

    const val ARCTICONS_URL = "https://github.com/Arcticons-Team/Arcticons"
}
