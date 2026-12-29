package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.companion.CompanionKind
import dev.cleanroom.launcher.icons.IconSettings
import dev.cleanroom.launcher.icons.IconSettingsStore
import dev.cleanroom.launcher.icons.Uncovered
import dev.cleanroom.launcher.motion.WallpaperOwn
import dev.cleanroom.launcher.search.PermissionRules
import dev.cleanroom.launcher.theme.DayNight
import dev.cleanroom.launcher.theme.LightDark
import dev.cleanroom.launcher.theme.PlateKind
import dev.cleanroom.launcher.theme.PlateShape
import dev.cleanroom.launcher.theme.ThemeSpec
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.Variants
import dev.cleanroom.launcher.theme.WallpaperAccent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Task 011 B4 and T12: stored values that are missing, of the wrong kind, out of range or unknown; older builds' settings. */
class BadSettingsTest {
    private fun read(vararg values: Pair<String, Any>) = store(FakePrefs(mapOf(*values))).current()
    private fun store(p: FakePrefs) = SettingsStore(FakeContext(mapOf("settings" to p)), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)

    /** Every key the store writes, with a value of its own kind that differs from the default. */
    private val chosen: Map<String, Any> by lazy {
        val p = FakePrefs()
        store(p).update {
            it.copy(mostUsedFirst = true, swipeDown = SwipeDown.SEARCH, quickSettingsSide = false, tapEmpty = true,
                clockLook = dev.cleanroom.launcher.theme.ClockLook(700, 200, 80, dev.cleanroom.launcher.theme.ClockAlign.RIGHT), stripLeft = true, dotPosition = DotPosition.LEFT, sizeStep = 0,
                topContent = TopContent.CLOCK, topHeightDp = 200, weatherOn = true, weatherPlace = WeatherPlace("Here", 1.0, 2.0),
                weatherTap = WeatherTapMode.APP, weatherApp = WeatherApp(10, "org.example.weather/.Main", "Name"),
                themeId = Themes.PAPER_ID, accentId = "wallpaper2", agendaRangeDays = 14, lightFrom = 360, darkFrom = 1200,
                devicePlace = 3.0 to 4.0, iconPlate = "disc", noteSeed = 5, companion = "cat", tiltFull = true,
                lightDark = mapOf(Themes.PAPER_ID to LightDark.DARK), parallaxThemes = setOf("paper"))
        }
        p.map.mapValues { it.value!! }
    }

    @Test fun everyKeyOfTheWrongKindFallsBackAlone() {
        val good = store(FakePrefs(chosen)).current()
        for ((key, value) in chosen) for (wrong in listOf<Any>(if (value is Boolean) "yes" else true, 1.5f, 7L, setOf("x"))) {
            val p = FakePrefs(chosen + (key to wrong))
            val s = store(p).current() // no throw
            // Writing what was read back over a good file changes this one key at most.
            val after = FakePrefs(chosen).also { store(it).update { _ -> s } }.map
            val changed = chosen.keys.filter { after[it] != chosen[it] }
            assertEquals("only $key may differ with $wrong", emptyList<String>(), changed - key)
        }
        assertEquals(good, store(FakePrefs(chosen)).current())
    }

    @Test fun emptyOrMissingIsTheDefault() = assertEquals(Settings(), read())

    @Test fun numbersOutOfRange() {
        for (n in listOf(-1000, -2, 99999, Int.MAX_VALUE, Int.MIN_VALUE)) {
            val s = read("size_step" to n, "top_height_dp" to n, "agenda_range_days" to n, "light_from" to n, "dark_from" to n, "clock_weight" to n, "clock_date_weight" to n)
            assertEquals(Settings().sizeStep, s.sizeStep)
            assertEquals(Settings.TOP_HEIGHT_AUTO, s.topHeightDp)
            assertEquals(7, s.agendaRangeDays)
            assertEquals(420 to 1140, s.lightFrom to s.darkFrom)
        }
        assertEquals(-1, read("top_widget_id" to -77).topWidgetId)
    }

