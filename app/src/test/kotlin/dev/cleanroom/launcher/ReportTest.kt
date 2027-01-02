package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.CalendarChoices
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.data.WeatherApp
import dev.cleanroom.launcher.data.WeatherPlace
import dev.cleanroom.launcher.data.WeatherTapMode
import dev.cleanroom.launcher.dot.DotAction
import dev.cleanroom.launcher.dot.Gesture
import dev.cleanroom.launcher.icons.IconSettings
import dev.cleanroom.launcher.report.CrashText
import dev.cleanroom.launcher.report.Missing
import dev.cleanroom.launcher.report.Report
import dev.cleanroom.launcher.report.ReportAddress
import dev.cleanroom.launcher.report.ReportFacts
import dev.cleanroom.launcher.report.ReportKind
import dev.cleanroom.launcher.report.ReportPart
import dev.cleanroom.launcher.report.ReportSettings
import dev.cleanroom.launcher.settings.SettingsTable
import dev.cleanroom.launcher.theme.Themes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URLDecoder

/** Task 035: the report, its address, the stored crash and the forms on GitHub. */
class ReportTest {
    private val repo = File(".").absoluteFile.let { d -> generateSequence(d) { it.parentFile }.first { File(it, "docs/DECISIONS.md").isFile } }
    private val base = "https://github.com/example/project/issues/new"
    private val smile = "\uD83D\uDE00"

    private fun fields(url: String): Map<String, String> = url.substringAfter('?').split('&').associate { f -> f.substringBefore('=') to URLDecoder.decode(f.substringAfter('='), "UTF-8") }

    // ------------------------------------------------------------------ C2's tables

    @Test fun lengthOfEachCharacter() {
        for ((s, enc, one, two) in listOf(listOf("a", "a", 1, 1), listOf(" ", "%20", 3, 5), listOf("\n", "%0A", 3, 5), listOf("&", "%26", 3, 5), listOf("é", "%C3%A9", 6, 10),
            listOf("ש", "%D7%A9", 6, 10), listOf("中", "%E4%B8%AD", 9, 15), listOf(smile, "%F0%9F%98%80", 12, 20))) {
            val e = ReportAddress.encode(s as String)
            assertEquals(enc, e); assertEquals(one, e.length); assertEquals(two, ReportAddress.twice(e))
        }
    }

    @Test fun wholeAddresses() {
        fun url(words: String) = "$base?template=problem.yml&title=T&what=${ReportAddress.encode(words)}&details=D"
        for ((c, n, one, two) in listOf(listOf("", 0, 90, 120), listOf("a", 4910, 5000, 5030), listOf("ש", 588, 3618, 6000), listOf("中", 392, 3618, 6000), listOf(smile, 294, 3618, 6000))) {
            val u = url((c as String).repeat(n as Int))
            assertEquals(one, u.length); assertEquals(two, ReportAddress.twice(u)); assertTrue(ReportAddress.fits(u))
            assertEquals("GitHub's own encoding", two, ReportAddress.encode(u).length)
            if (n > 0) assertFalse(ReportAddress.fits(url(c.repeat(n + 1))))
        }
    }

    @Test fun onlyAProjectOnGitHub() {
        assertEquals(base, ReportAddress.base("https://github.com/example/project"))
        assertEquals(base, ReportAddress.base("https://github.com/example/project/"))
        for (bad in listOf("", "https://example.org/weir", "http://github.com/example/project", "https://github.com/example", "https://github.com/example/project/wiki", "https://github.com.evil.org/example/project",
            "https://github.com/example/project?x=1", "https://gist.github.com/example/project")) assertNull(bad, ReportAddress.base(bad))
    }

    // ------------------------------------------------------------------ the address

    private val some = ReportFacts(listOf("Weir 0.10.0 (19), debug"), listOf("Android 14 (API level 34)", "Maker & Model #1"), listOf("Theme: Night, dark", "Clock size: 120%"), listOf("Default home app: yes"), listOf("2027-01-02, Weir 0.10.0 (19), main thread", "a.B", "  at a.B.c(B.kt:1)"))

