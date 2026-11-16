package dev.cleanroom.launcher.text

import java.text.Normalizer
import java.util.Locale

/** Platform transliteration hook (ICU on Android). May throw; callers fall back (spec 01 §2.6). */
fun interface Transliterator {
    fun apply(text: String): String
}

/**
 * Result of normalising a label (spec 01 §2).
 * [sortKey] keeps single spaces (for ordering); [matchKey] has all whitespace removed and
 * [wordStarts] are offsets into [matchKey]; [rawKey] is the lower-cased original without whitespace
 * (used for direct matching of non-Latin scripts).
 */
class NormalizedLabel(
    val sortKey: String,
    val matchKey: String,
    val rawKey: String,
    val wordStarts: IntArray,
    val indexLetter: Char,
)

class LabelNormalizer(private val transliterator: Transliterator?) {

    fun normalize(label: String): NormalizedLabel {
        val trimmed = label.trim()
        val sortKey = text(trimmed).replace(WS, " ")
        val match = StringBuilder()
        val starts = ArrayList<Int>()
        for (piece in pieces(trimmed)) {
            val n = text(piece).replace(WS, "")
            if (n.isEmpty()) continue
            starts.add(match.length)
            match.append(n)
        }
        val first = sortKey.firstOrNull()
        val letter = if (first != null && first in 'a'..'z') first.uppercaseChar() else '#'
        return NormalizedLabel(sortKey, match.toString(), rawOf(trimmed), starts.toIntArray(), letter)
    }

    /** Normalised form of a search query: whitespace removed, no word starts needed. */
    fun normalizeQuery(query: String): String = text(query.trim()).replace(WS, "")

    fun rawOf(s: String): String = s.trim().lowercase(Locale.ROOT).replace(WS, "")

    /** Transliterate, lower-case (locale independent), fold accents to ASCII. */
    private fun text(s: String): String {
        if (s.isEmpty()) return s
        var t = s
        if (transliterator != null && s.any { it.code > 127 }) {
            t = try {
                transliterator.apply(s)
            } catch (e: Exception) {
                s
            }
        }
        t = t.lowercase(Locale.ROOT)
        if (t.any { it.code > 127 }) {
            t = Normalizer.normalize(t, Normalizer.Form.NFD).replace(MARKS, "")
            val sb = StringBuilder(t.length + 2)
            for (c in t) {
                when (c) {
                    'ß' -> sb.append("ss")
                    'ø' -> sb.append('o')
                    'æ' -> sb.append("ae")
                    'œ' -> sb.append("oe")
                    'đ', 'ð' -> sb.append('d')
                    'ł' -> sb.append('l')
                    'þ' -> sb.append("th")
                    'ı' -> sb.append('i')
                    else -> sb.append(c)
                }
            }
            t = sb.toString()
        }
        return t
    }

    /** Words split at whitespace and at an upper-case letter following a lower-case one. */
    private fun pieces(s: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var prev: Char? = null
        for (c in s) {
            if (c.isWhitespace()) {
                if (cur.isNotEmpty()) { out.add(cur.toString()); cur.setLength(0) }
            } else {
                if (prev != null && prev.isLowerCase() && c.isUpperCase() && cur.isNotEmpty()) {
                    out.add(cur.toString()); cur.setLength(0)
                }
                cur.append(c)
            }
            prev = c
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private companion object {
        val WS = Regex("\\s+")
        val MARKS = Regex("\\p{M}+")
    }
}
