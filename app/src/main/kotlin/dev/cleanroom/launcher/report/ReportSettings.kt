package dev.cleanroom.launcher.report

import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.companion.CompanionChoice
import dev.cleanroom.launcher.companion.CompanionKind
import dev.cleanroom.launcher.data.AppListPreview
import dev.cleanroom.launcher.data.CalendarChoices
import dev.cleanroom.launcher.data.ClockLayout
import dev.cleanroom.launcher.data.DayTimes
import dev.cleanroom.launcher.data.Density
import dev.cleanroom.launcher.data.DotPosition
import dev.cleanroom.launcher.data.GroupPreview
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.SwipeDown
import dev.cleanroom.launcher.data.TempUnit
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.data.WeatherTapMode
import dev.cleanroom.launcher.data.WeatherWhere
import dev.cleanroom.launcher.data.WebTarget
import dev.cleanroom.launcher.dot.DotAction
import dev.cleanroom.launcher.dot.DotBuiltins
import dev.cleanroom.launcher.dot.DotButton
import dev.cleanroom.launcher.dot.DotSymbols
import dev.cleanroom.launcher.dot.Gesture
import dev.cleanroom.launcher.icons.IconSettings
import dev.cleanroom.launcher.icons.Uncovered
import dev.cleanroom.launcher.lock.LockMath
import dev.cleanroom.launcher.lock.LockStyle
import dev.cleanroom.launcher.settings.ClockLookPanel
import dev.cleanroom.launcher.settings.ClockSettings
import dev.cleanroom.launcher.settings.LockAnimationSettings
import dev.cleanroom.launcher.settings.PlateSettings
import dev.cleanroom.launcher.settings.SettingsTable
import dev.cleanroom.launcher.settings.ThemeSettings
import dev.cleanroom.launcher.theme.ClockAlign
import dev.cleanroom.launcher.theme.CustomAccent
import dev.cleanroom.launcher.theme.LightDark
import dev.cleanroom.launcher.theme.PlateKind
import dev.cleanroom.launcher.theme.PlateShape
import dev.cleanroom.launcher.theme.ThemeSpec
import dev.cleanroom.launcher.theme.Variants

/**
 * Task 035 B2: what a report says of each setting. Only a setting with a mark here can appear, and only what its [Row.value] gives; the unit test
 * fails for an entry of [SettingsTable] without one. A new setting whose value names an app, a folder, a person, a place or a text of the user's
 * must not show that value.
 */
object ReportSettings {
    enum class Mark { /** With its value, or a word for its kind where the value is private. */ VALUE, /** Only that it was changed. */ CHANGED, NEVER }

    /** What the settings are now. [word]: a text of the app in US English. */
    class Now(val s: Settings, val icons: IconSettings, val gestures: Map<Gesture, DotAction>, val dotIcon: String?,
        /** The launcher's wallpaper behind Home by its name, or that it is a photo of the user's; null: neither. */
        val wallpaper: String?, val spec: ThemeSpec, val word: (Int) -> String)

    /** [name]: the setting's name, in the parts that lead to it. [value]: null while it is at its default. */
    class Row(val mark: Mark, private vararg val name: Int, val value: Now.() -> String? = { null }) {
        fun lines(n: Now): List<String> {
            if (mark == Mark.NEVER) return emptyList()
            val v = n.value() ?: return emptyList()
            return listOf(name.joinToString(" › ") { n.word(it) } + ": " + if (mark == Mark.CHANGED) "changed" else v)
        }
    }

    private val D = Settings()
    private val I = IconSettings()
    private fun Now.onOff(b: Boolean) = word(if (b) R.string.setting_on else R.string.setting_off)
    private fun switch(vararg name: Int, of: (Settings) -> Boolean) = Row(Mark.VALUE, *name) { if (of(s) == of(D)) null else onOff(of(s)) }
    private fun <T> pick(vararg name: Int, of: (Settings) -> T, label: (T) -> Int) = Row(Mark.VALUE, *name) { if (of(s) == of(D)) null else word(label(of(s))) }
    private fun number(vararg name: Int, unit: String, of: (Settings) -> Int) = Row(Mark.VALUE, *name) { if (of(s) == of(D)) null else "${of(s)}$unit" }
    private val never = Row(Mark.NEVER)
    private val LOCK = R.string.sec_lock_anim
    private val DOT = R.string.cat_dot
    private val STRIP = R.string.sec_strip
    private const val PHOTO = "own photo"

