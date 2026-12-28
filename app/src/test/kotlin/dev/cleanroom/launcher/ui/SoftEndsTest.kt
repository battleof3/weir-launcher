package dev.cleanroom.launcher.ui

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

/** QA r28 p4a and p4b: the favorites' ends are soft only where rows are hidden beyond them. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class SoftEndsTest {
    private fun list(rows: Int) = RowRecyclerView(RuntimeEnvironment.getApplication()).apply {
        layoutManager = LinearLayoutManager(context)
        adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = rows
            override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(View(p.context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 100)
            }) {}
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) = Unit
        }
        setPadding(0, 50, 0, 50)
        lay()
    }

    private fun RecyclerView.lay() {
        measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(450, View.MeasureSpec.EXACTLY))
        layout(0, 0, 400, 450)
    }

    @Test fun rowsThatFitHaveNoSoftEnd() {
        val l = list(3)
        assertEquals(0f, l.hiddenAbove(80f), 0f)
        assertEquals(0f, l.hiddenBelow(80f), 0f)
    }

    @Test fun moreRowsThanFit() {
        val l = list(6) // 600 px of rows in 350 px
        assertEquals(0f, l.hiddenAbove(80f), 0f)
        assertEquals(80f, l.hiddenBelow(80f), 0f)
        l.scrollBy(0, 30)
        assertEquals(30f, l.hiddenAbove(80f), 0f)
        l.scrollBy(0, 1000) // the end: the last row is fully in view
        assertEquals(80f, l.hiddenAbove(80f), 0f)
        assertEquals(0f, l.hiddenBelow(80f), 0f)
    }

    /** QA r30 p1b: a step that ends between two pixels leaves a line of the rows' full strength. */
    @Test fun theStepsJoinOnWholePixelsAndNeverGrowStronger() {
        for (px in listOf(1, 2, 43, 72, 96, 120, 162)) {
            val n = fadeSteps(px)
            assertEquals(0, fadeEdge(0, n, px)); assertEquals(px, fadeEdge(n, n, px))
            var before = 256
            for (i in 0 until n) {
                val from = fadeEdge(i, n, px); val to = fadeEdge(i + 1, n, px)
                org.junit.Assert.assertTrue("$px: step $i", to - from in 1..2)
                val a = fadeAlpha((from + to) / 2f / px)
                org.junit.Assert.assertTrue("$px: step $i", a <= before && a in 0..255); before = a
            }
        }
    }
}
