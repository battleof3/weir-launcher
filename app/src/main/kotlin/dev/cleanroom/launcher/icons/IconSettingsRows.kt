package dev.cleanroom.launcher.icons

import android.os.Build
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.settings.PageBuilder
import dev.cleanroom.launcher.settings.SectionBuilder
import dev.cleanroom.launcher.settings.lowercaseFirst
import dev.cleanroom.launcher.settings.SettingsContext

/** The page Icons (tasks 010, 013, 015, 025) and its lines in About (010 D6). */
object IconSettingsRows {
    /** Task 025: the page Icons. */
    fun page(b: PageBuilder, ctx: SettingsContext) {
        val app = ctx.activity.application as LauncherApp
        val packs = app.iconPacks
        if (!packs.ready) return
        val s = packs.settings.current
        val none = if (s.pack.isEmpty()) ctx.str(R.string.icons_no_pack) else null
        b.section("icons", ctx.str(R.string.icons_sec_choose)) {
            rows(attention = s.pack.isNotEmpty() && packs.unavailable.value) {
                action("icons", ctx.str(R.string.setting_icons), currentValue(ctx), ctx.str(R.string.setting_icons_note), keywords = listOf("icon pack", "Arcticons", "pack")) { IconsActivity.open(ctx.activity) }
            }
            rows(none) { uncovered(ctx, packs, s) }
            rows(none ?: if (packs.activePack != null && packs.profile?.singleColor == true) null else ctx.str(R.string.icons_many_colors), changed = if (s.matchTheme) 1 else 0) {
                choice("icon_color", ctx.str(R.string.setting_icon_color), ctx.str(R.string.setting_icon_color_note),
                    listOf(ctx.str(R.string.setting_icon_color_pack), ctx.str(R.string.setting_icon_color_theme)), if (s.matchTheme) 1 else 0,
                    keywords = listOf("tint", "tinted")) { i -> packs.setMatchTheme(i == 1); ctx.render() }
            }
            if (BuildConfig.INSTALLER && app.packInstaller != null) rows(changed = if (s.checkUpdates) 0 else 1) {
                toggle("icons_updates", ctx.str(R.string.setting_check_updates), ctx.str(R.string.setting_check_updates_note), s.checkUpdates,
                    keywords = listOf("Arcticons")) { on -> packs.setCheckUpdates(on); true }
            }
            rows(changed = if (s.showArcticons) 1 else 0) {
                toggle("show_arcticons", ctx.str(R.string.setting_show_arcticons), ctx.str(R.string.setting_show_arcticons_note), s.showArcticons,
                    keywords = listOf("hidden", "icon pack")) { on -> packs.setShowArcticons(on); true }
            }
        }
        b.section("background", ctx.str(R.string.sec_background)) { dev.cleanroom.launcher.settings.PlateSettings.rows(this, ctx) }
        val n = packs.pickCount.value
        if (n > 0) b.section("picks", ctx.str(R.string.picks_title)) {
            panel("picks_reset", ctx.str(R.string.picks_reset), ctx.activity.resources.getQuantityString(R.plurals.picks_count, n, n), null,
                keywords = listOf("chosen icon", "custom icon", "change icon")) { p ->
                p.views.question(ctx.str(R.string.picks_reset_title), ctx.activity.resources.getQuantityString(R.plurals.picks_reset_text, n, n),
                    p.views.panelButton(ctx.str(R.string.picks_reset_ok)) { p.close(); packs.resetPicks(); ctx.activity.window.decorView.postDelayed({ ctx.render() }, 300) },
                    p.views.panelButton(ctx.str(android.R.string.cancel)) { p.close() })
            }
        }
    }

    /** What an app shows that the pack has no icon for; in Simple a switch between the category's icon and the app's own (B4). */
    private fun SectionBuilder.uncovered(ctx: SettingsContext, packs: IconPackManager, s: IconSettings) {
        val names = listOf(R.string.setting_uncovered_own, R.string.setting_uncovered_mono, R.string.setting_uncovered_gray, R.string.setting_uncovered_category).map { ctx.str(it) }
        val words = listOf("missing", "uncovered", "monochrome", "category")
        val mono = if (s.uncovered == Uncovered.MONO) ctx.str(if (Build.VERSION.SDK_INT >= 33) R.string.setting_uncovered_mono_note else R.string.setting_uncovered_mono_old) else null
        val title = ctx.str(R.string.setting_uncovered)
        fun put(u: Uncovered) { packs.setUncovered(u); ctx.render() }
        if (ctx.full("icons_uncovered")) {
            choice("icons_uncovered", title, mono, names, s.uncovered.ordinal, keywords = words) { i -> put(Uncovered.entries[i]) }
            return
        }
        if (s.uncovered == Uncovered.OWN || s.uncovered == Uncovered.CATEGORY) {
            toggle("icons_uncovered", title, names[s.uncovered.ordinal], s.uncovered == Uncovered.CATEGORY, keywords = words) { on -> put(if (on) Uncovered.CATEGORY else Uncovered.OWN); true }
            return
        }
        panel("icons_uncovered", title, ctx.str(R.string.custom_value, names[s.uncovered.ordinal].lowercaseFirst()), mono, keywords = words) { p ->
            p.views.question(null, ctx.str(R.string.custom_replace, names[s.uncovered.ordinal]),
                p.views.panelButton(names[3]) { p.close(); put(Uncovered.CATEGORY) }, p.views.panelButton(names[0]) { p.close(); put(Uncovered.OWN) },
                p.views.panelButton(ctx.str(android.R.string.cancel)) { p.close() })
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
