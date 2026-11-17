package dev.cleanroom.launcher

import dev.cleanroom.launcher.notif.stableOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelOrderTest {
    private fun order(shown: List<String>, fresh: List<String>) = stableOrder(shown, fresh, { it })

    @Test fun freshOpenUsesGivenOrder() = assertEquals(listOf("a", "b", "c"), order(emptyList(), listOf("a", "b", "c")))

    @Test fun updatedEntryKeepsItsPosition() =
        assertEquals(listOf("a", "b", "c"), order(listOf("a", "b", "c"), listOf("c", "a", "b"))) // c became newest in §5 order

    @Test fun removedEntryDisappearsOthersStay() = assertEquals(listOf("a", "c"), order(listOf("a", "b", "c"), listOf("c", "a")))

    @Test fun newEntryGoesAfterItsPredecessor() = assertEquals(listOf("a", "n", "b", "c"), order(listOf("a", "b", "c"), listOf("a", "n", "c", "b")))

    @Test fun newFirstEntryGoesToTop() = assertEquals(listOf("n", "a", "b"), order(listOf("a", "b"), listOf("n", "b", "a")))

    @Test fun twoNewEntriesKeepTheirRelativeOrder() = assertEquals(listOf("x", "y", "a", "b"), order(listOf("a", "b"), listOf("x", "y", "b", "a")))

    @Test fun newAtEndStaysAtEnd() = assertEquals(listOf("a", "b", "n"), order(listOf("a", "b"), listOf("a", "b", "n")))

    @Test fun updatesReplaceDataButNotPosition() {
        val shown = listOf("a", "b")
        val fresh = listOf("b" to 2, "a" to 1)
        assertEquals(listOf("a" to 1, "b" to 2), stableOrder(shown, fresh, { it.first }))
    }

    @Test fun allReplaced() = assertEquals(listOf("x", "y"), order(listOf("a", "b"), listOf("x", "y")))
}

class PanelSpeechTest {
    private val f = "Reply to %1\$s"
    @Test fun progressNotRepeated() = assertEquals("Download: Progress 40 percent",
        dev.cleanroom.launcher.notif.PanelText.speech("Download", "Progress 40 percent", "Progress 40 percent", 40))
    @Test fun progressNotRepeatedWhenTextHasNumber() = assertEquals("Download: 40% done",
        dev.cleanroom.launcher.notif.PanelText.speech("Download", "40% done", "Progress 40 percent", 40))
    @Test fun progressAddedWhenTextSilent() = assertEquals("Download: file.zip, Progress 40 percent",
        dev.cleanroom.launcher.notif.PanelText.speech("Download", "file.zip", "Progress 40 percent", 40))
    @Test fun progressOnly() = assertEquals("In progress", dev.cleanroom.launcher.notif.PanelText.speech(null, null, "In progress", null))
    @Test fun replyNamesTheNotification() = assertEquals("Reply to Chat", dev.cleanroom.launcher.notif.PanelText.replySpeech("Reply", "Chat", f))
    @Test fun replyNoRepeat() = assertEquals("Reply", dev.cleanroom.launcher.notif.PanelText.replySpeech("Reply", "Reply", f))
}