    @Test fun comesApartAgain() {
        for (words in listOf("a & b # c % d + e = f ? \"g\" 'h' / \\", "line 1\nline 2\n\n  line 4", "שלום, זה לא עובד", "中文 说明", "$smile e\u0301 \uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", "100%25 %0A")) for (kind in ReportKind.entries) {
            val a = ReportAddress.make(base, kind, words, some)
            val f = fields(a.url)
            assertTrue(a.url.startsWith("$base?")); assertTrue(a.url.all { it.code in 33..126 })
            assertEquals(kind.template, f["template"]); assertEquals(words, f["what"]); assertEquals(Report.title(words), f["title"]); assertEquals(emptySet<Missing>(), a.missing)
            val shown = Report.text(kind, words, some)
            for (k in listOf("what", "details", "crash")) f[k]?.let { assertTrue("$k is shown", it in shown) }
            assertEquals(kind == ReportKind.PROBLEM, "crash" in f)
            if (kind == ReportKind.IDEA) assertTrue(f.getValue("details").endsWith("  at a.B.c(B.kt:1)"))
        }
    }

    @Test fun namesAreTheFormsIds() {
        for (kind in ReportKind.entries) {
            val form = File(repo, ".github/ISSUE_TEMPLATE/${kind.template}").readText()
            val ids = Regex("(?m)^ {4}id: (\\w+)$").findAll(form).map { it.groupValues[1] }.toSet()
            val names = fields(ReportAddress.make(base, kind, "words", some).url).keys - setOf("template", "title")
            assertEquals(kind.template, if (kind == ReportKind.PROBLEM) setOf("what", "details", "crash") else setOf("what", "details"), names)
            assertTrue("$names in $ids", ids.containsAll(names))
        }
        assertEquals("blank_issues_enabled: false", File(repo, ".github/ISSUE_TEMPLATE/config.yml").readText().trim())
    }

    private val settings = listOf("Theme: Paper, dark") + List(70) { "A setting with a name $it: its value $it" }
    private val crash = List(100) { "  at dev.cleanroom.launcher.some.Place$it.method$it(Place$it.kt:$it)" }
    private val full = ReportFacts(listOf("Weir 0.10.0 (19), release"), some.phone, settings, List(8) { "Access $it" }, crash)

    @Test fun shortensInOrder() {
        // Little too long: only the crash loses lines; then the settings, then all of the crash, and the words last.
        fun made(words: String, kind: ReportKind = ReportKind.PROBLEM) = ReportAddress.make(base, kind, words, full)
        val seen = ArrayList<Set<Missing>>()
        for (n in listOf(0, 200, 800, 1500, 2500, 4000, 6000)) for (kind in ReportKind.entries) {
            val words = "word ".repeat(n / 5)
            val a = made(words, kind); val f = fields(a.url)
            assertTrue("$n fits", ReportAddress.fits(a.url))
            val details = f.getValue("details").lines()
            assertEquals(ReportAddress.SHORTENED, details[0])
            assertTrue("version and phone stay", details.containsAll(full.version + full.phone))
            val lines = f["crash"]?.lines() ?: details.filter { it.startsWith("  at") }
            val left = details.count { it in settings }
            if (left < settings.size) assertTrue("the crash keeps its first 12 until the settings are gone", lines.size <= 12)
            if (lines.size < 12) assertEquals(0, left)
            if (details.count { it.startsWith("Access ") && it != "Access that is on" } < 8) assertEquals(0, lines.size)
            if (Missing.WORDS in a.missing) { assertTrue(Missing.ACCESS in a.gone); assertTrue(words.startsWith(f.getValue("what"))); assertTrue(f.getValue("what").endsWith("word")) }
            if (kind == ReportKind.PROBLEM) seen += a.missing
        }
        assertEquals(setOf(Missing.CRASH, Missing.SETTINGS, Missing.ACCESS, Missing.WORDS), seen.last())
    }

    @Test fun onlyAsFarAsNeeded() {
        val a = ReportAddress.make(base, ReportKind.PROBLEM, "x", ReportFacts(full.version, full.phone, crash = crash))
        val kept = fields(a.url).getValue("crash").lines().size
        assertEquals(setOf(Missing.CRASH), a.missing)
        assertFalse(ReportAddress.fits(a.url + ReportAddress.encode("\n" + crash[kept])))
    }

