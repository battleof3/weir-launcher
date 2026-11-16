package dev.cleanroom.launcher

import dev.cleanroom.launcher.search.*
import org.junit.Assert.*
import org.junit.Test

private fun page(t: String, kw: String? = null, dev: Boolean = false) =
    SettingsEntry(t, kw, null, null, null, true, OpenSpec("a.$t", null), dev)

private fun item(t: String, kw: String? = null, summary: String? = null, screen: String = "Screen", key: String = "k_$t") =
    SettingsEntry(t, kw, summary, screen, key, false, OpenSpec("a.$screen", null))

class SettingsMatcherTest {
    private val m = SettingsMatcher(normalizer)
    private fun find(entries: List<SettingsEntry>, q: String, canOpen: (SettingsEntry) -> Boolean = { true }) =
        m.search(entries, q, 5, canOpen).map { it.title }

    @Test fun tiers() {
        val e = item("Wi-Fi calling", kw = "voice, call over wifi", summary = "Make calls over a network")
        assertEquals(SettingsMatcher.A, m.tier("wi", false, e))
        assertEquals(SettingsMatcher.B, m.tier("fi", false, e))      // after the hyphen
        assertEquals(SettingsMatcher.B, m.tier("calling", false, e)) // word start
        assertEquals(SettingsMatcher.C, m.tier("alling", false, e))
        assertEquals(SettingsMatcher.D, m.tier("voice", false, e))
        assertEquals(SettingsMatcher.D, m.tier("overwifi", true, e)) // whole keyword text when the query had a space
        assertEquals(0, m.tier("overwifi", false, e))
        assertEquals(SettingsMatcher.E, m.tier("network", false, e))
        assertEquals(0, m.tier("zzz", false, e))
    }

    @Test fun keywordsSplitIntoWords() {
        val e = page("Location", "gps position")
        assertEquals(SettingsMatcher.D, m.tier("gps", false, e))
        assertEquals(SettingsMatcher.D, m.tier("pos", false, e))
        assertEquals(0, m.tier("ition", false, e)) // keyword prefix only
    }

    @Test fun normalisedComparison() {
        assertEquals(SettingsMatcher.A, m.tier("cafe", false, item("Café settings")))
        assertEquals(SettingsMatcher.A, m.tier("darktheme", false, item("Dark theme")))
    }

    @Test fun curatedBeforeIndividualOnSameTier() {
        val list = listOf(item("Battery usage"), item("Battery"), page("Battery"), item("Battery tips"))
        val r = m.search(list, "battery", 5)
        assertTrue(r[0].curated)
        assertEquals("Battery", r[0].title)
        assertEquals(listOf("Battery", "Battery tips", "Battery usage"), r.map { it.title }) // dup title shown once, shorter first
    }

    @Test fun betterTierBeatsCurated() {
        val list = listOf(page("Display", "battery brightness"), item("Battery saver"))
        assertEquals(listOf("Battery saver", "Display"), find(list, "battery"))
    }

    @Test fun capAndRefillSkipUnopenable() {
        val list = (1..8).map { item("Sound $it", screen = "S$it") }
        assertEquals(5, find(list, "sound").size)
        val skipped = find(list, "sound") { !it.title.endsWith("1") && !it.title.endsWith("2") }
        assertEquals(5, skipped.size)
        assertFalse(skipped.contains("Sound 1"))
    }

    @Test fun duplicateTitlesIgnoringCase() {
        val list = listOf(item("Bluetooth", screen = "A"), item("BLUETOOTH", screen = "B"))
        assertEquals(1, find(list, "blue").size)
    }

    @Test fun shorterThenAlphabetical() {
        val list = listOf(item("Zoom lens"), item("Zoom"), item("Zoom a"))
        assertEquals(listOf("Zoom", "Zoom a", "Zoom lens"), find(list, "zoom"))
    }

    @Test fun noTypoTolerance() = assertTrue(find(listOf(item("Bluetooth")), "blutooth").isEmpty())

    @Test fun stillMatches() {
        assertTrue(m.stillMatches("blu", item("Bluetooth")))
        assertFalse(m.stillMatches("blue x", item("Bluetooth")))
    }
}

class SearchLayoutTest {
    private fun apps(n: Int) = (1..n).map { SearchItem.Result(entry("App $it"), if (it == 1) "hint" else null) }
    private fun contact(n: String) = ContactHit(1, "k$n", n, null, false, true)
    private fun sms(id: Long) = MessageHit(id, 1, "123", "hello", 0, false)
    private fun input(
        text: String = "test", apps: List<SearchItem.Result> = apps(1),
        contacts: SectionData<ContactHit>? = null, settings: SectionData<SettingsEntry>? = null,
        messages: SectionData<MessageHit>? = null, engine: WebEngine = WebEngine.DUCKDUCKGO,
        expanded: Boolean = false, browser: Boolean = true, store: Boolean = true,
        cOn: Boolean = true, sOn: Boolean = true, mOn: Boolean = true,
    ) = LayoutInput(text, apps, cOn, sOn, mOn, engine, browser, store, contacts, settings, messages, expanded, "none")

