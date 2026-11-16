package dev.cleanroom.launcher.ui

import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.IconLoader
import dev.cleanroom.launcher.list.AppRow
import dev.cleanroom.launcher.list.NewAppRow
import dev.cleanroom.launcher.list.Row
import dev.cleanroom.launcher.list.SettingsRow
import dev.cleanroom.launcher.model.AppEntry

class RowHolder(val row: AppRowView) : RecyclerView.ViewHolder(row)

/** What opened the options sheet; decides which actions it offers. */
enum class Source { LIST, FAVOURITE, SEARCH }

class RowCallbacks(
    val onClick: (AppEntry, View) -> Unit,
    val onLongClick: (AppEntry, View, Source) -> Unit,
    val onSettings: () -> Unit = {},
    /** The expand control of a row with a preview was tapped (06 §6.5). */
    val onExpand: (AppEntry, View) -> Unit = { _, _ -> },
    /** A row's previewed notification was swiped away (06 §8.1). */
    val onDismissPreview: (AppEntry, String) -> Unit = { _, _ -> },
)

private const val PREVIEW_PAYLOAD = "preview"

/** Hosts return false while the launcher is not in front: a change then applies at once, in one frame (06 §9.6). */
typealias PreviewAnimation = () -> Boolean

private fun AppRowView.wireNotifications(e: AppEntry, cb: RowCallbacks) {
    onExpand = { cb.onExpand(e, this) }
    onSwipeDismiss = { key -> cb.onDismissPreview(e, key) }
}

/** The alphabetical app list (spec 01). Rows are fixed height so the strip can centre sections exactly. */
class AppListAdapter(
    private val icons: IconLoader,
    private val cb: RowCallbacks,
    private val settingsIcon: Drawable,
    private val moreSymbol: String,
    private val previewFor: (AppEntry) -> RowPreview? = { null },
) : RecyclerView.Adapter<RowHolder>() {

    var animatePreviews: PreviewAnimation = { true }
    private val shown = HashMap<String, RowPreview?>()

    /** Px kept free at each row's end for the letter strip's touch area (06 §6.5). */
    var endInset = 0
        set(v) { if (field != v) { field = v; notifyDataSetChanged() } }

    /** Redraws only the rows whose preview changed since the last call (06 §9.5). */
    fun refreshPreviews() {
        for (i in rows.indices) {
            val e = (rows[i] as? AppRow)?.entry ?: (rows[i] as? NewAppRow)?.entry ?: continue
            val p = previewFor(e)
            if (shown[e.key.id] != p) { shown[e.key.id] = p; notifyItemChanged(i, PREVIEW_PAYLOAD) }
        }
    }

    var rows: List<Row> = emptyList()
        private set

    fun submit(new: List<Row>, animate: Boolean) {
        val old = rows
        rows = new
        if (!animate) {
            if (sameRows(old, new)) return // reopening the list with an unchanged model must not rebind every row
            notifyDataSetChanged(); return
        }
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = new.size
            override fun areItemsTheSame(a: Int, b: Int) = old[a].id == new[b].id
            override fun areContentsTheSame(a: Int, b: Int): Boolean {
                val x = old[a]; val y = new[b]
                return when {
                    x is AppRow && y is AppRow -> x.marker == y.marker && x.entry.sameContent(y.entry)
                    x is NewAppRow && y is NewAppRow -> x.entry.sameContent(y.entry)
                    else -> true
                }
            }
        }).dispatchUpdatesTo(this)
    }

    private fun sameRows(a: List<Row>, b: List<Row>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            val x = a[i]; val y = b[i]
            if (x.id != y.id) return false
            if (x is AppRow && y is AppRow && !(x.marker == y.marker && x.entry.sameContent(y.entry))) return false
            if (x is NewAppRow && y is NewAppRow && !x.entry.sameContent(y.entry)) return false
        }
        return true
    }

    override fun getItemCount() = rows.size
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = RowHolder(AppRowView(p.context, 44f, markerColumn = true, previews = true).apply {
        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    })

    override fun onBindViewHolder(h: RowHolder, i: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it == PREVIEW_PAYLOAD }) {
            val e = (rows[i] as? AppRow)?.entry ?: (rows[i] as? NewAppRow)?.entry ?: return
            h.row.setPreview(previewFor(e), animate = animatePreviews())
        } else super.onBindViewHolder(h, i, payloads)
    }

    override fun onBindViewHolder(h: RowHolder, i: Int) {
        val v = h.row
        when (val r = rows[i]) {
            is AppRow -> bindApp(v, r.entry, r.marker)
            is NewAppRow -> bindApp(v, r.entry, null)
            SettingsRow -> {
                v.bindCustom(v.context.getString(R.string.settings_entry), moreSymbol, settingsIcon)
                v.setOnClickListener { cb.onSettings() }
                v.setOnLongClickListener(null)
                v.isLongClickable = false
                v.onExpand = null; v.onSwipeDismiss = null
            }
        }
    }

    private fun bindApp(v: AppRowView, e: AppEntry, marker: String?) {
        val p = previewFor(e)
        shown[e.key.id] = p
        v.endInset = endInset
        v.bind(e, marker, null, icons, preview = p)
        v.wireNotifications(e, cb)
        v.setOnClickListener { cb.onClick(e, v) }
        v.setOnLongClickListener { cb.onLongClick(e, v, Source.LIST); true }
    }
}

