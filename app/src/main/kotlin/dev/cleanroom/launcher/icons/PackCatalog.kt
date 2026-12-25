package dev.cleanroom.launcher.icons

import android.content.Context
import android.content.res.Resources
import android.util.Xml
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.clipped
import org.xmlpull.v1.XmlPullParser

/**
 * Task 013 A2: the icons of one pack for browsing: its catalog (`res/xml/drawable.xml`, else `assets/drawable.xml`) in order under
 * its headings, or every drawable its appfilter names, alphabetically. Read when a pack is opened, off the main thread, and
 * let go with the screen.
 */
class PackCatalog(val sections: List<Section>, private val ids: Map<String, Int>) {
    /** [title] null: no heading. */
    class Section(val title: String?, val icons: List<String>)

    /** Every icon once, in the order of the sections, with its readable name in lower case (the search). */
    private val searchable: List<Pair<String, String>> by lazy {
        val seen = HashSet<String>()
        sections.flatMap { s -> s.icons.filter { seen.add(it) } }.map { it to readable(it).lowercase() }
    }
    val count: Int get() = searchable.size

    fun search(query: String): List<String> {
        val q = query.replace('_', ' ').trim().lowercase()
        return searchable.mapNotNull { (n, r) -> if (r.contains(q)) n else null }
    }

    fun id(name: String): Int = ids[name] ?: 0

    companion object {
        /** The drawable's name as people read it: no "ic_" in front, spaces for underscores, none at the ends, a capital first. */
        fun readable(drawable: String): String = drawable.removePrefix("ic_").replace('_', ' ').trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

        /** The rows of a catalog, each icon once under a heading; rows without a valid name are skipped, as is everything else (`<version>`). */
        fun parse(p: XmlPullParser): List<Section> {
            val out = ArrayList<Section>()
            var title: String? = null
            var icons = LinkedHashSet<String>()
            var count = 0
            fun close() { if (icons.isNotEmpty()) out.add(Section(title, icons.toList())); icons = LinkedHashSet() }
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) when (p.name) {
                    "category" -> { close(); title = p.getAttributeValue(null, "title")?.clipped(Clip.LABEL)?.trim()?.takeIf { it.isNotEmpty() } }
                    "item" -> p.getAttributeValue(null, "drawable")?.let { if (count < AppFilter.MAX_ROWS && AppFilter.validName(it) && icons.add(it)) count++ }
                }
                ev = p.next()
            }
            close()
            return out
        }

        /**
         * Null when the pack can't be read at all. A big pack's rows are handed to [early] before it is known which of them exist
         * (that takes about as long as reading them), so its first icons show at once; names that don't exist go a moment later.
         */
        fun read(c: Context, pkg: String, early: (PackCatalog) -> Unit = {}): PackCatalog? = try {
            readPack(c, pkg, early)
        } catch (e: Throwable) { // the pack was removed meanwhile, or is damaged or far too large
            android.util.Log.w(PackIndex.TAG, "catalog of $pkg not read: ${e.javaClass.simpleName}")
            null
        }

        private fun readPack(c: Context, pkg: String, early: (PackCatalog) -> Unit): PackCatalog? {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val res = try { PackIndex.resources(c, pkg, night = false) } catch (e: Exception) { return null }
            val rows = catalogRows(res, pkg)
                ?: PackIndex.names(c, pkg)?.sortedBy { readable(it).lowercase() }?.let { listOf(Section(null, it)) } ?: return null
            val tRows = android.os.SystemClock.elapsedRealtime()
            if (rows.sumOf { it.icons.size } > 2000) early(PackCatalog(rows, emptyMap()))
            val ids = resolve(res, pkg, rows)
            val sections = rows.map { s -> Section(s.title, s.icons.filter { it in ids }) }.filter { it.icons.isNotEmpty() }
            android.util.Log.i(PackIndex.TAG, "catalog of $pkg: ${sections.size} sections, ${ids.size} icons, rows ${tRows - t0} ms, all ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            return PackCatalog(sections, ids)
        }

        private fun catalogRows(res: Resources, pkg: String): List<Section>? {
            try {
                val id = res.getIdentifier("drawable", "xml", pkg)
                if (id != 0) return res.getXml(id).use { parse(it) }.takeIf { it.isNotEmpty() }
            } catch (e: Exception) { android.util.Log.w(PackIndex.TAG, "catalog of $pkg not readable: ${e.javaClass.simpleName}") }
            return try {
                res.assets.open("drawable.xml").use { s -> val p = Xml.newPullParser(); p.setInput(s, null); parse(p) }.takeIf { it.isNotEmpty() }
            } catch (e: Exception) { null }
        }

        /**
         * The resource ids of the names that exist. Looking each name up is slow in a pack with thousands of icons (the platform
         * searches its table of names every time), so the pack's drawables are listed once by id, which is quick; only names
         * not found that way are looked up one by one.
         */
        private fun resolve(res: Resources, pkg: String, rows: List<Section>): Map<String, Int> {
            val want = HashSet<String>()
            for (s in rows) want.addAll(s.icons)
            val out = HashMap<String, Int>(want.size * 2)
            val first = want.asSequence().take(50).map { res.getIdentifier(it, "drawable", pkg) }.firstOrNull { it != 0 }
            if (first != null && want.size > 200) {
                val base = first and 0xFFFF.inv() // package and type; the entry is the low half
                var misses = 0
                for (e in 0..0xFFFF) {
                    val name = try { res.getResourceEntryName(base or e) } catch (x: Resources.NotFoundException) { if (++misses > 64) break else continue }
                    misses = 0
                    if (name in want) out[name] = base or e
                }
            }
            for (n in want) if (n !in out) { val id = res.getIdentifier(n, "drawable", pkg); if (id != 0) out[n] = id }
            return out
        }
    }
}
