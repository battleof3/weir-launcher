package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 016 T2, T4, T5, T13, T17: the five themes and their plates, by their numbers. */
class FiveThemesTest {
    private val five = listOf(Themes.GLASS, Themes.AERO, Themes.SKEUOMORPHIC, Themes.HIVE, Themes.CAT_CAFE)
    private fun each(f: (String, Theme, Int?) -> Unit) {
        for (s in five) for (dark in listOf(true, false)) for (a in listOf<Accents.Choice?>(null) + Accents.ALL)
            f("${s.id}/${if (dark) "dark" else "light"}/${a?.id ?: "own"}", s.resolve(dark, null, a?.color), a?.color)
    }

    @Test fun theVariantTheOwnerDrewIsTheDefault() {
        assertEquals(listOf(LightDark.DARK, LightDark.DARK, LightDark.DARK, LightDark.DARK, LightDark.LIGHT), five.map { it.defaultMode })
        for (s in five) for (dark in listOf(true, false)) assertEquals(dark, s.resolve(dark, null, null).dark)
    }

    /** A1: what was stored for the old Glass is Frosted glass's; nothing stored before can choose the new one. */
    @Test fun aStoredGlassIsFrostedGlass() {
        assertEquals("glass", Themes.FROSTED_GLASS.id)
        assertTrue(Themes.byId("glass", false) === Themes.FROSTED_GLASS)
        val s = Settings(themeId = "glass", lightDark = Variants.decode("glass=light"))
        assertEquals(LightDark.LIGHT, Variants.mode(s, Themes.byId(s.themeId, false)))
        assertEquals(LightDark.DARK, Variants.mode(s, Themes.GLASS))
        assertNotEquals("glass", Themes.GLASS.id)
    }

    /** Home's texts, the strip and the marks: the panel, its gloss, the veil and the wallpaper together, over every gray. */
    @Test fun homeReadsOverAnyGray() {
        val bad = ArrayList<String>()
        each { n, t, _ ->
            val c = t.colors; val m = t.look.materials!!
            for (g in 0..255 step 5) {
                val wall = (0xFF shl 24) or (g * 0x010101)
                val home = Contrast.over(Contrast.withAlpha(c.homeVeil, HomeKit.veilAlpha(t, false, listOf(wall)) { 0 }), wall)
                val list = Contrast.over(c.scrimList, wall)
                val row = m.leather?.grounds() ?: m.row?.grounds(home) ?: listOf(home)
                val strip = m.strip?.let { s -> s.grounds(home) + s.grounds(list) } ?: listOf(home, list)
                fun check(what: String, color: Int, grounds: List<Int>, target: Double) {
                    val r = grounds.minOf { Contrast.ratio(color, it) }
                    if (r < target) bad += "$n $what over gray $g: ${"%.2f".format(r)}"
                }
                check("label", c.homeText, row, 4.5); check("preview", c.homePreview, row, 4.5); check("clock", c.homeText, listOf(home), 4.5)
                check("weather", c.homeTextSecondary, listOf(home), 4.5); check("list label", c.homeText, listOf(list), 4.5)
                check("strip", c.stripText, strip, 4.5); check("letter at rest", t.look.stripAtRest!!, strip.filter { m.strip != null || it == list }, 4.5)
                check("star", t.look.star!!, strip, 3.0); check("selected letter", c.stripTextActive, strip, 3.0); check("colon", t.colonColor, listOf(home), 3.0)
                check("unread mark", t.markAccent, row + list, 3.0); check("subline", c.homeAccent, listOf(list), 4.5)
                check("button", c.dotSymbol, m.button.grounds(home), 3.0)
            }
        }
        val worst = bad.filter { "/own" in it }.groupBy { it.substringBefore(" over") }.map { (k, v) -> k + ": " + v.minBy { it.substringAfterLast(" ").toDouble() }.substringAfter(" over") + " (" + v.size + ")" }
        assertTrue("${bad.size}\n" + (worst + bad).take(60).joinToString("\n"), bad.isEmpty())
    }

    /** B2: Aero's panels carry their text without the veil's help, the strip's first letters under the strongest gloss included. */
    @Test fun aeroPanelsReadOverWhiteAndBlack() {
        for (dark in listOf(true, false)) {
            val t = Themes.AERO.resolve(dark, null, null); val m = t.look.materials!!
            for (w in Legibility.WALLPAPERS) {
                for (g in m.row!!.grounds(w)) for (x in listOf(t.colors.homeText, t.colors.homePreview)) assertTrue("$dark row ${Contrast.ratio(x, g)}", Contrast.ratio(x, g) >= 4.5)
                for (g in m.strip!!.grounds(w)) assertTrue("$dark strip ${Contrast.ratio(t.colors.stripText, g)}", Contrast.ratio(t.colors.stripText, g) >= 4.5)
            }
        }
    }

