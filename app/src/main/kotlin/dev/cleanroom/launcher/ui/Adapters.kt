package dev.cleanroom.launcher.ui

import kotlin.math.abs
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DefaultItemAnimator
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
enum class Source { LIST, FAVORITE, SEARCH }

class RowCallbacks(
    val onClick: (AppEntry, View) -> Unit,
    val onLongClick: (AppEntry, View, Source) -> Unit,
    val onSettings: () -> Unit = {},
    /** The expand control of a row with a preview was tapped (06 §6.5). */
    val onExpand: (AppEntry, View) -> Unit = { _, _ -> },
    /** A row's previewed notification was swiped away (06 §8.1). */
    val onDismissPreview: (AppEntry, List<String>) -> Unit = { _, _ -> },
)

private const val PREVIEW_PAYLOAD = "preview"
private const val INSET_PAYLOAD = "inset"

/**
 * Item animator for the favorites and the app list. Rows animate their own height when a preview comes or goes
 * (AppRowView), so the platform's move animation of the rows below must not run for such a change: it would leave them
 * at their old positions while the changed row is already tall (the preview text then overlaps the next label).
 * Change animations are off: they keep two holders for one position, which raced with notifyDataSetChanged and
 * crashed the layout ("Called attach on a child which is not detached", QA round 4).
 */
class PreviewItemAnimator(
    /**
     * Task 004 D2: rows being added or removed also slide a little along the row direction (from/to the start side) and
     * moves settle with a slight overshoot; durations are the shared row motion. Off for the long app list.
     */
    private val slide: Boolean = false,
) : DefaultItemAnimator() {
    private var suppressMoves = false
    private val addedNow = ArrayList<RecyclerView.ViewHolder>()
    private val removedNow = ArrayList<RecyclerView.ViewHolder>()
    private val movedNow = ArrayList<RecyclerView.ViewHolder>()

    init {
        supportsChangeAnimations = false
        if (slide) { addDuration = Motion.ROW; removeDuration = Motion.EXIT; moveDuration = Motion.ROW }
    }

    private fun dist(h: RecyclerView.ViewHolder): Float {
        val d = h.itemView.resources.displayMetrics.density * 28f
        return if (h.itemView.layoutDirection == View.LAYOUT_DIRECTION_RTL) d else -d
    }

    /**
     * QA r28 p4a (004 T29): the platform's own animator scale is a copy the process may hold wrongly (after a framework restart),
     * so the system's setting is asked here. Off: the change is finished at once and the list shows its new state in one frame.
     */
    private fun off(h: RecyclerView.ViewHolder) = !Motion.enabled(h.itemView.context)

    override fun animateRemove(holder: RecyclerView.ViewHolder): Boolean {
        if (off(holder)) { dispatchRemoveFinished(holder); return false }
        val r = super.animateRemove(holder)
        if (slide && r) removedNow.add(holder)
        return r
    }

    override fun animateChange(oldHolder: RecyclerView.ViewHolder, newHolder: RecyclerView.ViewHolder?, fromX: Int, fromY: Int, toX: Int, toY: Int): Boolean {
        if (!off(oldHolder)) return super.animateChange(oldHolder, newHolder, fromX, fromY, toX, toY)
        dispatchChangeFinished(oldHolder, true)
        if (newHolder != null && newHolder !== oldHolder) dispatchChangeFinished(newHolder, false)
        return false
    }

    override fun animateAdd(holder: RecyclerView.ViewHolder): Boolean {
        if (off(holder)) { dispatchAddFinished(holder); return false }
        val r = super.animateAdd(holder)
        if (slide && r) { holder.itemView.translationX = dist(holder); addedNow.add(holder) }
        return r
    }

    override fun runPendingAnimations() {
        super.runPendingAnimations()
        for (h in addedNow) h.itemView.animate().translationX(0f).setInterpolator(Motion.spring)
        for (h in removedNow) h.itemView.animate().translationX(-dist(h)).setInterpolator(Motion.decel)
        for (h in movedNow) h.itemView.animate().setInterpolator(Motion.spring)
        addedNow.clear(); removedNow.clear(); movedNow.clear()
    }

    override fun onAddFinished(item: RecyclerView.ViewHolder) { item.itemView.translationX = 0f }
    override fun onRemoveFinished(item: RecyclerView.ViewHolder) { item.itemView.translationX = 0f }

    /** Moves caused by the next layout pass are applied at once. */
    fun suppressMovesForNextLayout() { suppressMoves = true }
    fun layoutDone() { suppressMoves = false }

    override fun animateMove(holder: RecyclerView.ViewHolder, fromX: Int, fromY: Int, toX: Int, toY: Int): Boolean {
        if (suppressMoves || off(holder)) { dispatchMoveFinished(holder); return false }
        // QA r10 visual 2: a row that reorder moves past several others used to be drawn across their labels while they swapped.
        // It is not carried across: it appears at its new place, fading in once the others are mostly in position.
        if (slide && abs(toY - fromY) > holder.itemView.height * 1.5f) {
            dispatchMoveFinished(holder)
            val v = holder.itemView
            v.animate().cancel()
            v.alpha = 0f
            v.animate().alpha(1f).setStartDelay(Motion.ROW * 45 / 100).setDuration(Motion.ROW * 55 / 100).setInterpolator(Motion.decel)
                .setListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: android.animation.Animator) { v.alpha = 1f; v.animate().setListener(null) }
                    override fun onAnimationCancel(a: android.animation.Animator) { v.alpha = 1f }
                }).start()
            return false
        }
        val r = super.animateMove(holder, fromX, fromY, toX, toY)
        if (slide && r) movedNow.add(holder)
        return r
    }
}

