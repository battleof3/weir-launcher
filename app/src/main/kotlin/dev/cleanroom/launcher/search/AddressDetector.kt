package dev.cleanroom.launcher.search

/** Recognises queries that look like a web address (spec 07 §5.3). */
object AddressDetector {
    val TLDS = setOf(
        "com", "org", "net", "edu", "gov", "mil", "int", "io", "co", "dev", "app", "ai", "me", "tv", "info", "biz",
        "xyz", "online", "site", "tech", "store", "blog", "news", "cloud", "page", "wiki", "eu", "us", "uk", "de",
        "fr", "es", "it", "nl", "se", "no", "dk", "fi", "pl", "cz", "ch", "at", "be", "ie", "pt", "ru", "ua", "jp",
        "cn", "kr", "in", "au", "nz", "ca", "br", "mx", "ar", "za", "tr", "gr", "hu", "ro", "bg", "sk", "si", "hr",
    )
    private val HOST = Regex("^[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)+$")

    /** The https/http URL to open, or null when [query] does not look like an address. */
    fun toUrl(query: String): String? {
        val q = query.trim()
        if (q.isEmpty() || q.any { it.isWhitespace() }) return null
        val lower = q.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val rest = q.substring(q.indexOf("://") + 3)
            return if (rest.isNotEmpty() && !rest.startsWith("/") && !rest.startsWith("?")) q else null
        }
        val hostPart = q.takeWhile { it != '/' && it != '?' && it != '#' }.substringBefore(':')
        if (!HOST.matches(hostPart)) return null
        val tld = hostPart.substringAfterLast('.').lowercase()
        if (tld !in TLDS) return null
        return "https://$q"
    }
}
