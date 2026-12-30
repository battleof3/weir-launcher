package dev.cleanroom.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.IconLoader
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager

/** Reorder favorites (spec 03 §6): drag handles, accessibility move actions, each drop saved at once. Rows launch nothing. */
class ReorderPanel(context: Context, private val icons: IconLoader) : LinearLayout(context) {
    var onOrder: (List<EntryKey>) -> Unit = {}
    var onDone: () -> Unit = {}
    /** While the screen is leaving it takes no touches: they reach Home underneath at once. */
    var passThrough = false
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean = if (passThrough) false else super.dispatchTouchEvent(ev)

    private val items = ArrayList<AppEntry>()
    /** 026 A4: the app list's height, but never less than its handle needs. */
    private val rowPx get() = HomeRows.rowPx(context, HomeRows.LIST_PITCH)
    private var highlight: EntryKey? = null
    internal val list = SpringyRecyclerView(context).apply { defaultFocusHighlightEnabled = false }
    private val title = TextView(context)
    private val done = Button(context)
    private lateinit var touch: ItemTouchHelper
    private var dragging = false

    private val adapter = object : RecyclerView.Adapter<RowHolder>() {
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): RowHolder {
            val v = AppRowView(p.context, rowPx).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                isClickable = false // tapping a row does nothing
                isLongClickable = false
                foreground = null
            }
            val h = RowHolder(v)
            v.onHandleDown = { touch.startDrag(h) }
            ViewCompat.addAccessibilityAction(v, context.getString(R.string.reorder_move_up)) { _, _ -> move(h, -1) }
            ViewCompat.addAccessibilityAction(v, context.getString(R.string.reorder_move_down)) { _, _ -> move(h, 1) }
            return h
        }

        override fun onBindViewHolder(h: RowHolder, i: Int) {
            val e = items[i]
            h.row.place = i
            h.row.bind(e, null, null, icons, showHandle = true)
            h.row.setBackgroundColor(Color.TRANSPARENT)
            if (e.key == highlight) {
                highlight = null
                if (Motion.enabled(context)) ValueAnimator.ofArgb(Contrast.withAlpha(ThemeManager.current.colors.homeAccent, 0x66), Contrast.withAlpha(ThemeManager.current.colors.homeAccent, 0)).apply {
                    duration = 1400; startDelay = 200
                    addUpdateListener { h.row.setBackgroundColor(it.animatedValue as Int) }
                    start()
                }
            }
        }
    }

    private fun move(h: RowHolder, by: Int): Boolean {
        val from = h.bindingAdapterPosition
        val to = from + by
        if (from < 0 || to !in items.indices) return false
        items.add(to, items.removeAt(from))
        adapter.notifyItemMoved(from, to)
        onOrder(items.map { it.key })
        return true
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(ThemeManager.current.colors.scrimPanel)
        isClickable = true; defaultFocusHighlightEnabled = false
        TouchShield.on(this)
        val bar = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dpi(24f), dpi(8f), dpi(16f), dpi(8f))
        }
        title.apply {
            setText(R.string.reorder_title); textSize = 20f * UiScale.factor; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutParams = LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        done.apply { setText(R.string.reorder_done); setOnClickListener { onDone() } }
        bar.addView(title); bar.addView(done)
        addView(bar)

        list.layoutManager = LinearLayoutManager(context)
        list.adapter = adapter
        list.clipToPadding = true
        list.addOnLayoutChangeListener(PlaceKeeper(list))
        list.itemAnimator = PreviewItemAnimator(slide = true) // task 004 D2: rows settle into place when moved
        list.layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        touch = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun isLongPressDragEnabled() = false
            override fun getAnimationDuration(rv: RecyclerView, type: Int, dx: Float, dy: Float) =
                if (Motion.enabled(context)) super.getAnimationDuration(rv, type, dx, dy) else 0L
            override fun onMove(rv: RecyclerView, a: RecyclerView.ViewHolder, b: RecyclerView.ViewHolder): Boolean {
                val from = a.bindingAdapterPosition; val to = b.bindingAdapterPosition
                items.add(to, items.removeAt(from))
                adapter.notifyItemMoved(from, to)
                return true
            }
            override fun onSwiped(h: RecyclerView.ViewHolder, d: Int) = Unit
            override fun onSelectedChanged(h: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(h, actionState)
                // The dragged row gets an opaque background so it does not blend with the row it passes over.
                // Its note keeps its tilt and color until it is dropped (task 015 D1).
                dragging = actionState == ItemTouchHelper.ACTION_STATE_DRAG
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) (h as? RowHolder)?.row?.holdPlace = true
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) h?.itemView?.setBackgroundColor(ThemeManager.current.colors.field)
            }
            override fun clearView(rv: RecyclerView, h: RecyclerView.ViewHolder) {
                super.clearView(rv, h)
                h.itemView.setBackgroundColor(Color.TRANSPARENT)
                (h as? RowHolder)?.row?.let { r -> r.holdPlace = false; h.bindingAdapterPosition.takeIf { it >= 0 }?.let { r.place = it } }
                onOrder(items.map { it.key }) // each drop is saved immediately
            }
        })
        touch.attachToRecyclerView(list)
        // Task 017 B1: a row being dragged to another place doesn't pull the list.
        list.stretch.top = { !dragging }; list.stretch.bottom = { !dragging }
        addView(list)
        applyTheme(ThemeManager.current)
    }

    /** Task 007 B: the screen's scrim, title, button and the visible rows follow the theme (live). */
    fun applyTheme(t: Theme) {
        background = dev.cleanroom.launcher.theme.HomeKit.layer(context, t, t.colors.scrimPanel)
        title.setTextColor(t.colors.homeText); title.typeface = ThemeKit.typeface(context, t.type.body)
        ThemeKit.styleButton(done, t)
        for (i in 0 until list.childCount) (list.getChildAt(i) as? AppRowView)?.applyTheme(t)
        list.recycledViewPool.clear()
    }

    fun open(favorites: List<AppEntry>, highlightKey: EntryKey?) {
        items.clear(); items.addAll(favorites)
        highlight = highlightKey
        adapter.notifyDataSetChanged()
        // Opens at the top (the favorites above the chosen one are not hidden). Only when the chosen row would be off screen
        // it is brought in with three and a half rows above it, so the ones before it are visibly there and the list is plainly scrollable.
        val idx = highlightKey?.let { k -> items.indexOfFirst { it.key == k } } ?: -1
        val lm = list.layoutManager as LinearLayoutManager
        val visibleRows = (resources.displayMetrics.heightPixels * 0.8f / rowPx).toInt()
        if (idx >= visibleRows - 1) lm.scrollToPositionWithOffset(idx, (rowPx * 3.5f).toInt()) else lm.scrollToPositionWithOffset(0, 0)
    }

    fun applyInsets(l: Int, t: Int, r: Int, b: Int) {
        setPadding(l, t, r, 0)
        list.setPadding(0, 0, 0, b)
    }
}
