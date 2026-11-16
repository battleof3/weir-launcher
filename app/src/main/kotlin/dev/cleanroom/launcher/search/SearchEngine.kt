package dev.cleanroom.launcher.search

import dev.cleanroom.launcher.list.AlphabeticalOrder
import dev.cleanroom.launcher.list.DAY_MS
import dev.cleanroom.launcher.list.NEW_APP_DAYS
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.text.LabelNormalizer

const val MAX_RESULTS = 50
const val MAX_SUGGESTIONS = 6

class Query(val key: String, val raw: String) {
    val isEmpty get() = key.isEmpty() && raw.isEmpty()
    val nonAscii = raw.any { it.code > 127 }
}

class Hit(val entry: AppEntry, val tier: Int, val edits: Int)

object Matcher {
    const val EXACT = 1
    const val PREFIX = 2
    const val WORD_START = 3
    const val SUBSTRING = 4
    const val TYPO = 5

    /** Edits allowed by normalised query length (spec 04 §3). */
    fun typoAllowance(len: Int): Int = when {
        len <= 5 -> 0
        len <= 7 -> 1
        len <= 10 -> 2
        else -> 3
    }

    /** Allowance for queries in CJK scripts matched on the original characters. */
    fun cjkAllowance(len: Int): Int = if (len >= 4) 1 else 0

    fun hasCjk(s: String) = s.any {
        when (Character.UnicodeScript.of(it.code)) {
            Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL -> true
            else -> false
        }
    }

    /** Optimal-string-alignment distance (insert, delete, substitute, swap adjacent), capped at [max]+1. */
    fun editDistance(a: String, b: String, max: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        var prev2 = IntArray(b.length + 1)
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, prev2[j - 2] + 1)
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > max) return max + 1
            val t = prev2; prev2 = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /** Returns tier*100+edits-less packed result as Pair(tier, edits) or null. */
    fun matchKey(q: String, label: String, wordStarts: IntArray, allowance: Int): Pair<Int, Int>? {
        if (q.isEmpty() || label.isEmpty()) return null
        if (label == q) return EXACT to 0
        if (label.startsWith(q)) return PREFIX to 0
        for (s in wordStarts) if (s > 0 && label.startsWith(q, s)) return WORD_START to 0
        if (q.length >= 2 && label.contains(q)) return SUBSTRING to 0
        if (allowance > 0) {
            var best = allowance + 1
            val starts = if (wordStarts.isEmpty() || wordStarts[0] != 0) intArrayOf(0) + wordStarts else wordStarts
            for (s in starts) {
                for (len in (q.length - allowance)..(q.length + allowance)) {
                    if (len <= 0 || s + len > label.length) continue
                    val d = editDistance(q, label.substring(s, s + len), allowance)
                    if (d < best) best = d
                }
            }
            if (best <= allowance) return TYPO to best
        }
        return null
    }

    fun match(q: Query, e: AppEntry): Hit? {
        var best = matchKey(q.key, e.norm.matchKey, e.norm.wordStarts, typoAllowance(q.key.length))
        if (q.nonAscii) {
            val allow = if (hasCjk(q.raw)) cjkAllowance(q.raw.length) else typoAllowance(q.raw.length)
            val r = matchKey(q.raw, e.norm.rawKey, IntArray(0), allow)
            if (r != null && (best == null || r.first < best.first || (r.first == best.first && r.second < best.second))) best = r
        }
        return best?.let { Hit(e, it.first, it.second) }
    }
}

class SearchEngine(private val normalizer: LabelNormalizer) {
    fun query(text: String) = Query(normalizer.normalizeQuery(text), normalizer.rawOf(text))

    fun search(entries: List<AppEntry>, q: Query, usage: Map<EntryKey, Int>): List<Hit> {
        if (q.isEmpty) return emptyList()
        val hits = ArrayList<Hit>()
        for (e in entries) Matcher.match(q, e)?.let { hits.add(it) }
        hits.sortWith(
            compareBy<Hit> { it.tier }
                .thenByDescending { usage[it.entry.key] ?: 0 }
                .thenBy { if (it.tier == Matcher.TYPO) it.edits else 0 }
                .then { a, b -> AlphabeticalOrder.compare(a.entry, b.entry) },
        )
        return if (hits.size > MAX_RESULTS) hits.subList(0, MAX_RESULTS).toList() else hits
    }
}

enum class Reason { RECENT_SEARCH, FREQUENT_SEARCH, NEW_APP }

class Suggestion(val entry: AppEntry, val reason: Reason)

class SearchLaunch(val key: EntryKey, val time: Long)

/** Empty-query suggestions (spec 04 §5). */
object Suggestions {
    const val RECENT_WINDOW_MS = 15L * 60 * 1000
    const val HISTORY_DAYS = 14L
    const val NEW_LIMIT = 5

    fun build(launches: List<SearchLaunch>, entries: List<AppEntry>, now: Long): List<Suggestion> {
        val byKey = entries.associateBy { it.key }
        val live = launches.filter { byKey.containsKey(it.key) }
        // (a)
        val a = live.maxByOrNull { it.time }?.takeIf { now - it.time in 0 until RECENT_WINDOW_MS }
        // (b)
        val window = HISTORY_DAYS * DAY_MS
        val scores = HashMap<EntryKey, Double>()
        for (l in live) {
            val age = now - l.time
            if (age < 0 || age >= window) continue
            scores.merge(l.key, 1.0 - age.toDouble() / window, Double::plus)
        }
        val b = scores.entries
            .sortedWith(compareByDescending<Map.Entry<EntryKey, Double>> { it.value }.thenBy { it.key.id })
            .map { it.key }
        // (c)
        val c = entries.filter { it.firstInstallTime > now - NEW_APP_DAYS * DAY_MS }
            .sortedWith(compareByDescending<AppEntry> { it.firstInstallTime }.then(AlphabeticalOrder))
            .take(NEW_LIMIT).map { it.key }

        val out = ArrayList<Pair<EntryKey, Reason>>()
        val seen = HashSet<EntryKey>()
        fun add(k: EntryKey, r: Reason) { if (seen.add(k)) out.add(k to r) }
        a?.let { add(it.key, Reason.RECENT_SEARCH) }
        b.forEach { add(it, Reason.FREQUENT_SEARCH) }
        c.forEach { add(it, Reason.NEW_APP) }
        // Drop (c) from the end first, then (b) from the end; (a) is never dropped.
        while (out.size > MAX_SUGGESTIONS) {
            val idx = out.indexOfLast { it.second == Reason.NEW_APP }.takeIf { it >= 0 }
                ?: out.indexOfLast { it.second == Reason.FREQUENT_SEARCH }
            out.removeAt(idx)
        }
        return out.map { Suggestion(byKey.getValue(it.first), it.second) }
    }
}
