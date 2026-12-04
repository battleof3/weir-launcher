package dev.cleanroom.launcher.theme

import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Task 007 B2 / T9: no colour, font family or corner radius is spelled out outside the theme definitions. Runs with the unit
 * tests (`gradle testDebugUnitTest`, part of the full check), so the build fails when one is added.
 *
 * Theme definitions: the `theme` package, res/values/colors.xml and res/values/themes.xml (the window styles the platform
 * draws before any code runs; they hold Default's values). A line may opt out with a trailing `// theme-ok: <reason>`
 * (artwork colours, values that are not colours); every such exception is listed in docs/DECISIONS.md.
 */
class NoHardcodedLookTest {
    private val root = File(".").absoluteFile.let { if (File(it, "src/main").isDirectory) it else File(it, "app") }

    private val colour = listOf(
        Regex("""\b0x[0-9A-Fa-f]{8}\b"""),
        Regex("""\bColor\.(WHITE|BLACK|RED|GREEN|BLUE|YELLOW|CYAN|MAGENTA|GRAY|GREY|DKGRAY|LTGRAY)\b"""),
        Regex("""\bColor\.(rgb|argb|parseColor|valueOf|HSVToColor)\("""),
        Regex("""\bR\.color\."""),
        Regex("""\bandroid\.R\.color\.(?!transparent)"""),
    )
    private val font = listOf(
        Regex("""\bTypeface\.(create|createFromAsset|createFromFile|DEFAULT|DEFAULT_BOLD|SANS_SERIF|SERIF|MONOSPACE)\b"""),
        Regex(""""(sans-serif[a-z-]*|serif|monospace|cursive|casual)""""),
        Regex("""\bgetFont\("""),
    )
    private val radius = listOf(
        Regex("""\bcornerRadius\s*="""),
        Regex("""\bcornerRadii\s*="""),
        Regex("""\bsetCornerRadius\("""),
        Regex("""\bsetCornerRadii\("""),
        Regex("""\bsetRoundRect\("""),
        Regex("""\bdrawRoundRect\("""),
        Regex("""\bRoundRectShape\("""),
    )
    private val xml = listOf(
        Regex("""<solid\b"""), Regex("""<corners\b"""), Regex("""android:radius"""),
        Regex("""android:(textColor|background|tint|fontFamily|typeface|colorBackground|colorAccent)\s*=\s*"[#@?]"""),
        Regex("""android:(strokeColor|fillColor)\s*=\s*"#(?!(FF)?FFFFFF\b|00)"""),
    )

    /**
     * Files not moved onto the theme yet (task 007 work in progress). This list must be empty when the task is done; each
     * worker removes the files it moved.
     */
    private val pending = setOf<String>(
        "dev/cleanroom/launcher/HomeActivity.kt",
        "dev/cleanroom/launcher/SettingsActivity.kt",
        "dev/cleanroom/launcher/agenda/AgendaRepository.kt",
        "dev/cleanroom/launcher/agenda/AgendaSheet.kt",
        "dev/cleanroom/launcher/agenda/AgendaTopList.kt",
        "dev/cleanroom/launcher/dot/DotButton.kt",
        "dev/cleanroom/launcher/dot/DotEffects.kt",
        "dev/cleanroom/launcher/dot/DotIconChooser.kt",
        "dev/cleanroom/launcher/dot/DotMenuPanel.kt",
        "dev/cleanroom/launcher/dot/DotPicker.kt",
        "dev/cleanroom/launcher/dot/DotResolver.kt",
        "dev/cleanroom/launcher/dot/DotSnack.kt",
        "dev/cleanroom/launcher/media/MediaCard.kt",
        "dev/cleanroom/launcher/ui/AppRowView.kt",
        "dev/cleanroom/launcher/ui/HomeSnack.kt",
        "dev/cleanroom/launcher/ui/ListSkeleton.kt",
        "dev/cleanroom/launcher/ui/NotificationPanel.kt",
        "dev/cleanroom/launcher/ui/OptionsSheet.kt",
        "dev/cleanroom/launcher/ui/ReorderPanel.kt",
        "dev/cleanroom/launcher/ui/ScrubberView.kt",
        "dev/cleanroom/launcher/ui/SearchAdapter.kt",
        "dev/cleanroom/launcher/ui/SearchPanel.kt",
        "dev/cleanroom/launcher/ui/TickSeekBar.kt",
        "dev/cleanroom/launcher/ui/TopArea.kt",
        "dev/cleanroom/launcher/weather/PlaceSearch.kt",
        "dev/cleanroom/launcher/weather/WeatherBadge.kt",
        "dev/cleanroom/launcher/weather/WeatherSymbols.kt",
        "dev/cleanroom/launcher/weather/WeatherUi.kt"
    )

    fun scan(): List<String> {
        val out = ArrayList<String>()
        val kt = File(root, "src/main/kotlin")
        kt.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            val rel = f.relativeTo(kt).invariantSeparatorsPath
            if (rel.startsWith("dev/cleanroom/launcher/theme/") || rel in pending) return@forEach
            f.readLines().forEachIndexed { i, raw ->
                if (raw.contains("// theme-ok:")) return@forEachIndexed
                val line = raw.substringBefore("//").replace(Regex("\"[^\"]*\"")) { m -> if (font[1].matches(m.value)) m.value else "\"\"" }
                val kind = when {
                    colour.any { it.containsMatchIn(line) } -> "colour"
                    font.any { it.containsMatchIn(line) } -> "font"
                    radius.any { it.containsMatchIn(line) } -> "corner radius"
                    else -> null
                }
                if (kind != null) out += "$rel:${i + 1}: $kind: ${raw.trim()}"
            }
        }
        val res = File(root, "src/main/res")
        res.walkTopDown().filter { it.isFile && it.extension == "xml" }.forEach { f ->
            val rel = f.relativeTo(res).invariantSeparatorsPath
            if (rel == "values/colors.xml" || rel == "values/themes.xml") return@forEach
            // Vector icons are masks drawn in white and tinted from the theme where they are used; artwork (weather symbols,
            // the app icon, role icons) keeps its own colours (DECISIONS: exceptions).
            if (rel.startsWith("drawable") && (f.name.startsWith("ic_wx_") || f.name.startsWith("ic_role_") || f.name.startsWith("ic_launcher"))) return@forEach
            f.readLines().forEachIndexed { i, raw ->
                if (raw.contains("theme-ok:")) return@forEachIndexed
                if (xml.any { it.containsMatchIn(raw) }) out += "res/$rel:${i + 1}: ${raw.trim()}"
            }
        }
        return out
    }

    @Test fun noColourFontOrRadiusOutsideTheTheme() {
        val found = scan()
        if (found.isNotEmpty()) fail("Hard-coded look outside the theme (task 007 B2), ${found.size}:\n" + found.joinToString("\n"))
    }

    @Test fun exceptionsGiveAReason() {
        val kt = File(root, "src/main/kotlin")
        val bad = kt.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l ->
                val r = l.substringAfter("// theme-ok:", "").trim()
                if (l.contains("// theme-ok:") && r.split(' ').size < 2) "${f.name}:${i + 1}" else null
            }
        }.toList()
        if (bad.isNotEmpty()) fail("theme-ok without a reason: $bad")
    }
}
