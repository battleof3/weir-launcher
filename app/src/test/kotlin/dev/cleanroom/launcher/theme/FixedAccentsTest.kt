package dev.cleanroom.launcher.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Answer 024: a fixed accent is adjusted only where it misses a limit. `fixed-accents-c685b8a.tsv` holds a digest of every value of each theme
 * as that build drew it, `fixed-accents-adjusted.tsv` what is drawn differently now; the second one is the table in STATUS.
 */
class FixedAccentsTest {
    /** Other tests leave results of their own in the memo. */
    @Before fun nothingKept() = ColorMemo.clear()

    private val specs get() = Themes.ALL.filter { !it.debugOnly && it.accentRule == AccentRule.FOLLOWS }
    private fun variants(s: ThemeSpec) = s.only?.let { listOf(it) } ?: listOf(false, true)
    private fun name(s: ThemeSpec, dark: Boolean, id: String) = "${s.id}\t${if (dark) "dark" else "light"}\t$id"
    private fun lines(f: String) = javaClass.classLoader!!.getResourceAsStream(f)!!.reader().readLines().filter { it.isNotEmpty() }

    private fun lowest(c: Int, grounds: List<Int>) = grounds.minOf { Contrast.ratio(c, it) }

    @Test fun everythingElseIsAsBefore() {
        val before = lines("fixed-accents-c685b8a.tsv").associate { it.substringBeforeLast('\t') to it.substringAfterLast('\t') }
        val adjusted = lines("fixed-accents-adjusted.tsv").map { it.split('\t').take(3).joinToString("\t") }.toSet()
        var same = 0
        for (s in specs) for (dark in variants(s)) for (a in Accents.ALL) {
            val n = name(s, dark, a.id)
            assertEquals("$n without the checks", before[n], ThemeValues.digest(s.resolve(dark, null, a.color)))
            val now = ThemeValues.digest(s.resolve(dark, null, a.color, checked = true))
            if (n in adjusted) assertFalse(n, before[n] == now) else { assertEquals(n, before[n], now); same++ }
        }
        assertEquals(before.size, same + adjusted.size)
    }

    @Test fun whatIsDrawnDifferently() {
        val out = ArrayList<String>()
        for (s in specs) for (dark in variants(s)) for (a in Accents.ALL) {
            val old = s.resolve(dark, null, a.color); val new = s.resolve(dark, null, a.color, checked = true)
            val mark = if (old.markAccent == new.markAccent) "\t" else {
                val g = PickedAccent.markGrounds(old)
                "%s %.2f\t%s %.2f".format(CustomAccent.format(old.markAccent), lowest(old.markAccent, g), CustomAccent.format(new.markAccent), lowest(new.markAccent, g))
            }
            fun tile(t: Theme) = "%.1f%% %.2f".format((t.colors.tileSelected ushr 24) * 100 / 255f, PickedAccent.tileContrast(t.colors, t.colors.tileSelected))
            val tile = if (old.colors.tileSelected == new.colors.tileSelected) "\t" else "${tile(old)}\t${tile(new)}"
            if (mark != "\t" || tile != "\t") out += "${name(s, dark, a.id)}\t$mark\t$tile"
        }
        File("build/fixed-accents-adjusted.tsv").writeText(out.joinToString("\n", postfix = "\n"))
        assertEquals(lines("fixed-accents-adjusted.tsv").joinToString("\n"), out.joinToString("\n"))
    }

    @Test fun onlyChosenColorsAreChecked() {
        for (a in Accents.ALL) assertTrue(PickedAccent.appliesTo(a.id))
        assertTrue(PickedAccent.appliesTo(CustomAccent.ID))
        for (id in listOf("", "no such color") + (0..2).map { WallpaperAccent.id(it) }) assertFalse(PickedAccent.appliesTo(id))
    }
}
