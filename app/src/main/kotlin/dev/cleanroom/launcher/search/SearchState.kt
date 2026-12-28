package dev.cleanroom.launcher.search

/**
 * Generation bookkeeping for the slower sections (spec 07 §1.3). Every new query text starts a new generation;
 * a result tagged with an older generation is thrown away, so rows for an outdated query never appear.
 * Plain data, no Android types.
 */
class SearchState {
    var generation = 0L
        private set
    var text = ""
        private set
    var contacts: SectionData<ContactHit>? = null
        private set
    var settings: SectionData<SettingsEntry>? = null
        private set
    var messages: SectionData<MessageHit>? = null
        private set
    var contactsExpanded = false
        private set

    /**
     * A new query text. Old rows survive only where they are still valid for the new text:
     * settings rows if [settingsStillMatch] says so for each row; permission rows always; contacts if [contactStillMatches]
     * says so for each row (and all of them when the text did not change: a re-run for the same query, e.g. after a settings
     * change, must not take the rows away and put them back, a tap on a button in them could land in the gap, QA r9 T52);
     * messages only for the same text (021 B4: a section that goes and comes back would move the list).
     */
    fun begin(
        newText: String,
        contactStillMatches: (ContactHit) -> Boolean = { false },
        settingsStillMatch: (SettingsEntry) -> Boolean = { false },
    ): Long {
        val same = newText == text
        text = newText
        generation++
        if (newText.trim().isEmpty()) contactsExpanded = false
        contacts = contacts?.let { c ->
            if (c.permissionMissing || same) c
            else SectionData(c.query, c.rows.filter(contactStillMatches)).takeIf { it.rows.isNotEmpty() }
        }
        messages = messages?.takeIf { it.permissionMissing || same }
        settings = settings?.let { s -> SectionData(s.query, s.rows.filter(settingsStillMatch)) }
        return generation
    }

    /** Stores a section result if it belongs to the current generation. Returns whether it was accepted. */
    fun deliverContacts(gen: Long, d: SectionData<ContactHit>): Boolean {
        if (gen != generation) return false
        contacts = d; return true
    }

    fun deliverSettings(gen: Long, d: SectionData<SettingsEntry>): Boolean {
        if (gen != generation) return false
        settings = d; return true
    }

    fun deliverMessages(gen: Long, d: SectionData<MessageHit>): Boolean {
        if (gen != generation) return false
        messages = d; return true
    }

    fun expandContacts() { contactsExpanded = true }

    /** Search closed or reopened: nothing from the old session may linger. */
    fun reset() {
        generation++
        text = ""
        contacts = null; settings = null; messages = null
        contactsExpanded = false
    }

    fun clearSection(section: Section) {
        when (section) {
            Section.CONTACTS -> contacts = null
            Section.SETTINGS -> settings = null
            Section.MESSAGES -> messages = null
            Section.WEB -> Unit
        }
    }
}