/** Keeps a reference to the list view so that preview changes can tell its animator about them. */
private class PreviewHost {
    private var rv: RecyclerView? = null
    private val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> (rv?.itemAnimator as? PreviewItemAnimator)?.layoutDone() }
    private var places: PlaceKeeper? = null
    fun attach(v: RecyclerView) { rv = v; v.addOnLayoutChangeListener(layoutListener); places = PlaceKeeper(v).also { v.addOnLayoutChangeListener(it) } }
    fun detach(v: RecyclerView) { v.removeOnLayoutChangeListener(layoutListener); places?.let { v.removeOnLayoutChangeListener(it) }; places = null; if (rv === v) rv = null }
    fun previewsChanging() { (rv?.itemAnimator as? PreviewItemAnimator)?.suppressMovesForNextLayout() }

    /**
     * Changes the row at adapter position [i]. A row that is on screen is updated in place: no adapter notification, so
     * the item animator is not involved (a notification while the animator was still running the rows' insert
     * animation crashed the layout on cold start: "Called attach on a child which is not detached", QA round 4), and
     * the rows below simply follow when the row's own height changes. Rows that are not on screen, and any change while
     * adapter updates are still waiting for their layout pass, are rebound through [notify].
     */
    fun update(i: Int, direct: (RowHolder) -> Unit, notify: () -> Unit) {
        val v = rv
        val h = if (v != null && !v.hasPendingAdapterUpdates() && !v.isComputingLayout) v.findViewHolderForAdapterPosition(i) as? RowHolder else null
        if (h != null) direct(h) else { previewsChanging(); notify() }
    }
}

/** Hosts return false while the launcher is not in front: a change then applies at once, in one frame (06 §9.6). */
typealias PreviewAnimation = () -> Boolean

private fun AppRowView.wireNotifications(e: AppEntry, cb: RowCallbacks) {
    onExpand = { cb.onExpand(e, this) }
    onSwipeDismiss = { keys -> cb.onDismissPreview(e, keys) }
}

