package dev.cleanroom.launcher.report

/** What had to be left out of an address, in the order it goes (task 035 C2). */
enum class Missing { CRASH, SETTINGS, ACCESS, WORDS, TITLE }

/**
 * Task 035 C: the address that hands a report to GitHub's form. Two limits hold: the address itself, and the same address encoded once more, as
 * GitHub puts it into the address of its sign-in page.
 */
class ReportAddress private constructor(val url: String, val missing: Set<Missing>, /** Those of which nothing is left. */ val gone: Set<Missing>) {
    companion object {
        const val MAX = 5000
        const val MAX_TWICE = 6000
        const val SHORTENED = "Shortened by Weir. Please paste the full report here if you can."
        private const val CRASH_FIRST = 12
        /** How far back a cut of the user's words looks for the end of a word. */
        private const val REACH = 100
        private val PROJECT = Regex("https://github\\.com/[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?/[A-Za-z0-9._-]+")
        private const val HEX = "0123456789ABCDEF"

        /** The address new reports go to, or null where [projectUrl] isn't a project on GitHub. */
        fun base(projectUrl: String): String? = projectUrl.trim().trimEnd('/').takeIf { PROJECT.matches(it) }?.plus("/issues/new")

        private fun plain(b: Int) = b in 'a'.code..'z'.code || b in 'A'.code..'Z'.code || b in '0'.code..'9'.code || b == '-'.code || b == '.'.code || b == '_'.code || b == '~'.code

        fun encode(s: String): String = buildString(s.length * 2) {
            for (x in s.toByteArray(Charsets.UTF_8)) { val b = x.toInt() and 0xFF; if (plain(b)) append(b.toChar()) else append('%').append(HEX[b shr 4]).append(HEX[b and 15]) }
        }

        /** How long a finished address is when it is encoded once more. */
        fun twice(url: String): Int = url.sumOf { c -> (if (plain(c.code)) 1 else 3).toInt() }

        fun fits(url: String) = url.length <= MAX && twice(url) <= MAX_TWICE

        private fun field(name: String, value: String) = "&$name=" + encode(value)

        /** [facts]: only what is switched on. */
        fun make(base: String, kind: ReportKind, words: String, facts: ReportFacts): ReportAddress {
            val text = Report.clean(words)
            val title = Report.title(text)
            val textEnds = Report.ends(text); val titleEnds = Report.ends(title)
            // How much of each stays: lines, or characters.
            val stays = linkedMapOf(Missing.CRASH to facts.crash.size, Missing.SETTINGS to facts.settings.size, Missing.ACCESS to facts.access.size,
                Missing.WORDS to textEnds.size, Missing.TITLE to titleEnds.size)
            val all = HashMap(stays)
            // The words are most of a long address: encoded again only when they are cut.
            var whatAt = -1; var what = ""
            fun build(): String {
                val n = stays.getValue(Missing.WORDS)
                if (n != whatAt) { whatAt = n; what = field("what", Report.cut(text, textEnds, n, REACH)) }
                val f = ReportFacts(facts.version, facts.phone, facts.settings.take(stays.getValue(Missing.SETTINGS)), facts.access.take(stays.getValue(Missing.ACCESS)), facts.crash.take(stays.getValue(Missing.CRASH)))
                val details = (if (stays == all) emptyList() else listOf(SHORTENED, "")) + Report.details(f) + if (kind == ReportKind.IDEA) Report.crash(f) else emptyList()
                return "$base?template=${kind.template}" + field("title", Report.cut(title, titleEnds, stays.getValue(Missing.TITLE))) + what + field("details", details.joinToString("\n")) +
                    if (kind == ReportKind.PROBLEM && f.crash.isNotEmpty()) field("crash", f.crash.joinToString("\n")) else ""
            }
            var url = build()
            for ((what1, floor) in listOf(Missing.CRASH to CRASH_FIRST, Missing.SETTINGS to 0, Missing.CRASH to 0, Missing.ACCESS to 0, Missing.WORDS to 0, Missing.TITLE to 0)) {
                if (fits(url)) break
                var high = stays.getValue(what1) // doesn't fit
                var low = minOf(floor, high)
                if (low == high) continue
                stays[what1] = low; url = build()
                if (!fits(url)) continue // all of it goes, and more after it
                while (high - low > 1) { val mid = (low + high) / 2; stays[what1] = mid; if (fits(build())) low = mid else high = mid }
                stays[what1] = low; url = build()
            }
            val cut = stays.filter { (k, n) -> n < all.getValue(k) }
            return ReportAddress(url, cut.keys, cut.filterValues { it == 0 }.keys)
        }
    }
}