/** Favourites on Home: same row format without section letters. */
class FavouritesAdapter(
    private val icons: IconLoader,
    private val cb: RowCallbacks,
    private val previewFor: (AppEntry) -> RowPreview? = { null },
) : RecyclerView.Adapter<RowHolder>() {
    var animatePreviews: PreviewAnimation = { true }
    private val shown = HashMap<String, RowPreview?>()

    /** Px kept free at each row's end for the letter strip's touch area (06 §6.5). */
    var endInset = 0
        set(v) { if (field != v) { field = v; notifyDataSetChanged() } }

    /** Sum of the final row heights (px), used by Home's grow-upward-then-scroll layout (03 §1). */
    fun contentHeight(ctx: android.content.Context): Int = items.sumOf { RowPreview.heightPx(ctx, 44f, previewFor(it)) }

    /** Redraws only the rows whose preview changed; returns whether any did. */
    fun refreshPreviews(): Boolean {
        var any = false
        for (i in items.indices) {
            val e = items[i]
            val p = previewFor(e)
            if (shown[e.key.id] != p) { shown[e.key.id] = p; notifyItemChanged(i, PREVIEW_PAYLOAD); any = true }
        }
        return any
    }

    override fun onBindViewHolder(h: RowHolder, i: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it == PREVIEW_PAYLOAD }) h.row.setPreview(previewFor(items[i]), animate = animatePreviews())
        else super.onBindViewHolder(h, i, payloads)
    }
    var items: List<AppEntry> = emptyList()
        private set

    fun submit(new: List<AppEntry>) {
        val old = items
        items = new
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = new.size
            override fun areItemsTheSame(a: Int, b: Int) = old[a].key == new[b].key
            override fun areContentsTheSame(a: Int, b: Int) = old[a].sameContent(new[b])
        }).dispatchUpdatesTo(this)
    }

    override fun getItemCount() = items.size
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = RowHolder(AppRowView(p.context, 44f, previews = true).apply {
        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    })

    override fun onBindViewHolder(h: RowHolder, i: Int) {
        val e = items[i]
        val v = h.row
        val p = previewFor(e)
        shown[e.key.id] = p
        v.endInset = endInset
        v.bind(e, null, null, icons, preview = p)
        v.wireNotifications(e, cb)
        v.setOnClickListener { cb.onClick(e, v) }
        v.setOnLongClickListener { cb.onLongClick(e, v, Source.FAVOURITE); true }
    }
}
