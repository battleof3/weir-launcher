package dev.cleanroom.launcher.search

import dev.cleanroom.launcher.text.LabelNormalizer

/** Matching and ranking of device-settings entries (spec 07 §3.6). */
class SettingsMatcher(private val normalizer: LabelNormalizer) {

    class Hit(val entry: SettingsEntry, val tier: Int)

    fun prepare(e: SettingsEntry): PreparedEntry {
        e.prepared?.let { return it }
        // Hyphen word start: a space after each hyphen makes the normaliser remember the position, and
        // is removed again with the other whitespace, so the normalised title is unchanged.
        val spaced = e.title.replace("-", "- ")
        val n = normalizer.normalize(spaced)
        val kwWords = e.keywords.orEmpty().split(WS_COMMA).filter { it.isNotBlank() }
            .map { normalizer.normalizeQuery(it) }.filter { it.isNotEmpty() }
        val p = PreparedEntry(
            title = n.matchKey,
            titleStarts = n.wordStarts,
            keywordWords = kwWords,
            keywordsAll = normalizer.normalizeQuery(e.keywords.orEmpty().replace(',', ' ')),
            summary = e.summary?.let { normalizer.normalizeQuery(it) }.orEmpty(),
            sortTitle = e.title.lowercase(java.util.Locale.ROOT),
            dedupeKey = e.title.trim().lowercase(java.util.Locale.ROOT),
        )
        e.prepared = p
        return p
    }

    /** The tier (1 = A ... 5 = E) the entry reaches for the normalised query, or 0 for no match. */
    fun tier(qNorm: String, rawQueryHasSpace: Boolean, e: SettingsEntry): Int {
        if (qNorm.isEmpty()) return 0
        val p = prepare(e)
        if (p.title.startsWith(qNorm)) return A
        for (s in p.titleStarts) if (s > 0 && p.title.startsWith(qNorm, s)) return B
        if (p.title.contains(qNorm)) return C
        if (p.keywordWords.any { it.startsWith(qNorm) } ||
            (rawQueryHasSpace && p.keywordsAll.contains(qNorm))
        ) return D
        if (p.summary.isNotEmpty() && p.summary.contains(qNorm)) return E
        return 0
    }

    /**
     * Ranked entries for [query], at most [limit] rows, skipping entries that cannot open ([canOpen]) and entries
     * whose title was already taken by a better one.
     */
    fun search(
        entries: List<SettingsEntry>,
        query: String,
        limit: Int = 5,
        canOpen: (SettingsEntry) -> Boolean = { true },
    ): List<SettingsEntry> {
        val raw = query.trim()
        val q = normalizer.normalizeQuery(raw)
        if (q.isEmpty()) return emptyList()
        val space = raw.any { it.isWhitespace() }
        val hits = ArrayList<Hit>()
        for (e in entries) {
            val t = tier(q, space, e)
            if (t > 0) hits.add(Hit(e, t))
        }
        hits.sortWith(compareBy<Hit>({ it.tier }, { if (it.entry.curated) 0 else 1 },
            { it.entry.title.length }, { prepare(it.entry).sortTitle }))
        val out = ArrayList<SettingsEntry>()
        val seen = HashSet<String>()
        for (h in hits) {
            if (out.size >= limit) break
            val key = prepare(h.entry).dedupeKey
            if (key in seen) continue
            if (!canOpen(h.entry)) continue
            seen.add(key)
            out.add(h.entry)
        }
        return out
    }

    /** True when [e] still matches [query] (used to keep old rows while new ones are computed). */
    fun stillMatches(query: String, e: SettingsEntry): Boolean {
        val raw = query.trim()
        return tier(normalizer.normalizeQuery(raw), raw.any { it.isWhitespace() }, e) > 0
    }

    companion object {
        const val A = 1; const val B = 2; const val C = 3; const val D = 4; const val E = 5
        private val WS_COMMA = Regex("[\\s,;]+")
    }
}
