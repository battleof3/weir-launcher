package dev.cleanroom.launcher.ui

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class RowSwipeTest {
    /** QA r28 p4a (004 T24 to T26): the list was clipped again at the row's next draw, and the indicator with it. */
    @Test fun listStaysUnclippedWhileARowIsSwiped() {
        val context = RuntimeEnvironment.getApplication()
        val list = FrameLayout(context)
        val row = View(context)
        list.addView(row)
        row.layout(0, 0, 900, 100)
        val plate = dev.cleanroom.launcher.icons.IconStyle.SYSTEM.plate
        FacePainter.clip(list, plate)
        assertTrue(list.clipChildren)

        val swipe = HorizontalSwipe(row, enabled = { true }, dismissable = { true }, onDismiss = {})
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float) = MotionEvent.obtain(down, down + 100, action, x, 50f, 0).let { swipe.handle(it); it.recycle() }
        send(MotionEvent.ACTION_DOWN, 500f)
        send(MotionEvent.ACTION_MOVE, 350f)
        FacePainter.clip(list, plate)
        assertFalse(list.clipChildren)

        swipe.reset()
        FacePainter.clip(list, plate)
        assertTrue(list.clipChildren)
    }
}
