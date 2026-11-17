package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Canvas
import androidx.recyclerview.widget.RecyclerView

/**
 * The list of Home and of the app list: the side padding (letter strip, system bars) must not clip rows that slide
 * sideways (QA r8: the row was cut about 50 px before the screen edge), but the top and bottom padding still keep rows
 * clear of the status bar and the navigation area. So the padding clip is replaced by a clip on the vertical axis only.
 */
class RowRecyclerView(context: Context) : RecyclerView(context) {
    /** Rows are cut at the top and bottom padding (what clipToPadding did); the sides are never cut. */
    var clipVertical = true
        set(v) { field = v; invalidate() }

    init { clipToPadding = false }

    override fun dispatchDraw(c: Canvas) {
        if (!clipVertical) { super.dispatchDraw(c); return }
        val save = c.save()
        c.clipRect(0, paddingTop, width, height - paddingBottom)
        super.dispatchDraw(c)
        c.restoreToCount(save)
    }
}