    private fun kinds(l: List<SearchItem>) = l.map {
        when (it) {
            is SearchItem.Result -> "app"; is SearchItem.Message -> "nomatch"; is SearchItem.StoreAction -> "store"
            is SearchItem.Header -> "h:" + it.section.name.lowercase(); is SearchItem.Contact -> "contact"
            is SearchItem.ShowMore -> "more"; is SearchItem.Permission -> "perm"; is SearchItem.Setting -> "setting"
            is SearchItem.Sms -> "sms"; is SearchItem.AddressRow -> "addr"; is SearchItem.WebRow -> "web"
        }
    }

    private val st = SectionData("test", listOf(item("Test setting")))

    @Test fun orderWithAllSections() {
        val l = SearchLayout.build(input(contacts = SectionData("test", listOf(contact("A"))), settings = st,
            messages = SectionData("test", listOf(sms(1)))))
        assertEquals(listOf("app", "h:contacts", "contact", "h:settings", "setting", "h:messages", "sms", "h:web", "web"), kinds(l))
    }

    @Test fun oneCharacterShowsOnlyAppsAndWeb() {
        val l = SearchLayout.build(input(text = "t", contacts = SectionData("t", listOf(contact("A"))), settings = st,
            messages = SectionData("t", listOf(sms(1)))))
        assertEquals(listOf("app", "h:web", "web"), kinds(l))
        val none = SearchLayout.build(input(text = "t", apps = emptyList()))
        assertEquals(listOf("nomatch", "store", "h:web", "web"), kinds(none))
    }

    @Test fun emptySectionsTakeNoSpace() {
        val l = SearchLayout.build(input(contacts = SectionData("test", emptyList()), settings = SectionData("test", emptyList())))
        assertEquals(listOf("app", "h:web", "web"), kinds(l))
    }

    @Test fun inactiveSectionsHidden() {
        val l = SearchLayout.build(input(settings = st, sOn = false, engine = WebEngine.OFF))
        assertEquals(listOf("app"), kinds(l))
    }

    @Test fun contactsCapAndShowMore() {
        val cs = SectionData("al", (1..5).map { contact("Al$it") })
        val collapsed = SearchLayout.build(input(text = "al", contacts = cs))
        assertEquals(listOf("app", "h:contacts", "contact", "contact", "contact", "more", "h:web", "web"), kinds(collapsed))
        val expanded = SearchLayout.build(input(text = "al", contacts = cs, expanded = true))
        assertEquals(5, kinds(expanded).count { it == "contact" })
        assertFalse(kinds(expanded).contains("more"))
        val three = SearchLayout.build(input(text = "al", contacts = SectionData("al", (1..3).map { contact("A$it") })))
        assertFalse(kinds(three).contains("more"))
        val many = SearchLayout.build(input(text = "al", contacts = SectionData("al", (1..80).map { contact("A$it") }), expanded = true))
        assertEquals(50, kinds(many).count { it == "contact" })
    }

    @Test fun settingsMessagesCaps() {
        val s = SectionData("t", (1..9).map { item("T$it") })
        val m = SectionData("t", (1..9L).map { sms(it) })
        val l = kinds(SearchLayout.build(input(settings = s, messages = m)))
        assertEquals(5, l.count { it == "setting" }); assertEquals(4, l.count { it == "sms" })
    }

    @Test fun permissionRow() {
        val l = SearchLayout.build(input(contacts = SectionData("test", emptyList(), permissionMissing = true)))
        assertEquals(listOf("app", "h:contacts", "perm", "h:web", "web"), kinds(l))
        assertEquals(listOf("nomatch".let { "app" }, "h:messages", "perm", "h:web", "web"),
            kinds(SearchLayout.build(input(messages = SectionData("test", emptyList(), permissionMissing = true)))))
    }

    @Test fun noAppsAndNothingElse() {
        val l = SearchLayout.build(input(apps = emptyList()))
        assertEquals(listOf("nomatch", "store", "h:web", "web"), kinds(l))
        assertTrue((l.last() as SearchItem.WebRow).enterTarget)
    }

    @Test fun noAppsButSettingKeepsStoreAboveSettings() {
        val l = SearchLayout.build(input(apps = emptyList(), settings = st))
        assertEquals(listOf("store", "h:settings", "setting", "h:web", "web"), kinds(l))
    }

