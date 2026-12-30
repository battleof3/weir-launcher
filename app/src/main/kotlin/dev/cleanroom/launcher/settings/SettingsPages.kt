package dev.cleanroom.launcher.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.Intents
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.agenda.AgendaSettings
import dev.cleanroom.launcher.data.AppListPreview
import dev.cleanroom.launcher.data.Density
import dev.cleanroom.launcher.data.DotPosition
import dev.cleanroom.launcher.data.GroupPreview
import dev.cleanroom.launcher.data.SwipeDown
import dev.cleanroom.launcher.dot.LockService
import dev.cleanroom.launcher.ui.QuickRoute
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.data.WebTarget
import dev.cleanroom.launcher.dot.DotSymbols
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.search.GoogleApp
import dev.cleanroom.launcher.theme.Accents
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.ui.TopWidgets
import dev.cleanroom.launcher.weather.WeatherSettings

/**
 * Task 007 A1/A2: the eight categories, each a [CategoryPage] that describes its sections, rows and one-line summary from the
 * current settings. The full setting-to-category table is in docs/DECISIONS.md (docs/notes/settings-categories.md).
 *
 * The comment lines `// == CATEGORY ==` mark where each category's rows start; `SettingsCategoriesTest` reads them to check
 * that every setting of build e5f9212 is in exactly one category.
 */
object SettingsPages {
    private class Page(
        override val category: SettingsCategory,
        private val body: PageBuilder.(SettingsContext) -> Unit,
        private val sum: (SettingsContext) -> CharSequence,
    ) : CategoryPage {
        override fun build(ctx: SettingsContext) = PageBuilder(category).apply { body(ctx) }.build()
        override fun summary(ctx: SettingsContext) = sum(ctx)
    }

    val all: List<CategoryPage> = listOf(appearance(), home(), clock(), appList(), dot(), notifications(), search(), about())

    fun of(c: SettingsCategory) = all.first { it.category == c }

    private fun onOff(ctx: SettingsContext, on: Boolean) = ctx.str(if (on) R.string.setting_on else R.string.setting_off)

    private fun sizeLabel(step: Int) = when (step) {
        0 -> R.string.setting_size_0; 1 -> R.string.setting_size_1; 3 -> R.string.setting_size_3; 4 -> R.string.setting_size_4
        else -> R.string.setting_size_2
    }
    private val sizeLabels = listOf(R.string.setting_size_0, R.string.setting_size_1, R.string.setting_size_2, R.string.setting_size_3, R.string.setting_size_4)

    private fun topLabel(c: TopContent) = when (c) {
        TopContent.NOTHING -> R.string.setting_top_nothing
        TopContent.CLOCK -> R.string.setting_top_clock
        TopContent.CLOCK_AGENDA -> R.string.setting_top_clock_agenda
        TopContent.WIDGET -> R.string.setting_top_widget
    }

