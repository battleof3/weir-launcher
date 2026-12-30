package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 024 C: the clock's weights in each theme's fonts, and where its lines stand. */
class ClockLookTest {
    private val all = Themes.ALL.flatMap { s -> listOf(true, false).map { s.resolve(it, null, null) } }

    @Test fun onlyDefaultsOtherTextsAreLighter() {
        for (t in all) {
            val c = t.forClock(ClockLook())
            assertEquals("${t.id}: the time", t.type.clock, c.clockFonts.time)
            assertEquals(t.type.digits ?: t.type.medium, c.clockFonts.line)
            if (t.id == Themes.DEFAULT_ID) {
                assertEquals("sans-serif-medium", c.clockFonts.time.family)
                for (f in listOf(c.type.medium, c.type.body, c.type.light, c.clockFonts.day)) assertEquals("sans-serif-light", f.family)
            } else {
                assertNull(t.id, t.type.clockText)
                assertEquals(t.type, c.type.copy(onClock = null))
                assertEquals(if (t.type.digits != null) t.type.medium else t.type.clock, c.clockFonts.day)
            }
        }
    }

    @Test fun everyWeightIsTheNearestTheFontHas() {
        for (t in all) for (w in ClockLook.WEIGHTS) {
            val c = t.forClock(ClockLook(timeWeight = w, textWeight = w))
            for (f in listOf(c.clockFonts.time, c.clockFonts.line, c.clockFonts.day, c.type.medium, c.type.body)) {
                val real = f.nearest(w)
                assertEquals("${t.id} $w", real, f.weight)
                if (f.asset?.contains("atkinson") == true) assertEquals(f.weight == 700, f.asset.contains("bold"))
            }
            assertTrue("${t.id} $w: the weekday isn't thinner", c.type.bold.weight >= c.type.medium.weight)
        }
    }

    /** 024 T14: only the thinnest letters of four dark variants get more shadow; every other theme, weight and unchanged text keeps its own. */
    @Test fun moreShadowOnlyUnderTheThinnestLettersOfFourDarkThemes() {
        val four = setOf(Themes.WALLPAPER_TINT_ID, Themes.AERO_ID, Themes.SKEUOMORPHIC_ID, Themes.HIVE_ID)
        val seen = mutableSetOf<String>()
        for (t in all) for (w in listOf(0) + ClockLook.WEIGHTS) {
            val f = t.forClock(ClockLook(timeWeight = w, textWeight = w)).clockFonts
            if (f.timeShades > 3 || f.textShades > 3) {
                assertTrue("${t.id} dark ${t.dark} $w", t.dark && t.id in four)
                assertTrue("${t.id} $w", w != 0 && t.type.medium.nearest(w) == t.type.medium.nearest(ClockLook.WEIGHTS.first()))
                assertEquals("${t.id} $w", 4 to 6, f.timeShades to f.textShades)
                seen += t.id
            } else assertTrue("${t.id} $w", f.timeShades in 1..3 && f.textShades in 1..3)
            if (w == 0 && t.id != Themes.DEFAULT_ID) assertEquals(t.id, 1 to 1, f.timeShades to f.textShades)
        }
        assertEquals(four, seen)
    }

    @Test fun whatLooksTheSameIsOfferedOnce() {
        fun font(id: String) = all.first { it.id == id }.type
        assertEquals(ClockLook.WEIGHTS, font(Themes.DEFAULT_ID).clock.offered())
        assertEquals(listOf(400, 700), font(Themes.PAPER_ID).clock.offered())
        for (t in all) for (f in listOf(clockTimeFont(t), clockTextFont(t))) {
            val o = f.offered()
            assertEquals(t.id, o.size, o.map { f.nearest(it) }.toSet().size)
            for (w in ClockLook.WEIGHTS) assertTrue("${t.id} $w", f.offeredFor(w) in o)
            assertEquals(0, f.offeredFor(0))
        }
    }

    @Test fun theWeekdayStaysBolderWhereTheThemeMakesItSo() {
        for (t in all.filter { it.look.dateWeekdayBold }) {
            val most = t.type.bold.offered().maxOf { t.type.bold.nearest(it) }
            for (w in ClockLook.WEIGHTS) t.forClock(ClockLook(textWeight = w)).type.let { assertTrue("${t.id} $w", it.bold.weight > it.medium.weight || it.medium.weight == most) }
        }
    }

    @Test fun sidesAreTheScreens() {
        // From the start edge: in right-to-left that is the right one.
        assertEquals(0f, ClockAlign.LEFT.lead(100f, 30f, false)); assertEquals(70f, ClockAlign.RIGHT.lead(100f, 30f, false))
        assertEquals(70f, ClockAlign.LEFT.lead(100f, 30f, true)); assertEquals(0f, ClockAlign.RIGHT.lead(100f, 30f, true))
        for (rtl in listOf(true, false)) { assertEquals(35f, ClockAlign.CENTER.lead(100f, 30f, rtl)); assertEquals(12f, ClockAlign.OWN.lead(100f, 30f, rtl, 12f)) }
    }
}
