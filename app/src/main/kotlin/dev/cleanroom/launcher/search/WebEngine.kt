package dev.cleanroom.launcher.search

import java.net.URLEncoder

/** Web search engines (spec 07 §5.2). Order: Off first, then alphabetical. */
enum class WebEngine(val id: String, val label: String, private val pattern: String?) {
    OFF("off", "Off", null),
    BING("bing", "Bing", "https://www.bing.com/search?q=%s"),
    BRAVE("brave", "Brave Search", "https://search.brave.com/search?q=%s"),
    DUCKDUCKGO("ddg", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    GOOGLE("google", "Google", "https://www.google.com/search?q=%s"),
    STARTPAGE("startpage", "Startpage", "https://www.startpage.com/sp/search?query=%s");

    /** The results URL for a trimmed query, or null when the engine is Off. */
    fun urlFor(query: String): String? = pattern?.replace("%s", URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20"))

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: DUCKDUCKGO
    }
}
