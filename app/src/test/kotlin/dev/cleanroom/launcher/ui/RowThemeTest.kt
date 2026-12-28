package dev.cleanroom.launcher.ui

import android.app.Activity
import dev.cleanroom.launcher.theme.ThemeLooks
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.Themes
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** QA r28 p4a: two rows of the light app list kept the dark variant's text shadow after a change of variant. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class RowThemeTest {
    private fun choose(t: dev.cleanroom.launcher.theme.Theme) =
        ReflectionHelpers.setStaticField(ThemeManager::class.java, "current", t)

    @After fun restore() = choose(Themes.defaultResolved)

    @Test fun aRowKeptAsideTakesTheThemeWhenItComesBack() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val row = AppRowView(activity, 100) // made under one theme, not attached: as a cached row
        val light = ThemeLooks.daylight(null)
        choose(light)
        activity.setContentView(row)
        assertSame(light, ReflectionHelpers.getField<Any>(row, "th"))
    }
}
