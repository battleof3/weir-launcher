package dev.cleanroom.launcher.settings

/**
 * Task 025: every setting with its number, its row, page and card, and whether only Advanced shows it. The same table with names, values and old
 * names is in docs/DECISIONS.md; `SettingsTableTest` compares the two, and `tools/settings_check.py` the built pages. What [SettingItem]s say about
 * themselves (texts, values, reasons) is in the pages; the page's order of rows is this table's.
 */
class TableEntry(val no: String, val id: String, val row: String, val page: SettingsCategory, val card: String, val advanced: Boolean,
    /** What stands behind the control while its value changes (task 025 F3), from 025b on. */
    val behind: String)

object SettingsTable {
    private fun e(no: String, id: String, row: String, page: SettingsCategory, card: String, advanced: Boolean, behind: String) = TableEntry(no, id, row, page, card, advanced, behind)
    private const val A = true

    val ALL: List<TableEntry> = listOf(
        e("1", "theme", "theme", SettingsCategory.APPEARANCE, "Theme", false, "own page"),
        e("2", "light_dark", "light_dark", SettingsCategory.APPEARANCE, "Theme", false, "Home"),
        e("3", "day_times", "light_dark", SettingsCategory.APPEARANCE, "Theme", false, "–"),
        e("4", "light_from", "light_dark", SettingsCategory.APPEARANCE, "Theme", false, "–"),
        e("5", "dark_from", "light_dark", SettingsCategory.APPEARANCE, "Theme", false, "–"),
        e("6", "wallpaper", "wallpaper", SettingsCategory.APPEARANCE, "Theme", false, "own page"),
        e("7", "accent", "accent", SettingsCategory.APPEARANCE, "Theme", false, "Home"),
        e("8", "size", "size", SettingsCategory.APPEARANCE, "Size", false, "Home"),
        e("9", "companion", "companion", SettingsCategory.APPEARANCE, "Companion", false, "Home"),
        e("9b", "companion_same", "companion", SettingsCategory.APPEARANCE, "Companion", A, "Home"),
        e("10", "companion_animate", "companion_animate", SettingsCategory.APPEARANCE, "Companion", A, "Home"),
        e("11", "companion_follow", "companion_follow", SettingsCategory.APPEARANCE, "Companion", A, "–"),
        e("12", "parallax_scroll", "parallax_scroll", SettingsCategory.APPEARANCE, "Movement", A, "List"),
        e("13", "parallax_tilt", "parallax_tilt", SettingsCategory.APPEARANCE, "Movement", A, "Home"),
        e("14", "tilt_strength", "parallax_tilt", SettingsCategory.APPEARANCE, "Movement", A, "Home"),
        e("15", "springy_ends", "springy_ends", SettingsCategory.APPEARANCE, "Movement", A, "List"),
        e("16", "icons", "icons", SettingsCategory.ICONS, "Icon pack", false, "Home"),
        e("17", "icons_uncovered", "icons_uncovered", SettingsCategory.ICONS, "Icon pack", false, "List"),
        e("18", "icon_color", "icon_color", SettingsCategory.ICONS, "Icon pack", A, "Home"),
        e("19", "icons_updates", "icons_updates", SettingsCategory.ICONS, "Icon pack", A, "–"),
        e("20", "show_arcticons", "show_arcticons", SettingsCategory.ICONS, "Icon pack", A, "List"),
        e("21", "icon_plate", "icon_plate", SettingsCategory.ICONS, "Background", A, "Home"),
        e("22", "plate_shape", "plate_shape", SettingsCategory.ICONS, "Background", A, "Home"),
        e("23", "note_color", "note_color", SettingsCategory.ICONS, "Background", A, "Home"),
        e("24", "note_mixed", "note_color", SettingsCategory.ICONS, "Background", A, "Home"),
        e("25", "picks_reset", "picks_reset", SettingsCategory.ICONS, "Icons you chose", A, "–"),
        e("26", "clock_layout", "clock_layout", SettingsCategory.CLOCK, "Clock", false, "Home"),
        e("31", "clock_alarm", "clock_show", SettingsCategory.CLOCK, "Clock", false, "Home"),
        e("32", "clock_battery", "clock_show", SettingsCategory.CLOCK, "Clock", false, "Home"),
        e("33", "clock_steps", "clock_show", SettingsCategory.CLOCK, "Clock", false, "Home"),
        e("34", "clock_screen_time", "clock_show", SettingsCategory.CLOCK, "Clock", false, "Home"),
        e("27", "clock_size", "clock_size", SettingsCategory.CLOCK, "Clock", false, "Home"),
        e("28", "clock_align", "clock_align", SettingsCategory.CLOCK, "Clock", false, "Home"),
        e("29", "clock_weight", "clock_weight", SettingsCategory.CLOCK, "Clock", A, "Home"),
        e("30", "clock_date_weight", "clock_date_weight", SettingsCategory.CLOCK, "Clock", A, "Home"),
        e("35", "weather_show", "weather_show", SettingsCategory.CLOCK, "Weather", false, "Home"),
        e("36", "weather_where", "weather_where", SettingsCategory.CLOCK, "Weather", false, "–"),
        e("37", "weather_place", "weather_where", SettingsCategory.CLOCK, "Weather", false, "–"),
        e("37a", "weather_every", "weather_every", SettingsCategory.CLOCK, "Weather", A, "–"),
        e("38", "weather_tap", "weather_tap", SettingsCategory.CLOCK, "Weather", A, "–"),
        e("39", "weather_unit", "weather_unit", SettingsCategory.CLOCK, "Weather", A, "Home"),
        e("40", "agenda_calendars", "agenda_calendars", SettingsCategory.CLOCK, "Agenda", false, "Home"),
        e("41", "agenda_range", "agenda_range", SettingsCategory.CLOCK, "Agenda", A, "Home"),
        e("42", "favorites", "favorites", SettingsCategory.HOME, "Favorites", false, "own page"),
        e("43", "top_height", "top_height", SettingsCategory.HOME, "Favorites", false, "Home"),
        e("44", "top_height_value", "top_height", SettingsCategory.HOME, "Favorites", false, "Home"),
        e("45", "top_content", "top_content", SettingsCategory.HOME, "Top of Home", false, "Home"),
        e("46", "top_widget", "top_content", SettingsCategory.HOME, "Top of Home", false, "–"),
        e("47", "swipe_down", "swipe_down", SettingsCategory.HOME, "Gestures", false, "–"),
        e("48", "quick_side", "quick_side", SettingsCategory.HOME, "Gestures", A, "–"),
        e("49", "lock_empty", "lock_taps", SettingsCategory.HOME, "Gestures", false, "–"),
        e("50", "lock_strip", "lock_taps", SettingsCategory.HOME, "Gestures", false, "–"),
        e("51", "lock_edge", "lock_taps", SettingsCategory.HOME, "Gestures", false, "–"),
        e("52", "home_search", "home_search", SettingsCategory.HOME, "Gestures", A, "–"),
        e("52a", "lock_anim", "lock_anim", SettingsCategory.HOME, "Lock animation", false, "Home"),
        e("52b", "lock_speed", "lock_speed", SettingsCategory.HOME, "Lock animation", false, "Home"),
        e("52c", "lock_length", "lock_length", SettingsCategory.HOME, "Lock animation", A, "Home"),
        e("53", "media", "media", SettingsCategory.HOME, "Media", false, "Home"),
        e("53a", "media_pause", "media_pause", SettingsCategory.HOME, "Media", A, "–"),
        e("54", "recent_apps", "recent_apps", SettingsCategory.APP_LIST, "App list", false, "List"),
        e("55", "order", "order", SettingsCategory.APP_LIST, "App list", A, "List"),
        e("56", "strip_side", "strip_side", SettingsCategory.APP_LIST, "Letter strip", false, "List"),
        e("57", "strip", "strip", SettingsCategory.APP_LIST, "Letter strip", A, "Home"),
        e("58", "strip_size", "strip_size", SettingsCategory.APP_LIST, "Letter strip", A, "Strip"),
        e("59", "strip_both", "strip_both", SettingsCategory.APP_LIST, "Letter strip", A, "–"),
        e("60", "strip_scrub", "strip_scrub", SettingsCategory.APP_LIST, "Letter strip", A, "Strip"),
        e("61", "letter_travel", "letter_travel", SettingsCategory.APP_LIST, "Letters under your finger", A, "Strip"),
        e("62", "letter_distance", "letter_distance", SettingsCategory.APP_LIST, "Letters under your finger", A, "Strip"),
        e("63", "letter_tilt", "letter_tilt", SettingsCategory.APP_LIST, "Letters under your finger", A, "Strip"),
        e("64", "dot_show", "dot_show", SettingsCategory.DOT, "Button", false, "Home"),
        e("65", "dot_position", "dot_position", SettingsCategory.DOT, "Button", false, "Home"),
        e("66", "dot_gestures", "dot_gestures", SettingsCategory.DOT, "Button", false, "the button's menu"),
        e("67", "dot_icon", "dot_icon", SettingsCategory.DOT, "Button", A, "Home"),
        e("68", "contacts", "search_what", SettingsCategory.SEARCH, "What to search", false, "Search"),
        e("69", "device_settings", "search_what", SettingsCategory.SEARCH, "What to search", false, "Search"),
        e("70", "messages", "search_what", SettingsCategory.SEARCH, "What to search", false, "Search"),
        e("71", "web", "search_what", SettingsCategory.SEARCH, "What to search", false, "Search"),
        e("72", "store", "search_what", SettingsCategory.SEARCH, "What to search", false, "Search"),
        e("73", "web_target", "web_target", SettingsCategory.SEARCH, "What to search", A, "–"),
        e("74", "result_order", "result_order", SettingsCategory.SEARCH, "Results", false, "Search"),
        e("75", "density", "density", SettingsCategory.SEARCH, "Results", A, "Search"),
        e("76", "notif", "notif", SettingsCategory.NOTIFICATIONS, "Notifications", false, "Notice, Home"),
        e("77", "notif_hide", "notif_hide", SettingsCategory.NOTIFICATIONS, "Notifications", false, "Notice, Home"),
        e("78", "applist_preview", "applist_preview", SettingsCategory.NOTIFICATIONS, "In the app list", A, "Notice, list"),
        e("79", "applist_swipes", "applist_swipes", SettingsCategory.NOTIFICATIONS, "In the app list", A, "–"),
        e("80", "notif_group", "notif_group", SettingsCategory.NOTIFICATIONS, "Details", A, "Notice, Home"),
        e("81", "notif_last", "notif_last", SettingsCategory.NOTIFICATIONS, "Details", A, "–"),
        e("82", "notif_call", "notif_call", SettingsCategory.NOTIFICATIONS, "Details", A, "Notice, Home"),
    )

    private val byId = ALL.associateBy { it.id }
    /** The row that holds a setting of an earlier build whose own row is gone (links, a task left in the recent apps). */
    private val gone = mapOf("clock_look" to "clock_size", "top" to "top_content", "weather" to "weather_show", "quick_access" to "quick_side")

    /** The entries of row [id]: one, or those inside a merged row. */
    fun of(id: String): List<TableEntry> = ALL.filter { it.row == id }
    /** Whether row [id] shows in Advanced only. Rows that are no settings (About, links) show in both. */
    fun advanced(id: String): Boolean = byId[id]?.takeIf { it.row == id }?.advanced == true
    fun behind(id: String): String = (byId[id] ?: of(id).firstOrNull())?.behind.orEmpty()

    /** The row that setting or link target [id] leads to, and its page; null: not in the table. */
    fun place(id: String): TableEntry? = gone[id]?.let { g -> ALL.firstOrNull { it.row == g } } ?: byId[id] ?: of(id).firstOrNull()
}