    @Test fun equalFixedHoursAreTheDefaults() {
        for (v in listOf(read("light_from" to 600, "dark_from" to 600), read("light_from" to 1140), read("dark_from" to 420)))
            assertEquals(420 to 1140, v.lightFrom to v.darkFrom)
        assertEquals(1200 to 300, read("light_from" to 1200, "dark_from" to 300).let { it.lightFrom to it.darkFrom })
    }

    @Test fun impossiblePlacesAreNoPlace() {
        for (bad in listOf("", ";", "200;0", "0;181", "-91;0", "NaN;0", "0;NaN", "Infinity;0", "a;b", "1")) {
            assertNull(bad, read("device_place" to bad).devicePlace)
            assertNull(bad, read("weather_place" to "$bad;Name").weatherPlace)
        }
        // The fixed hours apply then.
        val s = read("weather_on" to true, "weather_place" to "200;0;x", "day_times" to "sun")
        assertNull(DayNight.place(s))
        assertEquals(DayTimes.FIXED, DayNight.times(s))
        assertEquals(200, read("weather_place" to "1;2;" + "n".repeat(100_000)).weatherPlace!!.name.length)
    }

    @Test fun unknownIdsAndDamagedLists() {
        val s = read(
            "theme" to "vanished", "accent" to "plaid", "icon_plate" to "hexagon9", "icon_plate_shape" to "star", "note_color" to "?",
            "strip_companion" to "dragon", "clock_layout" to "round", "top_content" to "x", "swipe_down_v2" to "up", "web_target" to "x",
            "result_density" to "x", "temp_unit" to "k", "day_times" to "moon", "weather_where" to "x", "weather_tap" to "x", "weather_tap_app" to "x", "dot_position" to "middle",
            "light_dark" to "paper=sideways;=;;glass=dark;x", "calendars_shown" to "a:1,,5,:,6:0,7:z", "parallax_scroll_themes" to ",,,x,",
        )
        assertEquals(Themes.DEFAULT_ID, Themes.byId(s.themeId, false).id)
        assertEquals(-1, WallpaperAccent.place(s.accentId))
        assertNull(PlateKind.fromId(s.iconPlate)); assertNull(PlateShape.fromId(s.plateShape))
        assertEquals("", s.companion) // off, for the settings' rows too (QA r30 p3, item 7)
        for (good in listOf("own", "cat")) assertEquals(good, read("strip_companion" to good).companion)
        assertEquals(Settings().copy(themeId = s.themeId, accentId = s.accentId, iconPlate = s.iconPlate, plateShape = s.plateShape,
            noteColor = s.noteColor, lightDark = mapOf("glass" to LightDark.DARK),
            calendars = CalendarChoices(mapOf(5L to true, 6L to false, 7L to false)), parallaxThemes = setOf("x")), s)
    }

    @Test fun damagedColorsAndMemoDoNotThrow() {
        for (bad in listOf("", "1;", "1;=;a=zz;b=;=ff;x", "9;a=1", "1;" + "k=1;".repeat(10_000))) read("color_memo" to bad)
        assertEquals("zz,,!", store(FakePrefs(mapOf("wallpaper_colors" to "zz,,!"))).wallpaperColors)
        assertNull(store(FakePrefs(mapOf("wallpaper_colors" to 4))).wallpaperColors)
    }

    // ---- settings of older builds

    @Test fun before012_theDotButtonStaysWithTheStrip() {
        assertEquals(DotPosition.STRIP, read("dot_with_strip" to true, "strip_left" to true).dotPosition)
        assertEquals(DotPosition.RIGHT, read("dot_with_strip" to false).dotPosition)
        assertEquals(DotPosition.LEFT, read("dot_with_strip" to true, "dot_position" to "left").dotPosition)
    }