    // == CATEGORY APPEARANCE ==
    private fun appearance() = Page(SettingsCategory.APPEARANCE, { ctx ->
        val s = ctx.settings
        section("theme", ctx.str(R.string.sec_theme)) {
            val offered = Themes.offered(BuildConfig.DEBUG)
            val themes = (ctx.activity.application as dev.cleanroom.launcher.LauncherApp).themes
            choice("theme", ctx.str(R.string.setting_theme), ctx.str(ThemeSettings.note(s)),
                offered.map { ctx.str(it.nameRes) }, offered.indexOf(themes.shown(s).spec).coerceAtLeast(0) /* task 014 A3: of the pair, the one shown now */,
                keywords = listOf("colors", "dark", "light", "look"), optionNotes = offered.map { ctx.str(ThemeSettings.description(it.id)) },
                optionArt = { i -> ThemeSettings.preview(ctx, offered[i]) }) { i -> ctx.store.update { dev.cleanroom.launcher.theme.Variants.choose(it, offered[i].id, BuildConfig.DEBUG) } }
            LightDarkSettings.row(this, ctx) // task 014 A4: directly under the theme
            ThemeSettings.wallpaperRow(this, ctx) // task 012 A
            val colors = Accents.ALL
            val pick = { i: Int -> ctx.store.update { it.copy(accentId = ThemeSettings.accentIds[i]) } }
            choice("accent", ctx.str(R.string.setting_accent), ctx.str(ThemeSettings.accentNote(s)),
                listOf(ctx.str(R.string.accent_own)) + colors.map { ctx.str(ThemeSettings.accentName(it.id)) } + List(3) { ctx.str(R.string.accent_wallpaper) }, ThemeSettings.accentIds.indexOf(s.accentId).coerceAtLeast(0),
                keywords = listOf("colors", "highlight", "swatch", "earth", "mono", "wallpaper"), body = { p, choose -> ThemeSettings.accentGrid(ctx, p, choose) }, belowKey = ThemeSettings.accentKey(ctx), onChoose = pick)
        }
        section("size", ctx.str(R.string.sec_size)) {
            choice("size", ctx.str(R.string.setting_size), ctx.str(R.string.setting_size_note), sizeLabels.map { ctx.str(it) }, s.sizeStep,
                keywords = listOf("text", "icons", "large", "small")) { i -> ctx.store.update { it.copy(sizeStep = i) } }
        }
        dev.cleanroom.launcher.icons.IconSettingsRows.appearance(this, ctx) // task 010: Icons, Icon color, uncovered apps, updates
        section("movement", ctx.str(R.string.sec_movement)) { movement(ctx) }
    }) { ctx ->
        val s = ctx.settings
        val base = ctx.str(R.string.sum_appearance, ctx.str((ctx.activity.application as dev.cleanroom.launcher.LauncherApp).themes.shown(s).spec.nameRes), ctx.str(sizeLabel(s.sizeStep)))
        // Answer 011 §8: the chosen icon pack after the theme and size; nothing with System icons.
        dev.cleanroom.launcher.icons.IconSettingsRows.packInUse(ctx)?.let { ctx.str(R.string.sum_appearance_pack, base, it) } ?: base
    }

    /** A note with the line that says why nothing moves while the system's animations are off. */
    private fun withStill(ctx: SettingsContext, note: String) =
        if (dev.cleanroom.launcher.ui.Motion.enabled(ctx.activity)) note else "$note ${ctx.str(R.string.setting_still_no_animations)}"

    /** Task 017 A5, C1: the three parallax rows, disabled with the reason where nothing could move. */
    private fun SectionBuilder.movement(ctx: SettingsContext) {
        val s = ctx.settings
        val app = ctx.activity.application as LauncherApp
        val spec = app.themes.shown(s).spec
        val could = dev.cleanroom.launcher.motion.Movable.any(ctx.activity, dev.cleanroom.launcher.theme.ThemeManager.current, app.icons.plate.kind)
        val scrollNote = when {
            !could -> ctx.str(R.string.setting_parallax_nothing)
            dev.cleanroom.launcher.motion.WallpaperOwn.stored(ctx.activity) == null ->
                "${ctx.str(R.string.setting_parallax_scroll_note)} ${ctx.str(R.string.setting_parallax_old_wallpaper)}"
            else -> ctx.str(R.string.setting_parallax_scroll_note)
        }
        toggle("parallax_scroll", ctx.str(R.string.setting_parallax_scroll), withStill(ctx, scrollNote), spec.modeKey in s.parallaxThemes,
            enabled = could, keywords = listOf("depth", "layers", "motion", "move")) { on ->
            ctx.store.update { it.copy(parallaxThemes = if (on) it.parallaxThemes + spec.modeKey else it.parallaxThemes - spec.modeKey) }; true
        }
        val sensor = dev.cleanroom.launcher.motion.TiltSensor.sensor(ctx.activity) != null
        val tiltNote = ctx.str(if (!sensor) R.string.setting_parallax_no_sensor else if (!could) R.string.setting_parallax_nothing else R.string.setting_parallax_tilt_note)
        toggle("parallax_tilt", ctx.str(R.string.setting_parallax_tilt), withStill(ctx, tiltNote), s.parallaxTilt, enabled = sensor && could,
            keywords = listOf("depth", "layers", "motion", "gyroscope", "sensor")) { on -> ctx.store.update { it.copy(parallaxTilt = on) }; true }
        val strengthNote = if (!sensor) ctx.str(R.string.setting_parallax_no_sensor) else if (!could) ctx.str(R.string.setting_parallax_nothing)
            else if (!s.parallaxTilt) ctx.str(R.string.setting_tilt_strength_off) else null
        choice("tilt_strength", ctx.str(R.string.setting_tilt_strength), strengthNote,
            listOf(ctx.str(R.string.setting_tilt_subtle), ctx.str(R.string.setting_tilt_full)), if (s.tiltFull) 1 else 0,
            enabled = sensor && could && s.parallaxTilt, keywords = listOf("parallax", "depth", "motion")) { i ->
            ctx.store.update { it.copy(tiltFull = i == 1) }
        }
    }

