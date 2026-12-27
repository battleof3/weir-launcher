package dev.cleanroom.launcher.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.lang.ref.WeakReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Round 32, 011 T5: the closed icon chooser kept a page of icons (7 MB) until Home was built again. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class DropCellsTest {
    private class Cells(var count: Int) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        val made = ArrayList<WeakReference<View>>()
        override fun getItemCount() = count
        override fun onCreateViewHolder(parent: ViewGroup, type: Int) =
            object : RecyclerView.ViewHolder(View(parent.context).apply { layoutParams = RecyclerView.LayoutParams(-1, 100) }) {}.also { made.add(WeakReference(it.itemView)) }
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, p: Int) = Unit
    }

    @Test fun aHiddenListKeepsNoCell() {
        val list = RecyclerView(Robolectric.buildActivity(Activity::class.java).setup().get())
        val cells = Cells(40)
        list.layoutManager = GridLayoutManager(list.context, 5); list.adapter = cells
        list.measure(View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY))
        list.layout(0, 0, 500, 1000)
        assertTrue(list.childCount >= 40)
        // As the chooser closes: hidden, then emptied. Emptying the adapter alone leaves every cell in place.
        list.visibility = View.GONE
        cells.count = 0; cells.notifyDataSetChanged()
        assertTrue(list.childCount >= 40)
        list.dropCells()
        assertEquals(0, list.childCount)
        assertEquals(0, list.recycledViewPool.getRecycledViewCount(0))
        for (i in 0 until 50) { if (cells.made.all { it.get() == null }) break; System.gc(); Thread.sleep(20) }
        assertEquals(0, cells.made.count { it.get() != null })
        // Opened again, it shows its cells as before.
        list.visibility = View.VISIBLE; cells.count = 10; cells.notifyDataSetChanged()
        list.measure(View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY))
        list.layout(0, 0, 500, 1000)
        assertEquals(10, list.childCount)
    }
}
