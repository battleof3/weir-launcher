package dev.cleanroom.launcher.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 010: appfilter rows (A1), the family rules (B4, D1, T15) and the style keys (E3). */
class IconPackRulesTest {
    @Test fun componentsParseAndMalformedRowsAreAbsent() {
        assertEquals("a.b/a.b.Main", AppFilter.component("ComponentInfo{a.b/a.b.Main}"))
        assertEquals("a.b/a.b.Main", AppFilter.component("ComponentInfo{a.b/.Main}"))
        assertNull(AppFilter.component("ComponentInfo{a.b"))
        assertNull(AppFilter.component("ComponentInfo{a.b/}"))
        assertNull(AppFilter.component("ComponentInfo{/x}"))
        assertNull(AppFilter.component("{a.b/c}"))
        assertNull(AppFilter.component("ComponentInfo{a b/c}"))
        assertNull(AppFilter.component(null))
        assertTrue(AppFilter.validName("cal_"))
        assertFalse(AppFilter.validName("../x"))
        assertFalse(AppFilter.validName(""))
    }

    private val arc = Families.ARCTICONS

    @Test fun t15VariantsAboveTheDeviceVersionAreNotOffered() {
        assertEquals(listOf("normal", "black"), Families.offered(arc, sdk = 25).map { it.key })
        assertEquals(listOf("normal", "black", "you"), Families.offered(arc, sdk = 28).map { it.key })
        assertEquals(listOf("normal", "black", "you", "dayNight"), Families.offered(arc, sdk = 29).map { it.key })
        assertEquals(4, Families.offered(arc, sdk = 34).size)
    }

    @Test fun oneVariantIsMarkedForTheTheme() {
        assertEquals("com.donnnno.arcticons", Families.marked(arc, themeDark = true, sdk = 34)?.pkg)
        assertEquals("com.donnnno.arcticons.light", Families.marked(arc, themeDark = false, sdk = 34)?.pkg)
        // Material You is never marked: it is not single-color.
        assertFalse(Families.suits(arc[2], true)); assertFalse(Families.suits(arc[2], false))
        assertTrue(Families.suits(arc[3], true)); assertTrue(Families.suits(arc[3], false))
    }

    private fun plate(light: Boolean, vararg grounds: Int) = IconStyle.SYSTEM.plate.copy(light = light, line = if (light) -1 else 0xFF1D2330.toInt(), grounds = grounds.toList())
    private val white = PickSource("t.light", "1", true, Tone.LIGHT)
    private val black = PickSource("t.dark", "2", true, Tone.DARK)
    private val night = PickSource("t.daynight", "3", true, Tone.FOLLOWS_NIGHT)

    /** 015 C1: the variant with the right lines; of two the one that contrasts better, then the first; nothing where the lines are right. */
    @Test fun siblingsAreTakenOnlyWhereTheLinesAreWrong() {
        val src = white.copy(siblings = listOf(black, night))
        fun s(light: Boolean, match: Boolean = false) = IconStyle("t.light", "1", match = match, plate = plate(light), surface = if (light) 0xFF000000.toInt() else -1)
        assertEquals(null, s(true).sibling(src))
        assertEquals(black, s(false).sibling(src))
        assertEquals(null, s(false, match = true).sibling(src))
        assertEquals(null, s(false).sibling(white))
        assertEquals(night, s(false).sibling(white.copy(siblings = listOf(night))))
        val gray = black.copy(art = PackArt(0.9f, 0xFF555555.toInt(), 0xFF555555.toInt())); val darker = night.copy(art = PackArt(0.9f, 0xFF000000.toInt(), -1))
        assertEquals(darker, s(false).sibling(white.copy(siblings = listOf(gray, darker))))
        assertEquals(night, s(true).sibling(black.copy(siblings = listOf(night))))
        assertEquals(null, s(true).sibling(night))
        assertEquals(null, s(false).sibling(PickSource("t.you", "4", false, Tone.MULTI, listOf(black))))
    }

