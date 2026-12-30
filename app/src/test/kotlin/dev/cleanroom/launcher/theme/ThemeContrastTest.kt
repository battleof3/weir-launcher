package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Task 007 B7 / T11: every built-in theme reaches 4.5:1 for body text on the surfaces it sits on, in each variant. */
class ThemeContrastTest {
    /** Wallpaper colors the platform might report: none, very dark, very light, saturated, mid gray. */
    private val wallpapers = listOf<WallpaperTones?>(
        null,
        WallpaperTones(0xFF050505.toInt(), 0xFF101010.toInt(), null, true),
        WallpaperTones(0xFFFAFAFA.toInt(), 0xFFEFEFEF.toInt(), null, false),
        WallpaperTones(0xFF0050FF.toInt(), 0xFFFF2050.toInt(), 0xFF20C040.toInt(), true),
        WallpaperTones(0xFFFFE000.toInt(), 0xFF00E0E0.toInt(), null, false),
        WallpaperTones(0xFF808080.toInt(), null, null, true),
    )

    /** Text/background pairs of a theme: body text and the accent (used for values and headers) on every surface. */
    private fun pairs(t: Theme): List<Triple<String, Int, Int>> {
        val c = t.colors
        val surfaces = listOf("background" to c.background, "sheet" to c.sheet, "sheetSolid" to c.sheetSolid,
            "surface" to c.surface, "panelCard" to (c.panelCard ?: c.surface), "card" to c.card, "hintCard" to c.hintCard, "field" to c.field)
        val texts = listOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "accent" to c.accent, "link" to c.link)
        val out = ArrayList<Triple<String, Int, Int>>()
        for ((sn, s) in surfaces) for ((tn, tc) in texts) {
            if (tn == "link" && sn != "sheet" && sn != "sheetSolid" && sn != "background") continue
            out += Triple("$tn on $sn", tc, s)
        }
        out += Triple("onAccent on accent", c.onAccent, c.accent)
        if (t.look.materials == null) out += Triple("dotSymbol on dotDisc", c.dotSymbol, c.dotDisc) // else FiveThemesTest
        return out
    }

    /** Translucent surfaces lie over the wallpaper or over Home: the check composites them over black and over white. */
    private fun check(t: Theme): List<String> {
        val bad = ArrayList<String>()
        for ((name, fg, bg) in pairs(t)) for (base in intArrayOf(Contrast.OPAQUE_BLACK, Contrast.OPAQUE_WHITE)) {
            if ((bg ushr 24) == 0xFF && base == Contrast.OPAQUE_WHITE) continue
            val r = Contrast.ratio(fg, bg, base)
            if (r < Contrast.BODY) bad += "${t.id}${if (t.dark) "/dark" else "/light"}: $name over ${Integer.toHexString(base)} = ${"%.2f".format(r)}"
        }
        return bad
    }

    @Test fun everyBuiltInThemeReadsInEveryVariant() {
        val bad = ArrayList<String>()
        for (spec in Themes.ALL) for (dark in listOf(false, true)) for (wp in wallpapers) bad += check(spec.resolve(dark, wp))
        if (bad.isNotEmpty()) fail("Contrast below 4.5:1:\n" + bad.distinct().joinToString("\n"))
    }

    /** Task 029 A1: the refresh arrow is 3:1 on every ground of Home, and no clearer than the temperature beside it. */
    @Test fun theRefreshArrowReadsAndStaysQuiet() {
        val bad = ArrayList<String>()
        for (spec in Themes.ALL) for (dark in listOf(false, true)) for (wp in wallpapers) for (tile in listOf(false, true)) {
            val t = spec.resolve(dark, wp); val c = HomeKit.quietMark(t, tile)
            for (g in HomeKit.homeGrounds(t).let { l -> if (tile) l.map { Contrast.over(t.colors.card, it) } else l }) {
                val r = Contrast.ratio(c, g); val text = Contrast.ratio(t.colors.homeText, g)
                if (r < Legibility.MARK && text >= Legibility.MARK || r > text + 0.01) bad += "${t.id} dark=$dark tile=$tile on ${Integer.toHexString(g)}: ${"%.2f".format(r)}, text ${"%.2f".format(text)}"
            }
        }
        if (bad.isNotEmpty()) fail(bad.distinct().joinToString("\n"))
    }

    /** Task 025 A3 and T3: a settings card's text and its icons' grounds read, and the card stands out from the page, by its surface or by its edge. */
    @Test fun settingsCardsReadAndStandOut() {
        for (spec in Themes.ALL) for (dark in listOf(false, true)) for (wp in wallpapers) {
            val t = spec.resolve(dark, wp); val c = t.colors; val card = HomeKit.cardColor(t)
            for ((n, text) in listOf("primary" to c.textPrimary, "secondary" to c.textSecondary, "accent" to c.accent, "link" to c.link)) {
                val r = Contrast.ratio(text, card)
                assertTrue("${t.id} dark=$dark: $n on a card = $r", r >= Contrast.BODY)
            }
            val edge = HomeKit.cardEdge(t)
            if (edge == null) assertTrue(Contrast.ratio(card, c.background) >= HomeKit.CARD_APART)
            else if (t.look.materials?.trim == null) assertTrue("${t.id} dark=$dark: edge", Contrast.ratio(Contrast.over(edge, card), c.background) >= HomeKit.EDGE_APART)
        }
    }

    /** Task 024 F1: the pencil on the options sheet's icon is the text color on a disc with a ring of the sheet's color. */
    @Test fun thePencilBadgeStandsOutOfItsRingInEveryTheme() {
        for (spec in Themes.ALL) for (dark in listOf(false, true)) for (wp in wallpapers) {
            val c = spec.resolve(dark, wp).colors
            val r = Contrast.ratio(Contrast.withAlpha(c.textPrimary, 0xFF), Contrast.withAlpha(c.sheetSolid, 0xFF))
            assertTrue("${spec.id} dark=$dark: $r", r >= 3.0)
        }
    }

    @Test fun textOverTheWallpaperHasAShadowOrVeil() {
        for (spec in Themes.ALL) for (dark in listOf(false, true)) {
            val c = spec.resolve(dark, null).colors
            assertTrue("${spec.id}: shadow too faint", (c.homeShadow ushr 24) >= 0x99)
            assertTrue("${spec.id}: veil must be dark under light text", Contrast.ratio(c.homeText, c.homeVeil) >= Contrast.BODY)
        }
    }

    @Test fun aLowContrastPairFails() {
        // A deliberately weak pair (gray on gray) must be caught by the same check.
        val weak = Themes.DEFAULT.resolve(true, null).let { it.copy(colors = it.colors.copy(textSecondary = 0xFF3A3F45.toInt())) }
        assertFalse(check(weak).isEmpty())
        assertTrue(Contrast.ratio(0xFF777777.toInt(), 0xFF888888.toInt()) < Contrast.BODY)
    }

    @Test fun ratioOfBlackOnWhiteIs21() {
        assertEquals(21.0, Contrast.ratio(Contrast.OPAQUE_BLACK, Contrast.OPAQUE_WHITE), 0.01)
    }

    @Test fun ensureReachesTheTarget() {
        val c = Contrast.ensure(0xFF606060.toInt(), 0xFF505050.toInt())
        assertTrue(Contrast.ratio(c, 0xFF505050.toInt()) >= Contrast.BODY)
    }

    @Test fun releaseBuildsOfferTheTwelveThemes() {
        assertEquals(listOf(Themes.DEFAULT_ID, Themes.DAYLIGHT_ID, Themes.NIGHT_ID, Themes.PURE_BLACK_ID, Themes.WALLPAPER_TINT_ID, Themes.PAPER_ID, Themes.FROSTED_GLASS_ID,
            Themes.GLASS_ID, Themes.AERO_ID, Themes.SKEUOMORPHIC_ID, Themes.HIVE_ID, Themes.CAT_CAFE_ID),
            Themes.offered(false).map { it.id })
        assertEquals(Themes.DEFAULT_ID, Themes.byId(Themes.TEST_ID, debug = false).id)
        // Debug builds have the test theme; release builds do not have it at all (task 011 C4).
        val expected = if (dev.cleanroom.launcher.BuildConfig.DEBUG) Themes.TEST_ID else Themes.DEFAULT_ID
        assertEquals(expected, Themes.byId(Themes.TEST_ID, debug = true).id)
    }

    // ------------------------------------------------------------------ task 008 T7

    private val six get() = Themes.ALL.filter { it.id in Themes.BASICS }

    @Test fun wallpaperTintReadsForEveryWallpaperHue() {
        val bad = ArrayList<String>()
        for (h in 0 until 360 step 5) for (sat in listOf(0.2f, 0.6f, 1f)) for (l in listOf(0.15f, 0.5f, 0.85f)) {
            val wp = WallpaperTones(Contrast.hsl(h.toFloat(), sat, l), null, null, false)
            for (dark in listOf(false, true)) bad += check(Themes.WALLPAPER_TINT.resolve(dark, wp)).map { "hue $h: $it" }
        }
        if (bad.isNotEmpty()) fail(bad.take(20).joinToString("\n"))
    }

    @Test fun everyAccentReadsInEveryThemeThatFollowsIt() {
        val bad = ArrayList<String>()
        for (spec in six.filter { it.accentRule == AccentRule.FOLLOWS }) for (dark in listOf(false, true)) for (a in Accents.ALL) {
            val t = spec.resolve(dark, null, a.color); val c = t.colors
            bad += check(t).map { "${a.id}: $it" }
            // Marks and controls: 3:1 on the surfaces they sit on.
            for ((n, s) in listOf("background" to c.background, "surface" to c.surface, "sheetSolid" to c.sheetSolid))
                if (Contrast.ratio(c.switchThumbOn!!, s) < 3.0) bad += "${spec.id}/${a.id}: switch on $n"
                if (Contrast.ratio(c.switchThumbOn!!, c.background) < 3.0) bad += "${spec.id}/${a.id}: tick in a check box" // 024 A1
        }
        if (bad.isNotEmpty()) fail(bad.joinToString("\n"))
    }

    @Test fun paperReachesSevenToOne() {
        for (dark in listOf(false, true)) {
        val t = Themes.PAPER.resolve(dark, null); val c = t.colors
        val surfaces = listOf(c.background, c.sheet, c.sheetSolid, c.surface, c.card, c.hintCard, c.field, c.scrimList, c.scrimPanel, t.look.cover!!)
        for (s in surfaces) for (x in listOf(c.textPrimary, c.textSecondary, c.textBody, c.accent, c.link, c.homeText, c.homeTextSecondary, c.homePreview, c.homePreviewTitle, c.stripText, c.homeAccent))
            assertTrue("${Integer.toHexString(x)} on ${Integer.toHexString(s)} = ${Contrast.ratio(x, s)}", Contrast.ratio(x, s) >= 7.0)
        }
    }

    /** Home's texts on the veil (or cover, or Glass's plate) and the app list's on its scrim, over plain gray wallpapers from black to white. */
    @Test fun homeTextReadsOverTheVeilOnAnyGrayWallpaper() {
        val bad = ArrayList<String>()
        for (spec in six + Themes.DEFAULT) for (dark in listOf(false, true)) for (g in 0..255 step 15) {
            if (spec === Themes.DEFAULT && dark) continue // its veil is as it was (008)
            val t = spec.resolve(dark, null); val c = t.colors
            val wall = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
            val veil = Contrast.withAlpha(c.homeVeil, HomeKit.veilAlpha(t, false, listOf(wall)) { dev.cleanroom.launcher.ui.WallpaperTone.scrimAlpha(false, wall, null, null) })
            val home = t.look.cover ?: Contrast.over(veil, wall)
            val list = t.look.cover ?: Contrast.over(c.scrimList, wall)
            val grounds = mutableListOf("home" to home, "list" to list)
            t.look.plate?.let { grounds[0] = "plate" to Contrast.over(it.fill, home); grounds += "bare plate" to Contrast.over(it.fill, wall) }
            for ((n, b) in grounds) for ((xn, x) in listOf("label" to c.homeText, "secondary" to c.homeTextSecondary, "preview" to c.homePreview, "strip" to c.stripText)) {
                val r = Contrast.ratio(x, b)
                val today = xn == "strip" && t.dark == (spec.defaultMode == LightDark.DARK) // a fixed color of 008, unchanged by 014
                if (r < (if (today) 3.0 else Contrast.BODY)) bad += "${spec.id}/${if (t.dark) "dark" else "light"}: $xn on $n over gray $g = ${"%.2f".format(r)}"
            }
        }
        if (bad.isNotEmpty()) fail(bad.joinToString("\n"))
    }
}
