package dev.cleanroom.launcher.ui

import android.content.Context
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerViewAccessibilityDelegate
import dev.cleanroom.launcher.search.SearchItem
import dev.cleanroom.launcher.search.id
import dev.cleanroom.launcher.search.section

/**
 * The search results. From the bottom (task 021) the first item is the row right above the field and the others follow upward; "the
 * start" is then the list's lower end. Rows are cut at the edges of the list's room, also while its ends stretch (031 A3).
 */
class SearchList(context: Context) : SpringyRecyclerView(context) {
    private val order = Order(context)
    private val rows get() = adapter as? SearchAdapter
    /** The view a screen reader comes from: the last one of the field's own row. */
    var before: View? = null
    /** The list has come to rest with no finger on it: what came meanwhile can take its place. */
    var onRest: () -> Unit = {}

    var fromBottom = false
        set(v) { if (field != v) { field = v; order.reverseLayout = v; scrollToPosition(0) } }

    init {
        layoutManager = order
        setAccessibilityDelegateCompat(Names())
        addOnScrollListener(object : OnScrollListener() { override fun onScrollStateChanged(rv: RecyclerView, state: Int) { if (state == SCROLL_STATE_IDLE) rested() } })
        stretch.onStretch = { if (it == 0f) rested() }
    }

    /** What a row says of itself is filled in after the layout manager's part, so its additions come here. */
    private inner class Names : RecyclerViewAccessibilityDelegate(this) {
        private val item = object : ItemDelegate(this) {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                val i = getChildAdapterPosition(host); val items = rows?.items ?: return
                val it = items.getOrNull(i) ?: return
                if (it is SearchItem.Header) { info.isHeading = true; return }
                // Its heading is read after the rows, so the first row says the section's name.
                val s = it.section ?: return
                if (fromBottom && items.getOrNull(i - 1)?.section != s) info.contentDescription = "${context.getString(SearchAdapter.title(s))}, ${info.contentDescription ?: info.text ?: ""}"
            }
        }
        override fun getItemDelegate() = item
    }

    override fun dispatchDraw(c: android.graphics.Canvas) {
        val save = c.save()
        c.clipRect(0, paddingTop, width, height - paddingBottom)
        super.dispatchDraw(c)
        c.restoreToCount(save)
    }

    // ---- a finger on the list
    private var fingers = false
    private var ignored = false
    val atRest get() = !fingers && scrollState == SCROLL_STATE_IDLE && stretch.s == 0f
    private fun rested() { if (fromBottom) post { if (atRest) onRest() } }
    /** Runs after the tap that a lifting finger makes, which the platform posts. */
    private val lifted = Runnable { post { fingers = false; rested() } }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { removeCallbacks(lifted); fingers = true; ignored = false }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> post(lifted)
        }
        return if (ignored) true else super.dispatchTouchEvent(ev)
    }

    /** The rows under the finger are others now: it opens nothing any more (B4). */
    fun forgetFinger() {
        if (!fingers || ignored) return
        val now = android.os.SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(e); e.recycle()
        ignored = true
    }

    // ---- places
    val atStart get() = toStart || !canScrollVertically(if (fromBottom) 1 else -1)
    /** On its way to the start: the rows on screen are still those of before. */
    private var toStart = false
    override fun scrollToPosition(position: Int) { toStart = position == 0; super.scrollToPosition(position) }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(changed, l, t, r, b); toStart = false }

    /** Lets [change] put other items in: at the start the list stays there, elsewhere the lowest row in full view keeps its place, or the next one that stays. */
    fun keepingPlace(change: () -> Unit) {
        val a = rows
        if (!fromBottom || a == null) { change(); return }
        if (atStart) { change(); scrollToPosition(0); return }
        val end = height - paddingBottom
        val seen = (0 until childCount).map { getChildAt(it) }.filter { it.bottom <= end && it.top >= paddingTop }.sortedByDescending { it.bottom }
            .mapNotNull { v -> a.items.getOrNull(getChildAdapterPosition(v))?.let { it.id to end - v.bottom } }
        change()
        for ((id, off) in seen) { val i = a.items.indexOfFirst { it.id == id }; if (i >= 0) { order.scrollToPositionWithOffset(i, off); return } }
    }

    /** The row that gets the keyboard's focus once it is laid out; -1 for none. */
    private var aim = -1

    /** Puts the keyboard's focus on row [i], in full view. */
    fun focusRow(i: Int) {
        val v = findViewHolderForAdapterPosition(i)?.itemView
        aim = -1
        if (v != null && !isLayoutRequested && v.top >= paddingTop && v.bottom <= height - paddingBottom && !(i == 0 && !atStart)) { v.requestFocus(); return }
        aim = i
        scrollToPosition(i)
        addOnLayoutChangeListener(object : OnLayoutChangeListener {
            override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                removeOnLayoutChangeListener(this)
                if (aim == i) { aim = -1; findViewHolderForAdapterPosition(i)?.itemView?.requestFocus() } // else the next press was faster
            }
        })
        requestLayout()
    }

    /** The keyboard's focus leaves the rows. */
    fun leaveRows() { aim = -1 }

    /** The row that has the keyboard's focus or is about to; -1 for none. */
    fun focusedRow(): Int = if (aim >= 0) aim else focusedChild?.let { getChildAdapterPosition(it) } ?: -1

    /** A contact's buttons are reached sideways. Returns whether the row has any. */
    fun sideways(on: Boolean): Boolean {
        val row = focusedChild as? ContactRow ?: return false
        val stops = row.stops; val at = stops.indexOfFirst { it.isFocused }
        stops.getOrNull(if (on) at + 1 else at - 1)?.requestFocus()
        return true
    }

    private inner class Order(c: Context) : LinearLayoutManager(c) {
        // D3: a screen reader reads from the field upward and scrolls on that way. It goes by the rows' order, not by their place on screen.
        override fun onInitializeAccessibilityNodeInfoForItem(recycler: Recycler, state: State, host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfoForItem(recycler, state, host, info)
            if (!fromBottom) return
            val i = getChildAdapterPosition(host); if (i < 0) return
            (if (i == 0) before else findViewHolderForAdapterPosition(i - 1)?.itemView)?.let { p -> info.setTraversalAfter(p) }
        }

        override fun onInitializeAccessibilityNodeInfo(recycler: Recycler, state: State, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(recycler, state, info)
            if (!fromBottom) return
            val on = AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_FORWARD; val back = AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_BACKWARD
            info.removeAction(on); info.removeAction(back)
            if (canScrollVertically(-1)) info.addAction(on)
            if (canScrollVertically(1)) info.addAction(back)
        }

        override fun performAccessibilityAction(recycler: Recycler, state: State, action: Int, args: Bundle?): Boolean =
            super.performAccessibilityAction(recycler, state, when {
                !fromBottom -> action
                action == AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD -> AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD
                action == AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD -> AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD
                else -> action
            }, args)
    }
}
