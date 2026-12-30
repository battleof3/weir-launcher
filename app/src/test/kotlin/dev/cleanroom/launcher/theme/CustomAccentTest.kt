package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Task 028 B: the typed and stored form of the custom color and the picker's model (T4, T6). */
class CustomAccentTest {
    private fun hex(s: String) = CustomAccent.parse(s)

    @Test fun sixDigitsWithOrWithoutTheSign() {
        for (s in listOf("#3A6EA5", "3A6EA5", "#3a6ea5", "3a6Ea5", "  #3A6EA5  ", " 3a6ea5")) assertEquals(s, 0xFF3A6EA5.toInt(), hex(s))
        assertEquals("#3A6EA5", CustomAccent.format(0xFF3A6EA5.toInt()))
        assertEquals("#000000", CustomAccent.format(0xFF000000.toInt()))
        assertEquals("#0000FF", CustomAccent.format(0xFF0000FF.toInt()))
    }

    @Test fun everythingElseIsNoColor() {
        for (s in listOf("12345", "#GG0000", "#F00", "", "#", "#80FF0000", "3A6 EA5", "##3A6EA5", "0x3A6EA5", "#3A6EA50")) assertNull(s, hex(s))
        for (s in listOf("", "#", "1", "12345", "#F00", "  #3a ")) assertEquals(s, CustomAccent.Entry.UNFINISHED, CustomAccent.entry(s))
        for (s in listOf("#G", "#GG0000", "#3A6EA50", "#80FF0000", "3A6 E", "red")) assertEquals(s, CustomAccent.Entry.WRONG, CustomAccent.entry(s))
    }

    @Test fun onlyTheCustomValueUsesTheStoredColor() {
        assertEquals(0xFF102030.toInt(), CustomAccent.chosen("custom", "#102030"))
        assertNull(CustomAccent.chosen("rust", "#102030"))
        assertNull(CustomAccent.chosen("custom", "#zz"))
        assertNull(CustomAccent.chosen("custom", ""))
    }

    @Test fun blackAndWhiteKeepTheHandleAndGrayKeepsTheHue() {
        val c = CustomAccent.Hsl(); c.set(0xFF2060C0.toInt())
        val h = c.hue; val s = c.saturation; val l = c.lightness
        for (end in listOf(0f, 1f)) { c.light(end); assertEquals(h, c.hue, 0f); assertEquals(s, c.saturation, 0f) }
        c.light(l); assertEquals(0xFF2060C0.toInt(), c.color)
        for (typed in listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())) {
            c.set(typed); assertEquals(h, c.hue, 0f); assertEquals(s, c.saturation, 0f); assertEquals(typed, c.color)
        }
        c.set(0xFF808080.toInt()); assertEquals(0f, c.saturation, 0f); assertEquals(h, c.hue, 0f); assertEquals(0xFF808080.toInt(), c.color)
        c.wheel(c.hue, 1f); assertEquals(h.toDouble(), ThemeLooks.hslOf(c.color).first.toDouble(), 0.5)
    }

    @Test fun afterARestartThereIsNoHueAndTheHandleIsInTheMiddle() {
        for (rgb in listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF808080.toInt())) {
            val c = CustomAccent.Hsl(); c.set(rgb)
            assertEquals(0f, c.hue, 0f); assertEquals(0f, c.saturation, 0f); assertEquals(rgb, c.color)
        }
    }

    @Test fun everyColorGoesThroughTheModelUnchanged() {
        val c = CustomAccent.Hsl()
        for (r in 0..255 step 5) for (g in 0..255 step 3) for (b in 0..255 step 7) {
            val rgb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            c.set(rgb); assertEquals(CustomAccent.format(rgb), CustomAccent.format(c.color))
        }
    }

    @Test fun colorWords() {
        assertEquals(0, CustomAccent.hueWord(0f)); assertEquals(0, CustomAccent.hueWord(355f)); assertEquals(7, CustomAccent.hueWord(210f))
        assertEquals(10, CustomAccent.hueWord(330f)); assertEquals(1, CustomAccent.hueWord(30f))
    }
}
