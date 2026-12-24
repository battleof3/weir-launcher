package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Task 014 E and T20. */
class LegibilityTest {
    private fun gap(a: Double, b: Double) = abs(a - b).let { if (it > 180) 360 - it else it }

    @Test fun everyColorReachesItsTargetAndKeepsItsHue() {
        val grounds = listOf(
            "light" to listOf(0xFFF4F6F9.toInt()), "white" to listOf(-1), "dark" to listOf(0xFF16120E.toInt()), "black" to listOf(0xFF000000.toInt()),
            "middle" to listOf(0xFF777777.toInt()), "middle blue" to listOf(0xFF3A6EA5.toInt()), "dark veil" to listOf(0xFF424038.toInt(), 0xFF070504.toInt()), "light veil" to listOf(-1, 0xFFC3C4C7.toInt()))
        var n = 0
        for (hue in 0 until 360 step 15) for (chroma in listOf(4.0, 24.0, 48.0, 90.0)) for (tone in listOf(5.0, 25.0, 45.0, 60.0, 80.0, 95.0)) {
            val c = Tones.tone(hue.toDouble(), chroma, tone); n++
            for ((name, g) in grounds) for (target in listOf(3.0, 4.5)) {
                val r = Legibility.fitOrNull(c, g, target)
                val what = "${Integer.toHexString(c)} on $name at $target -> ${r?.let(Integer::toHexString)}"
                if (r == null) { assertTrue(what, name.startsWith("middle") && target == 4.5); continue }
                assertTrue(what, Legibility.passes(r, g, target))
                if (Legibility.passes(c, g, target)) assertEquals(what, c, r)
                val a = Tones.hct(c); val b = Tones.hct(r)
                if (a[1] > 10 && b[1] > 10) assertTrue("$what hue ${a[0]} -> ${b[0]}", gap(a[0], b[0]) <= 5.0)
            }
        }
        assertTrue("$n colors", n >= 500)
    }

    @Test fun theMoveIsTheSmallest() {
        val g = listOf(-1)
        for (hue in 0 until 360 step 30) {
            val c = Tones.tone(hue.toDouble(), 50.0, 70.0)
            val r = Legibility.fitOrNull(c, g, 4.5)!!
            assertTrue(Contrast.ratio(r, -1) < 4.62) // one step before it would fail
        }
    }

    @Test fun impossibleGroundsGiveNoColor() = assertEquals(null, Legibility.fitOrNull(0xFF3A6EA5.toInt(), Legibility.WALLPAPERS, 4.6))

    @Test fun theMemoSurvivesStoring() {
        ColorMemo.clear()
        val a = Legibility.fitOrNull(0xFF5CD6C0.toInt(), listOf(-1), 4.5)
        val s = ColorMemo.save()
        ColorMemo.clear(); ColorMemo.load(s)
        assertEquals(a, Legibility.fitOrNull(0xFF5CD6C0.toInt(), listOf(-1), 4.5))
        assertEquals(0, ColorMemo.calculated)
        ColorMemo.load("garbage;;="); ColorMemo.load(null)
    }

    /** T20: every pair the themes work out passes, in both variants, with every swatch and candidate and over the test wallpapers. */
    @Test fun theListHasNoFailures() {
        val wallpapers = listOf(null, WallpaperTones(0xFFC62828.toInt(), null, null, false), WallpaperTones(0xFF1E4FC2.toInt(), 0xFF7A1FA2.toInt(), 0xFFB8860B.toInt(), false),
            WallpaperTones(-1, null, null, false), WallpaperTones(0xFF000000.toInt(), null, null, false), WallpaperTones(0xFFE0C020.toInt(), 0xFF20A060.toInt(), 0xFFD03080.toInt(), false))
        val bad = ArrayList<String>(); var n = 0
        for (s in Themes.ALL) for (dark in listOf(false, true)) for (wp in wallpapers) {
            val accents: List<Int?> = if (s.accentRule == AccentRule.FOLLOWS) listOf<Int?>(null) + Accents.ALL.map { it.color } + WallpaperAccent.candidates(wp, dark) else listOf(null)
            for (a in accents) {
                val l = ArrayList<Legibility.Pair>()
                Legibility.record(l) { s.resolve(dark, wp, a) }
                n += l.size
                if (s === Themes.DEFAULT && dark) assertTrue(l.isEmpty())
                l.filter { !it.ok }.forEach { bad += "${s.id} ${if (dark) "dark" else "light"} ${it.name}: ${Integer.toHexString(it.color)} on ${Integer.toHexString(it.ground)} = ${it.ratio}" }
            }
        }
        assertTrue(bad.distinct().joinToString("\n"), bad.isEmpty())
        assertTrue("$n", n > 1000)
    }

    @Test fun candidates() {
        val red = 0xFFC62828.toInt(); val blue = 0xFF1E4FC2.toInt(); val green = 0xFF2E9E4F.toInt()
        for (dark in listOf(false, true)) {
            assertEquals(3, WallpaperAccent.candidates(WallpaperTones(red, blue, green, false), dark).size)
            assertEquals(2, WallpaperAccent.candidates(WallpaperTones(red, 0xFFD03030.toInt(), blue, false), dark).size) // two reds count once
            assertEquals(1, WallpaperAccent.candidates(WallpaperTones(0xFF808080.toInt(), blue, -1, false), dark).size)
            assertEquals(0, WallpaperAccent.candidates(WallpaperTones(0xFF808080.toInt(), -1, 0xFF000000.toInt(), false), dark).size)
            assertEquals(0, WallpaperAccent.candidates(null, dark).size)
            val two = WallpaperTones(red, blue, null, false)
            assertEquals(WallpaperAccent.color(two, dark, 0), WallpaperAccent.color(two, dark, 2)) // a missing place: the first
            assertEquals(null, WallpaperAccent.color(null, dark, 0))
        }
        assertEquals(1, WallpaperAccent.place("wallpaper2")); assertEquals(-1, WallpaperAccent.place("wallpaper4")); assertEquals(-1, WallpaperAccent.place("blue")); assertEquals(-1, WallpaperAccent.place(""))
    }
}