    @Test fun aNoteMarksTheKeysOfSystemIconsToo() {
        val note = IconStyle.SYSTEM.copy(plate = dev.cleanroom.launcher.theme.Plates.of(dev.cleanroom.launcher.theme.Themes.PAPER.resolve(false, null, null), "", "", "", false, 0))
        assertEquals(IconStyle.NOTE, note.fullKey)
        assertEquals("", note.bare.copy(plate = IconStyle.SYSTEM.plate).fullKey)
        // Another note color leaves the icons as they are: only what is under them changes.
        val yellow = note.copy(plate = dev.cleanroom.launcher.theme.Plates.of(dev.cleanroom.launcher.theme.Themes.PAPER.resolve(false, null, null), "", "circle", "yellow", false, 0))
        assertEquals(note.fullKey, yellow.fullKey)
        assertNotEquals(note.plate, yellow.plate)
    }

    @Test fun lineColorsAreJudged() {
        val clear = 0; val w = -1; val r = 0xFFC03030.toInt()
        assertTrue(LineArt.single(intArrayOf(clear, w, w, w, 0x40FFFFFF)))
        assertFalse(LineArt.single(intArrayOf(clear, w, w, r, r)))
        assertTrue(LineArt.hued(LineArt.color(intArrayOf(r, r, clear))))
        assertFalse(LineArt.hued(0xFF8A8A8A.toInt())); assertFalse(LineArt.hued(LineArt.color(intArrayOf(w, clear))))
    }

    /** Answer 013: only the old default is converted. */
    @Test fun theOldDefaultBecomesTheCategoryIcon() {
        assertEquals(Uncovered.CATEGORY, IconSettingsStore.convert(null)); assertEquals(Uncovered.CATEGORY, IconSettingsStore.convert("own"))
        assertEquals(Uncovered.MONO, IconSettingsStore.convert("mono")); assertEquals(Uncovered.GRAY, IconSettingsStore.convert("gray"))
        assertEquals(Uncovered.CATEGORY, IconSettings().uncovered)
    }

    @Test fun styleKeysChangeWithEveryInput() {
        assertEquals("", IconStyle.SYSTEM.baseKey)
        assertEquals("", IconStyle.SYSTEM.fullKey)
        val p = PackProfile(Tone.LIGHT, adaptive = false, hasCalendar = true, rows = 10)
        val a = IconStyle("x", "1.1", p, dark = true, uncovered = Uncovered.OWN, day = 20261206)
        assertNotEquals(a.fullKey, a.copy(dark = false).fullKey)
        assertNotEquals(a.fullKey, a.copy(version = "2.1").fullKey)
        assertNotEquals(a.fullKey, a.copy(match = true).fullKey)
        assertNotEquals(a.fullKey, a.copy(uncovered = Uncovered.GRAY).fullKey)
        assertNotEquals(a.fullKey, a.copy(day = 20261207).fullKey)
        assertEquals(a.baseKey, a.copy(day = 20261207).baseKey)
        val noCal = a.copy(profile = p.copy(hasCalendar = false))
        assertEquals(noCal.fullKey, noCal.copy(day = 20261207).fullKey)
        val adaptive = a.copy(profile = p.copy(adaptive = true, tone = Tone.MULTI), palette = "1")
        assertNotEquals(adaptive.fullKey, adaptive.copy(palette = "2").fullKey)
        assertEquals(PackProfile.decode(p.encode()), p)
    }

    /** QA r28 p1: a line pack with one blue icon among white ones is a single-color pack; one with many colors is not. */
    @Test fun aPackIsJudgedIconByIcon() {
        fun icon(vararg c: Long) = IntArray(100) { if (it < 40) c[it * c.size / 40].toInt() else 0 }
        val white = icon(0xFFFFFFFF); val black = icon(0xFF000000); val blue = icon(0xFF3C78D8)
        assertEquals(Tone.LIGHT, PackIndex.toneOf(List(10) { white } + listOf(blue)))
        assertEquals(Tone.DARK, PackIndex.toneOf(List(10) { black } + listOf(blue)))
        assertEquals(Tone.MULTI, PackIndex.toneOf(List(6) { white } + List(3) { blue }))
        assertEquals(Tone.MULTI, PackIndex.toneOf(List(10) { white } + listOf(icon(0xFFFFFFFF, 0xFFD04040))))
        assertEquals(null, PackIndex.toneOf(listOf(IntArray(100))))
        assertEquals(true, PackProfile.decode("MULTI;false;true;14")!!.doubtful)
        assertEquals(false, PackProfile.decode(PackProfile(Tone.MULTI, false, true, 14).encode())!!.doubtful)
    }
}