    @Test fun before013_theOwnIconBecomesTheCategoryIconOnce() {
        fun icons(p: FakePrefs) = IconSettingsStore(FakeContext(mapOf("icons" to p))).current
        for (old in listOf(mapOf<String, Any>("pack" to "a.b"), mapOf("pack" to "a.b", "uncovered" to "own"))) {
            val p = FakePrefs(old)
            assertEquals(Uncovered.CATEGORY, icons(p).uncovered)
            p.map["uncovered"] = "own" // chosen by hand afterward
            assertEquals(Uncovered.OWN, icons(p).uncovered)
        }
        assertEquals(Uncovered.GRAY, icons(FakePrefs(mapOf("uncovered" to "gray"))).uncovered)
    }

    @Test fun oneBadIconValueLeavesTheOthers() {
        val good = mapOf<String, Any>("uncovered_converted" to true, "pack" to "a.b", "match_theme" to true, "uncovered" to "mono",
            "check_updates" to false, "show_arcticons" to true)
        val all = IconSettings("a.b", true, Uncovered.MONO, false, true)
        fun icons(m: Map<String, Any>) = IconSettingsStore(FakeContext(mapOf("icons" to FakePrefs(m)))).current
        assertEquals(all, icons(good))
        assertEquals(all.copy(pack = ""), icons(good + ("pack" to 3)))
        assertEquals(all.copy(matchTheme = false), icons(good + ("match_theme" to "true")))
        assertEquals(all.copy(uncovered = Uncovered.CATEGORY), icons(good + ("uncovered" to false)))
        assertEquals(all.copy(checkUpdates = true), icons(good + ("check_updates" to 1)))
        assertEquals(all.copy(showArcticons = false), icons(good + ("show_arcticons" to 1L)))
        val s = IconSettingsStore(FakeContext(mapOf("icons" to FakePrefs(mapOf("notices" to 1, "t" to "x")))))
        assertNull(s.str("notices")); assertEquals(0L, s.long("t"))
    }

    @Test fun before014_daylightAndNightKeepTheirLook() {
        for ((id, mode) in listOf(Themes.DAYLIGHT_ID to LightDark.LIGHT, Themes.NIGHT_ID to LightDark.DARK)) {
            val s = read("theme" to id)
            assertEquals(mode, Variants.mode(s, Themes.byId(s.themeId, false)))
            assertNull(s.lightDark[ThemeSpec.PAIR_KEY])
        }
    }

    @Test fun before016_glassStaysFrostedGlass() {
        val s = read("theme" to Themes.FROSTED_GLASS_ID, "light_dark" to "${Themes.byId(Themes.FROSTED_GLASS_ID, false).modeKey}=light", "accent" to "wallpaper1")
        val spec = Themes.byId(s.themeId, false)
        assertEquals(Themes.FROSTED_GLASS_ID, spec.id)
        assertEquals("glass", spec.id) // the id of the builds before the rename
        assertEquals(LightDark.LIGHT, Variants.mode(s, spec))
    }

    // ---- the small preference files

    @Test fun wallpaperRecordAndPermissionMemory() {
        fun stored(m: Map<String, Any>) = WallpaperOwn.stored(FakeContext(mapOf("wallpaper_own" to FakePrefs(m))))
        assertNull(stored(emptyMap()))
        assertNull(stored(mapOf("theme" to 5)))
        assertEquals(WallpaperOwn.Stored("paper", "", -1, 0, 0, 0), stored(mapOf("theme" to "paper", "wallpaper" to 1, "id" to "3", "width" to true, "height" to 2L, "density" to "x")))
        assertEquals(false, PermissionRules.asked(FakePrefs(mapOf("asked/p" to "yes")), "p"))
    }

    @Test fun places() {
        assertEquals(true, validPlace(-90.0, 180.0))
        for ((a, b) in listOf(200.0 to 0.0, Double.NaN to 0.0, 0.0 to Double.NEGATIVE_INFINITY)) assertEquals(false, validPlace(a, b))
    }
}