/** The alphabetical app list (spec 01). Rows are fixed height so the strip can center sections exactly. */
class AppListAdapter(
    private val icons: IconLoader,
    private val cb: RowCallbacks,
    private val settingsIcon: Drawable,
    private val moreSymbol: String,
    private val previewFor: (AppEntry) -> RowPreview? = { null },
) : RecyclerView.Adapter<RowHolder>() {

    var animatePreviews: PreviewAnimation = { true }
    private val shown = HashMap<dev.cleanroom.launcher.model.EntryKey, RowPreview?>()
    private val host = PreviewHost()
    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) { host.attach(recyclerView); attachedRv = recyclerView; recyclerView.addOnChildAttachStateChangeListener(childListener) }
    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) { host.detach(recyclerView); recyclerView.removeOnChildAttachStateChangeListener(childListener); attachedRv = null }

    /** Px kept free at each row's end for the letter strip's touch area (06 §6.5). */
    var endInset = 0
        set(v) { if (field != v) { field = v; for (i in 0 until itemCount) host.update(i, { it.row.endInset = v }) { notifyItemChanged(i, INSET_PAYLOAD) } } }
    /** Px from each row's start edge to its icon's square (020 A1); 0: as a row begins with. */
    var startInset = 0
        set(v) { if (field != v) { field = v; for (i in 0 until itemCount) host.update(i, { it.row.startInset = v }) { notifyItemChanged(i, INSET_PAYLOAD) } } }

    /** 020 A2: the section letters fade away while the strip is drawn over them; 0..1. */
    private var markerAlpha = 1f
    private var markerFade: android.animation.ValueAnimator? = null
    fun fadeMarkers(shown: Boolean, ms: Long, ctx: android.content.Context) {
        val to = if (shown) 1f else 0f
        markerFade?.cancel(); markerFade = null
        if (markerAlpha == to) return
        fun set(a: Float) { markerAlpha = a; attachedRv?.let { rv -> for (i in 0 until rv.childCount) (rv.getChildAt(i) as? AppRowView)?.markerAlpha = a } }
        if (!Motion.enabled(ctx)) { set(to); return }
        markerFade = android.animation.ValueAnimator.ofFloat(markerAlpha, to).setDuration(ms).apply { addUpdateListener { set(it.animatedValue as Float) }; start() }
    }

    /** Redraws only the rows whose preview changed since the last call (06 §9.5). */
    fun refreshPreviews() {
        // An app can have two rows (its section and the extra section's "new" block, QA r14 06 §9 FAIL): first find what
        // changed by app, then update every row of those apps.
        val changed = HashMap<dev.cleanroom.launcher.model.EntryKey, RowPreview?>() // by the key itself: this runs over all rows at every change of a setting
        for (r in rows) {
            val e = (r as? AppRow)?.entry ?: (r as? NewAppRow)?.entry ?: continue
            if (e.key in changed) continue
            val p = previewFor(e)
            if (shown[e.key] != p) changed[e.key] = p
        }
        if (changed.isEmpty()) return
        for (i in rows.indices) {
            val e = (rows[i] as? AppRow)?.entry ?: (rows[i] as? NewAppRow)?.entry ?: continue
            if (e.key !in changed) continue
            val p = changed[e.key]
            shown[e.key] = p
            host.update(i, { it.row.setPreview(p, animate = animatePreviews()) }) { notifyItemChanged(i, PREVIEW_PAYLOAD) }
        }
    }

    var rows: List<Row> = emptyList()
        private set

    // ---- sections: gap between sections and the spotlight shown while scrubbing (answer 006)

    /** True for the first row of every section but the very first row of the list: the extra section included. */
    fun isSectionStart(i: Int): Boolean {
        if (i <= 0 || i >= rows.size) return false
        val r = rows[i]
        return (r is AppRow && r.marker != null) || r === SettingsRow
    }

    /** Heights (own height, and the section gap above) of every row in px, for [SectionPlacement]. */
    fun rowMetrics(ctx: android.content.Context, gapPx: Int): Pair<IntArray, IntArray> {
        val h = IntArray(rows.size) { i ->
            val e = (rows[i] as? AppRow)?.entry ?: (rows[i] as? NewAppRow)?.entry
            RowPreview.heightPx(ctx, HomeRows.listPx(ctx), if (e != null) previewFor(e) else null)
        }
        val g = IntArray(rows.size) { if (isSectionStart(it)) gapPx else 0 }
        return h to g
    }

    /** Rows outside this range are drawn at [otherAlpha] (0 while a section is the only one shown); null = no spotlight. */
    private var spotlight: IntRange? = null
    private var otherAlpha = 1f
    private var attachedRv: RecyclerView? = null
    private val childListener = object : RecyclerView.OnChildAttachStateChangeListener {
        override fun onChildViewAttachedToWindow(view: View) { applySpot(view) }
        override fun onChildViewDetachedFromWindow(view: View) = Unit
    }

    private fun applySpot(view: View) {
        val rv = attachedRv ?: return
        val pos = rv.getChildAdapterPosition(view)
        // A row that has no position yet (being inserted or removed) is not part of the shown section.
        val a = if (spotlight == null || pos in spotlight!!) 1f else otherAlpha
        (view as? AppRowView)?.setSpotAlpha(a)
    }

    /** Shows only the rows of [range] (or everything again for null) and applies it to the rows on screen. */
    fun setSpotlight(range: IntRange?, alpha: Float = 0f) {
        spotlight = range; otherAlpha = if (range == null) 1f else alpha
        val rv = attachedRv ?: return
        for (i in 0 until rv.childCount) applySpot(rv.getChildAt(i))
    }

    /** Fades the hidden rows back in; [then] runs at the end (the spotlight is gone). */
    fun endSpotlight(durationMs: Long, then: () -> Unit = {}) {
        val range = spotlight ?: run { then(); return }
        val rv = attachedRv
        if (rv == null || durationMs <= 0) { setSpotlight(null); then(); return }
        val anim = android.animation.ValueAnimator.ofFloat(otherAlpha, 1f).setDuration(durationMs)
        // Decelerating like the strip's return to rest, so the sections and the strip come back together (QA round 9, usability 1).
        anim.interpolator = android.view.animation.DecelerateInterpolator(1.5f)
        anim.addUpdateListener { setSpotlight(range, it.animatedValue as Float) }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(a: android.animation.Animator) { if (spotlight === range) setSpotlight(null); then() }
        })
        fadeAnim?.cancel(); fadeAnim = anim
        anim.start()
    }
    private var fadeAnim: android.animation.ValueAnimator? = null
    fun cancelSpotFade() { fadeAnim?.let { it.removeAllListeners(); it.cancel() }; fadeAnim = null }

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
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = RowHolder(AppRowView(p.context, HomeRows.listPx(p.context), markerColumn = true, previews = true).apply {
        moves = true
        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    })

    override fun onBindViewHolder(h: RowHolder, i: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it == PREVIEW_PAYLOAD || it == INSET_PAYLOAD }) {
            val e = (rows[i] as? AppRow)?.entry ?: (rows[i] as? NewAppRow)?.entry ?: return
            h.row.endInset = endInset; if (startInset > 0) h.row.startInset = startInset
            if (PREVIEW_PAYLOAD in payloads) h.row.setPreview(previewFor(e), animate = animatePreviews())
        } else super.onBindViewHolder(h, i, payloads)
    }

    override fun onBindViewHolder(h: RowHolder, i: Int) {
        val v = h.row
        v.place = i
        when (val r = rows[i]) {
            is AppRow -> bindApp(v, r.entry, r.marker)
            is NewAppRow -> bindApp(v, r.entry, null)
            SettingsRow -> {
                if (startInset > 0) v.startInset = startInset
                v.markerAlpha = markerAlpha
                v.bindCustom(v.context.getString(R.string.settings_entry), moreSymbol, settingsIcon, ownIcon = R.drawable.ic_settings, loader = icons)
                v.setOnClickListener { cb.onSettings() }
                v.setOnLongClickListener(null)
                v.isLongClickable = false
                v.onExpand = null; v.onSwipeDismiss = null
            }
        }
    }

    private fun bindApp(v: AppRowView, e: AppEntry, marker: String?) {
        val p = previewFor(e)
        shown[e.key] = p
        v.endInset = endInset; if (startInset > 0) v.startInset = startInset
        v.markerAlpha = markerAlpha
        v.bind(e, marker, null, icons, preview = p)
        v.wireNotifications(e, cb)
        v.setOnClickListener { cb.onClick(e, v) }
        v.setOnLongClickListener { cb.onLongClick(e, v, Source.LIST); true }
    }
}

