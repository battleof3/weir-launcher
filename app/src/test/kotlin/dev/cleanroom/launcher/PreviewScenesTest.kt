package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.GroupPreview
import dev.cleanroom.launcher.preview.Samples
import dev.cleanroom.launcher.settings.SettingsTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Task 025 F3: what stands behind each setting, and the invented contents. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class PreviewScenesTest {
    private val c get() = RuntimeEnvironment.getApplication()

    @Test fun everyMarkOfTheTableIsKnown() {
        val known = setOf("Home", "List", "Strip", "Search", "Notice, Home", "Notice, list", "own page", "the button's menu", "–")
        assertEquals(emptyList<String>(), SettingsTable.ALL.filter { it.behind !in known }.map { it.id })
    }

    @Test fun settingsThatMoveOrDrawIconsAreInTheTable() {
        for (id in SettingsActivity.MOVEMENTS + SettingsActivity.PICTURES) assertTrue(id, SettingsTable.ALL.any { it.id == id && it.behind in setOf("Home", "List") })
    }

    /** Read from the file: these tests run without the app's resources. */
    @Test fun theSampleTextFindsTheSampleNames() {
        val all = Regex("<string name=\"(sample_[a-z_0-9]+)\">([^<]*)<").findAll(java.io.File("src/main/res/values/strings.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }
        val q = all.getValue("sample_query")
        val names = all.filterKeys { it.startsWith("sample_contact_") }.values
        val messages = all.filterKeys { it.startsWith("sample_message_") }.values
        assertEquals(8, names.size); assertEquals(6, messages.size)
        for (n in names) assertTrue(n, n.startsWith(q, ignoreCase = true))
        for (m in messages) assertTrue(m, m.split(' ').any { it.startsWith(q, ignoreCase = true) })
    }

    @Test fun noAppNoSampleNotification() {
        assertTrue(Samples.Notice(c, progress = false).previews(GroupPreview.SUMMARY, callProgress = false, apps = emptyList()).isEmpty())
    }
}
