package dev.cleanroom.launcher.icons

import org.xmlpull.v1.XmlPullParser

/**
 * Task 010 A1: reading a pack's appfilter (`res/xml/appfilter.xml`, compiled, or `assets/appfilter.xml`). Only `<item>` rows
 * (component -> drawable) and `<calendar>` rows (component -> drawable prefix + day of month) are used; the pack's
 * background, mask, overlay and scale are not (C5). A row that does not parse is skipped (treated as absent).
 */
object AppFilter {
    const val ITEM: Byte = 0
    const val CALENDAR: Byte = 1

    /**
     * `ComponentInfo{pkg/cls}` -> `pkg/cls` with a relative class name (`.Main`) made absolute; null when malformed (no braces,
     * no slash, an empty part, spaces).
     */
    fun component(raw: String?): String? {
        if (raw == null) return null
        val s = raw.trim()
        val open = s.indexOf('{'); val close = s.lastIndexOf('}')
        if (!s.startsWith("ComponentInfo{") || open < 0 || close != s.length - 1) return null
        val inner = s.substring(open + 1, close)
        val slash = inner.indexOf('/')
        if (slash <= 0 || slash == inner.length - 1 || inner.indexOf('/', slash + 1) >= 0) return null
        val pkg = inner.substring(0, slash); var cls = inner.substring(slash + 1)
        if (pkg.any { it.isWhitespace() } || cls.any { it.isWhitespace() }) return null
        if (cls.startsWith(".")) cls = pkg + cls
        return "$pkg/$cls"
    }

    /** A drawable name as packs write it: letters, digits and underscores only. */
    fun validName(n: String?): Boolean = !n.isNullOrEmpty() && n.length < 200 && n.all { it == '_' || it.isLetterOrDigit() }

    /** Far beyond any real component name or pack (the largest have some ten thousand rows). */
    const val MAX_COMPONENT = 500
    const val MAX_ROWS = 100_000

    /** Streams every usable row of [p] to [row] (component, kind, drawable name or prefix). Returns the number of rows. */
    fun parse(p: XmlPullParser, row: (String, Byte, String) -> Unit): Int {
        var n = 0
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT && n < MAX_ROWS) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.name) {
                    "item" -> {
                        val c = component(p.getAttributeValue(null, "component"))
                        val d = p.getAttributeValue(null, "drawable")
                        if (c != null && c.length <= MAX_COMPONENT && validName(d)) { row(c, ITEM, d!!); n++ }
                    }
                    "calendar" -> {
                        val c = component(p.getAttributeValue(null, "component"))
                        val pre = p.getAttributeValue(null, "prefix")
                        if (c != null && c.length <= MAX_COMPONENT && validName(pre)) { row(c, CALENDAR, pre!!); n++ }
                    }
                }
            }
            ev = p.next()
        }
        return n
    }
}