/** Favorites on Home: same row format without section letters. */
class FavoritesAdapter(
    private val icons: IconLoader,
    private val cb: RowCallbacks,
    private val previewFor: (AppEntry) -> RowPreview? = { null },
) : RecyclerView.Adapter<RowHolder>() {
    var animatePreviews: PreviewAnimation = { true }
    private val shown = HashMap<dev.cleanroom.launcher.model.EntryKey, RowPreview?>()
    private val host = PreviewHost()
    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) = host.attach(recyclerView)
    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) = host.detach(recyclerView)
    /** The coming layout moves the rows at once: the list as a whole slides instead. */
    fun previewsChanging() = host.previewsChanging()

    /** Px kept free at each row's end for the letter strip's touch area (06 §6.5). */
    var endInset = 0
        set(v) { if (field != v) { field = v; for (i in 0 until itemCount) host.update(i, { it.row.endInset = v }) { notifyItemChanged(i, INSET_PAYLOAD) } } }
    /** Px from each row's start edge to its icon's square (020 A1); 0: as a row begins with. */
    var startInset = 0
        set(v) { if (field != v) { field = v; for (i in 0 until itemCount) host.update(i, { it.row.startInset = v }) { notifyItemChanged(i, INSET_PAYLOAD) } } }

    /** Redraws only the rows whose preview changed; returns whether any did. */
    fun refreshPreviews(): Boolean {
        val changed = HashMap<dev.cleanroom.launcher.model.EntryKey, RowPreview?>() // by the key itself: this runs over all rows at every change of a setting
        for (e in items) if (e.key !in changed) { val p = previewFor(e); if (shown[e.key] != p) changed[e.key] = p }
        val any = changed.isNotEmpty()
        for (i in items.indices) {
            val e = items[i]
            if (e.key !in changed) continue
            val p = changed[e.key]
            shown[e.key] = p
            host.update(i, { it.row.setPreview(p, animate = animatePreviews()) }) { notifyItemChanged(i, PREVIEW_PAYLOAD) }
        }
        return any
    }

    override fun onBindViewHolder(h: RowHolder, i: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it == PREVIEW_PAYLOAD || it == INSET_PAYLOAD }) {
            h.row.endInset = endInset; if (startInset > 0) h.row.startInset = startInset
            if (PREVIEW_PAYLOAD in payloads) h.row.setPreview(previewFor(items[i]), animate = animatePreviews())
        } else super.onBindViewHolder(h, i, payloads)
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
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = RowHolder(AppRowView(p.context, HomeRows.listPx(p.context), markerColumn = true, previews = true).apply {
        plate = true // task 008 A7: favorites sit on Glass's plates
        moves = true
        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    })

    override fun onBindViewHolder(h: RowHolder, i: Int) {
        val e = items[i]
        val v = h.row
        v.place = i
        val p = previewFor(e)
        shown[e.key] = p
        v.endInset = endInset; if (startInset > 0) v.startInset = startInset
        v.bind(e, null, null, icons, preview = p)
        v.wireNotifications(e, cb)
        v.setOnClickListener { cb.onClick(e, v) }
        v.setOnLongClickListener { cb.onLongClick(e, v, Source.FAVORITE); true }
    }
}
