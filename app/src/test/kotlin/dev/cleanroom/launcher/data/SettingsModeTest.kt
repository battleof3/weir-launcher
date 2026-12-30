package dev.cleanroom.launcher.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** Task 025 B1 and T9: the mode is decided once. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class SettingsModeTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val prefs: SharedPreferences get() = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private fun store() = SettingsStore(c, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)
    private fun updated(yes: Boolean) = Shadows.shadowOf(c.packageManager).getInternalMutablePackageInfo(c.packageName).let { it.firstInstallTime = 1000; it.lastUpdateTime = if (yes) 2000 else 1000 }

    @Test fun theDecision() {
        assertEquals("simple", SettingsMode.decide(false, { false }, false))
        assertEquals("advanced", SettingsMode.decide(false, { true }, false))
        assertEquals("advanced", SettingsMode.decide(false, { false }, true))
        assertNull(SettingsMode.decide(true, { throw AssertionError() }, true))
    }

    @Test fun aNewInstallIsSimpleAndStaysSo() {
        updated(false)
        val s = store()
        assertFalse(s.advanced.value)
        s.update { it.copy(stripLeft = true) }
        updated(true) // the next version
        assertFalse(store().advanced.value)
    }

    @Test fun anUpdateIsAdvancedAlsoWithNothingStored() { updated(true); assertTrue(store().advanced.value); updated(false); assertTrue(store().advanced.value) }

    @Test fun whatWasStoredMeansAnUpdate() { updated(false); prefs.edit().putBoolean("strip_left", true).commit(); assertTrue(store().advanced.value); assertTrue(store().current().stripLeft) }

    @Test fun aChoiceStays() {
        updated(true)
        store().setAdvanced(false)
        assertFalse(store().advanced.value)
    }

    @Test fun damagedIsAdvanced() {
        updated(false)
        for (bad in listOf<(SharedPreferences.Editor) -> Unit>({ it.putString("settings_mode", "???") }, { it.putInt("settings_mode", 3) })) {
            prefs.edit().putBoolean("strip_left", true).also(bad).commit()
            assertTrue(store().advanced.value); assertTrue(store().current().stripLeft)
        }
    }

    @Test fun theSwitchChangesNoSetting() {
        updated(true)
        val s = store(); s.update { it.copy(stripLeft = true, companion = "cat") }
        val before = prefs.all - "settings_mode"; val was = s.current()
        s.setAdvanced(false); s.setAdvanced(true); s.setAdvanced(false)
        assertEquals(before, prefs.all - "settings_mode"); assertTrue(was === s.current())
    }
}
