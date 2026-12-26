package dev.cleanroom.launcher.ui

import android.animation.ValueAnimator
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * QA r28 p4a (004 T29): the system's setting says no animations while the process still animates (its copy of the scale is stale).
 * The row-level motion asks the setting itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class StaleAnimatorScaleTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun holder(): RowHolderLike = RowHolderLike(View(context))
    private class RowHolderLike(v: View) : RecyclerView.ViewHolder(v)

    private fun scale(s: Float) {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, s)
        // The process's own copy stays at 1, whatever the setting says.
        ReflectionHelpers.callStaticMethod<Unit>(ValueAnimator::class.java, "setDurationScale", ReflectionHelpers.ClassParameter.from(Float::class.javaPrimitiveType, 1f))
    }

    @Test fun rowsAreRemovedAddedMovedAndChangedAtOnce() {
        scale(0f)
        assertTrue(ValueAnimator.areAnimatorsEnabled()) // the stale copy
        for (slide in listOf(true, false)) {
            val a = PreviewItemAnimator(slide)
            assertFalse(a.animateRemove(holder()))
            assertFalse(a.animateAdd(holder()))
            assertFalse(a.animateMove(holder(), 0, 100, 0, 0))
            assertFalse(a.animateChange(holder(), holder(), 0, 100, 0, 0))
            assertFalse(a.isRunning)
        }
    }

    @Test fun rowsStillAnimateWithAnimationsOn() {
        scale(1f)
        val a = PreviewItemAnimator(slide = true)
        assertTrue(a.animateRemove(holder()))
        assertTrue(a.isRunning)
        a.endAnimations()
    }

    @Test fun aSwipedRowSpringsBackAtOnce() {
        scale(0f)
        val row = View(context)
        FrameLayout(context).addView(row)
        row.layout(0, 0, 900, 100)
        row.translationX = -200f
        HorizontalSwipe(row, enabled = { true }, dismissable = { true }, onDismiss = {}).springBack()
        assertEquals(0f, row.translationX, 0f)
    }
}