    @Test fun longestWordsInFourScripts() {
        for (words in listOf(smile.repeat(1500), "\uD83D\uDC4D\uD83C\uDFFD".repeat(1500), "letters in words ".repeat(89).take(1500), "a".repeat(1500), "אבגד הוזח ".repeat(150), "ש".repeat(1500), "中".repeat(1500), "e\u0301".repeat(1500))) for (kind in ReportKind.entries) {
            val a = ReportAddress.make(base, kind, words, full); val f = fields(a.url)
            assertTrue(ReportAddress.fits(a.url))
            val what = f.getValue("what"); val title = f.getValue("title")
            assertTrue(what.isNotEmpty() && words.startsWith(what))
            assertTrue("no half character", what.length in Report.ends(words).toSet() + words.length || words[what.length].isWhitespace())
            assertFalse('\uFFFD' in what + title); assertTrue(Report.count(title) <= 60)
            assertTrue(Report.text(kind, words, full).contains(words) && crash.all { it in Report.text(kind, words, full) })
        }
    }

    // ------------------------------------------------------------------ the text

    @Test fun titles() {
        assertEquals("", Report.title(" \n\n "))
        assertEquals("Hello there", Report.title("\n  \n Hello there \nmore"))
        assertEquals("a".repeat(60), Report.title("a".repeat(80)))
        assertEquals("The clock on my Home is too small to read when the phone is", Report.title("The clock on my Home is too small to read when the phone is charging at night"))
        assertEquals(smile.repeat(60), Report.title(smile.repeat(61)))
        assertEquals(60, Report.count(Report.title("x ".repeat(30) + "yes")) + 1)
    }

    @Test fun countsAsTheUserSees() {
        assertEquals(1, Report.count(smile)); assertEquals(1, Report.count("e\u0301")); assertEquals(3, Report.count("aéb")); assertEquals(0, Report.count(""))
        assertTrue(Report.hasWords("中")); assertTrue(Report.hasWords("… 1")); assertFalse(Report.hasWords("$smile … \n"))
        assertEquals("a\nb\nc\uFFFDd", Report.clean("a\r\nb\rc\uD83Dd"))
    }

    @Test fun eachPartOnAndOff() {
        for (kind in ReportKind.entries) for (bits in 0..15) {
            val on = ReportPart.entries.filter { bits shr it.ordinal and 1 == 1 }.toSet()
            val s = Report.text(kind, "my words", some.only(on))
            assertTrue(s.startsWith(kind.heading + "\n\nmy words\n\n" + some.version[0]))
            assertEquals(ReportPart.PHONE in on, "Phone and screen" in s && some.phone.all { it in s }); assertEquals(ReportPart.SETTINGS in on, "Clock size" in s)
            assertEquals(ReportPart.ACCESS in on, "Default home app" in s); assertEquals(ReportPart.CRASH in on, "a.B.c" in s)
            val f = fields(ReportAddress.make(base, kind, "my words", some.only(on)).url)
            assertEquals(ReportPart.CRASH in on && kind == ReportKind.PROBLEM, "crash" in f)
            for ((k, v) in f) if (k != "template") assertTrue("$k is shown", v in s)
        }
    }

    // ------------------------------------------------------------------ settings

    private fun now(s: Settings, i: IconSettings = IconSettings(), g: Map<Gesture, DotAction> = emptyMap(), wallpaper: String? = null) =
        ReportSettings.Now(s, i, g, null, wallpaper, Themes.byId(s.themeId, true)) { "<$it>" }

    @Test fun everySettingHasAMark() {
        assertEquals("a setting without a mark, or a mark without a setting", SettingsTable.ALL.map { it.id }.toSet(), ReportSettings.ALL.keys)
        assertEquals(emptyList<String>(), ReportSettings.changed(now(Settings())))
    }

    @Test fun nothingPrivate() {
        val m = "Marker"
        val s = Settings(weatherOn = true, weatherPlace = WeatherPlace("$m town", 12.345678, 98.765432), devicePlace = 11.111111 to 22.222222, weatherTap = WeatherTapMode.APP, weatherApp = WeatherApp(0, "$m.app/$m.Main", "$m app"),
            calendars = CalendarChoices(mapOf(987654L to false)), topContent = TopContent.WIDGET, topWidgetProvider = "$m.widget/$m.Widget", topWidgetId = 424242, lightFrom = 401, darkFrom = 1201)
        val g = mapOf<Gesture, DotAction>(Gesture.TAP to DotAction.App("$m.app/$m.Main", 0), Gesture.LONG_PRESS to DotAction.Shortcut("$m.app", "$m-contact", 0), Gesture.SWIPE_UP to DotAction.Builtin(DotAction.Builtin.CAMERA))
        val lines = ReportSettings.changed(now(s, IconSettings(pack = "$m.pack"), g, ReportSettings.photo()))
        val all = lines.joinToString("\n")
        for (bad in listOf(m, "12.3", "98.7", "11.1", "987654", "424242", "401", "1201", "6:41")) assertFalse("$bad in\n$all", bad in all)
        for (good in listOf("an icon pack", "a widget", "an app", "a shortcut", "a place", "own photo", "changed")) assertTrue("$good in\n$all", good in all)
    }