    val ALL: Map<String, Row> = mapOf(
        "theme" to never, // the line above the settings says it, whatever it is ([theme])
        "light_dark" to Row(Mark.VALUE, R.string.light_dark_title) { Variants.mode(s, spec).let { if (it == spec.defaultMode) null else word(when (it) {
            LightDark.LIGHT -> R.string.light_dark_light; LightDark.DARK -> R.string.light_dark_dark; LightDark.SYSTEM -> R.string.light_dark_system; LightDark.DAY_NIGHT -> R.string.light_dark_day_night }) } },
        "day_times" to Row(Mark.VALUE, R.string.light_dark_title, R.string.day_times_title) {
            if (s.dayTimes == DayTimes.SUN) word(R.string.day_times_sun)
            else if (s.dayTimes == DayTimes.FIXED || s.lightFrom != D.lightFrom || s.darkFrom != D.darkFrom) word(R.string.day_times_fixed) else null },
        "light_from" to never, "dark_from" to never, // "Fixed hours", without the times
        "wallpaper" to Row(Mark.VALUE, R.string.wallpaper_title) { wallpaper },
        "accent" to Row(Mark.VALUE, R.string.setting_accent) {
            CustomAccent.chosen(s.accentId, s.accentCustom)?.let { "${word(R.string.accent_custom)}, #%06X".format(it and 0xFFFFFF) }
                ?: if (s.accentId.isEmpty() || s.accentId == CustomAccent.ID || s.accentId !in ThemeSettings.accentIds) null else word(if (s.accentId.startsWith("wallpaper")) R.string.accent_wallpaper else ThemeSettings.accentName(s.accentId)) },
        "size" to pick(R.string.setting_size, of = { it.sizeStep }) { listOf(R.string.setting_size_0, R.string.setting_size_1, R.string.setting_size_2, R.string.setting_size_3, R.string.setting_size_4)[it.coerceIn(0, 4)] },
        "companion" to Row(Mark.VALUE, R.string.setting_companion) { if (CompanionChoice.on(s)) onOff(true) else null },
        "companion_same" to Row(Mark.VALUE, R.string.setting_companion, R.string.setting_companion_same) { if (CompanionChoice.same(s)) CompanionKind.entries.firstOrNull { it.id == s.companion }?.let { word(it.nameRes) } else null },
        "companion_animate" to switch(R.string.setting_companion_animate) { it.companionAnimate },
        "companion_follow" to switch(R.string.setting_companion_follow) { it.companionFollow },
        "parallax_scroll" to Row(Mark.VALUE, R.string.setting_parallax_scroll) { if (spec.modeKey in s.parallaxThemes) onOff(true) else null },
        "parallax_tilt" to switch(R.string.setting_parallax_tilt) { it.parallaxTilt },
        "tilt_strength" to pick(R.string.setting_parallax_tilt, R.string.setting_tilt_strength, of = { it.tiltFull }) { if (it) R.string.setting_tilt_full else R.string.setting_tilt_subtle },
        "springy_ends" to switch(R.string.setting_springy) { it.springyEnds },
        "icons" to Row(Mark.VALUE, R.string.setting_icons) { if (icons.pack.isEmpty()) null else "an icon pack" },
        "icons_uncovered" to Row(Mark.VALUE, R.string.setting_uncovered) { if (icons.uncovered == I.uncovered) null else word(when (icons.uncovered) {
            Uncovered.OWN -> R.string.setting_uncovered_own; Uncovered.MONO -> R.string.setting_uncovered_mono; Uncovered.GRAY -> R.string.setting_uncovered_gray; Uncovered.CATEGORY -> R.string.setting_uncovered_category }) },
        "icon_color" to Row(Mark.VALUE, R.string.setting_icon_color) { if (icons.matchTheme == I.matchTheme) null else word(R.string.setting_icon_color_theme) },
        "icons_updates" to Row(Mark.VALUE, R.string.setting_check_updates) { if (icons.checkUpdates == I.checkUpdates) null else onOff(icons.checkUpdates) },
        "show_arcticons" to Row(Mark.VALUE, R.string.setting_show_arcticons) { if (icons.showArcticons == I.showArcticons) null else onOff(icons.showArcticons) },
        "icon_plate" to Row(Mark.VALUE, R.string.setting_plate) { PlateKind.entries.firstOrNull { it.id == s.iconPlate }?.let { word(PlateSettings.name(it)) } },
        "plate_shape" to Row(Mark.VALUE, R.string.setting_plate_shape) { PlateShape.entries.firstOrNull { it.id == s.plateShape }?.let { word(PlateSettings.name(it)) } },
        "note_color" to Row(Mark.VALUE, R.string.setting_note_color) { when (s.noteColor) { "yellow" -> word(R.string.note_yellow); "mixed" -> word(R.string.note_mixed); else -> null } },
        "note_mixed" to pick(R.string.setting_note_color, R.string.note_mixed_group, of = { it.notesRandom }) { if (it) R.string.note_random else R.string.note_patterned },
        "picks_reset" to never,
        "clock_layout" to pick(R.string.setting_clock_layout, of = { it.clockLayout }, label = { l: ClockLayout -> ClockSettings.label(l) }),
        "clock_alarm" to switch(R.string.clock_show, R.string.setting_show_alarm) { it.showAlarm },
        "clock_battery" to switch(R.string.clock_show, R.string.setting_show_battery) { it.showBattery },
        "clock_steps" to switch(R.string.clock_show, R.string.setting_show_steps) { it.showSteps },
        "clock_screen_time" to switch(R.string.clock_show, R.string.setting_show_screen_time) { it.showScreenTime },
        "clock_size" to number(R.string.clock_size, unit = "%") { it.clockLook.size },
        "clock_align" to pick(R.string.clock_align, of = { it.clockLook.align }) { when (it) {
            ClockAlign.LEFT -> R.string.clock_align_left; ClockAlign.CENTER -> R.string.clock_align_center; ClockAlign.RIGHT -> R.string.clock_align_right; ClockAlign.OWN -> R.string.clock_align_own } },
        "clock_weight" to Row(Mark.VALUE, R.string.clock_weight) { weight(s.clockLook.timeWeight) },
        "clock_date_weight" to Row(Mark.VALUE, R.string.clock_date_weight) { weight(s.clockLook.textWeight) },
        "weather_show" to switch(R.string.weather_show) { it.weatherOn },
        "weather_where" to Row(Mark.VALUE, R.string.weather_where) { if (s.weatherWhere == WeatherWhere.DEVICE) "this phone's location" else null },
        "weather_place" to Row(Mark.VALUE, R.string.weather_where, R.string.weather_place) { if (s.weatherPlace != null) "a place" else null },
        "weather_every" to Row(Mark.VALUE, R.string.weather_every) { if (s.weatherEvery == D.weatherEvery) null else if (s.weatherEvery == 0) onOff(false) else if (s.weatherEvery < 60) "${s.weatherEvery} min" else "${s.weatherEvery / 60} h" },
        "weather_tap" to Row(Mark.VALUE, R.string.weather_tap) { when (s.weatherTap) { WeatherTapMode.AUTO -> null; WeatherTapMode.APP -> "an app"; WeatherTapMode.CARD -> word(R.string.weather_tap_card) } },
        "weather_unit" to pick(R.string.weather_unit, of = { it.tempUnit }) { when (it) { TempUnit.AUTO -> R.string.weather_unit_auto; TempUnit.CELSIUS -> R.string.weather_unit_c; TempUnit.FAHRENHEIT -> R.string.weather_unit_f } },
        "agenda_calendars" to Row(Mark.CHANGED, R.string.setting_calendars) { if (s.calendars == CalendarChoices()) null else "" },
        "agenda_range" to Row(Mark.VALUE, R.string.setting_agenda_range) { if (s.agendaRangeDays == D.agendaRangeDays) null else if (s.agendaRangeDays == 1) word(R.string.agenda_range_today) else "${s.agendaRangeDays} days" },
        "favorites" to never,
        "top_height" to Row(Mark.VALUE, R.string.setting_fav_place) { if (s.favoritesInBlock) word(R.string.setting_fav_place_block) else if (s.topHeightDp != Settings.TOP_HEIGHT_AUTO) word(R.string.setting_fav_place_height) else null },
        "top_height_value" to Row(Mark.VALUE, R.string.setting_fav_place, R.string.setting_top_height) { if (s.topHeightDp == Settings.TOP_HEIGHT_AUTO) null else "${s.topHeightDp} dp" },
        "top_content" to pick(R.string.setting_top, of = { it.topContent }) { when (it) {
            TopContent.NOTHING -> R.string.setting_top_nothing; TopContent.CLOCK -> R.string.setting_top_clock; TopContent.CLOCK_AGENDA -> R.string.setting_top_clock_agenda; TopContent.WIDGET -> R.string.setting_top_widget } },
        "top_widget" to Row(Mark.VALUE, R.string.setting_top, R.string.setting_top_widget) { if (s.topWidgetProvider.isEmpty()) null else "a widget" },
        "swipe_down" to pick(R.string.setting_swipe, of = { it.swipeDown }) { if (it == SwipeDown.SEARCH) R.string.setting_swipe_search else R.string.setting_swipe_shade },
        "quick_side" to switch(R.string.setting_quick_side) { it.quickSettingsSide },
        "lock_empty" to switch(R.string.lock_tap, R.string.lock_tap_empty) { it.tapEmpty },
        "lock_strip" to switch(R.string.lock_tap, R.string.lock_tap_strip) { it.tapStrip },
        "lock_edge" to switch(R.string.lock_tap, R.string.lock_tap_edge) { it.tapEdge },
        "home_search" to switch(R.string.setting_home_search) { it.homeOpensSearch },
        "lock_anim" to Row(Mark.VALUE, LOCK, R.string.lock_anim) { LockStyle.fromId(s.lockStyle).let { if (it == LockStyle.NONE) null else word(LockAnimationSettings.name(it)) + if (s.lockAnyway) ", also beside the phone's own" else "" } },
        "lock_speed" to Row(Mark.VALUE, LOCK, R.string.lock_speed) { if (s.lockMs == LockMath.RELAXED) word(R.string.lock_speed_relaxed) else null },
        "lock_length" to number(LOCK, R.string.lock_length, unit = " ms") { it.lockMs },
        "media" to switch(R.string.setting_media) { it.mediaOnHome },
        "media_pause" to switch(R.string.setting_media, R.string.setting_media_pause) { it.mediaPauseSwiped },
        "recent_apps" to switch(R.string.setting_recent_apps) { it.recentApps },
        "order" to pick(R.string.setting_order, of = { it.mostUsedFirst }) { if (it) R.string.setting_order_used else R.string.setting_order_alpha },
        "strip_side" to pick(R.string.setting_side, of = { it.stripLeft }) { if (it) R.string.setting_side_left else R.string.setting_side_right },
        "strip" to Row(Mark.VALUE, R.string.setting_strip) { if (s.stripShownOnHome) null else "Hidden" },
        "strip_size" to pick(STRIP, R.string.setting_strip_size, of = { it.stripLarger }) { if (it) R.string.setting_strip_larger else R.string.setting_strip_compact },
        "strip_both" to switch(R.string.setting_both_edges) { it.stripBothEdges },
        "strip_scrub" to switch(R.string.setting_scrub_only) { it.scrubOnlySection },
        "letter_travel" to number(R.string.setting_letter_travel, unit = "%") { it.letterTravel },
        "letter_distance" to number(R.string.setting_letter_distance, unit = " dp") { it.letterDistance },
        "letter_tilt" to number(R.string.setting_letter_tilt, unit = "°") { it.letterTilt },
        "dot_show" to switch(R.string.setting_dot_show) { it.dotShown },
        "dot_position" to pick(DOT, R.string.setting_dot_position, of = { it.dotPosition }) { when (it) {
            DotPosition.RIGHT -> R.string.setting_dot_position_right; DotPosition.LEFT -> R.string.setting_dot_position_left; DotPosition.STRIP -> R.string.setting_dot_position_strip } },
        "dot_gestures" to Row(Mark.VALUE, R.string.setting_dot_gestures) {
            Gesture.entries.mapNotNull { g -> gestures[g]?.let { a -> word(DotButton.gestureLabel(g)) + " = " + when (a) {
                is DotAction.App -> "an app"; is DotAction.Shortcut -> "a shortcut"; is DotAction.Builtin -> word(DotBuiltins.nameRes(a.builtinId)) } } }.joinToString("; ").ifEmpty { null } },
        "dot_icon" to Row(Mark.VALUE, DOT, R.string.dot_icon_title) { DotSymbols.find(dotIcon)?.let { word(it.label) } },
        "contacts" to switch(R.string.search_what, R.string.setting_contacts) { it.searchContacts },
        "device_settings" to switch(R.string.search_what, R.string.setting_device_settings) { it.searchSettings },
        "messages" to switch(R.string.search_what, R.string.setting_messages) { it.searchMessages },
        "web" to switch(R.string.search_what, R.string.setting_web) { it.webSearchRow },
        "store" to switch(R.string.search_what, R.string.setting_store_row) { it.appStoreRow },
        "web_target" to pick(R.string.setting_web_target, of = { it.webTarget }) { if (it == WebTarget.GOOGLE) R.string.setting_web_target_google else R.string.setting_web_target_browser },
        "result_order" to pick(R.string.setting_result_order, of = { it.resultsFromBottom }) { if (it) R.string.setting_result_order_bottom else R.string.setting_result_order_top },
        "density" to pick(R.string.setting_density, of = { it.density }) { when (it) { Density.FEWEST -> R.string.setting_density_fewest; Density.STANDARD -> R.string.setting_density_standard; Density.MOST -> R.string.setting_density_most } },
        "notif" to switch(R.string.setting_notif) { it.notificationsOn },
        "notif_hide" to switch(R.string.cat_notifications, R.string.setting_notif_hide) { it.hideNotificationText },
        "applist_preview" to pick(R.string.setting_applist_preview, of = { it.appListPreview }) { if (it == AppListPreview.INDICATOR) R.string.setting_applist_preview_indicator else R.string.setting_applist_preview_full },
        "applist_swipes" to switch(R.string.setting_applist_swipes) { it.appListSwipes },
        "notif_group" to pick(R.string.setting_group_preview, of = { it.groupPreview }) { when (it) {
            GroupPreview.SUMMARY -> R.string.setting_group_preview_summary; GroupPreview.NEWEST -> R.string.setting_group_preview_newest; GroupPreview.OLDEST -> R.string.setting_group_preview_oldest } },
        "notif_last" to switch(R.string.cat_notifications, R.string.setting_notif_last) { it.showLastMessages },
        "notif_call" to switch(R.string.cat_notifications, R.string.setting_call_progress) { it.showCallProgress },
    )

    private fun Now.weight(w: Int) = if (w == 0) null else ClockLookPanel.NAMES[w]?.let(word) ?: "$w"

    fun photo() = PHOTO

    /** The theme and its variant; always there. */
    fun theme(n: Now, dark: Boolean) = "${n.word(R.string.setting_theme)}: ${n.word(n.spec.nameRes)}, ${if (dark) "dark" else "light"}"

    /** The settings that differ from their default, in the order of the settings pages. */
    fun changed(n: Now): List<String> = SettingsTable.ALL.flatMap { ALL[it.id]?.lines(n).orEmpty() }
}