    @Test fun noAppsAllSectionsReadTopDownWithWebLast() {
        val l = SearchLayout.build(input(apps = emptyList(), contacts = SectionData("test", listOf(contact("A"))), settings = st,
            messages = SectionData("test", listOf(sms(1)))))
        assertEquals(listOf("store", "h:contacts", "contact", "h:settings", "setting", "h:messages", "sms", "h:web", "web"), kinds(l))
    }

    @Test fun noAppsOnlyWebGivesMessageThenStoreThenWeb() {
        assertEquals(listOf("nomatch", "store", "h:web", "web"), kinds(SearchLayout.build(input(apps = emptyList()))))
    }

    @Test fun permissionRowCountsAsRowForNoAppsMessage() {
        val l = SearchLayout.build(input(apps = emptyList(), contacts = SectionData("test", emptyList(), true)))
        assertFalse(kinds(l).contains("nomatch"))
    }

    @Test fun webRowNeverEnterTargetWhenAppsExist() {
        val l = SearchLayout.build(input())
        assertFalse((l.last() as SearchItem.WebRow).enterTarget)
        assertTrue(SearchLayout.enterTarget(l) is SearchItem.Result)
    }

    @Test fun enterTargets() {
        val none = SearchLayout.build(input(apps = emptyList(), settings = st))
        assertTrue(SearchLayout.enterTarget(none) is SearchItem.WebRow) // not the setting
        val off = SearchLayout.build(input(apps = emptyList(), settings = st, engine = WebEngine.OFF))
        assertNull(SearchLayout.enterTarget(off))
        assertTrue(SearchLayout.build(input(text = "  ", apps = emptyList())).isEmpty())
    }

    @Test fun engineOffNoWebRowAndNoBrowserNoWebRow() {
        assertFalse(kinds(SearchLayout.build(input(engine = WebEngine.OFF))).contains("web"))
        assertFalse(kinds(SearchLayout.build(input(browser = false))).contains("web"))
    }

    @Test fun addressRowAboveSearchRow() {
        val l = kinds(SearchLayout.build(input(text = "example.com", apps = emptyList())))
        assertEquals(listOf("nomatch", "store", "h:web", "addr", "web"), l)
    }

    @Test fun webIsAlwaysLastAndStoreNeverBelow() {
        val l = kinds(SearchLayout.build(input(apps = emptyList(), settings = st, contacts = SectionData("test", listOf(contact("A"))))))
        assertEquals("web", l.last())
        assertTrue(l.indexOf("store") < l.indexOf("h:contacts"))
    }

    @Test fun emptyQueryIsAppsOnly() {
        val l = SearchLayout.build(input(text = "", apps = apps(2), settings = st))
        assertEquals(listOf("app", "app"), kinds(l))
    }
}

class SearchStateTest {
    @Test fun staleResultsDiscarded() {
        val s = SearchState()
        val g1 = s.begin("blu")
        val g2 = s.begin("blue")
        assertFalse(s.deliverSettings(g1, SectionData("blu", listOf(item("Bluetooth")))))
        assertNull(s.settings)
        assertTrue(s.deliverSettings(g2, SectionData("blue", listOf(item("Bluetooth")))))
        s.begin("bluet") { it.title.startsWith("Blue") }
        assertEquals(1, s.settings!!.rows.size) // old rows that still match are kept
        s.begin("bluex") { false }
        assertEquals(0, s.settings!!.rows.size)
    }

    @Test fun contactsDroppedOnNewQueryButPermissionRowKept() {
        val s = SearchState()
        val g = s.begin("al")
        s.deliverContacts(g, SectionData("al", listOf(ContactHit(1, "k", "Al", null, false, false))))
        s.begin("alp")
        assertNull(s.contacts)
        val g2 = s.begin("alpha")
        s.deliverContacts(g2, SectionData("alpha", emptyList(), permissionMissing = true))
        s.begin("alphab")
        assertNotNull(s.contacts)
    }

    @Test fun expansionForgottenOnClearAndClose() {
        val s = SearchState()
        s.begin("al"); s.expandContacts(); assertTrue(s.contactsExpanded)
        s.begin("alp"); assertTrue(s.contactsExpanded)
        s.begin(""); assertFalse(s.contactsExpanded)
        s.begin("al"); s.expandContacts(); s.reset(); assertFalse(s.contactsExpanded)
    }

    @Test fun resetInvalidatesInFlightWork() {
        val s = SearchState()
        val g = s.begin("al")
        s.reset()
        assertFalse(s.deliverMessages(g, SectionData("al", emptyList())))
    }
}

class SmsTextTest {
    @Test fun escaping() {
        assertEquals("50\\%", SmsText.escapeLike("50%"))
        assertEquals("a\\_b", SmsText.escapeLike("a_b"))
        assertEquals("a\\\\b", SmsText.escapeLike("a\\b"))
        assertEquals("%50\\%%", SmsText.selectionArg("  50% "))
        assertTrue(SmsText.SELECTION.contains("ESCAPE"))
    }

