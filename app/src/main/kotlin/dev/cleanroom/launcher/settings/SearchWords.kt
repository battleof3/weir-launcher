package dev.cleanroom.launcher.settings

/**
 * QA r41 part C: the other spellings of a word, and the setting that a plain name means.
 *
 * The other spellings are made by rule and stand beside each word of the index, so that every beginning of them finds the row too. None of them is
 * ever shown. The table of plain names is in docs/DECISIONS.md as well.
 */
object SearchWords {
    private val OR = Regex("^(col|fav|behavi|hon|lab|flav|neighb|harb)or")
    private val OUR = Regex("^(col|fav|behavi|hon|lab|flav|neighb|harb)our")
    private val ER = Regex("^(cent|met|fib|theat|lit)er(s|ed|ing)?$")
    private val RE = Regex("^(cent|met|fib|theat|lit)r(es?|ed|ing)$")
    private val Z = Regex("^(\\w{3,}[iy])z(e|es|ed|er|ing|ation)$")
    private val S = Regex("^(\\w{3,}[iy])s(e|es|ed|er|ing|ation)$")
    private val ONE_L = Regex("^(cance|labe|leve|mode|trave|signa|dia)l(ed|ing|er|ers)$")
    private val TWO_L = Regex("^(cance|labe|leve|mode|trave|signa|dia)ll(ed|ing|er|ers)$")
    private val OG = Regex("^(catal|dial|anal)og(s?)$")

    /** [word] and the ways to spell it on the other side of the ocean. */
    fun spellings(word: String): List<String> {
        val out = linkedSetOf(word)
        OR.find(word)?.let { out += it.groupValues[1] + "our" + word.substring(it.value.length) }
        OUR.find(word)?.let { out += it.groupValues[1] + "or" + word.substring(it.value.length) }
        if (word.startsWith("gray")) out += "gre" + word.substring(3)
        if (word.startsWith("gre") && word.startsWith("y", 3)) out += "gra" + word.substring(3)
        ER.find(word)?.let { m -> val end = m.groupValues[2]; out += m.groupValues[1] + "r" + when (end) { "" -> "e"; "s" -> "es"; else -> end } }
        RE.find(word)?.let { m -> val end = m.groupValues[2]; out += m.groupValues[1] + "er" + when (end) { "e" -> ""; "es" -> "s"; else -> end } }
        Z.find(word)?.let { out += it.groupValues[1] + "s" + it.groupValues[2] }
        S.find(word)?.let { out += it.groupValues[1] + "z" + it.groupValues[2] }
        ONE_L.find(word)?.let { out += it.groupValues[1] + "ll" + it.groupValues[2] }
        TWO_L.find(word)?.let { out += it.groupValues[1] + "l" + it.groupValues[2] }
        OG.find(word)?.let { out += it.groupValues[1] + "ogue" + it.groupValues[2] }
        return out.toList()
    }

    /** What was typed, and its singular: "clocks" finds the clock. */
    fun singular(word: String): String? = when {
        word.length < 4 || word.endsWith("ss") -> null
        word.endsWith("ies") -> word.dropLast(3) + "y"
        word.endsWith("s") -> word.dropLast(1)
        else -> null
    }

    /** The setting that a plain name means: it comes first when that name alone is typed. Entries of the settings table by their id. */
    val MAIN: Map<String, String> = mapOf(
        "theme" to "theme", "wallpaper" to "wallpaper", "background" to "wallpaper", "picture" to "wallpaper", "photo" to "wallpaper",
        "color" to "accent", "accent" to "accent", "size" to "size", "font" to "size", "text" to "size", "dark" to "light_dark", "light" to "light_dark",
        "companion" to "companion", "cat" to "companion", "pet" to "companion", "parallax" to "parallax_scroll", "tilt" to "parallax_tilt",
        "icon" to "icons", "arcticons" to "show_arcticons",
        "clock" to "clock_layout", "time" to "clock_layout", "alarm" to "clock_alarm", "battery" to "clock_battery", "step" to "clock_steps", "screen time" to "clock_screen_time",
        "weather" to "weather_show", "show weather" to "weather_show", "temperature" to "weather_show", "calendar" to "agenda_calendars", "agenda" to "agenda_calendars",
        "favorite" to "favorites", "widget" to "top_content", "music" to "media", "media" to "media", "gesture" to "swipe_down", "lock" to "lock_taps",
        "sort" to "order", "strip" to "strip_side", "letter strip" to "strip_side", "sidebar" to "strip_side",
        "button" to "dot_show", "dot" to "dot_show", "dot button" to "dot_show",
        "contact" to "contacts", "message" to "messages", "web" to "web", "store" to "store",
        "notification" to "notif", "badge" to "notif",
    )
    private val names: List<Pair<List<String>, String>> by lazy {
        MAIN.flatMap { (n, id) -> n.split(' ').map(::spellings).let { w -> if (w.size == 1) w[0].map { listOf(it) to id } else listOf(n.split(' ') to id) } }
    }

    /** The setting that [query] names, or that the beginning of a name, three letters and more, can only mean. */
    fun main(query: List<String>): String? {
        val whole = listOf(query, query.dropLast(1) + (singular(query.last()) ?: query.last()))
        names.firstOrNull { it.first in whole }?.let { return it.second }
        if (query.size > 1 || query[0].length < 3) return null
        return names.filter { it.first.size == 1 && it.first[0].startsWith(query[0]) }.map { it.second }.distinct().singleOrNull()
    }
}
