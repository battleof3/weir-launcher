package dev.cleanroom.launcher.search

import dev.cleanroom.launcher.data.Density

/** What a slower section currently holds. [query] is the trimmed text the rows were computed for. */
class SectionData<T>(val query: String, val rows: List<T>, val permissionMissing: Boolean = false)

/** Everything the layout needs to build the list; all plain data so it can be unit-tested. */
class LayoutInput(
    val text: String,
    /** App rows for the current text (already containing the empty-query suggestions when text is empty). */
    val apps: List<SearchItem.Result>,
    val contactsOn: Boolean,
    val settingsOn: Boolean,
    val messagesOn: Boolean,
    /** The web row is on in the settings and some app handles the web-search action (C07.2). */
    val webRowShown: Boolean,
    /** Name of where the web row sends the search (browser or Google app). */
    val webTarget: String,
    /** The store intent resolves and the app-store row setting is on (C07.5). */
    val storeAvailable: Boolean,
    val density: Density,
    val contacts: SectionData<ContactHit>?,
    val settings: SectionData<SettingsEntry>?,
    val messages: SectionData<MessageHit>?,
    val contactsExpanded: Boolean,
    val noAppsText: String,
    /**
     * Task 021 B4: the slower sources have not all answered yet. "No apps match" waits for them unless it stands there already
     * ([messageShown]), and the hint stays with the row that carries it ([hinted], its id) or is nowhere.
     */
    val waiting: Boolean = false,
    val messageShown: Boolean = false,
    val hinted: String? = null,
)

/** Section layout, caps and Enter target rules of spec 07 §1 and §6. */
object SearchLayout {
    const val CONTACTS_MAX = 50
    const val SETTINGS_MAX = 5
    const val MESSAGES_MAX = 4
    const val MIN_CHARS = 2

    fun build(i: LayoutInput): List<SearchItem> {
        val q = i.text.trim()
        if (q.isEmpty()) return i.apps // suggestions only; no other source speaks for an empty query
        val longEnough = q.codePointCount(0, q.length) >= MIN_CHARS
        val out = ArrayList<SearchItem>()
        val tail = ArrayList<SearchItem>()

        // Contacts
        if (i.contactsOn && longEnough && i.contacts != null) {
            val c = i.contacts
            if (c.permissionMissing) {
                tail.add(SearchItem.Header(Section.CONTACTS)); tail.add(SearchItem.Permission(Section.CONTACTS))
            } else if (c.rows.isNotEmpty()) {
                tail.add(SearchItem.Header(Section.CONTACTS))
                val all = c.rows.take(CONTACTS_MAX)
                val cap = i.density.contacts
                if (i.contactsExpanded || all.size <= cap) all.forEach { tail.add(SearchItem.Contact(it)) }
                else {
                    all.take(cap).forEach { tail.add(SearchItem.Contact(it)) }
                    tail.add(SearchItem.ShowMore(all.size - cap))
                }
            }
        }
        // Device settings
        if (i.settingsOn && longEnough && i.settings != null && i.settings.rows.isNotEmpty()) {
            tail.add(SearchItem.Header(Section.SETTINGS))
            i.settings.rows.take(i.density.settings).forEach { tail.add(SearchItem.Setting(it)) }
        }
        // Messages
        if (i.messagesOn && longEnough && i.messages != null) {
            val m = i.messages
            if (m.permissionMissing) {
                tail.add(SearchItem.Header(Section.MESSAGES)); tail.add(SearchItem.Permission(Section.MESSAGES))
            } else if (m.rows.isNotEmpty()) {
                tail.add(SearchItem.Header(Section.MESSAGES))
                m.rows.take(i.density.messages).forEach { tail.add(SearchItem.Sms(it)) }
            }
        }

        // Apps area
        if (i.apps.isNotEmpty()) {
            out.addAll(i.apps)
        } else {
            if (tail.isEmpty() && (!i.waiting || i.messageShown)) out.add(SearchItem.Message(i.noAppsText))
            if (i.storeAvailable) out.add(SearchItem.StoreAction(q))
        }
        out.addAll(tail)

        if (i.webRowShown) {
            out.add(SearchItem.Header(Section.WEB))
            out.add(SearchItem.WebRow(q, i.webTarget, false))
        }
        if (i.apps.isEmpty()) {
            // C07.1: with no app results the hint sits on the first contact, setting, message or web row.
            val idx = out.indexOfFirst { (it is SearchItem.Contact || it is SearchItem.Setting || it is SearchItem.Sms || it is SearchItem.WebRow) && (!i.waiting || it.id == i.hinted) }
            if (idx >= 0) out[idx] = when (val t = out[idx]) {
                is SearchItem.Contact -> SearchItem.Contact(t.hit, true)
                is SearchItem.Setting -> SearchItem.Setting(t.entry, true)
                is SearchItem.Sms -> SearchItem.Sms(t.hit, true)
                is SearchItem.WebRow -> SearchItem.WebRow(t.query, t.target, true)
                else -> t
            }
        }
        return out
    }

    /** Task 021 B1: the same rows counted from the field, upward: only a section's heading changes its place, to its rows' far end. */
    fun fromField(items: List<SearchItem>): List<SearchItem> {
        val out = ArrayList<SearchItem>(items.size); var heading: SearchItem? = null
        for (it in items) if (it is SearchItem.Header) { heading?.let(out::add); heading = it } else out.add(it)
        heading?.let(out::add)
        return out
    }

    /** The row Enter acts on: the top app, else the row carrying the hint (first contact, setting, message or web row), else nothing (C07.1). */
    fun enterTarget(items: List<SearchItem>): SearchItem? = items.firstOrNull {
        it is SearchItem.Result || (it is SearchItem.Contact && it.enterTarget) || (it is SearchItem.Setting && it.enterTarget) ||
            (it is SearchItem.Sms && it.enterTarget) || (it is SearchItem.WebRow && it.enterTarget)
    }
}
