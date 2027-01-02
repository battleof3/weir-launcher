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
import dev.cleanroom.launcher.ui.QuickMemory
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.data.WebTarget
import dev.cleanroom.launcher.dot.DotSymbols
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.search.GoogleApp
import dev.cleanroom.launcher.theme.Accents
import dev.cleanroom.launcher.theme.CustomAccent
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.ui.TopWidgets
import dev.cleanroom.launcher.weather.WeatherSettings

/**
 * Tasks 007 A and 025: the pages, each a [CategoryPage] that describes its cards, rows and one-line summary from the current settings, in the order of
 * [SettingsTable]. A page always describes all its rows; [Shown] leaves out what the mode doesn't show.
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

    val all: List<CategoryPage> = listOf(appearance(), icons(), clock(), home(), appList(), dot(), search(), notifications(), about())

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
            // Task 025 G: a page of its own. Of the pair of 014 A3 the one shown now.
            action("theme", ctx.str(R.string.setting_theme), ctx.str(themes.shown(s).spec.nameRes), ctx.str(ThemeSettings.note(s)),
                keywords = listOf("colors", "dark", "light", "look") + offered.map { ctx.str(it.nameRes) }) { ctx.activity.startActivity(ThemeActivity.intent(ctx.activity, wallpapers = false)) }
            LightDarkSettings.row(this, ctx) // task 014 A4: directly under the theme
            ThemeSettings.wallpaperRow(this, ctx) // task 012 A
            val colors = Accents.ALL
            val pick = { i: Int -> ctx.store.update { it.copy(accentId = ThemeSettings.accentIds[i]) } }
            // B3's exception: it shows with every theme and is never dimmed; the note says where it has no effect.
            choice("accent", ctx.str(R.string.setting_accent), ctx.str(ThemeSettings.accentNote(s)),
                listOf(ctx.str(R.string.accent_own)) + colors.map { ctx.str(ThemeSettings.accentName(it.id)) } + List(3) { ctx.str(R.string.accent_wallpaper) } + ctx.str(R.string.accent_custom),
                // Task 028 B: a custom color that can't be read shows as the theme's own.
                ThemeSettings.accentIds.indexOf(if (s.accentId == CustomAccent.ID && ThemeSettings.accentSummary(ctx) == null) "" else s.accentId).coerceAtLeast(0),
                keywords = listOf("colors", "highlight", "swatch", "earth", "mono", "wallpaper", "custom", "color picker", "color wheel", "hex"), summary = ThemeSettings.accentSummary(ctx), inPlace = true, body = { p, choose -> ThemeSettings.accentGrid(ctx, p, choose) }, belowKey = ThemeSettings.accentKey(ctx), onChoose = pick)
            if (!ThemeSettings.accentWorks(s)) items.last().meta.remark = ctx.str(ThemeSettings.accentNote(s))
        }
        section("size", ctx.str(R.string.sec_size)) {
            choice("size", ctx.str(R.string.setting_size), ctx.str(R.string.setting_size_note), sizeLabels.map { ctx.str(it) }, s.sizeStep,
                keywords = listOf("text", "icons", "large", "small")) { i -> ctx.store.update { it.copy(sizeStep = i) } }
        }
        section("companion", ctx.str(R.string.setting_companion)) { CompanionSettings.build(this, ctx) }
        section("movement", ctx.str(R.string.sec_movement)) { movement(ctx) }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(R.string.sum_appearance, ctx.str((ctx.activity.application as dev.cleanroom.launcher.LauncherApp).themes.shown(s).spec.nameRes), ctx.str(sizeLabel(s.sizeStep)))
    }

    /** Tasks 017 and 025: the card Movement; nothing in it has an effect while the system's animations are off, or where nothing could move. */
    private fun SectionBuilder.movement(ctx: SettingsContext) {
        val s = ctx.settings
        val app = ctx.activity.application as LauncherApp
        val spec = app.themes.shown(s).spec
        val still = if (dev.cleanroom.launcher.ui.Motion.enabled(ctx.activity)) null else ctx.str(R.string.setting_still_no_animations)
        val nothing = if (dev.cleanroom.launcher.motion.Movable.any(ctx.activity, dev.cleanroom.launcher.theme.ThemeManager.current, app.icons.plate.kind)) null else ctx.str(R.string.setting_parallax_nothing)
        val scrollNote = ctx.str(R.string.setting_parallax_scroll_note) +
            if (nothing == null && dev.cleanroom.launcher.motion.WallpaperOwn.stored(ctx.activity) == null) " " + ctx.str(R.string.setting_parallax_old_wallpaper) else ""
        val scrolls = spec.modeKey in s.parallaxThemes
        rows(nothing ?: still, changed = if (scrolls) 1 else 0) {
            toggle("parallax_scroll", ctx.str(R.string.setting_parallax_scroll), scrollNote, scrolls, keywords = listOf("depth", "layers", "motion", "move")) { on ->
                ctx.store.update { it.copy(parallaxThemes = if (on) it.parallaxThemes + spec.modeKey else it.parallaxThemes - spec.modeKey) }; true
            }
        }
        val sensor = if (dev.cleanroom.launcher.motion.TiltSensor.sensor(ctx.activity) != null) null else ctx.str(R.string.setting_parallax_no_sensor)
        val off = sensor ?: nothing ?: still
        val strengths = listOf(ctx.str(R.string.setting_tilt_subtle), ctx.str(R.string.setting_tilt_full))
        rows(off, changed = (if (s.parallaxTilt) 1 else 0) + if (s.tiltFull) 1 else 0,
            parts = listOf(RowPart("tilt_strength", ctx.str(R.string.setting_tilt_strength), strengths[if (s.tiltFull) 1 else 0], strengths, advanced = true,
                needs = off ?: if (s.parallaxTilt) null else ctx.str(R.string.needs_on, ctx.str(R.string.setting_parallax_tilt))))) {
            toggle("parallax_tilt", ctx.str(R.string.setting_parallax_tilt), ctx.str(R.string.setting_parallax_tilt_note), s.parallaxTilt,
                keywords = listOf("depth", "layers", "motion", "gyroscope", "sensor"), insideKey = s.tiltFull, inside = { p ->
                    p.views.panelBox().apply {
                        addView(p.views.panelText(ctx.str(R.string.setting_tilt_strength), secondary = false))
                        addView(p.views.pills(ctx.str(R.string.setting_tilt_strength), strengths, if (s.tiltFull) 1 else 0, part = "tilt_strength") { i -> ctx.store.update { it.copy(tiltFull = i == 1) } })
                    }
                }) { on -> ctx.store.update { it.copy(parallaxTilt = on) }; true }
        }
        rows(still, changed = if (s.springyEnds) 0 else 1) {
            toggle("springy_ends", ctx.str(R.string.setting_springy), ctx.str(R.string.setting_springy_note), s.springyEnds,
                keywords = listOf("bounce", "overscroll", "stretch", "spring", "scroll", "parallax")) { on -> ctx.store.update { it.copy(springyEnds = on) }; true }
        }
    }

    // == CATEGORY ICONS ==
    private fun icons() = Page(SettingsCategory.ICONS, { ctx -> dev.cleanroom.launcher.icons.IconSettingsRows.page(this, ctx) }) { ctx ->
        if ((ctx.activity.application as LauncherApp).iconPacks.ready) dev.cleanroom.launcher.icons.IconSettingsRows.currentValue(ctx) else ""
    }

    // == CATEGORY HOME ==
    private fun home() = Page(SettingsCategory.HOME, { ctx ->
        val s = ctx.settings
        section("favorites", ctx.str(R.string.favorites_title)) {
            val n = (ctx.activity.application as dev.cleanroom.launcher.LauncherApp).favorites.count
            action("favorites", ctx.str(R.string.favorites_title), if (n == 0) ctx.str(R.string.favorites_setting_none) else n.toString(), ctx.str(R.string.favorites_setting_note),
                keywords = listOf("apps", "choose", "reorder", "add", "remove")) { dev.cleanroom.launcher.favorites.FavoritesActivity.open(ctx.activity) }
            val set = s.topHeightDp != dev.cleanroom.launcher.data.Settings.TOP_HEIGHT_AUTO
            val place = if (s.favoritesInBlock) 1 else if (set) 2 else 0
            val height = if (place == 2) ctx.str(R.string.setting_top_height_value, s.topHeightDp) else null
            rows(parts = listOf(RowPart("top_height_value", ctx.str(R.string.setting_top_height), height,
                needs = if (place == 2) null else ctx.str(R.string.needs_value, ctx.str(R.string.setting_fav_place_height))))) {
                choice("top_height", ctx.str(R.string.setting_fav_place), null,
                    listOf(R.string.setting_fav_place_low, R.string.setting_fav_place_block, R.string.setting_fav_place_height).map { ctx.str(it) }, place,
                    keywords = listOf(ctx.str(R.string.setting_top_height_auto), "size", "clock", "widget"),
                    optionNotes = listOf(ctx.str(R.string.setting_fav_place_low_note), ctx.str(R.string.setting_fav_place_block_note), ""),
                    summary = if (height != null) "${ctx.str(R.string.setting_fav_place_height)}: $height" else null,
                    stays = { it == 2 }, below = { if (place == 2) Panels.topHeight(ctx, it) else null }, belowKey = place to s.topContent) { i ->
                    ctx.store.update { it.copy(favoritesInBlock = i == 1, topHeightDp = when (i) {
                        0 -> dev.cleanroom.launcher.data.Settings.TOP_HEIGHT_AUTO
                        1 -> it.topHeightDp
                        else -> if (it.topHeightDp >= 0) it.topHeightDp else Panels.contentHeight(ctx) ?: 0
                    }) }
                }
            }
        }
        section("top", ctx.str(R.string.setting_top)) { topOfHome(ctx) }
        section("gestures", ctx.str(R.string.sec_gestures)) {
            choice("swipe_down", ctx.str(R.string.setting_swipe), if (s.swipeDown == SwipeDown.SHADE) ctx.str(R.string.setting_swipe_shade_note) else null,
                listOf(ctx.str(R.string.setting_swipe_shade), ctx.str(R.string.setting_swipe_search)), if (s.swipeDown == SwipeDown.SHADE) 0 else 1) { i ->
                ctx.store.update { it.copy(swipeDown = if (i == 0) SwipeDown.SHADE else SwipeDown.SEARCH) }
            }
            val needsAccess = s.quickSettingsSide && QuickMemory.of(ctx.activity).recent && !LockService.enabled(ctx.activity)
            rows(changed = if (s.quickSettingsSide) 0 else 1, attention = needsAccess) {
                toggle("quick_side", ctx.str(R.string.setting_quick_side), ctx.str(if (needsAccess) R.string.setting_quick_side_needs else R.string.setting_quick_side_note),
                    s.quickSettingsSide, keywords = listOf("panel", "tiles", "swipe", "edge")) { on -> ctx.store.update { it.copy(quickSettingsSide = on) }; true }
            }
            if (needsAccess || ctx.expanded("quick_access")) panel("quick_access", ctx.str(R.string.setting_quick_access), null, null) { p -> Panels.lockAccess(ctx, p, R.string.setting_quick_access, R.string.setting_quick_access_message) { p.close() } }
            LockTaps.build(this, ctx)
            rows(changed = if (s.homeOpensSearch) 0 else 1) {
                toggle("home_search", ctx.str(R.string.setting_home_search), ctx.str(R.string.setting_home_search_note), s.homeOpensSearch) { on ->
                    ctx.store.update { it.copy(homeOpensSearch = on) }; true
                }
            }
        }
        section("lock_animation", ctx.str(R.string.sec_lock_anim)) { LockAnimationSettings.build(this, ctx) }
        section("media", ctx.str(R.string.sec_media)) {
            val access = NotificationAccess.isGranted(ctx.activity)
            toggle("media", ctx.str(R.string.setting_media), ctx.str(if (access) R.string.setting_media_note else R.string.setting_media_needs_access),
                s.mediaOnHome && access, keywords = listOf("music", "player", "playing"), panel = { Panels.notificationAccess(ctx, it, forMedia = true) }) { on ->
                if (!on) { ctx.store.update { it.copy(mediaOnHome = false) }; dev.cleanroom.launcher.media.SwipedPlayers.clear(); true }
                else if (NotificationAccess.isGranted(ctx.activity)) { ctx.store.update { it.copy(mediaOnHome = true) }; ctx.render(); true }
                else { ctx.store.update { it.copy(mediaOnHome = true) }; ctx.expand("media"); false } // on once access is granted
            }
            rows(if (s.mediaOnHome && access) null else ctx.str(R.string.needs_on, ctx.str(R.string.setting_media)), changed = if (s.mediaPauseSwiped) 0 else 1) {
                toggle("media_pause", ctx.str(R.string.setting_media_pause), ctx.str(R.string.setting_media_pause_note),
                    s.mediaPauseSwiped, keywords = listOf("music", "player", "dismiss", "swipe")) { on -> ctx.store.update { it.copy(mediaPauseSwiped = on) }; true }
            }
        }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(R.string.sum_home, ctx.str(topLabel(s.topContent)).replaceFirstChar { it.lowercase() },
            ctx.str(if (s.swipeDown == SwipeDown.SHADE) R.string.sum_swipe_shade else R.string.sum_swipe_search))
    }

    /** What stands at the top; with Widget chosen the widget in use and the way to another one, or the widgets to pick from, in the same section. */
    private fun SectionBuilder.topOfHome(ctx: SettingsContext) {
        val s = ctx.settings
        val widget = s.topContent == TopContent.WIDGET
        val info = if (widget) TopWidgets.info(ctx.activity, s.topWidgetId) else null
        val name = info?.loadLabel(ctx.activity.packageManager)
        val picking = ctx.pickingWidget
        val all = TopContent.entries.map { ctx.str(topLabel(it)) }
        rows(attention = widget && info == null, parts = listOf(RowPart("top_widget", ctx.str(R.string.setting_top_widget), name,
            needs = if (widget) null else ctx.str(R.string.needs_value, ctx.str(R.string.setting_top_widget))))) {
            choice("top_content", ctx.str(R.string.setting_top), ctx.str(if (widget && info == null) R.string.setting_top_widget_unavailable else R.string.setting_top_height_note_long),
                all, if (picking) TopContent.WIDGET.ordinal else s.topContent.ordinal,
                summary = if (name != null && !picking) "${ctx.str(R.string.setting_top_widget)}: $name" else ctx.str(topLabel(s.topContent)),
                stays = { it == TopContent.WIDGET.ordinal }, belowKey = listOf(picking, widget, s.topWidgetId), below = { p ->
                    when {
                        picking || widget && info == null -> ctx.widgetList(p)
                        widget -> p.views.panelBox().apply { addView(p.views.panelButton(ctx.str(R.string.setting_top_widget_change, name.toString())) { ctx.pickWidget() }) }
                        else -> null
                    }
                }) { i -> ctx.chooseTopContent(TopContent.entries[i]) }
        }
    }

    // == CATEGORY CLOCK ==
    private fun clock() = Page(SettingsCategory.CLOCK, { ctx ->
        section("clock", ctx.str(R.string.sec_clock)) { ClockSettings.build(this, ctx) }
        section("weather", ctx.str(R.string.sec_weather)) { WeatherSettings.build(this, ctx) }
        section("agenda", ctx.str(R.string.sec_agenda)) { AgendaSettings.build(this, ctx) }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(R.string.sum_clock_weather, ctx.str(ClockSettings.label(s.clockLayout)), onOff(ctx, s.weatherOn))
    }

    // == CATEGORY APP_LIST ==
    private fun appList() = Page(SettingsCategory.APP_LIST, { ctx ->
        val s = ctx.settings
        section("list", ctx.str(R.string.sec_list)) {
            toggle("recent_apps", ctx.str(R.string.setting_recent_apps), ctx.str(R.string.setting_recent_apps_note), s.recentApps,
                keywords = listOf("new", "installed", "end", "more")) { on -> ctx.store.update { it.copy(recentApps = on) }; true }
            rows(changed = if (s.mostUsedFirst) 1 else 0) {
                choice("order", ctx.str(R.string.setting_order), null, listOf(ctx.str(R.string.setting_order_alpha), ctx.str(R.string.setting_order_used)),
                    if (s.mostUsedFirst) 1 else 0) { i -> ctx.store.update { it.copy(mostUsedFirst = i == 1) } }
            }
        }
        section("strip", ctx.str(R.string.sec_strip)) {
            choice("strip_side", ctx.str(R.string.setting_side), null, listOf(ctx.str(R.string.setting_side_right), ctx.str(R.string.setting_side_left)),
                if (s.stripLeft) 1 else 0, keywords = listOf("strip")) { i -> ctx.store.update { it.copy(stripLeft = i == 1) } }
            rows(changed = if (s.stripShownOnHome) 0 else 1) {
                choice("strip", ctx.str(R.string.setting_strip), null, listOf(ctx.str(R.string.setting_strip_shown), ctx.str(R.string.setting_strip_hidden)),
                    if (s.stripShownOnHome) 0 else 1) { i -> ctx.store.update { it.copy(stripShownOnHome = i == 0) } }
            }
            rows(changed = if (s.stripLarger) 1 else 0) {
                choice("strip_size", ctx.str(R.string.setting_strip_size), null, listOf(ctx.str(R.string.setting_strip_larger), ctx.str(R.string.setting_strip_compact)),
                    if (s.stripLarger) 0 else 1, keywords = listOf("letters", "big", "small"),
                    optionNotes = listOf(ctx.str(R.string.setting_strip_larger_note), ctx.str(R.string.setting_strip_compact_note))) { i -> ctx.store.update { it.copy(stripLarger = i == 0) } }
            }
            rows(changed = if (s.stripBothEdges) 0 else 1) {
                toggle("strip_both", ctx.str(R.string.setting_both_edges), ctx.str(R.string.setting_both_edges_note), s.stripBothEdges, keywords = listOf("strip")) { on ->
                    ctx.store.update { it.copy(stripBothEdges = on) }; true
                }
            }
            rows(changed = if (s.scrubOnlySection) 0 else 1) {
                toggle("strip_scrub", ctx.str(R.string.setting_scrub_only), ctx.str(R.string.setting_scrub_only_note), s.scrubOnlySection, keywords = listOf("strip")) { on ->
                    ctx.store.update { it.copy(scrubOnlySection = on) }; true
                }
            }
        }
        section("letters", ctx.str(R.string.sec_letters)) {
            fun slider(b: Panels.Bulge, id: String, note: Int, needs: String?, vararg words: String) = rows(needs, changed = if (b.get(s) == b.default) 0 else 1) {
                panel(id, ctx.str(b.title), Panels.label(ctx, b), ctx.str(note), keywords = words.toList()) { Panels.bulge(ctx, it, b) }
            }
            slider(Panels.Bulge.TRAVEL, "letter_travel", R.string.setting_letter_travel_note, null, "strip", "bulge", "reach", "distance", "width")
            slider(Panels.Bulge.DISTANCE, "letter_distance", R.string.setting_letter_distance_note, null, "strip", "bulge", "letter", "spread", "space", "gap", "thumb")
            slider(Panels.Bulge.TILT, "letter_tilt", R.string.setting_letter_tilt_note,
                if (dev.cleanroom.launcher.ui.Motion.enabled(ctx.activity)) null else ctx.str(R.string.setting_letter_tilt_off), "strip", "lean", "angle", "slant")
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
            val off = if (s.dotShown) null else ctx.str(R.string.needs_on, ctx.str(R.string.setting_dot_show))
            rows(off) {
                choice("dot_position", ctx.str(R.string.setting_dot_position), if (s.dotPosition == DotPosition.STRIP) ctx.str(R.string.setting_dot_position_strip_note) else null,
                    DotPosition.entries.map { ctx.str(dotPositionLabel(it)) }, s.dotPosition.ordinal, keywords = listOf("corner", "side", "strip")) { i ->
                    ctx.store.update { it.copy(dotPosition = DotPosition.entries[i]) }
                }
                action("dot_gestures", ctx.str(R.string.setting_dot_gestures), null, ctx.str(R.string.setting_dot_gestures_note)) {
                    (ctx.activity.application as LauncherApp).askDotMenu()
                    ctx.activity.startActivity(Intents.home(ctx.activity))
                    ctx.activity.finishAndRemoveTask()
                }
            }
            val app = ctx.activity.application as LauncherApp
            val cur = app.dot.icon.value
            val syms = DotSymbols.ALL
            val idx = syms.indexOfFirst { it.id == cur }.let { if (it < 0) 0 else it + 1 }
            rows(off, changed = if (idx == 0) 0 else 1) {
                choice("dot_icon", ctx.str(R.string.dot_icon_title), ctx.str(R.string.setting_dot_icon_note),
                    listOf(ctx.str(R.string.dot_icon_follow)) + syms.map { ctx.str(it.label) }, idx) { i -> app.dot.setIcon(if (i == 0) null else syms[i - 1].id) }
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
        val off = if (s.notificationsOn) null else ctx.str(R.string.needs_on, ctx.str(R.string.setting_notif))
        section("notifications", ctx.str(R.string.sec_notif_access)) {
            if (s.notificationsOn && (ctx.activity.application as LauncherApp).notifications.broken.value) {
                action("notif_broken", ctx.str(R.string.setting_notif_broken), null, null) { NotificationAccess.openAccessScreen(ctx.activity, checkListener = true) }
            }
            val note = ctx.str(R.string.setting_notif_note)
            toggle("notif", ctx.str(R.string.setting_notif), if (s.notificationsOn) note else "$note ${ctx.str(R.string.setting_notif_hide_later)}", s.notificationsOn,
                panel = { Panels.notificationAccess(ctx, it, forMedia = false) }) { on ->
                if (!on) { ctx.store.update { it.copy(notificationsOn = false) }; true }
                else if (NotificationAccess.isGranted(ctx.activity)) { ctx.store.update { it.copy(notificationsOn = true) }; true } // checked now, no dialog
                else { ctx.expand("notif"); false } // the switch stays off until access is really granted (06 §1.3)
            }
            rows(off) {
                toggle("notif_hide", ctx.str(R.string.setting_notif_hide), ctx.str(R.string.setting_notif_hide_note), s.hideNotificationText) { on ->
                    ctx.store.update { it.copy(hideNotificationText = on) }; true
                }
            }
        }
        section("applist", ctx.str(R.string.sec_notif_list)) {
            rows(off, changed = if (s.appListPreview == AppListPreview.FULL) 0 else 1) {
                choice("applist_preview", ctx.str(R.string.setting_applist_preview), null,
                    listOf(ctx.str(R.string.setting_applist_preview_full), ctx.str(R.string.setting_applist_preview_indicator)),
                    if (s.appListPreview == AppListPreview.FULL) 0 else 1) { i ->
                    ctx.store.update { it.copy(appListPreview = if (i == 0) AppListPreview.FULL else AppListPreview.INDICATOR) }
                }
            }
            rows(off, changed = if (s.appListSwipes) 1 else 0) {
                toggle("applist_swipes", ctx.str(R.string.setting_applist_swipes), ctx.str(R.string.setting_applist_swipes_note), s.appListSwipes) { on ->
                    ctx.store.update { it.copy(appListSwipes = on) }; true
                }
            }
        }
        section("details", ctx.str(R.string.sec_notif_details)) {
            rows(off, changed = if (s.groupPreview == GroupPreview.SUMMARY) 0 else 1) {
                choice("notif_group", ctx.str(R.string.setting_group_preview), null,
                    listOf(ctx.str(R.string.setting_group_preview_summary), ctx.str(R.string.setting_group_preview_newest), ctx.str(R.string.setting_group_preview_oldest)),
                    s.groupPreview.ordinal) { i -> ctx.store.update { it.copy(groupPreview = GroupPreview.entries[i]) } }
            }
            rows(off, changed = if (s.showLastMessages) 1 else 0) {
                toggle("notif_last", ctx.str(R.string.setting_notif_last), ctx.str(R.string.setting_notif_last_note), s.showLastMessages) { on ->
                    ctx.store.update { it.copy(showLastMessages = on) }; true
                }
            }
            rows(off, changed = if (s.showCallProgress) 1 else 0) {
                toggle("notif_call", ctx.str(R.string.setting_call_progress), ctx.str(R.string.setting_call_progress_note), s.showCallProgress) { on ->
                    ctx.store.update { it.copy(showCallProgress = on) }; true
                }
            }
        }
    }) { ctx ->
        val s = ctx.settings
        ctx.str(if (!s.notificationsOn) R.string.sum_notif_off else if (s.hideNotificationText) R.string.sum_notif_hidden else R.string.sum_notif_on)
    }

    /** Task 025 A4: the five things to search as check marks in one row. A missing access is asked for when one is turned on. */
    private fun SectionBuilder.sources(ctx: SettingsContext) {
        fun checks(): List<Check> {
            val s = ctx.store.current()
            fun lacks(perm: String) = ctx.activity.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED
            fun put(perm: String?, on: Boolean, f: (dev.cleanroom.launcher.data.Settings) -> dev.cleanroom.launcher.data.Settings): Boolean {
                ctx.store.update(f)
                if (on && perm != null && lacks(perm)) ctx.requestPermission(perm) { }
                return true
            }
            return listOfNotNull(
                Check("contacts", ctx.str(R.string.setting_contacts), ctx.str(R.string.setting_contacts_note), s.searchContacts) { on -> put(Manifest.permission.READ_CONTACTS, on) { it.copy(searchContacts = on) } },
                Check("device_settings", ctx.str(R.string.setting_device_settings), ctx.str(R.string.setting_device_settings_note), s.searchSettings) { on -> put(null, on) { it.copy(searchSettings = on) } },
                if (BuildConfig.SMS_SEARCH) Check("messages", ctx.str(R.string.setting_messages), ctx.str(R.string.setting_messages_note), s.searchMessages) { on -> put(Manifest.permission.READ_SMS, on) { it.copy(searchMessages = on) } } else null,
                Check("web", ctx.str(R.string.setting_web), ctx.str(R.string.setting_web_note), s.webSearchRow) { on -> put(null, on) { it.copy(webSearchRow = on) } },
                Check("store", ctx.str(R.string.setting_store_row), ctx.str(R.string.setting_store_row_note), s.appStoreRow) { on -> put(null, on) { it.copy(appStoreRow = on) } },
            )
        }
        val now = checks()
        rows(parts = now.map { RowPart(it.id, it.title, ctx.str(if (it.on) R.string.setting_on else R.string.setting_off), listOfNotNull(it.note)) }) {
            panel("search_what", ctx.str(R.string.search_what), sourceNames(ctx).joinToString(", ").ifEmpty { ctx.str(R.string.sum_search_none) }, null) { p -> CheckPanel(p, ::checks) }
        }
    }

    private fun sourceNames(ctx: SettingsContext): List<String> {
        val s = ctx.settings
        return buildList {
            if (s.searchContacts) add(ctx.str(R.string.src_contacts))
            if (s.searchSettings) add(ctx.str(R.string.src_settings))
            if (BuildConfig.SMS_SEARCH && s.searchMessages) add(ctx.str(R.string.src_messages))
            if (s.webSearchRow) add(ctx.str(R.string.src_web))
            if (s.appStoreRow) add(ctx.str(R.string.src_store))
        }
    }

    // == CATEGORY SEARCH ==
    private fun search() = Page(SettingsCategory.SEARCH, { ctx ->
        val s = ctx.settings
        section("what", ctx.str(R.string.search_what)) {
            sources(ctx)
            // The Google app is offered only while it is installed and handles the web-search action (C07.2).
            val googleOk = GoogleApp.usable(ctx.activity)
            val target = if (s.webTarget == WebTarget.GOOGLE && googleOk) WebTarget.GOOGLE else WebTarget.BROWSER
            rows(if (s.webSearchRow) null else ctx.str(R.string.setting_web_target_off), changed = if (s.webTarget == WebTarget.BROWSER) 0 else 1) {
                choice("web_target", ctx.str(R.string.setting_web_target), null,
                    if (googleOk) listOf(ctx.str(R.string.setting_web_target_browser), ctx.str(R.string.setting_web_target_google)) else listOf(ctx.str(R.string.setting_web_target_browser)),
                    target.ordinal) { i -> if (googleOk) ctx.store.update { it.copy(webTarget = WebTarget.entries[i]) } }
            }
        }
        section("results", ctx.str(R.string.sec_search_results)) {
            choice("result_order", ctx.str(R.string.setting_result_order), null,
                listOf(ctx.str(R.string.setting_result_order_top), ctx.str(R.string.setting_result_order_bottom)),
                if (s.resultsFromBottom) 1 else 0, keywords = listOf("sort", "upward", "thumb", "reach", "result order", "best match", "next to the search field"),
                summary = ctx.str(if (s.resultsFromBottom) R.string.sum_search_field_bottom else R.string.sum_search_field_top),
                optionNotes = listOf(ctx.str(R.string.setting_result_order_top_note), ctx.str(R.string.setting_result_order_bottom_note))) { i -> ctx.store.update { it.copy(resultsFromBottom = i == 1) } }
            rows(changed = if (s.density == Density.STANDARD) 0 else 1) {
                choice("density", ctx.str(R.string.setting_density), null,
                    listOf(ctx.str(R.string.setting_density_fewest), ctx.str(R.string.setting_density_standard), ctx.str(R.string.setting_density_most)), s.density.ordinal,
                    keywords = listOf("density"), optionNotes = listOf(ctx.str(R.string.density_note, 2, 3, 2), ctx.str(R.string.density_note, 3, 5, 4), ctx.str(R.string.density_note, 5, 8, 6))) { i ->
                    ctx.store.update { it.copy(density = Density.entries[i]) }
                }
            }
        }
    }) { ctx ->
        sourceNames(ctx).joinToString(", ").ifEmpty { ctx.str(R.string.sum_search_none) }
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
        section("help", ctx.str(R.string.sec_about_help)) { // task 035 A
            val crashes = (ctx.activity.application as LauncherApp).crashes
            action("report", ctx.str(R.string.report_title), null, ctx.str(R.string.report_note), keywords = listOf("report", "problem", "bug", "issue", "feedback", "crash", "idea", "wish", "suggestion", "help", "GitHub")) {
                dev.cleanroom.launcher.report.ReportActivity.open(ctx.activity)
            }
            crashes.state.value?.takeIf { !it.told }?.let { c ->
                action("report_crash", ctx.str(R.string.report_crash_line, android.text.format.DateFormat.getLongDateFormat(ctx.activity).format(java.util.Date(c.crash.at))), null, null, remove = { crashes.remove() }) {
                    dev.cleanroom.launcher.report.ReportActivity.open(ctx.activity, crash = true)
                }
            }
        }
        dev.cleanroom.launcher.icons.IconSettingsRows.about(this, ctx) // task 010 D6: network uses and the Arcticons credit
        section("weather", ctx.str(R.string.weather_credit_title)) { WeatherSettings.credits(this, ctx) }
        section("credits", ctx.str(R.string.sec_about_credits)) {
            info("about_credits", ctx.str(R.string.about_credits_title), ctx.str(R.string.about_credits_text), keywords = listOf("licenses", "libraries"))
        }
    }) { ctx -> ctx.str(R.string.sum_about, BuildConfig.VERSION_NAME) }

    const val GPL_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
    const val PLACEHOLDER_URL = "https://example.org/weir"
    /** The source address is shown only once the build names it (nothing while it holds the placeholder). */
    fun hasSourceAddress() = BuildConfig.PROJECT_URL.isNotBlank() && BuildConfig.PROJECT_URL != PLACEHOLDER_URL
}