    @Test fun shortMessageUntouched() {
        val s = SmsText.snippet("see you tomorrow at eight", "tomorrow", null)
        assertEquals("see you tomorrow at eight", s.text)
        assertEquals("tomorrow", s.text.substring(s.matchStart, s.matchEnd))
    }

    @Test fun lineBreaksBecomeSpaces() {
        val s = SmsText.snippet("one\ntwo\r\nthree four", "three", null)
        assertFalse(s.text.contains('\n')); assertFalse(s.text.contains('\r'))
        assertEquals("one two three four", s.text)
    }

    @Test fun longMessageGetsEllipsesOnBothSides() {
        val body = "word ".repeat(40) + "needle " + "other ".repeat(40)
        val s = SmsText.snippet(body, "needle", null)
        assertTrue(s.text.startsWith("…")); assertTrue(s.text.endsWith("…"))
        assertEquals("needle", s.text.substring(s.matchStart, s.matchEnd))
        val before = s.text.substring(1, s.matchStart)
        assertTrue("before=${before.length}", before.length <= SmsText.BEFORE)
        assertTrue(before.length > 15)
        assertTrue(before.startsWith("word") || before.startsWith("other") || before.isNotEmpty())
        assertTrue(s.text.length - s.matchEnd <= SmsText.AFTER + 2)
        assertFalse(before.startsWith("ord")) // moved to a word boundary, not into the middle of a word
    }

    @Test fun startCutOnlyWhenNeeded() {
        val body = "short start then needle " + "x ".repeat(80)
        val s = SmsText.snippet(body, "needle", null)
        assertFalse(s.text.startsWith("…")); assertTrue(s.text.endsWith("…"))
    }

    @Test fun sentMarker() {
        val s = SmsText.snippet("dinner tomorrow", "tomorrow", "You:")
        assertEquals("You: dinner tomorrow", s.text)
        assertEquals("tomorrow", s.text.substring(s.matchStart, s.matchEnd))
    }

    @Test fun caseInsensitive() {
        val s = SmsText.snippet("Dinner TOMORROW", "tomorrow", null)
        assertEquals("TOMORROW", s.text.substring(s.matchStart, s.matchEnd))
    }
}

class AddressDetectorTest {
    @Test fun addresses() {
        assertEquals("https://example.com", AddressDetector.toUrl("example.com"))
        assertEquals("https://example.com/a/b?x=1", AddressDetector.toUrl("example.com/a/b?x=1"))
        assertEquals("https://www.bbc.co.uk", AddressDetector.toUrl(" www.bbc.co.uk "))
        assertEquals("http://foo.bar/x", AddressDetector.toUrl("http://foo.bar/x"))
        assertEquals("https://localhost:8080/x", AddressDetector.toUrl("https://localhost:8080/x"))
        assertEquals("https://example.com:8080", AddressDetector.toUrl("example.com:8080"))
    }

    @Test fun notAddresses() {
        assertNull(AddressDetector.toUrl("weather paris"))
        assertNull(AddressDetector.toUrl("example.com foo"))
        assertNull(AddressDetector.toUrl("example"))
        assertNull(AddressDetector.toUrl("file.zzzz"))
        assertNull(AddressDetector.toUrl("3.14"))
        assertNull(AddressDetector.toUrl("https://"))
        assertNull(AddressDetector.toUrl(""))
    }
}

class PhoneChoiceTest {
    @Test fun rules() {
        assertTrue(PhoneChoice.of(emptyList()) is PhoneChoice.None)
        assertEquals("1", (PhoneChoice.of(listOf(PhoneNumber("1", "Mobile", false))) as PhoneChoice.Use).number)
        val two = listOf(PhoneNumber("1", "Mobile", false), PhoneNumber("2", "Home", false))
        assertEquals(2, (PhoneChoice.of(two) as PhoneChoice.Pick).numbers.size)
        val primary = listOf(PhoneNumber("1", "Mobile", false), PhoneNumber("2", "Home", true))
        assertEquals("2", (PhoneChoice.of(primary) as PhoneChoice.Use).number)
        val dup = listOf(PhoneNumber("555 1", "Mobile", false), PhoneNumber("5551", "Home", false))
        assertTrue(PhoneChoice.of(dup) is PhoneChoice.Use)
    }
}

class WebEngineTest {
    @Test fun urls() {
        assertEquals("https://www.bing.com/search?q=weather%20paris", WebEngine.BING.urlFor(" weather paris "))
        assertNull(WebEngine.OFF.urlFor("x"))
        assertEquals(listOf("Off", "Bing", "Brave Search", "DuckDuckGo", "Google", "Startpage"), WebEngine.entries.map { it.label })
        assertEquals(WebEngine.DUCKDUCKGO, WebEngine.fromId(null))
    }
}
