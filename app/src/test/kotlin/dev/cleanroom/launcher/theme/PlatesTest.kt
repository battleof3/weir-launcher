package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 015 T9: icon lines on every plate at 3:1, in every theme and variant, see-through plates in C2's worst case. */
class PlatesTest {
    private val hues = listOf(null, 0xFFC62828, 0xFFE8A33A, 0xFF3FA34D, 0xFF1E4FC2, 0xFF7E3FF2, 0xFFFFFFFF, 0xFF000000)

    private fun looks(): List<Pair<String, Theme>> {
        val out = ArrayList<Pair<String, Theme>>()
        for (s in listOf(Themes.DEFAULT, Themes.DAYLIGHT, Themes.NIGHT, Themes.PURE_BLACK, Themes.WALLPAPER_TINT, Themes.PAPER, Themes.FROSTED_GLASS, Themes.GLASS, Themes.AERO, Themes.SKEUOMORPHIC, Themes.HIVE, Themes.CAT_CAFE))
            for (dark in s.only?.let { listOf(it) } ?: listOf(true, false))
                for (h in if (s.usesWallpaper) hues else listOf(null)) {
                    val wp = h?.let { WallpaperTones(it.toInt(), null, null, false) }
                    out += "${s.id}/${if (dark) "dark" else "light"}/${h?.toString(16)}" to s.resolve(dark, wp, null)
                }
        return out
    }

    @Test fun linesReadOnEveryPlate() {
        for ((n, t) in looks()) for (k in PlateKind.entries - FiveThemesTest.NEW_PLATES) for (note in listOf("" to false, "yellow" to false, "mixed" to false, "mixed" to true)) {
            val p = Plates.of(t, k.id, "", note.first, note.second, 1)
            for (g in p.grounds) assertTrue("$n ${k.id} ${note.first}: ${Integer.toHexString(p.line)} on ${Integer.toHexString(g)}", Contrast.ratio(p.line, g) >= 3.0)
            // The plate goes with its own variant: the line color was not pushed to the other side.
            val wanted = k == PlateKind.DISC && t.plates.discLine != null
            assertEquals("$n ${k.id}", if (wanted) !t.dark else t.dark, p.light)
        }
    }

    /**
     * Answer 016 §3: lines with a hue of their own and nothing filled behind them, over an uncovered wallpaper: 3:1 against each of the
     * theme's own grounds, or the best tone there is (listed in DECISIONS), and the hue stays.
     */
    @Test fun coloredLinesReadWithoutAPlate() {
        val short = java.util.TreeMap<String, String>(); var n = 0
        // The system palette's first accent (system_accent1_800, _100, _200) of a red, a blue and a gray wallpaper, and 015 F's line.
        val lines = listOf("red" to 0xFFC62828, "blue" to 0xFF1E4FC2, "gray" to 0xFF1B6EF3).flatMap { (w, c) -> // the platform takes its blue for a gray one
            listOf(20.0, 90.0, 80.0).map { "$w $it" to Tones.tone(Tones.hct(c.toInt())[0], 36.0, it) } } + ("the colored line" to 0xFF6FA0E0.toInt())
        for ((name, t) in looks()) {
            val grounds = Plates.lineGrounds(t)
            if (t.look.cover != null) { assertTrue(name, grounds.isEmpty()); continue }
            for (g in listOf(t.colors.background, t.colors.sheetSolid, t.colors.surface)) assertTrue(name, (g or (0xFF shl 24)) in grounds)
            for (k in listOf("none", "outline")) assertEquals("$name $k", grounds, Plates.of(t, k, "", "", false, 0).colored)
            for (k in listOf("disc", "frosted", "note")) assertTrue("$name $k", Plates.of(t, k, "", "", false, 0).colored.isEmpty())
            for ((l, c) in lines) {
                val r = Legibility.fitLines("test", c, grounds); n++
                val what = "$name, $l: ${Integer.toHexString(c)} -> ${Integer.toHexString(r)}"
                if (Legibility.passes(c, grounds, 3.0)) assertEquals(what, c, r)
                val a = Tones.hct(c); val b = Tones.hct(r)
                if (a[1] > 10 && b[1] > 10) assertTrue("$what hue", kotlin.math.abs(a[0] - b[0]).let { minOf(it, 360 - it) } <= 5.0)
                val worst = grounds.minOf { Contrast.ratio(r, it) }
                if (worst < 3.0) short["$name, $l"] = "%.2f on %s".format(worst, grounds.joinToString { Integer.toHexString(it) })
            }
        }
        assertTrue("$n pairs", n > 300)
        println("short of 3:1: $short")
        assertEquals("cases to record in DECISIONS", emptySet<String>(), short.keys.map { it.substringBefore('/') }.toSet())
    }

