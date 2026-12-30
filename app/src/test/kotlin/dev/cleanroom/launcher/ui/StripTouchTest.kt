package dev.cleanroom.launcher.ui

import dev.cleanroom.launcher.list.StripItem
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Where a touch belongs to the strip (024 B2): on Home a swipe that starts right above it is not a scrub. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class StripTouchTest {
    private val v = ScrubberView(RuntimeEnvironment.getApplication()).apply {
        items = listOf(StripItem.Favorites) + ('A'..'Z').map { StripItem.Letter(it.toString()) } + StripItem.More
        layout(0, 0, 1080, 2400)
    }

    @Test fun aboveTheFirstEntry() {
        for (left in listOf(false, true)) {
            val x = if (left) 5f else 1075f; val top = v.touchRect(left).top.toFloat(); val half = (v.centerY(1, left) - v.centerY(0, left)) / 2
            fun at(y: Float) = v.hits(x, y)
            v.startsAbove = { true }
            assertEquals("in the app list", listOf(false, true, true), listOf(at(top - half - 2), at(top - half + 2), at(top + 2)))
            v.startsAbove = { false }
            assertEquals("on Home", listOf(false, false, false, true), listOf(at(top - half + 2), at(top - 8), at(top - 1), at(top + 2)))
            assertEquals("the lower end is the same", true, at(v.touchBottom(left) - 1) && !at(v.touchBottom(left) + 1))
        }
    }
}
