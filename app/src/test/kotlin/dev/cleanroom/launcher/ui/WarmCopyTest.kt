package dev.cleanroom.launcher.ui

import dev.cleanroom.launcher.list.StripItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import android.os.Looper
import java.time.Duration

/** The copy that warms the strip's large letters after a start must not be seen, and stands where the strip does (QA r30 p3, finding 1). */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class WarmCopyTest {
    private fun strip(left: Boolean, dotLeft: Boolean) = ScrubberView(RuntimeEnvironment.getApplication()).apply {
        leftSide = left; insetTop = 60; insetBottom = 40; extraBottom = 200; reserveLeft = dotLeft
        items = listOf(StripItem.Favorites) + ('A'..'Z').map { StripItem.Letter(it.toString()) } + StripItem.More
        layout(0, 0, 1080, 2400)
    }

    @Test fun itHasTheStripsPlacesOnBothEdges() {
        for (left in listOf(false, true)) for (dotLeft in listOf(false, true)) {
            val s = strip(left, dotLeft); val copy = s.warmCopy().apply { layout(0, 0, 1080, 2400) }
            for (edge in listOf(false, true)) for (i in s.items.indices)
                assertEquals("strip left $left, button left $dotLeft, edge $edge, item $i", s.centerY(i, edge), copy.centerY(i, edge), 0.01f)
        }
    }

    @Test fun itIsNeverVisible() {
        val copy = strip(left = false, dotLeft = true).warmCopy().apply { layout(0, 0, 1080, 2400) }
        assertTrue("before the warm-up: ${copy.alpha}", copy.alpha < 0.01f)
        copy.warmUp()
        for (ms in 0..900 step 30) {
            assertTrue("$ms ms: ${copy.alpha}", copy.alpha < 0.01f)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(30))
        }
    }
}
