package dev.cleanroom.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Task 026 B: the favorites are cut along a straight line at full strength, and what is cut off can't be touched. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RowEndsTest {
    private var clicked = -1

    /** Rows of 100 px in the 350 px from 50 to 400. */
    private fun list(rows: Int) = RowRecyclerView(RuntimeEnvironment.getApplication()).apply {
        layoutManager = LinearLayoutManager(context)
        adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = rows
            override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(View(p.context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 100); setBackgroundColor(Color.WHITE)
            }) {}
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) = h.itemView.setOnTouchListener { _, _ -> clicked = i; true }
        }
        cutTouches = true
        setPadding(0, 50, 0, 50)
        measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(450, View.MeasureSpec.EXACTLY))
        layout(0, 0, 400, 450)
    }

    private fun column(l: RowRecyclerView): String {
        val b = Bitmap.createBitmap(400, 450, Bitmap.Config.ARGB_8888); l.draw(Canvas(b))
        val a = IntArray(450) { Color.alpha(b.getPixel(200, it)) }
        val on = a.indices.filter { a[it] == 255 }
        assertEquals("nothing in between", 450 - on.size, a.count { it == 0 })
        return "${on.first()}..${on.last()}"
    }

    private fun touch(l: RowRecyclerView, y: Float): Int {
        clicked = -1
        val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 200f, y, 0); l.dispatchTouchEvent(e)
        e.action = MotionEvent.ACTION_CANCEL; l.dispatchTouchEvent(e)
        return clicked
    }

    @Test fun rowsAreWholeOrCutAlongALine() {
        val l = list(6)
        assertEquals("50..399", column(l)) // the first row whole at the upper edge
        l.scrollBy(0, 30); assertEquals("50..399", column(l))
        l.scrollBy(0, 1000); assertEquals("50..399", column(l))
        assertEquals("50..349", column(list(3)))
    }

    @Test fun aPullMovesTheRowsWithinTheSameLines() {
        val l = list(6)
        l.debugHold(40f); assertEquals("90..399", column(l))
        l.scrollBy(0, 1000); l.debugHold(-40f); assertEquals("50..359", column(l))
    }

    @Test fun whatIsCutOffCannotBeTouched() {
        val l = list(6); l.scrollBy(0, 30)
        assertEquals(-1, touch(l, 49f)); assertEquals(0, touch(l, 51f))
        assertEquals(3, touch(l, 399f)); assertEquals(-1, touch(l, 401f))
    }
}
