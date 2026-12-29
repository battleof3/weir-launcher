package dev.cleanroom.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Task 007 T2: every setting of build e5f9212 (its settings screen) is a row of exactly one category page, and in the category
 * of the table in docs/DECISIONS.md. The pages are read from their sources: each row is declared with a literal id, and the
 * `// == CATEGORY X ==` comments in SettingsPages mark where a category's rows start (weather and agenda rows belong to the
 * clock, weather and agenda category).
 */
class SettingsCategoriesTest {
    private val root = File(".").absoluteFile.let { if (File(it, "src/main").isDirectory) it else File(it, "app") }
    private val kotlin = File(root, "src/main/kotlin/dev/cleanroom/launcher")

    private val expected = mapOf(
        "APPEARANCE" to listOf("theme", "accent", "size", "icon_plate", "plate_shape", "note_color"),
        "HOME" to listOf("favorites", "top_content", "top_widget", "top_height", "home_search", "swipe_down", "quick_side", "quick_access", "lock_taps", "media"),
        "CLOCK_WEATHER_AGENDA" to listOf("weather_show", "weather_where", "weather_place", "weather_unit", "weather_tap", "weather_credit",
            "weather_link_om", "weather_link_met", "weather_link_license", "agenda_range", "agenda_calendars",
            "clock_layout", "clock_look", "clock_alarm", "clock_battery", "clock_steps", "clock_screen_time"),
        "APP_LIST" to listOf("order", "strip", "strip_side", "strip_both", "strip_scrub", "applist_preview", "applist_swipes", "recent_apps"),
        "DOT" to listOf("dot_show", "dot_position", "dot_gestures"),
        "NOTIFICATIONS" to listOf("notif", "notif_broken", "notif_hide", "notif_group", "notif_last", "notif_call"),
        "SEARCH" to listOf("contacts", "device_settings", "messages", "web", "web_target", "store", "density"),
    )

    private val idRe = Regex("""\b(?:toggle|choice|panel|action|info|permissionToggle)\(\s*(?:ctx,\s*)?"([a-z_]+)"""")

    private fun ids(text: String) = idRe.findAll(text).map { it.groupValues[1] }.toList()

    /** category name -> row ids declared for it */
    private fun declared(): Map<String, List<String>> {
        val pages = File(kotlin, "settings/SettingsPages.kt").readText()
        val out = HashMap<String, MutableList<String>>()
        val marks = Regex("""// == CATEGORY (\w+) ==""").findAll(pages).toList()
        for ((i, m) in marks.withIndex()) {
            val end = if (i + 1 < marks.size) marks[i + 1].range.first else pages.length
            out.getOrPut(m.groupValues[1]) { ArrayList() } += ids(pages.substring(m.range.last, end))
        }
        out.getOrPut("CLOCK_WEATHER_AGENDA") { ArrayList() } +=
            ids(File(kotlin, "weather/WeatherSettings.kt").readText()) + ids(File(kotlin, "weather/WeatherTapSettings.kt").readText()) + ids(File(kotlin, "agenda/AgendaSettings.kt").readText()) +
                ids(File(kotlin, "settings/ClockSettings.kt").readText()) + ids(File(kotlin, "settings/ClockLookPanel.kt").readText())
        out.getOrPut("HOME") { ArrayList() } += ids(File(kotlin, "settings/LockTaps.kt").readText())
        out.getOrPut("APPEARANCE") { ArrayList() } += ids(File(kotlin, "settings/PlateSettings.kt").readText())
        return out
    }

    @Test fun everyEarlierSettingIsInItsCategoryExactlyOnce() {
        val d = declared()
        val all = d.values.flatten()
        for ((cat, list) in expected) for (id in list) {
            assertEquals("$id is declared once, in $cat", 1, all.count { it == id })
            assertTrue("$id is in $cat", d[cat].orEmpty().contains(id))
        }
    }

    @Test fun noRowIdIsUsedTwice() {
        val all = declared().values.flatten()
        assertEquals("ids: " + all.groupBy { it }.filter { it.value.size > 1 }.keys, all.size, all.toSet().size)
    }

    @Test fun everyCategoryHasRows() {
        val d = declared()
        for (c in dev.cleanroom.launcher.settings.SettingsCategory.entries) assertTrue("${c.name} has rows", d[c.name].orEmpty().isNotEmpty())
    }
}
