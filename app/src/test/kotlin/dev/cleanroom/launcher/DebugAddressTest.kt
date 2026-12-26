package dev.cleanroom.launcher

import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import dev.cleanroom.launcher.icons.IconDebug
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** QA r28 p1, 011 T11: the stored stand-in address is read off the main thread, and the first use still gets it. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class DebugAddressTest {
    @Test fun firstUseRightAfterTheStartHasTheStoredAddress() {
        val c = RuntimeEnvironment.getApplication()
        c.getSharedPreferences("debug_icons", Context.MODE_PRIVATE).edit().putString("base", "http://127.0.0.1:8766").commit()
        IconDebug.init(c)
        // Release builds have no stand-in at all.
        assertEquals(if (BuildConfig.DEBUG) "http://127.0.0.1:8766" else null, IconDebug.standIn())
    }
}
