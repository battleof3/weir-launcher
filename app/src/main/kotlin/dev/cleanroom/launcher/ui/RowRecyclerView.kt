package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Canvas

/**
 * The list of Home and of the app list: the side padding (letter strip, system bars) must not clip rows that slide
 * sideways (QA r8: the row was cut about 50 px before the screen edge), but the top and bottom padding still keep rows
 * clear of the status bar and the navigation area. So the padding clip is replaced by a clip on the vertical axis only.
 */
class RowRecyclerView(context: Context) : SpringyRecyclerView(context) {
    /** Rows are cut at the top and bottom padding (what clipToPadding did); the sides are never cut. */
    var clipVertical = true
        set(v) { field = v; invalidate() }

    init { clipToPadding = false }

    /** The letter strip's letters stand beside the rows' resting left or right edge: a row swiped that way stops short of them. */
    var stripLeft = false
    var stripRight = false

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
        // Task 017 B: the panel and the line its rows are cut at go with the stretched content.
        val pulled = stretch.s
        if (b != null) { c.translate(0f, pulled); b.draw(c, this) }
        if (b != null && b.scrolling && !b.panel.isEmpty) {
            val save = c.save()
            b.clip(c, this)
            c.translate(0f, -pulled)
            super.dispatchDraw(c)
            c.restoreToCount(save)
            c.translate(0f, -pulled)
            return
        }
        if (b != null) c.translate(0f, -pulled)
        if (!clipVertical) { super.dispatchDraw(c); return }
        val save = c.save()
        // 016 B2: gloss panels keep their drop shadow whole at the ends of a list that doesn't scroll.
        val gloss = dev.cleanroom.launcher.theme.ThemeManager.current.look.materials?.row is dev.cleanroom.launcher.theme.GlossLook
        val room = if (!gloss || clipChildren || canScrollVertically(-1) || canScrollVertically(1)) 0 else (SHADOW_ROOM * resources.displayMetrics.density).toInt()
        c.clipRect(0, paddingTop - room, width, height - paddingBottom + room)
        super.dispatchDraw(c)
        c.restoreToCount(save)
    }

    private companion object {
        /** How far a gloss panel's shadow reaches, dp. */
        const val SHADOW_ROOM = 28f
    }
}
