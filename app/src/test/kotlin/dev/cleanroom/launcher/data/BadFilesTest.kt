package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.dot.FaceBytes
import dev.cleanroom.launcher.icons.AppFilter
import dev.cleanroom.launcher.icons.PackCatalog
import dev.cleanroom.launcher.icons.PackIndex
import dev.cleanroom.launcher.icons.PackVersion
import dev.cleanroom.launcher.list.cachedStripLetters
import dev.cleanroom.launcher.motion.Tilt
import dev.cleanroom.launcher.net.Http
import dev.cleanroom.launcher.normalizer
import dev.cleanroom.launcher.text.Clip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** Task 011 B4: damaged files, tables, sensor readings and over-long texts. */
class BadFilesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val garbage = ByteArray(4096) { (it * 31 + 7).toByte() }

    @Test fun longTextsAreCut() {
        assertEquals("abc", Clip.of("abc", 200))
        assertEquals(200, Clip.of("x".repeat(100_000), Clip.LABEL).length)
        assertEquals("ab", Clip.of("ab\uD83D\uDE00", 3)) // no half of a pair
        assertEquals(Clip.LABEL, normalizer.normalize(Clip.of("Ab ".repeat(5000), Clip.LABEL)).sortKey.length.coerceAtLeast(Clip.LABEL))
    }

    @Test fun workLines() {
        assertEquals(WorkLine(10, "a.b/.C", "Mail", true, 3), WorkLine.parse("10\ta.b/.C\tMail\t0\t1\t3"))
        assertEquals("a.b", WorkLine.parse("10\ta.b/.C\t \t0\t0")!!.label)
        assertEquals(Clip.LABEL, WorkLine.parse("10\ta.b/.C\t${"m".repeat(9000)}\t0\t0\tx")!!.label.length)
        for (bad in listOf("", "x", "10\ta.b/.C", "ten\ta.b/.C\tMail\t0\t1", "10\tnoslash\tMail\t0\t1", "10\t/x\tMail\t0\t1", "10\ta/\tMail\t0\t1"))
            assertNull(bad, WorkLine.parse(bad))
    }

    @Test fun stripLetters() {
        assertEquals(listOf("#", "A", "Z"), cachedStripLetters("#AZ\n"))
        assertEquals(listOf("B"), cachedStripLetters("B".repeat(100_000) + " \u0000é7"))
        assertEquals(emptyList<String>(), cachedStripLetters(String(garbage.copyOf(64).map { 0.toByte() }.toByteArray())))
    }

    @Test fun labelCacheWithDamagedLines() {
        val f = tmp.newFile()
        f.writeText("h\n" + listOf(
            "a/x\ts\tAlpha\talpha\talpha\talpha\t0\tA", "b/x\ts\tBeta\tbeta\tbeta\tbeta\t99\tB", "c/x\ts\tCee\tcee\tcee\tcee\tq\tC",
            "d/x\ts\tDee\tdee\tdee\tdee\t0\t!", "e/x\ts\t \t", "f/x\ts\t${"l".repeat(5000)}", "junk", "",
        ).joinToString("\n"))
        val c = LabelCache(f, "h").apply { load() }
        assertNotNull(c.get("a/x", "s")!!.norm)
        for (k in listOf("b/x", "c/x", "d/x")) assertNull(k, c.get(k, "s")!!.norm)
        assertNull(c.get("e/x", "s")); assertNull(c.get("f/x", "s"))
        f.writeBytes(garbage)
        assertNull(LabelCache(f, "h").apply { load() }.get("a/x", "s"))
        assertNull(LabelCache(tmp.newFolder(), "h").apply { load() }.get("a/x", "s"))
    }

    @Test fun installTimesAndChosenIconsFromGarbage() {
        val f = tmp.newFile().apply { writeBytes(garbage) }
        val t = InstallTimes(f)
        assertEquals(0L, t.timeFor(10, "a.b", 5, false))
        t.profiles()
        f.writeText("x|y\tz\n10|a.b\t77\n\t\t\n10|c\t9999999999999999999999\n")
        assertEquals(77L, InstallTimes(f).timeFor(10, "a.b", 5, false))
        assertEquals(0L, InstallTimes(tmp.newFolder()).timeFor(10, "a.b", 5, false))
        val picks = dev.cleanroom.launcher.icons.ChosenIconStore(f.apply { writeBytes(garbage) }).apply { load() }
        assertTrue(picks.picks.isEmpty())
    }

    @Test fun aSavedFaceWithAnImpossibleLength() {
        fun read(n: Int) = FaceBytes.read(DataInputStream(ByteArrayInputStream(ByteArray(8))), n, 8)
        assertEquals(4, read(4).size)
        for (n in listOf(-1, Int.MIN_VALUE, Int.MAX_VALUE, 9)) try { read(n); throw AssertionError("$n") } catch (e: IOException) { }
    }

    private val tmpDir by lazy { tmp.newFolder("files").also { File(it, "iconpacks").mkdirs() } }
    private fun index(name: String, write: DataOutputStream.() -> Unit) = DataOutputStream(File(tmpDir, "iconpacks/$name").outputStream()).use { it.write() }
    private fun DataOutputStream.head(stamp: String = "1.1") { writeInt(0x57495058); writeInt(1); writeUTF(stamp) }

    @Test fun damagedPackIndexAndSelection() {
        val c = FakeContext(files = tmpDir)
        File(tmpDir, "iconpacks/p.idx").writeBytes(garbage)
        assertNull(PackIndex.storedProfile(c, "p", PackVersion(1, 1)))
        assertNull(PackIndex.scan(c, "p", setOf("a/b")))
        // A head that looks right over a cut body: the index is thrown away, so the pack is read again.
        index("p.idx") { head(); writeUTF("LIGHT;false;false;9"); writeInt(9); writeUTF("a/b"); writeByte(0) }
        assertNotNull(PackIndex.storedProfile(c, "p", PackVersion(1, 1)))
        assertNull(PackIndex.scan(c, "p", setOf("a/b")))
        assertTrue(!File(tmpDir, "iconpacks/p.idx").exists())
        index("p.idx") { head(); writeUTF("PURPLE;false;false;x"); writeInt(-4) }
        assertNull(PackIndex.storedProfile(c, "p", PackVersion(1, 1)))
        for (count in listOf<Int>(-1, 100)) {
            index("p.sel") { head(); writeInt(1); writeUTF("a/b"); writeByte(count) }
            assertNull(PackIndex.readSelection(c, "p", "1.1"))
        }
    }

    /** A parser over start tags; fails where a cut-off or malformed file would. */
    private fun parser(tags: List<Pair<String, Map<String, String>>>, cutOff: Boolean = false): XmlPullParser {
        var i = -1
        return java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(XmlPullParser::class.java)) { _, m, args ->
            when (m.name) {
                "getEventType" -> XmlPullParser.START_DOCUMENT
                "next" -> { i++; if (i < tags.size) XmlPullParser.START_TAG else if (cutOff) throw IOException("cut off") else XmlPullParser.END_DOCUMENT }
                "getName" -> tags[i].first
                "getAttributeValue" -> tags[i].second[args!![1]]
                else -> null
            }
        } as XmlPullParser
    }

    @Test fun appfilterRowsThatCannotBeUsed() {
        fun item(comp: String, d: String) = "item" to mapOf("component" to comp, "drawable" to d)
        val rows = ArrayList<String>()
        val n = AppFilter.parse(parser(listOf(item("ComponentInfo{a/b}", "ok"), item("ComponentInfo{a/${"c".repeat(70_000)}}", "ok"),
            item("ComponentInfo{a/b}", "x".repeat(70_000)), item("nonsense", "ok"), "item" to emptyMap(), "deep" to emptyMap()))) { c, _, _ -> rows.add(c) }
        assertEquals(1, n); assertEquals(listOf("a/b"), rows)
        var count = 0
        AppFilter.parse(parser(List(AppFilter.MAX_ROWS + 50) { item("ComponentInfo{a/b}", "ok") })) { _, _, _ -> count++ }
        assertEquals(AppFilter.MAX_ROWS, count)
        try { AppFilter.parse(parser(listOf(item("ComponentInfo{a/b}", "ok")), cutOff = true)) { _, _, _ -> }; throw AssertionError() } catch (e: IOException) { }
    }

    @Test fun catalogWithHugeHeadingsAndNumbers() {
        val s = PackCatalog.parse(parser(listOf("category" to mapOf("title" to "t".repeat(100_000))) +
            List(AppFilter.MAX_ROWS + 10) { "item" to mapOf("drawable" to "d$it") } + ("item" to mapOf("drawable" to "../x"))))
        assertEquals(Clip.LABEL, s.single().title!!.length)
        assertEquals(AppFilter.MAX_ROWS, s.single().icons.size)
    }

    @Test fun tiltReadings() {
        assertNotNull(Tilt.quaternion(floatArrayOf(0f, 0f, 0f)))
        assertNotNull(Tilt.quaternion(floatArrayOf(0f, 0f, 0f, 1f, 0.1f)))
        for (bad in listOf(floatArrayOf(), floatArrayOf(1f, 0f), floatArrayOf(Float.NaN, 0f, 0f), floatArrayOf(0f, Float.POSITIVE_INFINITY, 0f, 1f),
            floatArrayOf(0f, 0f, 0f, 0f), floatArrayOf(9f, 9f, 9f))) assertNull(bad.joinToString(), Tilt.quaternion(bad))
    }

    @Test fun aHugeAnswerIsRefused() {
        assertEquals(10, Http.readLimited(ByteArrayInputStream(ByteArray(10)), 10).size)
        try { Http.readLimited(ByteArrayInputStream(ByteArray(11)), 10); throw AssertionError() } catch (e: IOException) { }
    }

    @Test fun tablesOfALaterOrDamagedDatabase() {
        val spec = TableSpec("t", "", listOf("a", "b"), listOf("a"))
        fun col(n: String, notNull: Boolean = false, def: Boolean = false, key: Boolean = false) = ColumnInfo(n, notNull, def, key)
        val a = col("a", key = true)
        assertTrue(tableFits(listOf(a, col("b")), spec))
        assertTrue(tableFits(listOf(a, col("b"), col("c"), col("d", notNull = true, def = true)), spec))
        assertTrue(!tableFits(listOf(a), spec))
        assertTrue(!tableFits(listOf(a, col("b"), col("c", notNull = true)), spec))
        assertTrue(!tableFits(listOf(col("a"), col("b")), spec))
    }
}
