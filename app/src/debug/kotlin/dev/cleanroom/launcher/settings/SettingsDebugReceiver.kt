package dev.cleanroom.launcher.settings

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.LauncherApp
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
import dev.cleanroom.launcher.data.WeatherPlace
import dev.cleanroom.launcher.data.WebTarget
import dev.cleanroom.launcher.icons.IconSettings
import dev.cleanroom.launcher.icons.Uncovered
import dev.cleanroom.launcher.theme.ClockAlign
import dev.cleanroom.launcher.theme.ClockLook
import dev.cleanroom.launcher.theme.LightDark
import java.io.File

/**
 * Task 025 K, debug builds only (tools/settings_check.py). Answers go to logcat under "WeirSettings"; lists into files/.
 *
 *   --es mode simple|advanced                 as the switch does
 *   --es op open [--es page home] [--es target media] [--ez expand true]      the settings as a link opens them
 *   --es op list [--ez all true]              the rows now shown (all: every row in its full form) of all pages into files/settings-rows.tsv;
 *                                             the settings screen has to be open
 *   --es op size --ei step 0..4               the size of text and icons
 *   --es op layout                            whether a text of the open page is cut off, leaves its card or lies over another
 *   --es op search                            every query of files/settings-queries.txt, what it finds into files/settings-hits.tsv
 *   --es op fill                              every setting at another value than its default
 *   --es op one                               one setting of Advanced on each page at another value (after reset)
 *   --es op hold --ez on true|false           a page that turns transparent stays so, for pictures; a touch or Back still ends it
 *   --es op theme_page [--ez wallpapers true]   the theme page, at its wallpapers
 *   --es op photo --es file name               the theme page as if files/name had been picked (the system's picker hides damaged ones)
 *   --es op forget_companion_offer            the companion's card may come once more
 *   --es op effect --es pack <package>        values with which every row has an effect; accesses are given by the script
 *   --es op nothing                           task 025 T11: no clock, agenda, pack, companion, weather, notifications, dot button
 *   --es op fill090                           the same as 0.9.0 stored it: without what came later; end the process right after it
 *   --es op reset                             every setting at its default; the mode stays
 */
