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

    @Test fun hardToSeeFollowsB4() {
        assertTrue(Families.hardToSee(Tone.LIGHT, themeDark = false))
        assertFalse(Families.hardToSee(Tone.LIGHT, themeDark = true))
        assertTrue(Families.hardToSee(Tone.DARK, themeDark = true))
        assertFalse(Families.hardToSee(Tone.FOLLOWS_NIGHT, themeDark = true))
        assertFalse(Families.hardToSee(Tone.MULTI, themeDark = false))
    }

    @Test fun styleKeysChangeWithEveryInput() {
        assertEquals("", IconStyle.SYSTEM.baseKey)
        assertEquals("", IconStyle.SYSTEM.fullKey)
        val p = PackProfile(Tone.LIGHT, adaptive = false, hasCalendar = true, rows = 10)
        val a = IconStyle("x", "1.1", p, dark = true, uncovered = Uncovered.OWN, day = 20261206)
        assertNotEquals(a.fullKey, a.copy(dark = false).fullKey)
        assertNotEquals(a.fullKey, a.copy(version = "2.1").fullKey)
        assertNotEquals(a.fullKey, a.copy(tint = 0x11223344).fullKey)
        assertNotEquals(a.fullKey, a.copy(uncovered = Uncovered.GRAY).fullKey)
        assertNotEquals(a.fullKey, a.copy(day = 20261207).fullKey)
        assertEquals(a.baseKey, a.copy(day = 20261207).baseKey)
        val noCal = a.copy(profile = p.copy(hasCalendar = false))
        assertEquals(noCal.fullKey, noCal.copy(day = 20261207).fullKey)
        val adaptive = a.copy(profile = p.copy(adaptive = true, tone = Tone.MULTI), palette = "1")
        assertNotEquals(adaptive.fullKey, adaptive.copy(palette = "2").fullKey)
        assertEquals(PackProfile.decode(p.encode()), p)
    }
}
