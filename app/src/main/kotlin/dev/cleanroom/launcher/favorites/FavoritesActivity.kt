package dev.cleanroom.launcher.favorites

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.FavoritesLogic
import dev.cleanroom.launcher.list.AppListBuilder
import dev.cleanroom.launcher.list.ListModel
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.Matcher
import dev.cleanroom.launcher.settings.SettingsViews
import dev.cleanroom.launcher.theme.LookFade
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.PreviewItemAnimator
import dev.cleanroom.launcher.ui.SpringyRecyclerView
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.CompactRows
import dev.cleanroom.launcher.ui.HomeRows
import dev.cleanroom.launcher.ui.sdpi
import dev.cleanroom.launcher.ui.showFace
import dev.cleanroom.launcher.ui.syncLayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Task 024 A: the page for choosing favorites. What it shows and remembers is in [FavoritesPick]; every change is stored at once. */
class FavoritesActivity : ComponentActivity() {
    private val app get() = application as LauncherApp
    private val pick = FavoritesPick()
    private val rowsAdapter = Rows()
    private lateinit var root: FrameLayout
    private lateinit var page: LinearLayout
    private lateinit var list: SpringyRecyclerView
    private lateinit var views: SettingsViews
    private lateinit var bar: dev.cleanroom.launcher.ui.MessageText
    private var field: EditText? = null
    private var t: Theme = ThemeManager.current

