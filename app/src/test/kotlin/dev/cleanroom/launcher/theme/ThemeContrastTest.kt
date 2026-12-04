package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Task 007 B7 / T11: every built-in theme reaches 4.5:1 for body text on the surfaces it sits on, in each variant. */
class ThemeContrastTest {
    /** Wallpaper colours the platform might report: none, very dark, very light, saturated, mid grey. */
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
            "surface" to c.surface, "card" to c.card, "hintCard" to c.hintCard, "field" to c.field)
        val texts = listOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "accent" to c.accent, "link" to c.link)
        val out = ArrayList<Triple<String, Int, Int>>()
        for ((sn, s) in surfaces) for ((tn, tc) in texts) {
            if (tn == "link" && sn != "sheet" && sn != "sheetSolid" && sn != "background") continue
            out += Triple("$tn on $sn", tc, s)
        }
        out += Triple("onAccent on accent", c.onAccent, c.accent)
        out += Triple("dotSymbol on dotDisc", c.dotSymbol, c.dotDisc)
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

    @Test fun textOverTheWallpaperHasAShadowOrVeil() {
        for (spec in Themes.ALL) for (dark in listOf(false, true)) {
            val c = spec.resolve(dark, null).colors
            assertTrue("${spec.id}: shadow too faint", (c.homeShadow ushr 24) >= 0x99)
            assertTrue("${spec.id}: veil must be dark under light text", Contrast.ratio(c.homeText, c.homeVeil) >= Contrast.BODY)
        }
    }

    @Test fun aLowContrastPairFails() {
        // A deliberately weak pair (grey on grey) must be caught by the same check.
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

    @Test fun releaseBuildsOfferOnlyDefault() {
        assertEquals(listOf(Themes.DEFAULT_ID), Themes.offered(false).map { it.id })
        assertEquals(Themes.DEFAULT_ID, Themes.byId(Themes.TEST_ID, debug = false).id)
        assertEquals(Themes.TEST_ID, Themes.byId(Themes.TEST_ID, debug = true).id)
    }
}
