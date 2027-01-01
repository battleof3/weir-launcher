package dev.cleanroom.launcher.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import dev.cleanroom.launcher.dot.DotAction
import dev.cleanroom.launcher.dot.DotAssignment
import dev.cleanroom.launcher.dot.DotDb
import dev.cleanroom.launcher.dot.Gesture
import dev.cleanroom.launcher.icons.IconSettings
import dev.cleanroom.launcher.icons.IconSettingsStore
import dev.cleanroom.launcher.icons.Uncovered
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.theme.LightDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * What 0.6.1 stored on a device is found again, whatever the names in the code are now. The files in `stored-0.6.1` were written by
 * the storage code of 0.6.1 itself (commit e319ecf) and must never be written anew; every setting in them differs from its default.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class StoredNamesTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val u = Dispatchers.Unconfined

    private fun stored(name: String) = javaClass.getResourceAsStream("/stored-0.6.1/$name")!!.use { it.readBytes() }

    @Before fun putStoredFiles() {
        for (n in listOf("launcher.db", "dot.db")) c.getDatabasePath(n).apply { parentFile!!.mkdirs(); writeBytes(stored(n)) }
        for (n in listOf("settings.xml", "icons.xml")) File(c.dataDir, "shared_prefs/$n").apply { parentFile!!.mkdirs(); writeBytes(stored(n)) }
    }

    private val mail = EntryKey("org.example.mail/.Main", 0)
    private val maps = EntryKey("org.example.maps/org.example.maps.Start", 10)
    private val favorites = listOf(Fav(mail, "org.example.mail"), Fav(maps, "org.example.maps"),
        Fav(EntryKey("org.example.gone/.Main", 0), "org.example.gone", 1_760_000_000_000))

    /** The first column of every row, read past the launcher's code. */
    private fun raw(file: String, sql: String): List<String> = SQLiteDatabase.openDatabase(c.getDatabasePath(file).path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        db.rawQuery(sql, null).use { r -> buildList { while (r.moveToNext()) add(r.getString(0)) } }
    }
    private fun tables(file: String) = raw(file, "SELECT sql FROM sqlite_master WHERE type = 'table' ORDER BY name")

    @Test fun favoritesAndLaunches() {
        val before = tables("launcher.db")
        val db = Db(c)
        assertEquals(favorites, db.readFavorites())
        assertEquals(listOf(mail), db.readLaunches("launches", 0).map { it.key })
        assertEquals(listOf(maps), db.readLaunches("search_launches", 0).map { it.key })
        db.replaceFavorites(favorites.reversed())
        db.close()
        // Written to the same table, which is still the only one: an older build finds them too.
        assertEquals(favorites.reversed().map { it.key.component }, raw("launcher.db", "SELECT component FROM favourites ORDER BY pos"))
        assertEquals("the tables of before are as they were", before, tables("launcher.db").filter { "favorite_ways" !in it })
    }

    /** Answer 021: the way back is stored beside them, and read again. */
    @Test fun waysBack() {
        val f = listOf(Fav(mail, "org.example.mail", null, WayBack("org.example.mail/.Old", 1_790_000_000_000)),
            Fav(maps, "org.example.maps", 1_790_000_000_001, null, "org.example.maps/.Other"), favorites[2])
        Db(c).apply { replaceFavorites(f); close() }
        assertEquals(f, Db(c).use { it.readFavorites() })
        Db(c).apply { replaceFavorites(favorites); close() }
        assertEquals(favorites, Db(c).use { it.readFavorites() })
        val way = DotAssignment(DotAction.App("org.example.mail/.Main", 0), null, WayBack("org.example.mail/.Old", 1_790_000_000_000))
        DotDb(c).apply { write(Gesture.TAP, way); close() }
        assertEquals(way, DotDb(c).use { it.read() }[Gesture.TAP])
        DotDb(c).apply { val m = read(); replaceAll(m); assertEquals(m, read()); write(Gesture.TAP, DotAssignment(way.action)); close() }
        assertEquals("assigned anew", DotAssignment(way.action), DotDb(c).use { it.read() }[Gesture.TAP])
        // A build from before wrote another app there: the way that was stored with the old one doesn't count.
        DotDb(c).apply { write(Gesture.TAP, way); writableDatabase.execSQL("UPDATE assignments SET component = 'org.example.maps/.Main' WHERE gesture = 'tap'"); close() }
        assertEquals(null, DotDb(c).use { it.read() }.getValue(Gesture.TAP).way)
    }

    @Test fun dotButtonAssignments() {
        val before = tables("dot.db")
        val want = mapOf(
            Gesture.TAP to DotAssignment(DotAction.App("org.example.mail/.Main", 0)),
            Gesture.SWIPE_UP to DotAssignment(DotAction.Shortcut("org.example.maps", "home", 10)),
            Gesture.SWIPE_DOWN to DotAssignment(DotAction.Builtin(DotAction.Builtin.FLIP_LIGHT_DARK)),
            Gesture.SWIPE_LEFT to DotAssignment(DotAction.App("org.example.gone/.Main", 0), 1_760_000_000_000))
        val db = DotDb(c)
        assertEquals(want, db.read())
        assertEquals("star", db.readIcon())
        db.replaceAll(want)
        db.close()
        assertEquals(before, tables("dot.db").filter { "assignment_ways" !in it })
    }

    @Test fun settings() {
        val want = Settings(
            mostUsedFirst = true, stripShownOnHome = false, swipeDown = SwipeDown.SHADE, stripLeft = true, dotShown = false, dotPosition = DotPosition.STRIP,
            notificationsOn = true, hideNotificationText = true, appListSwipes = true, appListPreview = AppListPreview.INDICATOR, groupPreview = GroupPreview.OLDEST,
            showCallProgress = true, searchContacts = false, searchSettings = false, searchMessages = true, webSearchRow = false, webTarget = WebTarget.GOOGLE,
            appStoreRow = false, density = Density.MOST, showLastMessages = true, stripBothEdges = false, topContent = TopContent.CLOCK_AGENDA, topHeightDp = 210,
            topWidgetProvider = "org.example.clock/.Widget", topWidgetId = 7, homeOpensSearch = false, sizeStep = 0, scrubOnlySection = false, weatherOn = true,
            weatherWhere = WeatherWhere.DEVICE, weatherPlace = WeatherPlace("Springfield", 39.8, -89.6), tempUnit = TempUnit.FAHRENHEIT, agendaRangeDays = 14,
            calendars = CalendarChoices(mapOf(3L to false, 5L to true)), mediaOnHome = false, themeId = "paper", accentId = "ochre", clockLayout = ClockLayout.GLANCE,
            showAlarm = true, showBattery = true, showSteps = true, showScreenTime = true, lightDark = mapOf("paper" to LightDark.DARK), dayTimes = DayTimes.FIXED,
            lightFrom = 400, darkFrom = 1200, devicePlace = 3.0 to 4.0, iconPlate = "note", plateShape = "circle", noteColor = "yellow", notesRandom = true, noteSeed = 5,
            parallaxThemes = setOf("paper"), springyEnds = false, parallaxTilt = true, tiltFull = true, companion = "cat", companionAnimate = false, companionFollow = false)
        val p = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val before = HashMap(p.all)
        val s = SettingsStore(c, CoroutineScope(u), u)
        assertEquals(want, s.current())
        assertTrue(s.notifHintDone && s.homePromptShown && s.contactsPermissionAsked)
        assertEquals("ff102030,ff405060", s.wallpaperColors)
        s.update { it } // everything is written back under the same names, with the same values, and what came later with its default
        val later = mapOf("favorites_in_block" to false, "results_from_bottom" to false, // 0.8.0
            "recent_apps_at_end" to true, "swipe_down_v2" to "shade", "quick_settings_side" to true, "double_tap_empty" to false, "double_tap_strip" to false, "double_tap_edge" to false,
            "clock_weight" to 0, "clock_date_weight" to 0, "clock_size" to 100, "clock_align" to "own",
            "strip_letters_larger" to false, "letter_lean" to 24, "letter_limit" to 29, "letter_distance" to 26, "media_pause_swiped" to true,
            "weather_tap" to "auto", "weather_tap_app" to "", // 0.9.0
            "weather_every" to 240, // 0.10.0, task 029
            "lock_animation" to "", "lock_animation_ms" to 300, "lock_animation_anyway" to false, // task 032
            "settings_mode" to "advanced", "strip_companion_kept" to "own", "strip_companion_name" to "",
            "accent_custom" to "") // 0.10.0
        assertEquals(before + later, p.all)
        s.update { it.copy(favoritesInBlock = true, stripLarger = true, letterTilt = 20, letterTravel = 55, letterDistance = 90, resultsFromBottom = true) }
        val again = SettingsStore(c, CoroutineScope(u), u).current()
        assertTrue(again.favoritesInBlock && again.stripLarger && again.letterTilt == 20 && again.letterTravel == 55 && again.letterDistance == 90 && again.resultsFromBottom && again.topHeightDp == 210)
    }

    /** Task 026 C4: what 0.8.0 stored for the letters is dropped once, their size too; later choices are kept over the next update. */
    @Test fun theLettersStartAnewOnce() {
        val p = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val old = mapOf("letter_tilt_most" to 10, "letter_travel" to 60, "letter_spread" to 150)
        p.edit().putBoolean("strip_larger", true).putBoolean("strip_left", true).also { e -> old.forEach { (k, v) -> e.putInt(k, v) } }.commit()
        val s = SettingsStore(c, CoroutineScope(u), u).current()
        assertTrue(!s.stripLarger && s.letterTilt == 24 && s.letterTravel == 29 && s.letterDistance == 26 && s.stripLeft)
        SettingsStore(c, CoroutineScope(u), u).update { it.copy(stripLarger = true, letterTravel = 40) }
        assertTrue(old.keys.none { it in p.all } && "strip_larger" !in p.all)
        val again = SettingsStore(c, CoroutineScope(u), u).current()
        assertTrue(again.stripLarger && again.letterTravel == 40 && again.letterDistance == 26)
    }

    /** The icon settings, and with them the only entries the app list leaves out by a setting: the Arcticons packs' own ("show_arcticons"). */
    @Test fun iconsAndEntriesLeftOutOfTheAppList() {
        val s = IconSettingsStore(c)
        assertEquals(IconSettings("org.example.icons", true, Uncovered.GRAY, checkUpdates = false, showArcticons = true), s.current)
        val p = c.getSharedPreferences("icons", Context.MODE_PRIVATE)
        val names = p.all.keys.toSet()
        s.update { it.copy(showArcticons = false) }
        assertEquals(names, p.all.keys)
        assertEquals(false, p.all["show_arcticons"])
    }
}