    // == CATEGORY HOME ==
    private fun home() = Page(SettingsCategory.HOME, { ctx ->
        val s = ctx.settings
        section("top", ctx.str(R.string.sec_top)) {
            val n = (ctx.activity.application as dev.cleanroom.launcher.LauncherApp).favorites.count
            action("favorites", ctx.str(R.string.favorites_title), if (n == 0) ctx.str(R.string.favorites_setting_none) else n.toString(), ctx.str(R.string.favorites_setting_note),
                keywords = listOf("apps", "choose", "reorder", "add", "remove")) { dev.cleanroom.launcher.favorites.FavoritesActivity.open(ctx.activity) }
            choice("top_content", ctx.str(R.string.setting_top), null,
                listOf(TopContent.NOTHING, TopContent.CLOCK, TopContent.CLOCK_AGENDA, TopContent.WIDGET).map { ctx.str(topLabel(it)) },
                s.topContent.ordinal) { i -> ctx.chooseTopContent(TopContent.entries[i]) }
            if (s.topContent == TopContent.WIDGET || ctx.expanded("top_widget")) {
                val info = if (s.topContent == TopContent.WIDGET) TopWidgets.info(ctx.activity, s.topWidgetId) else null
                panel("top_widget", ctx.str(R.string.setting_top_widget_pick),
                    info?.let { ctx.str(R.string.setting_top_widget_change, it.loadLabel(ctx.activity.packageManager)) },
                    if (info == null && s.topContent == TopContent.WIDGET) ctx.str(R.string.setting_top_widget_unavailable) else null) { ctx.widgetList(it) }
            }
            val auto = s.topHeightDp == dev.cleanroom.launcher.data.Settings.TOP_HEIGHT_AUTO
            val place = if (s.favoritesInBlock) 1 else if (auto) 0 else 2
            choice("top_height", ctx.str(R.string.setting_fav_place), if (s.topContent == TopContent.NOTHING) null else ctx.str(R.string.setting_top_height_note_long),
                listOf(R.string.setting_fav_place_low, R.string.setting_fav_place_block, R.string.setting_fav_place_height).map { ctx.str(it) }, place,
                keywords = listOf(ctx.str(R.string.setting_top_height), ctx.str(R.string.setting_top_height_auto), "size", "clock", "widget"),
                optionNotes = listOf(ctx.str(R.string.setting_fav_place_low_note), ctx.str(R.string.setting_fav_place_block_note), ""),
                summary = if (place == 2) "${ctx.str(R.string.setting_fav_place_height)}: ${ctx.str(R.string.setting_top_height_value, s.topHeightDp)}" else null,
                stays = { it == 2 }, below = { if (place == 2) Panels.topHeight(ctx, it) else null }, belowKey = place to s.topContent) { i ->
                ctx.store.update { it.copy(favoritesInBlock = i == 1, topHeightDp = when (i) {
                    0 -> dev.cleanroom.launcher.data.Settings.TOP_HEIGHT_AUTO
                    1 -> it.topHeightDp
                    else -> if (it.topHeightDp >= 0) it.topHeightDp else Panels.contentHeight(ctx) ?: 0
                }) }
            }
        }
        section("gestures", ctx.str(R.string.sec_gestures)) {
            toggle("home_search", ctx.str(R.string.setting_home_search), ctx.str(R.string.setting_home_search_note), s.homeOpensSearch) { on ->
                ctx.store.update { it.copy(homeOpensSearch = on) }; true
            }
            choice("swipe_down", ctx.str(R.string.setting_swipe), if (s.swipeDown == SwipeDown.SHADE) ctx.str(R.string.setting_swipe_shade_note) else null,
                listOf(ctx.str(R.string.setting_swipe_shade), ctx.str(R.string.setting_swipe_search)), if (s.swipeDown == SwipeDown.SHADE) 0 else 1) { i ->
                ctx.store.update { it.copy(swipeDown = if (i == 0) SwipeDown.SHADE else SwipeDown.SEARCH) }
            }
            val needsAccess = s.quickSettingsSide && QuickRoute.of(ctx.activity).broken && !LockService.enabled(ctx.activity)
            toggle("quick_side", ctx.str(R.string.setting_quick_side), ctx.str(if (needsAccess) R.string.setting_quick_side_needs else R.string.setting_quick_side_note),
                s.quickSettingsSide, keywords = listOf("panel", "tiles", "swipe")) { on -> ctx.store.update { it.copy(quickSettingsSide = on) }; true }
            if (needsAccess || ctx.expanded("quick_access")) panel("quick_access", ctx.str(R.string.setting_quick_access), null, null) { p -> Panels.lockAccess(ctx, p, R.string.setting_quick_access) { p.close() } }
            LockTaps.build(this, ctx)
        }
        section("media", ctx.str(R.string.sec_media)) {
            val access = NotificationAccess.isGranted(ctx.activity)
            toggle("media", ctx.str(R.string.setting_media), ctx.str(if (access) R.string.setting_media_note else R.string.setting_media_needs_access),
                s.mediaOnHome && access, keywords = listOf("music", "player", "playing"), panel = { Panels.notificationAccess(ctx, it, forMedia = true) }) { on ->
                if (!on) { ctx.store.update { it.copy(mediaOnHome = false) }; dev.cleanroom.launcher.media.SwipedPlayers.clear(); true }
                else if (NotificationAccess.isGranted(ctx.activity)) { ctx.store.update { it.copy(mediaOnHome = true) }; ctx.render(); true }
                else { ctx.store.update { it.copy(mediaOnHome = true) }; ctx.expand("media"); false } // on once access is granted
            }
            val shown = s.mediaOnHome && access
            toggle("media_pause", ctx.str(R.string.setting_media_pause), ctx.str(if (shown) R.string.setting_media_pause_note else R.string.setting_media_pause_off),
                s.mediaPauseSwiped, enabled = shown, keywords = listOf("music", "player", "dismiss", "swipe")) { on -> ctx.store.update { it.copy(mediaPauseSwiped = on) }; true }
        }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(R.string.sum_home, ctx.str(topLabel(s.topContent)).replaceFirstChar { it.lowercase() },
            ctx.str(if (s.swipeDown == SwipeDown.SHADE) R.string.sum_swipe_shade else R.string.sum_swipe_search))
    }

    // == CATEGORY CLOCK_WEATHER_AGENDA ==
    private fun clock() = Page(SettingsCategory.CLOCK_WEATHER_AGENDA, { ctx ->
        section("clock", ctx.str(R.string.sec_clock)) { ClockSettings.build(this, ctx) }
        section("weather", ctx.str(R.string.sec_weather)) { WeatherSettings.build(this, ctx) }
        section("agenda", ctx.str(R.string.sec_agenda)) { AgendaSettings.build(this, ctx) }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(R.string.sum_clock, onOff(ctx, s.weatherOn), AgendaSettings.rangeLabel(ctx, s.agendaRangeDays))
    }

    // == CATEGORY APP_LIST ==
    private fun appList() = Page(SettingsCategory.APP_LIST, { ctx ->
        val s = ctx.settings
        section("list", ctx.str(R.string.sec_list)) {
            choice("order", ctx.str(R.string.setting_order), null, listOf(ctx.str(R.string.setting_order_alpha), ctx.str(R.string.setting_order_used)),
                if (s.mostUsedFirst) 1 else 0) { i -> ctx.store.update { it.copy(mostUsedFirst = i == 1) } }
            choice("applist_preview", ctx.str(R.string.setting_applist_preview), null,
                listOf(ctx.str(R.string.setting_applist_preview_full), ctx.str(R.string.setting_applist_preview_indicator)),
                if (s.appListPreview == AppListPreview.FULL) 0 else 1) { i ->
                ctx.store.update { it.copy(appListPreview = if (i == 0) AppListPreview.FULL else AppListPreview.INDICATOR) }
            }
            toggle("applist_swipes", ctx.str(R.string.setting_applist_swipes), ctx.str(R.string.setting_applist_swipes_note), s.appListSwipes
                ) { on -> ctx.store.update { it.copy(appListSwipes = on) }; true }
            toggle("recent_apps", ctx.str(R.string.setting_recent_apps), ctx.str(R.string.setting_recent_apps_note), s.recentApps,
                keywords = listOf("new", "installed", "end", "more")) { on -> ctx.store.update { it.copy(recentApps = on) }; true }
            toggle("springy_ends", ctx.str(R.string.setting_springy), withStill(ctx, ctx.str(R.string.setting_springy_note)), s.springyEnds,
                keywords = listOf("bounce", "overscroll", "stretch", "spring", "scroll", "parallax")) { on ->
                ctx.store.update { it.copy(springyEnds = on) }; true
            }
        }
        section("strip", ctx.str(R.string.sec_strip)) {
            choice("strip", ctx.str(R.string.setting_strip), null, listOf(ctx.str(R.string.setting_strip_shown), ctx.str(R.string.setting_strip_hidden)),
                if (s.stripShownOnHome) 0 else 1) { i -> ctx.store.update { it.copy(stripShownOnHome = i == 0) } }
            choice("strip_side", ctx.str(R.string.setting_side), null, listOf(ctx.str(R.string.setting_side_right), ctx.str(R.string.setting_side_left)),
                if (s.stripLeft) 1 else 0, keywords = listOf("strip")) { i -> ctx.store.update { it.copy(stripLeft = i == 1) } }
            choice("strip_size", ctx.str(R.string.setting_strip_size), null, listOf(ctx.str(R.string.setting_strip_compact), ctx.str(R.string.setting_strip_larger)),
                if (s.stripLarger) 1 else 0, keywords = listOf("letters", "big", "small"),
                optionNotes = listOf(ctx.str(R.string.setting_strip_compact_note), ctx.str(R.string.setting_strip_larger_note))) { i -> ctx.store.update { it.copy(stripLarger = i == 1) } }
            val still = !dev.cleanroom.launcher.ui.Motion.enabled(ctx.activity)
            panel("letter_travel", ctx.str(R.string.setting_letter_travel), Panels.label(ctx, Panels.Bulge.TRAVEL), ctx.str(R.string.setting_letter_travel_note),
                keywords = listOf("strip", "bulge", "reach", "distance", "width")) { Panels.bulge(ctx, it, Panels.Bulge.TRAVEL) }
            panel("letter_distance", ctx.str(R.string.setting_letter_distance), Panels.label(ctx, Panels.Bulge.DISTANCE), ctx.str(R.string.setting_letter_distance_note),
                keywords = listOf("strip", "bulge", "letter", "spread", "space", "gap", "thumb")) { Panels.bulge(ctx, it, Panels.Bulge.DISTANCE) }
            panel("letter_tilt", ctx.str(R.string.setting_letter_tilt), Panels.label(ctx, Panels.Bulge.TILT),
                ctx.str(if (still) R.string.setting_letter_tilt_off else R.string.setting_letter_tilt_note), enabled = !still,
                keywords = listOf("strip", "lean", "angle", "slant")) { Panels.bulge(ctx, it, Panels.Bulge.TILT) }
            toggle("strip_both", ctx.str(R.string.setting_both_edges), ctx.str(R.string.setting_both_edges_note), s.stripBothEdges, keywords = listOf("strip")) { on ->
                ctx.store.update { it.copy(stripBothEdges = on) }; true
            }
            toggle("strip_scrub", ctx.str(R.string.setting_scrub_only), ctx.str(R.string.setting_scrub_only_note), s.scrubOnlySection, keywords = listOf("strip")) { on ->
                ctx.store.update { it.copy(scrubOnlySection = on) }; true
            }
            CompanionSettings.build(this, ctx)
        }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(R.string.sum_applist,
            ctx.str(if (!s.stripShownOnHome) (if (s.stripLeft) R.string.sum_strip_hidden_left else R.string.sum_strip_hidden_right) else if (s.stripLeft) R.string.sum_strip_left else R.string.sum_strip_right),
            ctx.str(if (s.mostUsedFirst) R.string.setting_order_used else R.string.setting_order_alpha))
    }

    private fun dotPositionLabel(p: DotPosition) = when (p) {
        DotPosition.RIGHT -> R.string.setting_dot_position_right
        DotPosition.LEFT -> R.string.setting_dot_position_left
        DotPosition.STRIP -> R.string.setting_dot_position_strip
    }

    // == CATEGORY DOT ==
    private fun dot() = Page(SettingsCategory.DOT, { ctx ->
        val s = ctx.settings
        section("button", ctx.str(R.string.sec_dot_button)) {
            toggle("dot_show", ctx.str(R.string.setting_dot_show), ctx.str(R.string.setting_dot_show_note), s.dotShown) { on ->
                ctx.store.update { it.copy(dotShown = on) }; true
            }
            choice("dot_position", ctx.str(R.string.setting_dot_position), if (s.dotPosition == DotPosition.STRIP) ctx.str(R.string.setting_dot_position_strip_note) else null,
                DotPosition.entries.map { ctx.str(dotPositionLabel(it)) }, s.dotPosition.ordinal, keywords = listOf("corner", "side", "strip")) { i ->
                ctx.store.update { it.copy(dotPosition = DotPosition.entries[i]) }
            }
        }
        section("icon", ctx.str(R.string.sec_dot_icon)) {
            val app = ctx.activity.application as LauncherApp
            val cur = app.dot.icon.value
            val syms = DotSymbols.ALL
            val idx = syms.indexOfFirst { it.id == cur }.let { if (it < 0) 0 else it + 1 }
            choice("dot_icon", ctx.str(R.string.dot_icon_title), ctx.str(R.string.setting_dot_icon_note),
                listOf(ctx.str(R.string.dot_icon_follow)) + syms.map { ctx.str(it.label) }, idx) { i -> app.dot.setIcon(if (i == 0) null else syms[i - 1].id) }
        }
        section("gestures", ctx.str(R.string.sec_dot_gestures)) {
            action("dot_gestures", ctx.str(R.string.setting_dot_gestures), null,
                ctx.str(if (s.dotShown) R.string.setting_dot_gestures_note else R.string.setting_dot_gestures_off), enabled = s.dotShown) {
                (ctx.activity.application as LauncherApp).askDotMenu()
                ctx.activity.startActivity(Intents.home(ctx.activity))
                ctx.activity.finishAndRemoveTask()
            }
        }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(if (!s.dotShown) R.string.sum_dot_off else when (s.dotPosition) {
            DotPosition.RIGHT -> R.string.sum_dot_on; DotPosition.LEFT -> R.string.sum_dot_left; DotPosition.STRIP -> R.string.sum_dot_with_strip
        })
    }

    // == CATEGORY NOTIFICATIONS ==
    private fun notifications() = Page(SettingsCategory.NOTIFICATIONS, { ctx ->
        val s = ctx.settings
        section("access", ctx.str(R.string.sec_notif_access)) {
            toggle("notif", ctx.str(R.string.setting_notif), ctx.str(R.string.setting_notif_note), s.notificationsOn, panel = { Panels.notificationAccess(ctx, it, forMedia = false) }) { on ->
                if (!on) { ctx.store.update { it.copy(notificationsOn = false) }; true }
                else if (NotificationAccess.isGranted(ctx.activity)) { ctx.store.update { it.copy(notificationsOn = true) }; true } // checked now, no dialog
                else { ctx.expand("notif"); false } // the switch stays off until access is really granted (06 §1.3)
            }
            if (s.notificationsOn && (ctx.activity.application as LauncherApp).notifications.broken.value) {
                action("notif_broken", ctx.str(R.string.setting_notif_broken), null, null) { NotificationAccess.openAccessScreen(ctx.activity, checkListener = true) }
            }
        }
        section("text", ctx.str(R.string.sec_notif_text)) {
            toggle("notif_hide", ctx.str(R.string.setting_notif_hide), ctx.str(R.string.setting_notif_hide_note), s.hideNotificationText) { on ->
                ctx.store.update { it.copy(hideNotificationText = on) }; true
            }
            choice("notif_group", ctx.str(R.string.setting_group_preview), null,
                listOf(ctx.str(R.string.setting_group_preview_summary), ctx.str(R.string.setting_group_preview_newest), ctx.str(R.string.setting_group_preview_oldest)),
                s.groupPreview.ordinal) { i -> ctx.store.update { it.copy(groupPreview = GroupPreview.entries[i]) } }
            toggle("notif_last", ctx.str(R.string.setting_notif_last), ctx.str(R.string.setting_notif_last_note), s.showLastMessages) { on ->
                ctx.store.update { it.copy(showLastMessages = on) }; true
            }
        }
        section("ongoing", ctx.str(R.string.sec_notif_ongoing)) {
            toggle("notif_call", ctx.str(R.string.setting_call_progress), ctx.str(R.string.setting_call_progress_note), s.showCallProgress) { on ->
                ctx.store.update { it.copy(showCallProgress = on) }; true
            }
        }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(if (!s.notificationsOn) R.string.sum_notif_off else if (s.hideNotificationText) R.string.sum_notif_hidden else R.string.sum_notif_on)
    }

    private fun SectionBuilder.permissionToggle(ctx: SettingsContext, id: String, title: Int, note: Int, on: Boolean, perm: String,
                                                set: (dev.cleanroom.launcher.data.Settings, Boolean) -> dev.cleanroom.launcher.data.Settings) =
        toggle(id, ctx.str(title), ctx.str(note), on) { v ->
            ctx.store.update { set(it, v) }
            if (v && ctx.activity.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) ctx.requestPermission(perm) { }
            true
        }

    // == CATEGORY SEARCH ==
    private fun search() = Page(SettingsCategory.SEARCH, { ctx ->
        val s = ctx.settings
        section("sources", ctx.str(R.string.sec_search_sources)) {
            permissionToggle(ctx, "contacts", R.string.setting_contacts, R.string.setting_contacts_note, s.searchContacts, Manifest.permission.READ_CONTACTS) { x, v -> x.copy(searchContacts = v) }
            toggle("device_settings", ctx.str(R.string.setting_device_settings), ctx.str(R.string.setting_device_settings_note), s.searchSettings) { on ->
                ctx.store.update { it.copy(searchSettings = on) }; true
            }
            if (BuildConfig.SMS_SEARCH) {
                permissionToggle(ctx, "messages", R.string.setting_messages, R.string.setting_messages_note, s.searchMessages, Manifest.permission.READ_SMS) { x, v -> x.copy(searchMessages = v) }
            }
        }
        section("web", ctx.str(R.string.sec_search_web)) {
            toggle("web", ctx.str(R.string.setting_web), ctx.str(R.string.setting_web_note), s.webSearchRow) { on -> ctx.store.update { it.copy(webSearchRow = on) }; true }
            // The Google app is offered only while it is installed and handles the web-search action (C07.2).
            val googleOk = GoogleApp.usable(ctx.activity)
            val target = if (s.webTarget == WebTarget.GOOGLE && googleOk) WebTarget.GOOGLE else WebTarget.BROWSER
            choice("web_target", ctx.str(R.string.setting_web_target), if (s.webSearchRow) null else ctx.str(R.string.setting_web_target_off),
                if (googleOk) listOf(ctx.str(R.string.setting_web_target_browser), ctx.str(R.string.setting_web_target_google)) else listOf(ctx.str(R.string.setting_web_target_browser)),
                target.ordinal, enabled = s.webSearchRow) { i ->
                if (googleOk) ctx.store.update { it.copy(webTarget = WebTarget.entries[i]) }
            }
            toggle("store", ctx.str(R.string.setting_store_row), ctx.str(R.string.setting_store_row_note), s.appStoreRow) { on -> ctx.store.update { it.copy(appStoreRow = on) }; true }
        }
        section("results", ctx.str(R.string.sec_search_results)) {
            choice("result_order", ctx.str(R.string.setting_result_order), null,
                listOf(ctx.str(R.string.setting_result_order_top), ctx.str(R.string.setting_result_order_bottom)),
                if (s.resultsFromBottom) 1 else 0, keywords = listOf("sort", "upward", "thumb", "reach"),
                optionNotes = listOf(ctx.str(R.string.setting_result_order_top_note), ctx.str(R.string.setting_result_order_bottom_note))) { i -> ctx.store.update { it.copy(resultsFromBottom = i == 1) } }
            choice("density", ctx.str(R.string.setting_density), null,
                listOf(ctx.str(R.string.setting_density_fewest), ctx.str(R.string.setting_density_standard), ctx.str(R.string.setting_density_most)),
                s.density.ordinal, keywords = listOf("density")) { i -> ctx.store.update { it.copy(density = Density.entries[i]) } }
        }
    }) { ctx ->
        val s = ctx.settings
        val on = buildList {
            if (s.searchContacts) add(ctx.str(R.string.src_contacts))
            if (s.searchSettings) add(ctx.str(R.string.src_settings))
            if (BuildConfig.SMS_SEARCH && s.searchMessages) add(ctx.str(R.string.src_messages))
            if (s.webSearchRow) add(ctx.str(R.string.src_web))
            if (s.appStoreRow) add(ctx.str(R.string.src_store))
        }
        if (on.isEmpty()) ctx.str(R.string.sum_search_none) else on.joinToString(", ")
    }

    // == CATEGORY ABOUT ==
    private fun about() = Page(SettingsCategory.ABOUT, { ctx ->
        section("app", ctx.str(R.string.sec_about_app)) {
            info("about_version", ctx.str(R.string.about_version), "${ctx.str(R.string.app_name)} ${BuildConfig.VERSION_NAME}", keywords = listOf("name"))
            info("about_license", ctx.str(R.string.about_license), ctx.str(R.string.about_license_value), keywords = listOf("GPL"))
            action("about_license_link", ctx.str(R.string.about_license_link), null, ctx.str(R.string.weather_link_note), link = true) {
                dev.cleanroom.launcher.weather.WeatherLinks.open(ctx.activity, GPL_URL) { ctx.message(R.string.about_link_none) }
            }
            if (hasSourceAddress()) {
                action("about_source", ctx.str(R.string.about_source), BuildConfig.PROJECT_URL, ctx.str(R.string.weather_link_note), link = true) {
                    dev.cleanroom.launcher.weather.WeatherLinks.open(ctx.activity, BuildConfig.PROJECT_URL) { ctx.message(R.string.about_link_none) }
                }
            }
        }
        dev.cleanroom.launcher.icons.IconSettingsRows.about(this, ctx) // task 010 D6: network uses and the Arcticons credit
        section("credits", ctx.str(R.string.sec_about_credits)) {
            info("about_credits", ctx.str(R.string.about_credits_title), ctx.str(R.string.about_credits_text), keywords = listOf("licenses", "libraries"))
        }
    }) { ctx -> ctx.str(R.string.sum_about, BuildConfig.VERSION_NAME) }

    const val GPL_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
    const val PLACEHOLDER_URL = "https://example.org/weir"
    /** The source address is shown only once the build names it (nothing while it holds the placeholder). */
    fun hasSourceAddress() = BuildConfig.PROJECT_URL.isNotBlank() && BuildConfig.PROJECT_URL != PLACEHOLDER_URL
}