    /** T17: marks follow a chosen accent, materials don't; "the theme's own" brings the drawn colors back. */
    @Test fun aChosenAccentChangesMarksOnly() {
        for (s in five) for (dark in listOf(true, false)) {
            val own = s.resolve(dark, null, null); val blue = s.resolve(dark, null, 0xFF3D7BD9.toInt())
            val a = own.look.materials!!; val b = blue.look.materials!!
            assertEquals(listOf(a.row, a.leather, a.strip, a.flip, a.trim, a.text), listOf(b.row, b.leather, b.strip, b.flip, b.trim, b.text))
            assertNotEquals(s.id, own.look.star, blue.look.star); assertNotEquals(s.id, own.colors.stripTextActive, blue.colors.stripTextActive)
            val follows = s === Themes.HIVE || s === Themes.CAT_CAFE
            assertEquals(s.id, !follows, a.button == b.button)
        }
        fun star(s: ThemeSpec, dark: Boolean) = Integer.toHexString(s.resolve(dark, null, null).look.star!!)
        assertEquals(listOf("ffffffff", "ff14161b", "ffffffff", "ff06264f", "ffe6dcc8", "ff452f1f", "ffd9a84e", "ff6e4a0c", "ffe39a7d", "ffa8553d"),
            five.flatMap { listOf(star(it, true), star(it, false)) })
    }

    // ------------------------------------------------------------------ C

    /** T12, T13: 3:1 for the lines on all five plates, in every theme and variant, with its own accent and every color of the grid. */
    @Test fun linesReadOnTheNewPlatesEverywhere() {
        val bad = ArrayList<String>()
        for (s in Themes.ALL) for (dark in s.only?.let { listOf(it) } ?: listOf(true, false))
            for (a in if (s.accentRule == AccentRule.FOLLOWS) listOf<Int?>(null) + Accents.ALL.map { it.color } else listOf(null))
                for (k in NEW_PLATES) {
                    val t = s.resolve(dark, if (s.usesWallpaper) WallpaperTones(0xFF1E4FC2.toInt(), null, null, false) else null, a)
                    val p = Plates.of(t, k.id, "", "", false, 0)
                    val r = p.grounds.minOf { Contrast.ratio(p.line, it) }
                    if (r < 3.0) bad += "${s.id}/$dark/${a?.let(Integer::toHexString)} ${k.id}: $r"
                    if (k == PlateKind.EARED) assertEquals(PlateShape.EARED, p.shape)
                }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** C3: when neither line reads, the plate's accent moves away from the better one and keeps its hue. */
    @Test fun thePlateMovesNotTheLine() {
        val t = Themes.NIGHT.resolve(true, null, null).let { it.copy(plates = it.plates.copy(accent = 0xFF6FA0E0.toInt(), iconOther = 0xFFE0E0E0.toInt())) }
        for (k in listOf(PlateKind.ORB, PlateKind.TILE, PlateKind.CELL)) {
            val p = Plates.of(t, k.id, "", "", false, 0)
            assertEquals(t.colors.iconColor, p.line); assertNotEquals(0xFF6FA0E0.toInt(), p.fillB)
            assertTrue(p.grounds.all { Contrast.ratio(p.line, it) >= 3.0 } && p.grounds.minOf { Contrast.ratio(p.line, it) } < 3.05)
            assertTrue(kotlin.math.abs(Tones.hct(p.fillB)[0] - Tones.hct(0xFF6FA0E0.toInt())[0]) < 5)
        }
    }

    /** C1's table of light and dark lines, and C2: white lines on every color of both plates. */
    @Test fun ownPlates() {
        fun light(s: ThemeSpec) = listOf(true, false).map { Plates.of(s.resolve(it, null, null), "", "", "", false, 0).light }
        assertEquals(listOf(listOf(true, false), listOf(true, true), listOf(true, true), listOf(false, false), listOf(true, false)), five.map { light(it) })
        assertEquals(NEW_PLATES, five.map { it.resolve(true, null, null).plates.own })
        for (k in listOf(PlateKind.ORB, PlateKind.TILE)) for (c in PlateTones.all(k)) for (g in PlateTones.extremes(k, c.light, c.deep))
            assertTrue("${k.id} ${Integer.toHexString(c.light)}: ${Contrast.ratio(-1, g)}", Contrast.ratio(-1, g) >= 3.0)
        val orb = Plates.of(Themes.AERO.resolve(true, null, null), "", "", "", false, 0)
        assertEquals(0xFF7FE08A.toInt(), orb.forCategory(0).fillA); assertEquals(0xFF4C535E.toInt(), orb.forCategory(-1).fillB)
        assertEquals(orb.forCategory(4).fillB, orb.forCategory(8).fillB)
    }

    companion object { val NEW_PLATES = listOf(PlateKind.LENS, PlateKind.ORB, PlateKind.TILE, PlateKind.CELL, PlateKind.EARED) }
}
