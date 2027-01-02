package dev.cleanroom.launcher.report

import java.text.BreakIterator
import java.util.Locale

enum class ReportKind(val template: String, val heading: String) {
    PROBLEM("problem.yml", "Something's wrong"), IDEA("idea.yml", "Idea or wish")
}

/** What the user can leave out (task 035 B1). */
enum class ReportPart { PHONE, SETTINGS, ACCESS, CRASH }

/** The lines of each part, in US English whatever the app's language is. An empty part doesn't show. */
class ReportFacts(val version: List<String>, val phone: List<String> = emptyList(), val settings: List<String> = emptyList(),
    val access: List<String> = emptyList(), val crash: List<String> = emptyList()) {
    fun only(on: Set<ReportPart>) = ReportFacts(version, if (ReportPart.PHONE in on) phone else emptyList(), if (ReportPart.SETTINGS in on) settings else emptyList(),
        if (ReportPart.ACCESS in on) access else emptyList(), if (ReportPart.CRASH in on) crash else emptyList())
}

/** Task 035 B: the report as plain text. [facts] hold only what is switched on. */
object Report {
    const val MAX_WORDS = 1500

    /** The same report always has the same letters: line breaks of one kind, and no half characters. */
    fun clean(words: String): String {
        val s = words.replace("\r\n", "\n").replace('\r', '\n')
        if (s.indices.none { s[it].isSurrogate() && !whole(s, it) }) return s
        return buildString { for (i in s.indices) append(if (s[i].isSurrogate() && !whole(s, i)) '\uFFFD' else s[i]) }
    }
    private fun whole(s: String, i: Int) = if (s[i].isHighSurrogate()) i + 1 < s.length && s[i + 1].isLowSurrogate() else i > 0 && s[i - 1].isHighSurrogate()

    private fun block(title: String, lines: List<String>) = if (lines.isEmpty()) emptyList() else listOf("", title) + lines

    /** Everything but the user's words and the crash: what the form's `details` gets. */
    fun details(f: ReportFacts): List<String> =
        f.version + block("Phone and screen", f.phone) + block("Theme and changed settings", f.settings) + block("Access that is on", f.access)

    fun crash(f: ReportFacts): List<String> = block("Last crash", f.crash)

    fun text(kind: ReportKind, words: String, f: ReportFacts): String =
        (listOf(kind.heading) + (if (words.isBlank()) emptyList() else listOf("", clean(words))) + "" + details(f) + crash(f)).joinToString("\n")

    /** Where each character ends, as the user sees characters: an emoji or an accented letter is one. */
    fun ends(s: String): IntArray {
        val b = BreakIterator.getCharacterInstance(Locale.US).apply { setText(s) }
        val out = IntArray(s.length); var n = 0
        b.first()
        while (true) { val e = b.next(); if (e == BreakIterator.DONE) break; out[n++] = e }
        return out.copyOf(n)
    }
    fun count(s: String) = ends(s).size

    /** Where to cut [s] after at most [n] characters: after a word where one ends not more than [reach] characters before, else right there. */
    fun cut(s: String, ends: IntArray, n: Int, reach: Int = Int.MAX_VALUE): String {
        if (n >= ends.size) return s
        if (n <= 0) return ""
        val end = ends[n - 1]
        if (s[end].isWhitespace()) return s.substring(0, end).trimEnd()
        var at = n - 1
        while (at > 0 && n - at <= reach) {
            if (s[ends[at - 1]].isWhitespace()) { val w = s.substring(0, ends[at - 1]).trimEnd(); if (w.isNotEmpty()) return w else break }
            at--
        }
        return s.substring(0, end)
    }

    /** C1: the first line of the words that isn't empty, cut at a word to at most 60 characters. */
    fun title(words: String): String {
        val line = clean(words).lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
        return cut(line, ends(line), MAX_TITLE)
    }
    const val MAX_TITLE = 60

    fun hasWords(words: String): Boolean { var i = 0; while (i < words.length) { val c = words.codePointAt(i); if (Character.isLetterOrDigit(c)) return true; i += Character.charCount(c) }; return false }
}