    /** C2: the layer under a see-through plate is the lowest that lets the theme's own icon color pass. */
    @Test fun theLayersUnderAreTheLowest() {
        val bad = ArrayList<String>()
        for ((n, t) in looks()) {
            val b = Plates.below(t); val p = t.plates
            fun lowest(line: Int, fills: List<Int>) = (0..255).first { u -> fills.all { f -> Plates.ground(f, u, b).all { Contrast.ratio(line, it) >= 3.0 } } || !t.dark }
            lowest(p.discLine ?: t.colors.iconColor, listOf(p.discFill)).let { if (it != p.discUnder) bad += "$n disc: $it, not ${p.discUnder}" }
            lowest(t.colors.iconColor, listOf(p.frostA, p.frostB)).let { if (it != p.frostUnder) bad += "$n frosted: $it, not ${p.frostUnder}" }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** D1, D2: tilts and patterned colors go round; Random gives an entry one color for a seed, and every color is used. */
    @Test fun notesFollowTheirPlace() {
        assertEquals(listOf(-4f, 3f, -2f, 5f, -3f, 2f, -5f, -4f, 3f), (0..8).map { Plates.tilt(it) })
        val p = Plates.of(Themes.PAPER.resolve(false, null, null), "", "", "mixed", false, 0).note!!
        assertEquals(listOf(0, 1, 2, 3, 0, 1), (0..5).map { p.color(it, "x") })
        assertEquals(listOf(0xFFF7E27A, 0xFFF6B6C8, 0xFFA9D4F2, 0xFFB9E3A4).map { it.toInt() }, p.colors)
        fun random(seed: Int) = Plates.of(Themes.NIGHT.resolve(true, null, null), "note", "", "mixed", true, seed).note!!
        val ids = (0 until 400).map { "0/com.example.app$it/.Main" }
        val a = ids.map { random(5).color(0, it) }
        assertEquals(a, ids.mapIndexed { i, id -> random(5).color(i, id) })
        for (k in 0..3) assertTrue("${a.count { it == k }}", a.count { it == k } in 70..130)
        assertTrue(ids.map { random(6).color(0, it) }.zip(a).count { it.first != it.second } > 250)
    }

    /** B1, B2: a borrowed plate takes the new theme's colors, and a square note keeps its sharp corners. */
    @Test fun theSettingsWin() {
        val night = Themes.NIGHT.resolve(true, null, null); val day = Themes.DAYLIGHT.resolve(false, null, null)
        assertEquals(PlateKind.DISC, Plates.of(night, "", "", "", false, 0).kind)
        assertEquals(PlateKind.NONE, Plates.of(night, "none", "hexagon", "", false, 0).kind)
        assertEquals(PlateShape.SHARP, Plates.of(night, "note", "square", "", false, 0).shape)
        assertEquals(PlateShape.SQUARE, Plates.of(night, "disc", "square", "", false, 0).shape)
        assertEquals(PlateShape.ROUNDED, Plates.of(day, "frosted", "", "", false, 0).shape)
        assertEquals(day.colors.surface or (0xFF shl 24), Plates.of(day, "note", "", "", false, 0).note!!.colors.single())
        assertEquals("", Plates.of(Themes.DEFAULT.resolve(true, null, null), "", "", "", false, 0).layerKey)
    }
}