    private var model: ListModel? = null
    private var byKey: Map<EntryKey, AppEntry> = emptyMap()
    private var query = ""
    private var dragging = false
    /** Something changed while a row was being dragged; shown after the drop. */
    private var late = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UiScale.factor = UiScale.forStep(app.settings.sizeStepNow()) // the page may be the first screen of the process
        WindowCompat.setDecorFitsSystemWindows(window, false)
        query = savedInstanceState?.getString(S_QUERY).orEmpty()
        page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root = FrameLayout(this).apply { addView(page, FrameLayout.LayoutParams(-1, -1)) }
        list = SpringyRecyclerView(this).apply {
            layoutManager = LinearLayoutManager(context); adapter = rowsAdapter; itemAnimator = null
            clipToPadding = false; defaultFocusHighlightEnabled = false
            stretch.top = { !dragging }; stretch.bottom = { !dragging }
        }
        touch.attachToRecyclerView(list)
        setContentView(root)
        syncLayoutDirection(resources.configuration)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keys = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            v.setPadding(b.left, b.top, b.right, maxOf(keys, b.bottom)) // no row lies under the navigation bar
            roomBelow()
            WindowInsetsCompat.CONSUMED
        }
        applyTheme(t)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { app.themes.theme.collect { if (it !== t) applyTheme(it) } }
                launch {
                    combine(app.repo.entries.filterNotNull(), app.usage.version, app.iconPacks.packagesTick) { e, _, _ -> e }.collect { all ->
                        val used = app.settings.current().mostUsedFirst
                        val made = withContext(Dispatchers.Default) {
                            val now = System.currentTimeMillis(); val counts = app.usage.counts(now)
                            Triple(AppListBuilder.build(all, used, counts, now) { app.iconPacks.hidesEntries(it.packageName) }, all.associateBy { it.key }, counts)
                        }
                        if (model == null) pick.stored(app.favorites.state.filterNotNull().first().map { it.key })
                        model = made.first; byKey = made.second
                        pick.suggest(made.first.rows.mapNotNull { (it as? dev.cleanroom.launcher.list.AppRow)?.entry }, made.third)
                        show()
                    }
                }
                launch { app.favorites.state.filterNotNull().collect { if (model != null) { pick.stored(it.map { f -> f.key }); show() } } }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putString(S_QUERY, query) }

    private val lookFade by lazy { LookFade(window, root, seeThrough = false) }
    private val restyled: () -> Unit = { rowsAdapter.refresh() }
    override fun onStart() { super.onStart(); lookFade.register(); app.icons.restyleListeners.add(restyled) }
    override fun onStop() { super.onStop(); lookFade.unregister(); app.icons.restyleListeners.remove(restyled) }
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean { app.themes.onTouch(ev); return super.dispatchTouchEvent(ev) }

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()
    private fun text(sp: Float, color: Int) = TextView(this).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color); typeface = ThemeKit.typeface(context, t.type.body)
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }

    private fun applyTheme(theme: Theme) {
        t = theme; views = SettingsViews(this, theme)
        ThemeKit.applyWindow(this, theme)
        val focused = field?.isFocused == true
        page.removeAllViews()
        page.addView(views.titleBar(getString(R.string.favorites_title)) { finish() })
        field = views.searchField(query) { typed(it) }.apply { setHint(R.string.search_hint); contentDescription = getString(R.string.search_hint) }
        page.addView(field, views.searchFieldParams())
        page.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        if (focused) field?.requestFocus()
        if (this::bar.isInitialized) root.removeView(bar)
        bar = views.messageBar(); bar.onGone = ::roomBelow; bar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> bar.post { roomBelow() } }
        root.addView(bar, views.messageParams())
        list.recycledViewPool.clear(); list.adapter = rowsAdapter // rows are made anew in the theme's look
        ViewCompat.requestApplyInsets(root)
    }

    // ------------------------------------------------------------------ what is shown

    private fun typed(s: String) {
        if (s == query) return
        query = s
        if (s.isNotBlank()) pick.settle()
        show(); list.scrollToPosition(0)
    }

    /** [keep]: the row that stays where it is on the screen. */
    private fun show(keep: Pair<String, Int>? = null) {
        val m = model ?: return
        if (dragging) { late = true; return }
        val q = app.search.query(query)
        rowsAdapter.submit(pick.rows(m, byKey, if (q.isEmpty) null else { e -> Matcher.match(q, e) != null }))
        val at = keep?.let { k -> rowsAdapter.rows.indexOfFirst { it.id == k.first } } ?: -1
        if (at >= 0) (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(at, keep!!.second - list.paddingTop)
    }

    private fun shownCount(keys: List<EntryKey>) = keys.count { it in byKey }
    private fun storedNow() = app.favorites.state.value.orEmpty().map { it.key }

    private fun toggle(row: View, r: FavoritesPick.Row.App) {
        val e = r.entry; val before = shownCount(storedNow())
        if (pick.isOn(e.key)) { pick.slip(e.key); app.favorites.remove(e.key) }
        else if (pick.slippedNow(e.key)) app.favorites.putBack(e, pick.before(e.key))
        else app.favorites.add(e)
        pick.stored(storedNow())
        show(r.id to row.top)
        if (FavoritesLogic.crosses(before, shownCount(storedNow()))) say(getString(R.string.too_many_favorites))
    }

    private fun move(r: FavoritesPick.Row.App, by: Int): Boolean {
        val order = inOrder(); val from = order.indexOf(r.entry.key); val to = from + by
        if (from < 0 || to !in order.indices) return false
        pick.settle()
        app.favorites.reorder(ArrayList(order).apply { add(to, removeAt(from)) })
        pick.stored(storedNow())
        show()
        val at = rowsAdapter.rows.indexOfFirst { it.id == r.id }
        val lm = list.layoutManager as LinearLayoutManager
        if (at <= lm.findFirstCompletelyVisibleItemPosition() || at >= lm.findLastCompletelyVisibleItemPosition()) lm.scrollToPositionWithOffset(at, list.height / 3)
        return true
    }
    private fun inOrder() = rowsAdapter.rows.mapNotNull { x -> (x as? FavoritesPick.Row.App)?.takeIf { it.part == FavoritesPick.Part.FAVORITES && it.on }?.entry?.key }

    private fun say(s: String) { bar.show(s, MESSAGE_MS) }

    /** 024 F2: while the message shows, the last row can be scrolled clear of it. */
    private fun roomBelow() {
        val want = if (bar.visibility == View.VISIBLE && bar.height > 0) maxOf(dp(16f), list.height - (bar.top - page.top - list.top) + dp(8f)) else dp(16f)
        if (want != list.paddingBottom) list.setPadding(0, 0, 0, want)
    }

    // ------------------------------------------------------------------ dragging

    private val touch = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        override fun isLongPressDragEnabled() = false
        override fun getAnimationDuration(rv: RecyclerView, type: Int, dx: Float, dy: Float) = if (Motion.enabled(this@FavoritesActivity)) super.getAnimationDuration(rv, type, dx, dy) else 0L
        private fun favorite(h: RecyclerView.ViewHolder) = (rowsAdapter.rows.getOrNull(h.bindingAdapterPosition) as? FavoritesPick.Row.App)?.part == FavoritesPick.Part.FAVORITES
        override fun canDropOver(rv: RecyclerView, a: RecyclerView.ViewHolder, b: RecyclerView.ViewHolder) = favorite(b)
        override fun onMove(rv: RecyclerView, a: RecyclerView.ViewHolder, b: RecyclerView.ViewHolder): Boolean {
            if (!favorite(b)) return false
            rowsAdapter.moved(a.bindingAdapterPosition, b.bindingAdapterPosition); return true
        }
        override fun onSwiped(h: RecyclerView.ViewHolder, d: Int) = Unit
        override fun onSelectedChanged(h: RecyclerView.ViewHolder?, state: Int) {
            super.onSelectedChanged(h, state)
            if (state != ItemTouchHelper.ACTION_STATE_DRAG || h == null) return
            dragging = true
            list.itemAnimator = PreviewItemAnimator(slide = true)
            h.itemView.setBackgroundColor(t.colors.field)
        }
        override fun clearView(rv: RecyclerView, h: RecyclerView.ViewHolder) {
            super.clearView(rv, h)
            dragging = false; late = false
            h.itemView.background = ThemeKit.ripple(t.colors.ripple)
            val id = rowsAdapter.rows.getOrNull(h.bindingAdapterPosition)?.id
            app.favorites.reorder(inOrder())
            pick.settle(); pick.stored(storedNow())
            list.itemAnimator = null
            show(id?.let { it to h.itemView.top })
        }
    })

    // ------------------------------------------------------------------ rows

    private class Holder(v: View) : RecyclerView.ViewHolder(v)

    private inner class Rows : RecyclerView.Adapter<Holder>() {
        var rows: ArrayList<FavoritesPick.Row> = ArrayList()
            private set

        fun submit(new: List<FavoritesPick.Row>) {
            val old = rows; rows = ArrayList(new)
            DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                override fun getOldListSize() = old.size
                override fun getNewListSize() = new.size
                override fun areItemsTheSame(a: Int, b: Int) = old[a].id == new[b].id
                override fun areContentsTheSame(a: Int, b: Int): Boolean {
                    val x = old[a]; val y = new[b]
                    if (x !is FavoritesPick.Row.App || y !is FavoritesPick.Row.App) return true
                    return x.on == y.on && x.place == y.place && x.count == y.count && x.letter == y.letter && x.handle == y.handle && (x.entry === y.entry || x.entry.sameContent(y.entry))
                }
                override fun getChangePayload(a: Int, b: Int) = Unit // the same view, so that focus and a screen reader stay on it
            }, false).dispatchUpdatesTo(this)
        }

        fun moved(from: Int, to: Int) { rows.add(to, rows.removeAt(from)); notifyItemMoved(from, to) }
        fun refresh() = notifyItemRangeChanged(0, rows.size, Unit)

        override fun getItemCount() = rows.size
        override fun getItemViewType(i: Int) = when (rows[i]) { is FavoritesPick.Row.Title -> 0; is FavoritesPick.Row.None -> 1; is FavoritesPick.Row.App -> 2 }
        override fun onCreateViewHolder(p: ViewGroup, type: Int): Holder = when (type) {
            0 -> Holder(views.sectionHeader(""))
            1 -> Holder(text(t.type.secondarySp, t.colors.textSecondary).apply { setText(R.string.favorites_none); setPaddingRelative(dp(24f), dp(8f), dp(24f), dp(8f)); minHeight = dp(48f); gravity = Gravity.CENTER_VERTICAL })
            else -> { val r = AppChoice(this@FavoritesActivity); Holder(r).also { r.wire(it) } }
        }.also { it.itemView.layoutParams = RecyclerView.LayoutParams(-1, -2) }

        override fun onBindViewHolder(h: Holder, i: Int) {
            when (val r = rows[i]) {
                is FavoritesPick.Row.Title -> (h.itemView as TextView).setText(when (r.part) {
                    FavoritesPick.Part.FAVORITES -> R.string.favorites_part_yours; FavoritesPick.Part.SUGGESTIONS -> R.string.favorites_part_suggested; else -> R.string.favorites_part_all })
                is FavoritesPick.Row.App -> (h.itemView as AppChoice).bind(r)
                else -> Unit
            }
        }
    }

    /** An app: the section's letter, the icon, the name, the handle and the check mark. */
    @SuppressLint("ViewConstructor")
    private inner class AppChoice(c: Context) : LinearLayout(c) {
        private var r: FavoritesPick.Row.App? = null
        private val letter = text(t.type.secondarySp, t.colors.accent).apply { gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        private val icon = ImageView(c)
        private val name = text(CompactRows.LABEL * UiScale.factor, t.colors.textPrimary).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        private val check = CheckBox(c).apply {
            isClickable = false; isFocusable = false; background = null; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            ThemeKit.tintCompound(this, t)
            if (t.colors.switchThumbOn == null) buttonTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(t.colors.accent, t.colors.textSecondary))
        }
        private val handle = ImageView(c).apply {
            setImageResource(R.drawable.ic_drag_handle); ThemeKit.tintIcon(this, t.colors.textSecondary); scaleType = ImageView.ScaleType.CENTER
            background = ThemeKit.rippleOval(t.colors.ripple); isFocusable = true; defaultFocusHighlightEnabled = false
            contentDescription = getString(R.string.reorder_handle); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO // the row has "move up" and "move down"
        }
        /** Icon, plate and name as in the app list (026 A4). */
        private val iconPx get() = sdpi(CompactRows.ICON)
        private val plateMost get() = HomeRows.listPx(context) - dp(4f).toFloat()
        private var up = 0; private var down = 0

        init {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = HomeRows.rowPx(c, HomeRows.LIST_PITCH); setPaddingRelative(dp(8f), 0, dp(12f), 0)
            clipChildren = false
            background = ThemeKit.ripple(t.colors.ripple); defaultFocusHighlightEnabled = false
            isClickable = true; isFocusable = true
            addView(letter, LayoutParams(dp(28f), -2))
            addView(icon, LayoutParams(iconPx, iconPx).apply { topMargin = dp(4f); bottomMargin = dp(4f); marginStart = dp(4f); marginEnd = dp(16f) })
            addView(name, LayoutParams(0, -2, 1f))
            addView(handle, LayoutParams(dp(48f), dp(48f)))
            addView(check, LayoutParams(-2, dp(48f)))
            setOnClickListener { r?.let { toggle(this, it) } }
        }

        /** A check box for a screen reader. Said by the row itself: the list puts a delegate of its own in place of one set here and may drop it (QA r37). */
        override fun getAccessibilityClassName(): CharSequence = CheckBox::class.java.name
        override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.isCheckable = true
            @Suppress("DEPRECATION") run { info.isChecked = r?.on == true }
        }

        @SuppressLint("ClickableViewAccessibility")
        fun wire(h: Holder) {
            handle.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN) { touch.startDrag(h); true } else false }
            fun toward(code: Int, end: Boolean) = code == if ((layoutDirection == LAYOUT_DIRECTION_RTL) != end) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            setOnKeyListener { _, code, e ->
                if (!isFocused || handle.visibility != View.VISIBLE || !toward(code, true)) return@setOnKeyListener false
                if (e.action == KeyEvent.ACTION_DOWN) handle.requestFocus()
                true
            }
            handle.setOnKeyListener { _, code, e ->
                if (toward(code, false)) { if (e.action == KeyEvent.ACTION_DOWN) requestFocus(); return@setOnKeyListener true }
                val by = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
                if (by == 0) return@setOnKeyListener false
                if (e.action == KeyEvent.ACTION_DOWN) r?.let { x -> if (move(x, by)) list.post { focusHandle(x.id) } }
                true
            }
        }

        fun bind(x: FavoritesPick.Row.App) {
            r = x; val e = x.entry
            letter.text = x.letter
            name.text = e.label
            val f = if (e.dimmed) DIMMED else 1f
            icon.alpha = f; name.alpha = f
            if (check.isChecked != x.on) check.isChecked = x.on
            handle.visibility = if (x.handle) View.VISIBLE else View.GONE
            app.icons.cached(e)?.let { icon.showFace(it, iconPx, e.key.id, max = plateMost) } ?: run {
                icon.setImageDrawable(null)
                app.icons.load(e) { if (r?.entry?.key == e.key) app.icons.cached(e)?.let { icon.showFace(it, iconPx, e.key.id, max = plateMost) } }
            }
            val state = when { x.place > 0 -> getString(R.string.favorites_place, x.place, x.count); x.on -> getString(R.string.favorites_is); else -> getString(R.string.favorites_is_not) }
            contentDescription = listOfNotNull(e.label, if (e.isWork) getString(R.string.work_suffix) else null, state).joinToString(", ")
            if (up != 0) ViewCompat.removeAccessibilityAction(this, up); if (down != 0) ViewCompat.removeAccessibilityAction(this, down)
            up = if (x.place > 1) ViewCompat.addAccessibilityAction(this, getString(R.string.reorder_move_up)) { _, _ -> r?.let { move(it, -1) } == true } else 0
            down = if (x.place in 1 until x.count) ViewCompat.addAccessibilityAction(this, getString(R.string.reorder_move_down)) { _, _ -> r?.let { move(it, 1) } == true } else 0
        }

        fun focusHandle() { handle.requestFocus() }
    }

    private fun focusHandle(id: String) {
        val i = rowsAdapter.rows.indexOfFirst { it.id == id }
        (list.findViewHolderForAdapterPosition(i)?.itemView as? AppChoice)?.focusHandle()
    }

    companion object {
        private const val DIMMED = 0.45f
        private const val MESSAGE_MS = 3500L
        private const val S_QUERY = "query"

        /** [fromHome]: a task of its own over Home, so that Back returns there. */
        fun open(c: Context, fromHome: Boolean = false) = c.startActivity(Intent(c, FavoritesActivity::class.java)
            .apply { if (fromHome) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK) })
    }
}
