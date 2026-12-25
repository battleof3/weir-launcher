package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.text.LabelNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Task 011 A1, B4: the favorites kept for the next start's first frame; a damaged file only means the platform is asked. */
class HomeSnapshotTest {
    private val norm = LabelNormalizer(null)
    private fun entry(i: Int, label: String) = AppEntry(EntryKey("p$i/p$i.Main", i % 2L), "p$i", label, i % 2 == 1, 1000L + i, i == 3, i != 2, norm.normalize(label), i - 1)
    private val entries = listOf(entry(1, "Ünïcode"), entry(2, ""), entry(3, "שלום"), entry(4, "a\tb\nc"))
    private val saved = HomeSnapshot.Saved(entries.mapTo(LinkedHashSet()) { it.key } + EntryKey("gone/gone.Main", 0), entries, entries.associate { it.key to "stamp ${it.key.id}" })

    private fun same(a: HomeSnapshot.Saved, b: HomeSnapshot.Saved) {
        assertEquals(a.known, b.known); assertEquals(a.stamps, b.stamps); assertEquals(a.entries.map { it.key }, b.entries.map { it.key })
        for ((x, y) in a.entries.zip(b.entries)) {
            assert(x.sameContent(y)); assertEquals(x.firstInstallTime, y.firstInstallTime); assertEquals(x.packageName, y.packageName)
            assertEquals(x.norm.sortKey, y.norm.sortKey); assertEquals(x.norm.wordStarts.toList(), y.norm.wordStarts.toList()); assertEquals(x.norm.indexLetter, y.norm.indexLetter)
        }
    }

    @Test fun `what was written is read back`() = same(saved, HomeSnapshot.decode(HomeSnapshot.encode(saved, "en-US"), "en-US")!!)

    @Test fun `another language does not use it`() = assertNull(HomeSnapshot.decode(HomeSnapshot.encode(saved, "en-US"), "iw-IL"))

    @Test fun `a file cut off anywhere is not used`() {
        val d = HomeSnapshot.encode(saved, "en-US")
        for (n in 0 until d.size) assertNull(HomeSnapshot.decode(d.copyOf(n), "en-US"))
    }

    @Test fun `random damage never throws`() {
        val d = HomeSnapshot.encode(saved, "en-US"); val r = Random(7)
        repeat(3000) { val c = d.copyOf(); repeat(1 + r.nextInt(4)) { c[r.nextInt(c.size)] = r.nextInt().toByte() }; HomeSnapshot.decode(c, "en-US") }
    }

    @Test fun `a label too long to store leaves no file behind`() {
        val f = File.createTempFile("home", ".bin"); val s = HomeSnapshot(f)
        s.write(saved, "en-US"); assertNotNull(HomeSnapshot(f).read("en-US"))
        val long = entry(5, "x".repeat(70_000))
        s.write(HomeSnapshot.Saved(setOf(long.key), listOf(long), emptyMap()), "en-US")
        assertNull(HomeSnapshot(f).read("en-US")); f.delete()
    }
}