    // ------------------------------------------------------------------ the crash

    private fun error(n: Int): Throwable = if (n == 0) IllegalArgumentException("Marker secret") else IllegalStateException("Marker $n", error(n - 1))

    @Test fun aCrashWithoutItsMessages() {
        val text = CrashText.make(error(7), 1_700_000_000_000, "2027-01-02", "0.10.0 (19)", true)
        assertFalse("Marker" in text); assertTrue(text.length <= CrashText.MAX_BYTES)
        val c = CrashText.read(text)!!
        assertEquals(1_700_000_000_000, c.at)
        assertEquals("2027-01-02, Weir 0.10.0 (19), main thread", c.lines[0]); assertEquals("java.lang.IllegalStateException", c.lines[1])
        assertEquals(4, c.lines.count { it.startsWith("Caused by: java.lang.IllegalStateException") })
        assertTrue(c.lines[2].matches(Regex("  at dev\\.cleanroom\\.launcher\\.ReportTest\\.\\w+\\(ReportTest\\.kt:\\d+\\)")))
    }

    @Test fun tooLongLosesTheLastCauseFirst() {
        fun long(n: Int, cause: Throwable?) = RuntimeException("m", cause).apply { stackTrace = Array(40) { StackTraceElement("some.Class$n" + "x".repeat(80), "method$it", "File.kt", it) } }
        val c = CrashText.read(CrashText.make(long(0, long(1, long(2, long(3, null)))), 5, "d", "v", false))!!
        assertTrue(c.lines.any { "Class1" in it }); assertTrue(c.lines.none { "Class3" in it }); assertEquals(20, c.lines.count { "Class0" in it })
        val huge = RuntimeException().apply { stackTrace = Array(20) { StackTraceElement("c".repeat(900), "m".repeat(900), "f".repeat(900), it) } }
        val t = CrashText.make(huge, 5, "d", "v", false)
        assertTrue(t.length in 6000..CrashText.MAX_BYTES); assertNotNull(CrashText.read(t))
    }

    @Test fun oddNamesAndLoops() {
        val a = RuntimeException("a"); val b = RuntimeException("b", a); a.initCause(b)
        a.stackTrace = arrayOf(StackTraceElement("x.שם y@mail.org\n", "<init>", null, -1), StackTraceElement("a\$b", "n", "F.java", -2))
        val t = CrashText.make(a, 5, "d", "v", false)
        assertTrue("x.???y?mail.org?.<init>(unknown)" in t); assertTrue("a\$b.n(F.java)" in t); assertEquals(1, Regex("Caused by").findAll(t).count())
    }

    @Test fun halfWrittenIsNone() {
        val t = CrashText.make(error(3), 5, "d", "v", true)
        for (n in listOf(0, 1, 20, t.length / 2, t.length - 5, t.length - 1)) assertNull("$n", CrashText.read(t.take(n)))
        assertNull(CrashText.read(t.replaceFirst("weir", "other"))); assertNull(CrashText.read("weir-crash 1 x\na\nb\nend\n"))
    }

    /** T13: the project's own address is given at build time only. */
    @Test fun noRealAddressInTheRepository() {
        val files = File(repo, ".github").walk() + File(repo, "app/src").walk() + File(repo, "docs").walk().maxDepth(1) + File(repo, "tools").walk()
        val found = files.filter { it.isFile && it.extension in setOf("kt", "xml", "yml", "md", "kts", "py", "sh") }.flatMap { f -> Regex("github\\.com/([\\w-]+)/(?:weir|Weir)[\\w-]*").findAll(f.readText()).map { f.name + " " + it.value } }.toList()
        assertEquals(emptyList<String>(), found)
    }
}
