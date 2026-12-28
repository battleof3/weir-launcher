package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.Density
import dev.cleanroom.launcher.search.*
import dev.cleanroom.launcher.ui.KeyboardRoom
import org.junit.Assert.*
import org.junit.Test

/** Task 021: the order counted from the field, the common step of the slower sections, and the room above the keyboard. */
class SearchFromBottomTest {
    private fun setting(t: String) = SettingsEntry(t, null, null, "Screen", "k_$t", false, OpenSpec("a.Screen", null))
    private fun contacts(vararg n: String) = SectionData("test", n.map { ContactHit(1, "k$it", it, null, false, true) })
    private val settings = SectionData("test", listOf(setting("Test")))
    private val messages = SectionData("test", listOf(MessageHit(1, 1, "123", "hello", 0, false)))
    private fun input(
        apps: Int = 1, contacts: SectionData<ContactHit>? = null, settings: SectionData<SettingsEntry>? = null, messages: SectionData<MessageHit>? = null,
        expanded: Boolean = false, store: Boolean = true, web: Boolean = true, waiting: Boolean = false, messageShown: Boolean = false, hinted: String? = null, text: String = "test",
    ) = LayoutInput(text, (1..apps).map { SearchItem.Result(entry("App $it"), null) }, true, true, true, web, "Web", store, Density.STANDARD, contacts, settings, messages, expanded, "none",
        waiting, messageShown, hinted)
    private fun up(i: LayoutInput) = SearchLayout.fromField(SearchLayout.build(i))
    private fun ids(l: List<SearchItem>) = l.map { it.id.substringBefore('/') + if (it is SearchItem.Header) "/" + it.section.name.lowercase() else "" }

    @Test fun headingsStandAtTheFarEndOfTheirRows() {
        val l = up(input(apps = 2, contacts = contacts("A", "B", "C", "D"), settings = settings, messages = messages))
        assertEquals(listOf("app", "app", "c", "c", "c", "more", "h/contacts", "s", "h/settings", "sms", "h/messages", "web", "h/web"), ids(l))
    }

    @Test fun onlyHeadingsChangeTheirPlace() {
        val i = input(apps = 2, contacts = contacts("A", "B", "C", "D"), settings = settings, messages = messages)
        val rows = { l: List<SearchItem> -> l.filter { it !is SearchItem.Header }.map { it.id } }
        assertEquals(rows(SearchLayout.build(i)), rows(up(i)))
    }

    @Test fun specialRows() {
        assertEquals(listOf("msg", "store", "web", "h/web"), ids(up(input(apps = 0))))
        assertEquals(listOf("store", "s", "h/settings", "web", "h/web"), ids(up(input(apps = 0, settings = settings))))
        assertEquals(listOf("app", "perm", "h/contacts", "web", "h/web"), ids(up(input(contacts = SectionData("test", emptyList(), permissionMissing = true)))))
        assertEquals(listOf("app", "app"), ids(up(input(apps = 2, text = "", contacts = contacts("A")))))
        assertEquals(emptyList<String>(), ids(up(input(apps = 0, text = ""))))
    }

    @Test fun showMoreGrowsAwayFromTheField() {
        val names = contacts("A", "B", "C", "D", "E")
        val before = up(input(contacts = names)).map { it.id }; val after = up(input(contacts = names, expanded = true)).map { it.id }
        val near = before.indexOf("more")
        assertEquals(before.take(near), after.take(near))
        assertEquals("c/kDfalse", after[near])
    }

    @Test fun theMessageAndTheHintWaitForTheStep() {
        assertEquals(listOf("store", "web", "h/web"), ids(up(input(apps = 0, waiting = true))))
        assertNull(SearchLayout.enterTarget(up(input(apps = 0, waiting = true))))
        assertEquals("a message that stands there stays", "msg", up(input(apps = 0, waiting = true, messageShown = true))[0].id)
        assertTrue(SearchLayout.enterTarget(up(input(apps = 0, waiting = false))) is SearchItem.WebRow)
    }

