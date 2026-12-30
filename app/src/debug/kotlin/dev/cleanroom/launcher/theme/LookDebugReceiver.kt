package dev.cleanroom.launcher.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.DayTimes
import dev.cleanroom.launcher.data.IconFace
import dev.cleanroom.launcher.data.WeatherPlace
import dev.cleanroom.launcher.data.WeatherWhere
import dev.cleanroom.launcher.icons.CategoryIcons
import dev.cleanroom.launcher.icons.IconStyle
import dev.cleanroom.launcher.ui.FacePainter
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Tasks 014 G and 015 F, debug builds only (this source set). Everything is one broadcast, any number of extras at once, in the
 * order below; answers go to logcat under "WeirLook" (tools/look.sh sends it and prints them):
 *
 *   --es theme <id>  --es mode light|dark|system|day_night  --ez flip true  --es accent <id>|own|#RRGGBB
 *                                                       (#RRGGBB: the custom color of task 028; anything else starting with # is stored as a damaged one)
 *   --es plate own|none|disc|outline|frosted|lens_ring|gloss_orb|beveled_tile|hexagon_cell|eared_tile|note  --es shape own|circle|squircle|square|hexagon
 *   --es note paper|yellow|mixed  --es mixed patterned|random  --ez shuffle true
 *   --es clock 2026-06-21T12:00@Europe/Berlin|real      the date, time and zone day and night go by (the time runs on)
 *   --es place 52.52,13.40|none  --es weather on|off    the weather place, with no request to a weather service from then on
 *   --es times sun|fixed  --es hours 420,1140           what day and night go by; light from and dark from, minutes of the day
 *   --es colors ff0000,00ff00|none|real                 wallpaper colors standing in for the platform's
 *   --es android80 on|off                               behaves as if the platform reported no wallpaper colors at all
 *   --ez sun true        prints sunrise and sunset      --ez listening true   prints whether and why colors are listened for
 *   --ez pairs true      every computed color pair in use, into files/pairs.txt; the last line counts pairs and failures
 *   --ez pairs_all true  the same for every theme, variant, accent (fixed, own, from the wallpaper), plate and shape over the wallpaper shown
 *   --es sheet all|<theme>/<light|dark>                 the plate sheets, into files/plates/<theme>-<variant>.png
 */
class LookDebugReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as LauncherApp
        val st = app.settings
        val themes = app.themes
        fun say(s: String) { Log.i("WeirLook", s) }
        fun own(s: String) = if (s == "own") "" else s
        i.getStringExtra("theme")?.let { id -> st.update { Variants.choose(it, id, true) } }
        i.getStringExtra("mode")?.let { m -> LightDark.fromId(m)?.let { v -> st.update { Variants.setMode(it, v, true) } } }
        if (i.getBooleanExtra("flip", false)) say("flip: was ${themes.flip().id}")
        i.getStringExtra("accent")?.let { v ->
            st.update { if (v.startsWith("#")) it.copy(accentId = CustomAccent.ID, accentCustom = CustomAccent.parse(v)?.let(CustomAccent::format) ?: v) else it.copy(accentId = own(v)) }
        }
        i.getStringExtra("plate")?.let { v -> st.update { it.copy(iconPlate = own(v)) } }
        i.getStringExtra("shape")?.let { v -> st.update { it.copy(plateShape = own(v)) } }
        i.getStringExtra("note")?.let { v -> st.update { it.copy(noteColor = if (v == "paper") "" else v) } }
        i.getStringExtra("mixed")?.let { v -> st.update { it.copy(notesRandom = v == "random") } }
        if (i.getBooleanExtra("shuffle", false)) st.update { it.copy(noteSeed = kotlin.random.Random.nextInt()) }
        i.getStringExtra("clock")?.let { v ->
            DebugAids.clock = if (v == "real") null else {
                val zone = ZoneId.of(v.substringAfter('@', ZoneId.systemDefault().id))
                val off = Duration.between(ZonedDateTime.now(), LocalDateTime.parse(v.substringBefore('@')).atZone(zone));
                { ZonedDateTime.now(zone).plus(off) }
            }
            themes.timeChanged()
        }
        i.getStringExtra("place")?.let { v ->
            DebugAids.netOff = true
            c.getSharedPreferences("debug_knobs", Context.MODE_PRIVATE).edit().putBoolean("net_off", true).apply()
            val p = v.split(',').mapNotNull { it.toDoubleOrNull() }
            st.update { it.copy(weatherWhere = WeatherWhere.PLACE, weatherPlace = if (p.size == 2) WeatherPlace("Test place", p[0], p[1]) else null) }
        }
        i.getStringExtra("weather")?.let { v -> DebugAids.netOff = true; st.update { it.copy(weatherOn = v == "on") } }
        i.getStringExtra("times")?.let { v -> st.update { it.copy(dayTimes = DayTimes.fromId(v)) } }
        i.getStringExtra("hours")?.let { v -> val h = v.split(',').map { it.toInt() }; st.update { it.copy(lightFrom = h[0], darkFrom = h[1]) } }
        i.getStringExtra("colors")?.let { v ->
            DebugAids.wallpaperColors = when (v) { "real" -> null; "none" -> emptyList(); else -> v.split(',').map { Integer.parseUnsignedInt(it, 16) or (0xFF shl 24) } }
            themes.colorsChanged()
        }
        i.getStringExtra("android80")?.let { DebugAids.noWallpaperColors = it == "on"; themes.colorsChanged() }
        // The settings reach the theme and the icons by their flows: answers are given a moment later.
        val wait = goAsync()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            val sh = themes.shown(); val s = st.current()
            say("shown ${sh.spec.id}/${if (sh.dark) "dark" else "light"} mode ${Variants.mode(s, sh.spec).id} plate ${app.icons.plate.kind.id}/${app.icons.plate.shape.id} colors ${themes.colors.value?.let { t -> listOfNotNull(t.primary, t.secondary, t.tertiary).joinToString { Integer.toHexString(it) } }}")
            if (i.getBooleanExtra("sun", false)) {
                val p = DayNight.place(s); val now = themes.now()
                say("time $now, by ${DayNight.times(s).id}, ${if (DayNight.isNight(s, now)) "night" else "day"}, next change in ${DayNight.untilChange(s, now) / 1000} s")
                say(if (p == null) "sun: no place" else Sun.day(now, p.first, p.second).let { d -> "sun at $p: " + (if (d.rise != null && d.set != null) "rises ${d.rise}, sets ${d.set}" else if (d.up) "up all day" else "down all day") })
            }
            if (i.getBooleanExtra("listening", false)) say("listening ${themes.isListening}: ${themes.reasons().ifEmpty { listOf("no reason") }.joinToString("; ")}")
            i.getStringExtra("sheet")?.let { sheets(app, it, ::say) }
            if (i.getBooleanExtra("pairs_all", false)) Thread({ pairsAll(app, ::say); wait.finish() }, "look-pairs").start()
            else if (i.getBooleanExtra("pairs", false)) Thread({ pairs(app, ::say); wait.finish() }, "look-pairs").start() else wait.finish()
        }, 400)
    }

    /** 014 E3 with the plates' pairs (015 C2) and the icons drawn now. */
    private fun pairs(app: LauncherApp, say: (String) -> Unit) {
        val list = ArrayList<Legibility.Pair>()
        val s = app.settings.current(); val sh = app.themes.shown(s)
        Legibility.record(list) {
            val t = app.themes.variant(sh.spec, sh.dark, s.accentId)
            Plates.of(t, s.iconPlate, s.plateShape, s.noteColor, s.notesRandom, s.noteSeed)
            panels(app, t)
            for (e in app.repo.entries.value.orEmpty()) app.iconPacks.source.render(e, app.repo.infoFor(e.key), null, 96)
        }
        fun hex(c: Int) = "#%06x".format(c and 0xFFFFFF)
        val lines = list.distinctBy { listOf(it.name, it.from, it.color, it.ground) }.map { p ->
            String.format(Locale.US, "%-44s %s on %s  target %.1f  ratio %.2f  %s  %s", p.name, hex(p.color), hex(p.ground), p.target, p.ratio,
                if (p.moved) "moved from ${hex(p.from)}" else "as given", if (!p.ok) "FAIL" else if (p.note.isNotEmpty()) "note: ${p.note}" else "pass")
        }
        val bad = lines.count { it.endsWith("FAIL") }
        val head = "${sh.spec.id}/${if (sh.dark) "dark" else "light"} accent ${CustomAccent.chosen(s.accentId, s.accentCustom)?.let(CustomAccent::format) ?: s.accentId.ifEmpty { "own" }}"
        val last = "$head: ${lines.size} pairs, $bad failures"
        File(app.filesDir, "pairs.txt").writeText((listOf(head) + lines + last).joinToString("\n", postfix = "\n"))
        lines.filter { it.endsWith("FAIL") }.forEach(say)
        say("pairs: $last")
    }

    /**
     * 016 F: Home's texts and marks in the five themes of task 016, with panel, gloss and veil counted, over a white and a black
     * wallpaper and, for information, over the main colors of the theme's own.
     */
    private fun panels(app: LauncherApp, t: Theme) {
        val m = t.look.materials ?: return; val c = t.colors
        val own = Wallpapers.of(t.id).firstOrNull { it.dark == t.dark }?.let { w ->
            ownColors.getOrPut(w.id) { WallpaperRenderer.render(w, 39, 84).let { b -> (0 until b.height step 6).flatMap { y -> (0 until b.width step 6).map { x -> b.getPixel(x, y) } } } }
        }
        for ((where, walls) in listOf("white" to listOf(-1), "black" to listOf(0xFF shl 24), "own wallpaper" to own)) {
            if (walls == null) continue
            fun over(f: (Int, Int) -> List<Int>) = walls.flatMap { w ->
                val home = Contrast.over(Contrast.withAlpha(c.homeVeil, HomeKit.veilAlpha(t, false, if (walls.size > 1) walls else listOf(w)) { 0 }), w)
                f(home, Contrast.over(c.scrimList, w))
            }
            val row = m.leather?.grounds() ?: over { h, _ -> m.row?.grounds(h) ?: listOf(h) }
            val strip = over { h, l -> m.strip?.let { s -> s.grounds(h) + s.grounds(l) } ?: listOf(h, l) }
            fun pair(what: String, color: Int, grounds: List<Int>, target: Double) = Legibility.note("$what, over $where", color, color, grounds, target)
            pair("favorite label", c.homeText, row, 4.5); pair("favorite preview", c.homePreview, row, 4.5)
            pair("clock", c.homeText, over { h, _ -> listOf(h) }, 4.5); pair("weather", c.homeTextSecondary, over { h, _ -> listOf(h) }, 4.5)
            pair("app-list label", c.homeText, over { _, l -> listOf(l) }, 4.5); pair("strip letter", c.stripText, strip, 4.5)
            pair("selected letter", c.stripTextActive, strip, 3.0); pair("strip star", t.look.star ?: c.accent, strip, 3.0)
            pair("dot button symbol", c.dotSymbol, over { h, _ -> m.button.grounds(h) }, 3.0)
        }
    }
    private val ownColors = HashMap<String, List<Int>>()

    private fun pairsAll(app: LauncherApp, say: (String) -> Unit) {
        val out = ArrayList<String>(); var looks = 0; var pairs = 0; var bad = 0
        val accents = listOf("") + Accents.ALL.map { it.id } + (0..2).map { WallpaperAccent.id(it) }
        val shapes = PlateShape.entries.filter { it.offered }.map { it.id }
        for (spec in Themes.ALL) if (!spec.debugOnly) for (dark in spec.only?.let { listOf(it) } ?: listOf(false, true)) for (a in accents) {
            val list = ArrayList<Legibility.Pair>()
            Legibility.record(list) {
                val t = app.themes.variant(spec, dark, a); panels(app, t)
                for (k in PlateKind.entries) for (sh in shapes) for (n in if (k == PlateKind.NOTE) listOf("", "yellow", "mixed") else listOf("")) Plates.of(t, k.id, sh, n, false, 0)
            }
            looks++; pairs += list.size
            for (p in list) if (!p.ok) { bad++; out += "${spec.id}/${if (dark) "dark" else "light"} ${a.ifEmpty { "own" }}: ${p.name} ${"%08x".format(p.color)} on ${"%08x".format(p.ground)} target ${p.target} ratio ${p.ratio}" }
        }
        out.distinct().take(40).forEach(say)
        say("pairs_all over ${app.themes.colors.value?.let { t -> listOfNotNull(t.primary, t.secondary, t.tertiary).joinToString { Integer.toHexString(it) } }}: $looks looks, $pairs pairs, $bad failures")
    }

    /** 015 F: every kind of plate in every shape with a line icon, over a white and over a black wallpaper; then the notes. */
    private fun sheets(app: LauncherApp, which: String, say: (String) -> Unit) {
        val dir = File(app.filesDir, "plates").apply { mkdirs() }
        for (spec in Themes.ALL) for (dark in spec.only?.let { listOf(it) } ?: listOf(false, true)) {
            val name = "${spec.id}/${if (dark) "dark" else "light"}"
            if (spec.debugOnly || (which != "all" && which != name)) continue
            val t = app.themes.variant(spec, dark, "")
            File(dir, name.replace('/', '-') + ".png").outputStream().use { sheet(app, t).compress(Bitmap.CompressFormat.PNG, 100, it) }
            say("sheet $name")
        }
        say("sheets done")
    }

    private fun sheet(app: LauncherApp, t: Theme): Bitmap {
        val icon = 100f; val cell = 170f; val size = 144; val w = (cell * 10).toInt()
        val kinds = listOf(PlateKind.DISC, PlateKind.OUTLINE, PlateKind.FROSTED, PlateKind.LENS, PlateKind.ORB, PlateKind.TILE, PlateKind.CELL, PlateKind.EARED); val shapes = listOf("") + PlateShape.entries.filter { it.offered }.map { it.id }
        val noteColors = listOf("", "yellow", "mixed")
        val b = Bitmap.createBitmap(w, (cell * (kinds.size + 14)).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b); val p = Paint()
        // Home behind the plates: left over a white wallpaper, right over a black one; the notes on what the theme shows.
        val below = if (t.look.cover != null) listOf(t.look.cover, t.look.cover) else Plates.below(t)
        c.drawColor(t.colors.background or (0xFF shl 24))
        p.color = below[0]; c.drawRect(0f, 0f, w / 2f, cell * kinds.size, p)
        p.color = below[1]; c.drawRect(w / 2f, 0f, w.toFloat(), cell * kinds.size, p)
        val line = app.getDrawable(CategoryIcons.drawable(android.content.pm.ApplicationInfo.CATEGORY_SOCIAL))!!
        val full = app.packageManager.getApplicationIcon(app.packageName)
        fun cell(plate: IconPlate, x: Int, y: Float, place: Int, color: Boolean) {
            val art = if (color) app.repo.onNote(full, size) else app.iconPacks.source.own(line, CategoryIcons.EXTENT, IconStyle(null, plate = plate, shadow = t.colors.homeShadow), size)
            FacePainter.draw(c, IconFace(art, plate), cell * (x + 0.5f), cell * (y + 0.5f), icon, Float.MAX_VALUE, place, "0/sample", 255)
        }
        for ((y, k) in kinds.withIndex()) for ((x, s) in shapes.withIndex()) for (half in 0..1) cell(Plates.of(t, k.id, s, "", false, 0), x + 5 * half, y.toFloat(), 0, false)
        // The five note colors, each with all seven tilts, with the line icon and with a full-color one.
        val looks = noteColors.map { Plates.of(t, "note", "", it, false, 0) }
        val five = looks.flatMap { l -> l.note!!.colors.map { col -> l.copy(note = l.note.copy(mode = NoteMode.YELLOW, colors = listOf(col))) } }.distinctBy { it.note!!.colors }
        for ((i, l) in five.withIndex()) for (tilt in 0..6) for (color in 0..1) cell(l, tilt, kinds.size + i * 2f + color, tilt, color == 1)
        // And cut to every shape, in yellow and paper.
        for ((x, s) in PlateShape.entries.filter { it.offered }.withIndex()) for ((k, n) in listOf("yellow", "").withIndex()) cell(Plates.of(t, "note", s.id, n, false, 0), x + 5 * k, kinds.size + 10.5f, x, false)
        // Task 016 C2: orbs and tiles in every category's color (as in their own themes), the last one an app that declares none.
        for ((y, own) in listOf(Themes.AERO, Themes.SKEUOMORPHIC).withIndex()) {
            val plate = Plates.of(own.resolve(t.dark, null, null), "", "", "", false, 0)
            for ((x, cat) in listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, -1).withIndex()) cell(plate.forCategory(cat), x, kinds.size + 12f + y, 0, false)
        }
        return b
    }
}
