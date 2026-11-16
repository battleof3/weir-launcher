package dev.cleanroom.launcher

import dev.cleanroom.launcher.notif.AppId
import dev.cleanroom.launcher.notif.Msg
import dev.cleanroom.launcher.notif.NotifData
import dev.cleanroom.launcher.notif.NotifEngine
import dev.cleanroom.launcher.notif.PanelText
import org.junit.Assert.assertEquals
import org.junit.Test

/** Optional "last messages" list in the panel (answer 004 item 3): off by default, ordering unaffected. */
class PanelTextTest {
    private val app = AppId("chat.app", 0)
    private val msgs = listOf(Msg("Bob", "one"), Msg("Bob", "two"), Msg("Bob", "three"), Msg(null, "four"))
    private val chat = NotifData("c", app, conversation = true, title = "Bob", text = "four", messages = msgs, postTime = 1)
    private val plain = NotifData("p", app, title = "Plain", text = "body", longText = "long body", postTime = 2)

    @Test fun offListsConversationLikeAnyNotification() = assertEquals("four", PanelText.body(chat, false))

    @Test fun onListsLastThreeMessagesWithSenders() = assertEquals("Bob: two\nBob: three\nfour", PanelText.body(chat, true))

    @Test fun onDoesNotChangeOrdinaryNotifications() {
        assertEquals("long body", PanelText.body(plain, true))
        assertEquals("long body", PanelText.body(plain, false))
    }

    @Test fun singleMessageConversationIsPlainInBothModes() {
        val one = chat.copy(messages = msgs.take(1))
        assertEquals("four", PanelText.body(one, true))
    }

    @Test fun orderingIsTheSameInBothModes() {
        val e = NotifEngine().also { it.post(plain); it.post(chat) }
        assertEquals(listOf("c", "p"), e.panel(app).map { it.n.key }) // conversations first (06 §5), independent of the setting
    }
}