    @Test fun aRowThatStaysKeepsTheHintWhileWaiting() {
        val i = input(apps = 0, contacts = contacts("A", "B"), waiting = true, hinted = "c/kBfalse")
        assertEquals("c/kBfalse", SearchLayout.enterTarget(up(i))?.id)
        assertEquals("the step gives it to the first one", "c/kAfalse", SearchLayout.enterTarget(up(input(apps = 0, contacts = contacts("A", "B"))))?.id)
    }

    @Test fun slowerSectionsComeTogether() {
        val a = Answers()
        a.ask(listOf(Section.CONTACTS, Section.SETTINGS, Section.MESSAGES))
        assertTrue(a.waiting)
        assertFalse(a.answered(Section.SETTINGS)); assertFalse(a.answered(Section.CONTACTS)); assertTrue(a.waiting)
        assertTrue("the last answer is the step", a.answered(Section.MESSAGES)); assertFalse(a.waiting); assertFalse(a.over())
    }

    @Test fun theStepComesAtTheLatestWhenTheTimeIsOver() {
        val a = Answers()
        a.ask(listOf(Section.CONTACTS, Section.SETTINGS)); a.answered(Section.SETTINGS)
        assertTrue(a.over()); assertFalse(a.waiting)
        assertFalse("a source that answers later is no step any more", a.answered(Section.CONTACTS))
        a.ask(emptyList()); assertFalse("nobody was asked", a.waiting)
        a.ask(listOf(Section.CONTACTS)); a.ask(listOf(Section.SETTINGS)); assertTrue("each query starts over", a.answered(Section.SETTINGS))
        assertTrue(Answers.WAIT_MS == 300L)
    }

    @Test fun theSameQueryAgainKeepsItsMessages() {
        val s = SearchState(); s.deliverMessages(s.begin("al"), messages)
        s.begin("al"); assertSame(messages, s.messages)
        s.begin("ala"); assertNull("another text drops them", s.messages)
    }

    @Test fun theFieldStandsAboveTheHighestOfThree() {
        fun at(bar: Int, ime: Int, hidden: Int) = KeyboardRoom.settled(bar, ime, KeyboardRoom.strip(bar, ime, hidden))
        assertEquals("the bar alone", 60, at(60, 0, 60)); assertEquals("the keyboard", 750, at(60, 750, 750))
        assertEquals("suggestions above the keys", 860, at(60, 750, 860)); assertEquals("suggestions alone", 170, at(60, 0, 170))
        assertEquals("a visible area that says less doesn't count", 750, at(60, 750, 0))
    }

    @Test fun aSuggestionsBarRidesOnTheKeys() {
        assertEquals(60, KeyboardRoom.moving(60, 0, 0)); assertEquals(410, KeyboardRoom.moving(60, 300, 110)); assertEquals(860, KeyboardRoom.moving(60, 750, 110))
        assertEquals("never below the navigation bar", 60, KeyboardRoom.moving(60, 20, 0))
        assertEquals("the end of the way is the place at rest", KeyboardRoom.settled(60, 750, 110), KeyboardRoom.moving(60, 750, 110))
    }
}

/** The title around a typed query on a narrow screen. */
class QueryTitleTest {
    private fun pick(vararg rooms: Float, query: Float) = dev.cleanroom.launcher.ui.QueryTitle.pick(rooms.toList(), query, 20f)
    @Test fun theLongestFormWithRoomForTheQuery() {
        assertEquals(0, pick(100f, 200f, 300f, query = 90f))
        assertEquals("a long query may be cut", 0, pick(100f, 200f, 300f, query = 900f))
        assertEquals("a short one is not", 1, pick(30f, 200f, 300f, query = 40f))
        assertEquals("the short form is no better", 2, pick(-40f, 10f, 200f, query = 900f))
        assertEquals("no room anywhere", 2, pick(-40f, -10f, 5f, query = 900f))
    }
}
