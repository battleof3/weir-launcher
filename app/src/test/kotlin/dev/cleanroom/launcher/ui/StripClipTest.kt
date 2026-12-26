package dev.cleanroom.launcher.ui

import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class StripClipTest {
    @Test fun movedRowStopsAtTheStripColumn() {
        assertNull(stripClip(0f, 900, 100, stripLeft = true, stripRight = true))
        assertNull(stripClip(200f, 900, 100, stripLeft = true, stripRight = false))
        // Dragged right by 200 with the strip at the right: nothing beyond the resting edge, the indicator's room at the left stays.
        assertEquals(Rect(-900, -100, 700, 200), stripClip(200f, 900, 100, stripLeft = false, stripRight = true))
        assertEquals(Rect(200, -100, 1800, 200), stripClip(-200f, 900, 100, stripLeft = true, stripRight = false))
    }
}
