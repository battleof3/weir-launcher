package dev.cleanroom.launcher

import dev.cleanroom.launcher.search.CuratedPages
import dev.cleanroom.launcher.search.FeatureGate
import dev.cleanroom.launcher.search.OpenSpec
import dev.cleanroom.launcher.search.SettingsEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeatureGateTest {
    private fun e(title: String, key: String?, action: String? = null, kw: String? = null) =
        SettingsEntry(title, kw, null, "Screen", key, false, OpenSpec(action, "a/b"))

    @Test fun nfcEntriesNeedNfc() {
        assertEquals(FeatureGate.NFC, FeatureGate.requiredFeature(e("Use NFC", "toggle_nfc", "android.settings.NFC_SETTINGS")))
        assertEquals(FeatureGate.NFC, FeatureGate.requiredFeature(e("Launch via NFC", "special_access")))
        assertEquals(FeatureGate.NFC, FeatureGate.requiredFeature(e("Default payment app", "nfc_payment_app")))
        assertEquals(FeatureGate.NFC, FeatureGate.requiredFeature(CuratedPages.all.first { it.title == "NFC" }))
    }

    @Test fun otherEntriesNeedNothing() {
        assertNull(FeatureGate.requiredFeature(e("Screen timeout", "screen_timeout", "android.settings.DISPLAY_SETTINGS")))
        assertNull(FeatureGate.requiredFeature(e("Infancy", "infancy")))
        assertEquals(1, CuratedPages.all.count { FeatureGate.requiredFeature(it) != null })
    }
}
