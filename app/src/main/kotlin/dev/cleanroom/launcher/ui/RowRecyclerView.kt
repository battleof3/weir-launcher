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

    /** Task 016 B3: the leather panel behind the favorites' rows; null in every other theme and in the app list. */
    var board: FavoritesBoard? = null
        set(v) {
            if (field == null && v != null && isAttachedToWindow) viewTreeObserver.addOnPreDrawListener(follow)
            if (field != null && v == null) viewTreeObserver.removeOnPreDrawListener(follow)
            field = v; invalidate()
        }
    // A row that grows or moves does not redraw the list by itself: the panel behind it is checked before every frame.
    private val follow = android.view.ViewTreeObserver.OnPreDrawListener { if (board?.measure(this) == true) invalidate(); true }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (board != null) viewTreeObserver.addOnPreDrawListener(follow) }
    override fun onDetachedFromWindow() { viewTreeObserver.removeOnPreDrawListener(follow); super.onDetachedFromWindow() }

    override fun dispatchDraw(c: Canvas) {
        val b = board
        b?.draw(c, this)
        if (b != null && b.scrolling && !b.panel.isEmpty) {
            val save = c.save()
            b.clip(c, this)
            super.dispatchDraw(c)
            c.restoreToCount(save)
            return
        }
        if (!clipVertical) { super.dispatchDraw(c); return }
        val save = c.save()
        c.clipRect(0, paddingTop, width, height - paddingBottom)
        super.dispatchDraw(c)
        c.restoreToCount(save)
    }
}
