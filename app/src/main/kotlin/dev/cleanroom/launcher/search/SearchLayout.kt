package dev.cleanroom.launcher.search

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
    val engine: WebEngine,
    val browserAvailable: Boolean,
    val storeAvailable: Boolean,
    val contacts: SectionData<ContactHit>?,
    val settings: SectionData<SettingsEntry>?,
    val messages: SectionData<MessageHit>?,
    val contactsExpanded: Boolean,
    val noAppsText: String,
)

/** Section layout, caps and Enter target rules of spec 07 §1 and §6. */
object SearchLayout {
    const val CONTACTS_COLLAPSED = 3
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
                if (i.contactsExpanded || all.size <= CONTACTS_COLLAPSED) all.forEach { tail.add(SearchItem.Contact(it)) }
                else {
                    all.take(CONTACTS_COLLAPSED).forEach { tail.add(SearchItem.Contact(it)) }
                    tail.add(SearchItem.ShowMore(all.size - CONTACTS_COLLAPSED))
                }
            }
        }
        // Device settings
        if (i.settingsOn && longEnough && i.settings != null && i.settings.rows.isNotEmpty()) {
            tail.add(SearchItem.Header(Section.SETTINGS))
            i.settings.rows.take(SETTINGS_MAX).forEach { tail.add(SearchItem.Setting(it)) }
        }
        // Messages
        if (i.messagesOn && longEnough && i.messages != null) {
            val m = i.messages
            if (m.permissionMissing) {
                tail.add(SearchItem.Header(Section.MESSAGES)); tail.add(SearchItem.Permission(Section.MESSAGES))
            } else if (m.rows.isNotEmpty()) {
                tail.add(SearchItem.Header(Section.MESSAGES))
                m.rows.take(MESSAGES_MAX).forEach { tail.add(SearchItem.Sms(it)) }
            }
        }

        // Apps area
        val webShown = i.engine != WebEngine.OFF && i.browserAvailable
        if (i.apps.isNotEmpty()) {
            out.addAll(i.apps)
        } else {
            if (tail.isEmpty()) out.add(SearchItem.Message(i.noAppsText))
            if (i.storeAvailable) out.add(SearchItem.StoreAction(q))
        }
        out.addAll(tail)

        if (webShown) {
            out.add(SearchItem.Header(Section.WEB))
            AddressDetector.toUrl(q)?.let { out.add(SearchItem.AddressRow(it)) }
            out.add(SearchItem.WebRow(q, i.engine, enterTarget = i.apps.isEmpty()))
        }
        return out
    }

    /** The row Enter acts on: the top app, else the web row, else nothing (§6.1). */
    fun enterTarget(items: List<SearchItem>): SearchItem? =
        items.firstOrNull { it is SearchItem.Result } ?: items.firstOrNull { it is SearchItem.WebRow }
}
