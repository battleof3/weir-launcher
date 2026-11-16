package dev.cleanroom.launcher.search

/** How to open a settings screen: a public settings action if there is one, else an explicit activity. */
class OpenSpec(val action: String?, val component: String?) {
    /** Identity used for the per-screen "can this open here" cache. */
    val cacheKey: String get() = action ?: component.orEmpty()
}

/** One searchable settings entry, curated page or individual setting (spec 07 §3.1). */
class SettingsEntry(
    val title: String,
    val keywords: String?,
    val summary: String?,
    /** Title of the screen the item lives on (row subtitle); null for curated pages. */
    val screenTitle: String?,
    /** Preference key to highlight (null for curated pages). */
    val key: String?,
    val curated: Boolean,
    val open: OpenSpec,
    /** Needs developer options to be enabled (spec 07 §3.5). */
    val dev: Boolean = false,
) {
    @Volatile internal var prepared: PreparedEntry? = null
}

/** Normalised forms of an entry, computed once. */
class PreparedEntry(
    val title: String,
    val titleStarts: IntArray,
    val keywordWords: List<String>,
    val keywordsAll: String,
    val summary: String,
    val sortTitle: String,
    val dedupeKey: String,
)
