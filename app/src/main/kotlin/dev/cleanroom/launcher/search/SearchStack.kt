package dev.cleanroom.launcher.search

/**
 * The result list is drawn from the bottom up (the field is at the bottom, DECISIONS 16): adapter position 0 sits next to
 * the field and later positions stack above it. This turns the top-down section layout of [SearchLayout] into that
 * adapter order: the app block first (best result nearest the field), then the other sections, each one reversed so that
 * it reads top-down on screen (header above its rows). The web block moves to the front when no app was found, because
 * then it is the Enter target.
 */
object SearchStack {
    fun order(items: List<SearchItem>): List<SearchItem> {
        val firstHeader = items.indexOfFirst { it is SearchItem.Header }
        if (firstHeader < 0) return items
        val apps = items.subList(0, firstHeader)
        val blocks = ArrayList<List<SearchItem>>()
        var start = firstHeader
        for (i in firstHeader + 1..items.size) {
            if (i == items.size || items[i] is SearchItem.Header) { blocks.add(items.subList(start, i)); start = i }
        }
        val web = blocks.firstOrNull { (it.first() as SearchItem.Header).section == Section.WEB }
        val others = blocks.filter { it !== web }
        val out = ArrayList<SearchItem>(items.size)
        val hasApp = apps.any { it is SearchItem.Result }
        if (web != null && !hasApp) out.addAll(web.reversed())
        out.addAll(apps)
        others.forEach { out.addAll(it.reversed()) }
        if (web != null && hasApp) out.addAll(web.reversed())
        return out
    }
}
