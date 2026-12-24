package dev.cleanroom.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Task 004 C1: every user-visible text of the base resources is US English. Scans res/values xml files, the search titles and
 * keywords (curated pages, generated settings index) and the string literals of the Kotlin sources for British spellings.
 * values-en-rGB is the intended British variant and is not scanned.
 */
class SpellingTest {
    private val module: File = listOf(File("."), File("app")).first { File(it, "src/main").isDirectory }

    /** Matches a lower-case word that is a British spelling; null when fine. */
    private val patterns = listOf(
        Regex("\\w*(is(ation|ations|e|es|ed|ing|er|ers))"),
        Regex("\\w*(colo|favo|behavio|neighbo|hono|humo|labo|flavo|harbo|rumo|vapo|odo|armo|savo|endeavo)ur\\w*"),
        Regex("\\w*(cent|met|lit|theat|fib|calib|lust)res?"),
        Regex("\\w*(catalog|analog)ue\\w*"),
        Regex("\\w*(paral|anal|catal)yse[sd]?|\\w*(paral|anal|catal)ysing"),
        Regex("grey\\w*|licen[cs]e[sd]?|defence\\w*|offence\\w*|pretence|programme\\w*|tyres?|aluminium|ageing|judgement\\w*"),
        Regex("whilst|mum|storey\\w*|sceptic\\w*|cheque\\w*|kerb\\w*|pyjamas|anticlockwise|learnt|spelt|enrol|fulfil|skilful|wilful|practise[sd]?"),
        Regex("cancell\\w*|travell\\w*|labell\\w*|modell\\w*|signall\\w*|fuell\\w*|levell\\w*|counsell\\w*"),
    )

    /** Legitimate words that end like British spellings. */
    private val allowBase = setOf(
        "advertis", "advis", "apprais", "aris", "compris", "compromis", "concis", "demis", "despis", "devis", "disguis",
        "enterpris", "exercis", "expertis", "franchis", "improvis", "merchandis", "nois", "otherwis", "paradis", "pois",
        "prais", "precis", "premis", "promis", "rais", "revis", "ris", "supervis", "surpris", "televis", "wis", "likewis",
        "clockwis", "treatis", "chastis", "incis", "excis", "cruis", "bruis", "guis", "vis", "anis", "valis", "rehears",
        "licens",
    )
    private val allowWords = setOf("license", "licensed", "licenses", "licensing", "meter", "meters", "center", "centered", "mumble", "sunrise")

    /** Words kept on purpose in search keywords so both spellings find a page. */
    private val searchAliases = setOf("colour", "colours", "aeroplane", "optimisation", "grey")

    private fun isAllowed(w: String): Boolean {
        if (w in allowWords) return true
        for (b in allowBase) {
            if (w.startsWith(b) && w.removePrefix(b).let { it == "e" || it == "es" || it == "ed" || it == "ing" || it == "d" || it == "s" || it == "r" || it == "rs" || it == "" }) return true
        }
        return false
    }

    fun british(word: String): Boolean {
        val w = word.lowercase()
        if (isAllowed(w)) return false
        return patterns.any { it.matches(w) }
    }

    private fun words(text: String) = Regex("[A-Za-z]+").findAll(text).map { it.value }

    private fun scan(where: String, text: String, aliases: Set<String> = emptySet(), out: MutableList<String>) {
        for (w in words(text)) if (w.lowercase() !in aliases && british(w)) out += "$where: '$w' in \"${text.take(80)}\""
    }

    private fun assertClean(out: List<String>) = assertEquals("British spellings found:\n" + out.joinToString("\n"), 0, out.size)

    @Test fun detectorKnowsBritishAndUs() {
        for (w in listOf("colour", "Favourites", "optimisation", "organise", "centre", "greyed", "licence", "catalogue", "cancelled", "travelling", "personalised"))
            assertTrue(w, british(w))
        for (w in listOf("color", "favorites", "optimization", "promise", "exercise", "otherwise", "noise", "precise", "rise", "raising",
            "surprise", "license", "center", "canceled", "meter", "gray", "enterprise", "premises", "advertise", "revised"))
            assertTrue(w, !british(w))
    }

    @Test fun baseResourcesAreUsEnglish() {
        val out = mutableListOf<String>()
        val dir = File(module, "src/main/res/values")
        val item = Regex("<(string|item)\\b([^>]*)>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
        for (f in dir.listFiles { x -> x.extension == "xml" }!!.sortedBy { it.name }) {
            val txt = f.readText()
            for (m in item.findAll(txt)) {
                val line = txt.substring(0, m.range.first).count { it == '\n' } + 1
                val name = Regex("name=\"([^\"]+)\"").find(m.groupValues[2])?.groupValues?.get(1) ?: "item"
                scan("${f.name}:$line [$name]", m.groupValues[3].replace(Regex("<[^>]+>"), " "), emptySet(), out)
            }
        }
        assertClean(out)
    }

    @Test fun searchTitlesAndKeywordsAreUsEnglish() {
        val out = mutableListOf<String>()
        val cur = File(module, "src/main/kotlin/dev/cleanroom/launcher/search/CuratedPages.kt")
        for (m in Regex("\\bp\\(\"([^\"]*)\",\\s*\"([^\"]*)\"").findAll(cur.readText())) {
            scan("CuratedPages title", m.groupValues[1], emptySet(), out)
            scan("CuratedPages keywords of '${m.groupValues[1]}'", m.groupValues[2], searchAliases, out)
        }
        val json = File(module, "src/main/assets/settings_index/settings_index.json").readText()
        for (m in Regex("\"t\":\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(json)) scan("settings_index title", m.groupValues[1], emptySet(), out)
        for (m in Regex("\"k\":\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(json)) scan("settings_index keywords", m.groupValues[1], searchAliases, out)
        assertTrue("curated pages not found", cur.readText().contains("p(\""))
        assertClean(out)
    }

    @Test fun kotlinStringLiteralsAreUsEnglish() {
        val out = mutableListOf<String>()
        val lit = Regex("\"((?:[^\"\\\\\\n]|\\\\.)*)\"")
        // Db.kt: internal SQL table name (a rename would need a migration); CuratedPages: checked as search data above.
        val skip = setOf("Db.kt", "CuratedPages.kt")
        File(module, "src/main/kotlin").walkTopDown().filter { it.extension == "kt" && it.name !in skip }.forEach { f ->
            f.readLines().forEachIndexed { i, raw ->
                val line = raw.substringBefore("//").takeIf { !raw.trimStart().startsWith("*") && !raw.trimStart().startsWith("/*") } ?: return@forEachIndexed
                for (m in lit.findAll(line)) scan("${f.name}:${i + 1}", m.groupValues[1], emptySet(), out)
            }
        }
        assertClean(out)
    }
}