class SettingsDebugReceiver : BroadcastReceiver() {
    private fun say(s: String) { Log.i("WeirSettings", s) }

    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as LauncherApp
        i.getStringExtra("mode")?.let { app.settings.setAdvanced(it == "advanced"); say("mode $it") }
        when (i.getStringExtra("op")) {
            "open" -> c.startActivity(dev.cleanroom.launcher.Intents.settings(c, SettingsCategory.byKey(i.getStringExtra("page")), i.getStringExtra("target"))
                .putExtra(dev.cleanroom.launcher.Intents.EXTRA_EXPAND, i.getBooleanExtra("expand", false)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "list" -> open { a -> list(c, a.describe(i.getBooleanExtra("all", false)), app.settings.advanced.value) }
            "size" -> app.settings.update { it.copy(sizeStep = i.getIntExtra("step", 2)) }
            "layout" -> open { a -> layout(a) }
            "search" -> open { a -> search(c, a.describe(true)) }
            "fill" -> { fill(app); say("filled") }
            "fill090" -> {
                fill(app)
                c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().remove("settings_mode").remove("strip_companion_kept").remove("strip_companion_name").commit()
                say("filled as 0.9.0")
            }
            "one" -> {
                app.settings.update { it.copy(springyEnds = false, clockLook = it.clockLook.copy(timeWeight = 500), homeOpensSearch = false, mostUsedFirst = true, density = Density.MOST, showCallProgress = true) }
                app.iconPacks.settings.update { it.copy(checkUpdates = false) }
                app.dot.setIcon(dev.cleanroom.launcher.dot.DotSymbols.ALL[2].id)
                say("one each")
            }
            "hold" -> DebugAids.live?.let { it.held = i.getBooleanExtra("on", true); say("hold ${it.held}") }
            "theme_page" -> c.startActivity(Intent(c, ThemeActivity::class.java).putExtra(ThemeActivity.EXTRA_WALLPAPERS, i.getBooleanExtra("wallpapers", false)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "photo" -> (DebugAids.live?.a as? ThemeActivity)?.onPhoto(android.net.Uri.fromFile(File(c.filesDir, i.getStringExtra("file") ?: "photo")))
            "forget_companion_offer" -> { app.settings.companionOffered = false; say("companion offer forgotten") }
            "effect" -> {
                app.settings.update { s -> s.copy(themeId = "hive", lockStyle = "crt", tapEmpty = true, companion = "own", iconPlate = "note", noteColor = "mixed", topContent = TopContent.CLOCK_AGENDA, clockLayout = ClockLayout.STANDARD, weatherOn = true,
                    weatherPlace = WeatherPlace("Springfield", 39.8, -89.6), notificationsOn = true, dotShown = true, mediaOnHome = true, webSearchRow = true) }
                app.iconPacks.choose(i.getStringExtra("pack"))
                say("in effect")
            }
            "nothing" -> {
                app.settings.update { s -> s.copy(themeId = "", companion = "", topContent = TopContent.NOTHING, clockLayout = ClockLayout.STANDARD, weatherOn = false, notificationsOn = false, dotShown = false, iconPlate = "", lockStyle = "") }
                app.iconPacks.choose(null)
                say("nothing in effect")
            }
            "reset" -> { app.iconPacks.choose(null); app.settings.update { Settings() }; app.iconPacks.settings.update { IconSettings() }; app.dot.setIcon(null); say("reset") }
        }
    }

    private fun open(f: (dev.cleanroom.launcher.SettingsActivity) -> Unit) { DebugAids.settings?.let(f) ?: say("no settings screen") }

    private fun one(s: CharSequence?) = s?.toString().orEmpty().replace(Regex("\\s+"), " ")
    private fun value(i: SettingItem) = one(when (i) {
        is SettingItem.Toggle -> if (i.checked) "On" else "Off"
        is SettingItem.Choice -> i.value
        is SettingItem.Panel -> i.value
        is SettingItem.Action -> i.value
        is SettingItem.Info -> i.text
    })

    private fun list(c: Context, pages: List<SettingsPage>, advanced: Boolean) {
        val out = StringBuilder("page\tcard\tid\tname\tvalue\tmode\tdimmed\tline\tbehind\tinside\n")
        for (p in pages) for (s in p.sections) for (i in s.items) {
            out.append(listOf(c.getString(p.category.titleRes), s.title, i.id, i.title, value(i), if (i.meta.advanced) "Advanced" else "both", if (i.usable) "" else "dimmed", i.line,
                SettingsTable.behind(i.id), i.meta.parts.joinToString("; ") { "${it.id}=${it.title}" }).joinToString("\t") { one(it) }).append('\n')
        }
        for (p in pages) Shown.more(p)?.let { out.append("#more\t${c.getString(p.category.titleRes)}\t$it\n") }
        File(c.filesDir, "settings-rows.tsv").writeText(out.toString())
        say("listed ${pages.sumOf { p -> p.sections.sumOf { it.items.size } }} rows, ${if (advanced) "advanced" else "simple"}")
    }

    private fun layout(a: android.app.Activity) {
        val root = a.window.decorView
        val texts = ArrayList<Pair<android.widget.TextView, android.graphics.Rect>>()
        val bad = ArrayList<String>()
        fun walk(v: android.view.View) {
            if (v.visibility != android.view.View.VISIBLE || v.width == 0) return
            if (v is android.view.ViewGroup) { for (n in 0 until v.childCount) walk(v.getChildAt(n)); return }
            if (v !is android.widget.TextView || v.text.isNullOrEmpty()) return
            val l = v.layout ?: return
            val at = IntArray(2).also(v::getLocationInWindow)
            val name = one(v.text).take(40)
            if ((0 until l.lineCount).any { l.getEllipsisCount(it) > 0 }) bad += "shortened: $name"
            if (l.height > v.height - v.compoundPaddingTop - v.compoundPaddingBottom + 1) bad += "cut below: $name"
            if (l.lineCount > 1 && (0 until l.lineCount - 1).any { e -> val c = v.text[l.getLineEnd(e) - 1]; val d = v.text[l.getLineEnd(e)]; c.isLetterOrDigit() && d.isLetterOrDigit() }) bad += "broken inside a word: $name"
            if (at[0] < 0 || at[0] + v.width > root.width) bad += "beyond the screen: $name"
            var scale = 1f; var up: android.view.View? = v; while (up != null) { scale *= up.scaleX; up = up.parent as? android.view.View }
            texts += v to android.graphics.Rect(at[0], at[1], at[0] + (v.width * scale).toInt(), at[1] + (v.height * scale).toInt())
        }
        walk(root)
        for (i in texts.indices) for (j in i + 1 until texts.size) {
            val r = android.graphics.Rect(texts[i].second)
            if (r.intersect(texts[j].second) && r.width() > 1 && r.height() > 1) bad += "over another: ${one(texts[i].first.text).take(30)} / ${one(texts[j].first.text).take(30)}"
        }
        say("layout ${texts.size} texts, ${bad.size} wrong ${bad.distinct().joinToString("; ")}")
    }

    private fun search(c: Context, pages: List<SettingsPage>) {
        val index = SettingsIndex(pages) { c.getString(it.titleRes) }
        val out = StringBuilder()
        var most = 0L
        for (q in File(c.filesDir, "settings-queries.txt").readLines()) {
            val t = System.nanoTime()
            val hits = index.search(q)
            most = maxOf(most, System.nanoTime() - t)
            out.append(q).append('\t').append(hits.joinToString(" ") { it.part?.id ?: it.item.id }).append('\n')
        }
        File(c.filesDir, "settings-hits.tsv").writeText(out.toString())
        say("searched, longest ${most / 1000} us")
    }

    private fun fill(app: LauncherApp) {
        app.settings.update { s ->
            s.copy(mostUsedFirst = true, stripShownOnHome = false, swipeDown = SwipeDown.SEARCH, stripLeft = true, dotShown = false, dotPosition = DotPosition.LEFT,
                notificationsOn = true, hideNotificationText = true, appListSwipes = true, appListPreview = AppListPreview.INDICATOR, groupPreview = GroupPreview.NEWEST,
                showCallProgress = true, searchContacts = false, searchSettings = false, searchMessages = true, webSearchRow = false, webTarget = WebTarget.GOOGLE, appStoreRow = false,
                density = Density.MOST, showLastMessages = true, stripBothEdges = false, topContent = TopContent.CLOCK_AGENDA, topHeightDp = 210, homeOpensSearch = false, sizeStep = 3,
                scrubOnlySection = false, weatherOn = true, weatherPlace = WeatherPlace("Springfield", 39.8, -89.6), tempUnit = TempUnit.FAHRENHEIT, weatherEvery = 60, accentCustom = "#2060C0",
                weatherTap = dev.cleanroom.launcher.data.WeatherTapMode.CARD, agendaRangeDays = 14, calendars = CalendarChoices(mapOf(3L to false, 5L to true)), mediaOnHome = false,
                mediaPauseSwiped = false, themeId = "paper", accentId = "ochre", clockLayout = ClockLayout.GLANCE, showAlarm = true, showBattery = true, showSteps = true, showScreenTime = true,
                lightDark = mapOf("paper" to LightDark.DARK), dayTimes = DayTimes.FIXED, lightFrom = 400, darkFrom = 1200, iconPlate = "note", plateShape = "circle", noteColor = "mixed",
                notesRandom = true, noteSeed = 5, parallaxThemes = setOf("paper"), springyEnds = false, parallaxTilt = true, tiltFull = true, companion = "cat", companionKept = "cat", companionName = "cat",
                companionAnimate = false, companionFollow = false, favoritesInBlock = false, resultsFromBottom = true, recentApps = false, stripLarger = true,
                clockLook = ClockLook(500, 300, 120, ClockAlign.CENTER), quickSettingsSide = false, tapEmpty = true, tapStrip = false, tapEdge = true, letterTilt = 10, letterTravel = 55, letterDistance = 60,
                lockStyle = "iris", lockMs = 600)
        }
        app.iconPacks.settings.update { it.copy(matchTheme = true, uncovered = Uncovered.entries.first { u -> u.id != IconSettings().uncovered.id && u != Uncovered.entries[0] }, checkUpdates = false, showArcticons = true) }
        app.dot.setIcon(dev.cleanroom.launcher.dot.DotSymbols.ALL[2].id)
    }
}
