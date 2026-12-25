package dev.cleanroom.launcher

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Task 011 C2/C3/C4, read from the sources: no log line carries a label, a name, an address or an exception's message; every
 * receiver registered at run time is closed to other apps; a debug command is for the shell only.
 */
class SourceRulesTest {
    private val src = File(".").absoluteFile.let { if (File(it, "src/main").isDirectory) File(it, "src") else File(it, "app/src") }

    private fun sources(vararg sets: String) = sets.flatMap { set ->
        File(src, set).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }
    private val all get() = sources("main", "installer", "noinstaller", "release", "debug")

    /** Every call starting with [start] in [f], whole (to its closing parenthesis or brace), with its line number. */
    private fun calls(f: File, start: Regex): List<Pair<Int, String>> {
        val text = f.readLines().joinToString("\n") { l -> if (l.trimStart().startsWith("//") || l.trimStart().startsWith("*")) "" else l }
        return start.findAll(text).map { m ->
            var i = m.range.last
            val open = text[i]; val close = if (open == '(') ')' else '}'
            var depth = 0; var quoted = false
            while (i < text.length) {
                val c = text[i]
                if (c == '"' && text[i - 1] != '\\') quoted = !quoted
                if (!quoted && c == open) depth++
                if (!quoted && c == close && --depth == 0) break
                i++
            }
            (text.substring(0, m.range.first).count { it == '\n' } + 1) to text.substring(m.range.first, minOf(i + 1, text.length))
        }.toList()
    }

    private val logCall = Regex("""(\bLog\.(v|d|i|w|e|wtf|println)\(|\bDebugAids\.log\([^()]*\) \{|\bdbg \{|\bsay\(|\bprintln\()""")
    /** What must not be written into a log line: these values of a variable or property. */
    private val private = Regex("""(\.|\$\{?)(label|name|title|text|query|url|uri|address|message|localizedMessage|stackTrace|lat|lon|latitude|longitude|place)\b(?!\()""", RegexOption.IGNORE_CASE)
    /** `$e`, `+ e` or `, e)`: a throwable written or handed over whole, its message with it. */
    private val whole = Regex("""(\$\{?(e|t|ex|err|error|exception)\b(?![.\w])|[,+]\s*(e|t|ex|err|exception)\s*\)$)""")

    /** Files whose "name" is one of the launcher's own things (a trace step, a theme, a plate). */
    private val ownNames = setOf("Perf.kt", "CompanionSheet.kt", "ParallaxDebugReceiver.kt", "LookDebugReceiver.kt")

    @Test fun noLogLineCarriesALabelAnAddressOrAFailuresMessage() {
        val found = ArrayList<String>()
        for (f in all) for ((line, call) in calls(f, logCall)) {
            if (whole.containsMatchIn(call)) found += "${f.name}:$line: a whole failure: $call"
            if (f.name !in ownNames && private.containsMatchIn(call)) found += "${f.name}:$line: $call"
        }
        if (found.isNotEmpty()) fail("Task 011 C3, ${found.size}:\n" + found.joinToString("\n"))
    }

    @Test fun theRulesCatchWhatTheyAreFor() {
        for (bad in listOf("Log.i(T, \"x \" + row.text)", "Log.i(T, \"request \$url\")", "Log.w(T, \"no: \${e.message}\")", "Log.w(T, \"no: \$e\")", "Log.w(T, \"no\", e)", "Log.i(T, \"\${app.label}\")"))
            assertTrue(bad, private.containsMatchIn(bad) || whole.containsMatchIn(bad))
        for (good in listOf("Log.w(T, \"no: \${e.javaClass.simpleName}\")", "Log.i(T, \"request to \${LogSafe.host(u)}\")", "Log.d(T, \"published \${list.size} previews\")"))
            assertTrue(good, !private.containsMatchIn(good) && !whole.containsMatchIn(good))
    }

    @Test fun everyReceiverRegisteredAtRunTimeIsClosedToOtherApps() {
        val found = ArrayList<String>()
        for (f in all) for ((line, call) in calls(f, Regex("""\bregisterReceiver\("""))) {
            val closed = "RECEIVER_NOT_EXPORTED" in call ||
                (f.invariantSeparatorsPath.contains("/src/debug/") && "Manifest.permission.DUMP" in call) // the shell only
            if (!closed) found += "${f.name}:$line: $call"
        }
        if (found.isNotEmpty()) fail("Task 011 C2:\n" + found.joinToString("\n"))
    }

    @Test fun everyExportedDebugReceiverIsForTheShellOnly() {
        val manifest = File(src, "debug/AndroidManifest.xml").readText()
        for (r in Regex("(?s)<receiver\\b.*?>").findAll(manifest)) assertTrue(r.value, "android.permission.DUMP" in r.value)
    }

    @Test fun releaseSourcesRegisterNoDebugCommand() {
        for (f in sources("main", "installer", "release")) assertTrue(f.name, !f.readText().contains(Regex("\"dev\\.cleanroom\\.launcher\\.DEBUG_")))
    }
}

/** Task 011 C4: the license texts that must travel with the app are among its assets. */
class LicenseAssetsTest {
    private val assets = File(".").absoluteFile.let { if (File(it, "src/main").isDirectory) File(it, "src/main/assets") else File(it, "app/src/main/assets") }

    @Test fun everyFontTheColorLibraryAndTheSettingsIndexShipTheirLicense() {
        val texts = listOf("fonts/inter_LICENSE.txt", "fonts/dm_sans_OFL.txt", "fonts/atkinson_OFL.txt", "fonts/quicksand_OFL.txt", "fonts/nunito_OFL.txt",
            "licenses/material_color_utilities_LICENSE.txt", "settings_index/LICENSE")
        for (t in texts) assertTrue(t, File(assets, t).isFile && File(assets, t).length() > 1000)
        // A new font needs its license added above.
        val fonts = File(assets, "fonts").listFiles().orEmpty().filter { it.extension == "ttf" }.map { it.name }.toSet()
        assertTrue(fonts.toString(), fonts == setOf("inter_var.ttf", "dm_sans_var.ttf", "atkinson_regular.ttf", "atkinson_bold.ttf", "Quicksand[wght].ttf", "Nunito[wght].ttf"))
    }
}
