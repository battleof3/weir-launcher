package dev.cleanroom.launcher.search

/** Pure text helpers for message search (spec 07 §4). */
object SmsText {
    const val BEFORE = 30
    const val AFTER = 90
    private const val ELLIPSIS = "…"

    /** One-line snippet; [matchStart] and [matchEnd] delimit the emphasised part inside [text] (or -1). */
    class Snippet(val text: String, val matchStart: Int, val matchEnd: Int)

    /** Escapes LIKE wildcards with backslash; use together with `ESCAPE '\'`. */
    fun escapeLike(s: String): String =
        s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    /** The selection used on the SMS provider: body contains the query literally (LIKE is case-insensitive for ASCII). */
    const val SELECTION = "body LIKE ? ESCAPE '\\'"
    fun selectionArg(query: String) = "%" + escapeLike(query.trim()) + "%"

    fun snippet(body: String, query: String, sentMarker: String?): Snippet {
        val flat = body.replace(Regex("[\\r\\n\\u2028\\u2029]+"), " ")
        val q = query.trim()
        val idx = if (q.isEmpty()) -1 else flat.indexOf(q, ignoreCase = true)
        var start = 0
        var end = flat.length
        if (idx >= 0) {
            start = (idx - BEFORE).coerceAtLeast(0)
            if (start > 0) {
                // Move forward to the next word boundary, never past the match.
                var s = start
                while (s < idx && !flat[s - 1].isWhitespace()) s++
                start = s
            }
            end = (idx + q.length + AFTER).coerceAtMost(flat.length)
            if (end < flat.length) {
                // Prefer to cut at a word boundary just before the limit, but never inside the match.
                var e = end
                while (e > idx + q.length && !flat[e].isWhitespace()) e--
                if (e > idx + q.length) end = e
            }
        } else if (end > AFTER + BEFORE) {
            end = AFTER + BEFORE
        }
        val sb = StringBuilder()
        if (sentMarker != null) sb.append(sentMarker).append(' ')
        if (start > 0) sb.append(ELLIPSIS)
        val offset = sb.length - start
        sb.append(flat, start, end)
        if (end < flat.length) sb.append(ELLIPSIS)
        return if (idx >= 0) Snippet(sb.toString(), idx + offset, idx + offset + q.length) else Snippet(sb.toString(), -1, -1)
    }
}
