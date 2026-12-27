package dev.cleanroom.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Text over the wallpaper isn't cut off at its view's edges, so it must not draw before the view has a place. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class HomeTextTest {
    private class Counting : Canvas(Bitmap.createBitmap(400, 100, Bitmap.Config.ARGB_8888)) {
        var texts = 0
        override fun drawText(text: CharSequence, start: Int, end: Int, x: Float, y: Float, paint: Paint) { texts++ }
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { texts++ }
        override fun drawText(text: String, start: Int, end: Int, x: Float, y: Float, paint: Paint) { texts++ }
        override fun drawText(text: CharArray, index: Int, count: Int, x: Float, y: Float, paint: Paint) { texts++ }
        override fun drawTextRun(text: CharSequence, start: Int, end: Int, contextStart: Int, contextEnd: Int, x: Float, y: Float, isRtl: Boolean, paint: Paint) { texts++ }
        override fun drawTextRun(text: CharArray, index: Int, count: Int, contextIndex: Int, contextCount: Int, x: Float, y: Float, isRtl: Boolean, paint: Paint) { texts++ }
    }

    @Test fun aLineWithoutAPlaceDrawsNothing() {
        val v = HomeTextView(RuntimeEnvironment.getApplication()).apply { text = "Team lunch"; setShadowLayer(6f, 0f, 1f, 0xFF000000.toInt()) }
        val any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        v.measure(any, any)
        assertEquals(0, Counting().also { v.draw(it) }.texts)
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        assertTrue(Counting().also { v.draw(it) }.texts > 0)
    }
}
