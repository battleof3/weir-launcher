package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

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

    /**
     * Where the list holds more rows than fit (the favorites, QA r28 p4a and p4b), the rows leaving at the top or bottom fade
     * out there; without this they are cut along a line. A list that fits, or an end that is scrolled fully into view, is drawn
     * as before.
     */
    var softEnds = false
        set(v) { field = v; invalidate() }
    private val fadeLength = FADE_DP * resources.displayMetrics.density
    private val fadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    /** How far the rows reach beyond the top and the bottom line they are cut at, in px, at most [limit]. */
    internal fun hiddenAbove(limit: Float): Float {
        var at = 0
        while (at < childCount && getChildAdapterPosition(getChildAt(at)) == NO_POSITION) at++
        val first = getChildAt(at) ?: return 0f
        if (getChildAdapterPosition(first) > 0) return limit
        return (paddingTop - layoutManager!!.getDecoratedTop(first) - first.translationY).coerceIn(0f, limit)
    }
    internal fun hiddenBelow(limit: Float): Float {
        // The last view may be a row that is leaving: it has no place in the list any more and hides nothing (QA r30 p1c).
        var at = childCount - 1
        while (at >= 0 && getChildAdapterPosition(getChildAt(at)) == NO_POSITION) at--
        val last = getChildAt(at) ?: return 0f
        if (getChildAdapterPosition(last) < (adapter?.itemCount ?: 0) - 1) return limit
        return (layoutManager!!.getDecoratedBottom(last) + last.translationY - (height - paddingBottom)).coerceIn(0f, limit)
    }

    /**
     * Takes the rows away gradually from [edge] (nothing left) over [length] px; [down]: toward larger y. In plain steps, not with a
     * gradient: a gradient taken out of a band ended the emulator's graphics within a minute (round 32). Every step begins and ends on
     * a whole pixel: with ends between two pixels, one line of each step kept the rows' full strength (QA r30 p1b).
     */
    private fun fade(c: Canvas, edge: Float, length: Float, down: Boolean) {
        val px = length.toInt(); val w = width.toFloat()
        val steps = fadeSteps(px)
        for (i in 0 until steps) {
            val from = fadeEdge(i, steps, px).toFloat(); val to = fadeEdge(i + 1, steps, px).toFloat()
            fadePaint.alpha = fadeAlpha((from + to) / 2f / px)
            if (down) c.drawRect(0f, edge + from, w, edge + to, fadePaint) else c.drawRect(0f, edge - to, w, edge - from, fadePaint)
        }
    }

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
        // 019 A1: pulled up past its end, the panel is cut off where the media controls above it end.
        val clear = board?.clear ?: 0f
        if (clear <= 0f || stretch.s >= 0f) { drawRows(c); return }
        val save = c.save()
        c.clipRect(0f, clear, width.toFloat(), height.toFloat())
        drawRows(c)
        c.restoreToCount(save)
    }

    private fun drawRows(c: Canvas) {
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
        val above = if (softEnds) hiddenAbove(fadeLength) else 0f
        val below = if (softEnds) hiddenBelow(fadeLength) else 0f
        if (above < 1f && below < 1f) super.dispatchDraw(c)
        else {
            // Only the two bands need a picture of their own to be faded in: one of the whole list on every frame is slow and ended
            // the emulator's graphics. So the rows are drawn once between the bands and once in each.
            val top = paddingTop.toFloat(); val end = (height - paddingBottom).toFloat(); val w = width.toFloat()
            // The bands grow with what is hidden, so that they neither appear nor go in one step.
            val half = floor((end - top) / 2)
            val a = if (above < 1f) 0f else min(ceil(above), half); val b = if (below < 1f) 0f else min(ceil(below), half)
            val middle = c.save(); c.clipRect(0f, top + a, w, end - b); super.dispatchDraw(c); c.restoreToCount(middle)
            if (a > 0f) { val l = c.saveLayer(0f, top, w, top + a, null); super.dispatchDraw(c); fade(c, top, a, down = true); c.restoreToCount(l) }
            if (b > 0f) { val l = c.saveLayer(0f, end - b, w, end, null); super.dispatchDraw(c); fade(c, end, b, down = false); c.restoreToCount(l) }
        }
        c.restoreToCount(save)
    }

    private companion object {
        /** How far a gloss panel's shadow reaches, dp. */
        const val SHADOW_ROOM = 28f
        /** The height of a soft end, dp. */
        const val FADE_DP = 48f
    }
}

/** The steps of a soft end [px] pixels long: two pixels each, so that the difference between two of them can't be seen. */
internal fun fadeSteps(px: Int) = ((px + 1) / 2).coerceAtLeast(1)
/** Where step [i] of [steps] begins, in whole pixels from the cut. */
internal fun fadeEdge(i: Int, steps: Int, px: Int) = i * px / steps
/** How much is taken away at [t] (0 at the cut, 1 at the inner end); eased at both ends, so that nothing shows a line where the rows are cut. */
internal fun fadeAlpha(t: Float) = (255 * (1f - t * t * (3f - 2f * t))).roundToInt()
