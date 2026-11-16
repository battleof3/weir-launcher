package dev.cleanroom.launcher

import android.app.ActivityOptions
import android.app.AlertDialog
import android.app.Dialog
import android.app.KeyguardManager
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.LinearLayout
import dev.cleanroom.launcher.notif.AppId
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.notif.PreviewInfo
import dev.cleanroom.launcher.ui.NotificationPanel
import dev.cleanroom.launcher.ui.RowPreview
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SysSettings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.data.Fav
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.SwipeDown
import dev.cleanroom.launcher.list.AppListBuilder
import dev.cleanroom.launcher.list.ListModel
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.Reason
import dev.cleanroom.launcher.search.Suggestions
import dev.cleanroom.launcher.ui.AppListAdapter
import dev.cleanroom.launcher.ui.FavouritesAdapter
import dev.cleanroom.launcher.ui.OptionsSheet
import dev.cleanroom.launcher.ui.ReorderPanel
import dev.cleanroom.launcher.ui.RootLayout
import dev.cleanroom.launcher.ui.RowCallbacks
import dev.cleanroom.launcher.ui.ScrubberView
import dev.cleanroom.launcher.ui.SearchAdapter
import dev.cleanroom.launcher.ui.SearchItem
import dev.cleanroom.launcher.ui.SearchPanel
import dev.cleanroom.launcher.ui.SheetActions
import dev.cleanroom.launcher.ui.Source
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * The single home activity. Three states layered over the wallpaper: Home (favourites), the app list and search,
 * plus the reorder screen as an overlay of Home. The letter strip bridges Home and the app list.
 */
class HomeActivity : ComponentActivity() {

    private enum class Mode { HOME, LIST, SEARCH }

    private lateinit var app: LauncherApp
    private var mode = Mode.HOME
    private var listShown = false
    private var reorderShown = false
    private var scrubbing = false
    private var awayFromHome = false
    private var ready = false
    private var settingsLoaded = false
    private var favsLoaded = false

    private var settings = Settings()
    private var entries: List<AppEntry> = emptyList()
    private var entriesLoaded = false
    private var storedFavs: List<Fav> = emptyList()
    private var visibleFavs: List<AppEntry> = emptyList()
    private var model: ListModel = AppListBuilder.build(emptyList(), false, emptyMap(), 0)
    private var usageSnapshot: Map<EntryKey, Int> = emptyMap()
    private var bars: Insets = Insets.NONE
    private var imeBottom = 0
    private var sheet: Dialog? = null

    private lateinit var root: RootLayout
    private lateinit var homeLayer: FrameLayout
    private lateinit var favs: RecyclerView
    private lateinit var hint: TextView
    private lateinit var listLayer: FrameLayout
    private lateinit var listRv: RecyclerView
    private lateinit var scrubber: ScrubberView
    private lateinit var searchPanel: SearchPanel
    private lateinit var reorderPanel: ReorderPanel
    private lateinit var favAdapter: FavouritesAdapter
    private lateinit var listAdapter: AppListAdapter
    private lateinit var searchAdapter: SearchAdapter
    private lateinit var notifPanel: NotificationPanel
    private lateinit var notifHint: LinearLayout
    private var previewMap: Map<AppId, PreviewInfo> = emptyMap()
    private var firstRunSession = false
    private var favPadAnim: ValueAnimator? = null

    private val rowH get() = dpi(44f)
    private val stripReserve get() = dpi(56f)

    private val homeRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    // ------------------------------------------------------------------ setup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as LauncherApp
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false
        }
        buildViews()
        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            applyInsets()
            WindowInsetsCompat.CONSUMED
        }
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, orr, ob -> if (b - t != ob - ot || r - l != orr - ol) layoutFavs() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = onBack()
        })

        lifecycleScope.launch { app.settings.state.filterNotNull().collect { settingsLoaded = true; applySettings(it) } }
        lifecycleScope.launch { app.favourites.state.filterNotNull().collect { storedFavs = it; favsLoaded = true; refreshFavourites(); checkReady() } }
        lifecycleScope.launch { app.repo.entries.filterNotNull().collect { entries = it; entriesLoaded = true; onEntriesChanged() } }
        firstRunSession = !app.settings.homePromptShown
        lifecycleScope.launch { app.notifications.previews.collect { previewMap = it; applyPreviews() } }
        lifecycleScope.launch { app.notifications.revision.collect { notifPanel.refresh() } }
    }

    private fun buildViews() {
        val callbacks = RowCallbacks(
            onClick = { e, v -> launchEntry(e, v, mode == Mode.SEARCH) },
            onLongClick = { e, v, s -> showOptions(e, v, s) },
            onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
            onExpand = { e, v -> openPanel(e, v) },
            onDismissPreview = { _, key -> app.notifications.dismiss(listOf(key)) },
        )
        root = RootLayout(this)

        favAdapter = FavouritesAdapter(app.icons, callbacks, ::previewFor)
        favs = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = favAdapter
            clipToPadding = false
            itemAnimator?.apply { removeDuration = 120; addDuration = 120; moveDuration = 120 }
        }
        hint = TextView(this).apply {
            setText(R.string.favourites_hint)
            textSize = 16f
            setTextColor(Color.WHITE)
            setShadowLayer(dp(4f), 0f, dp(1f), 0xCC000000.toInt())
            visibility = View.GONE
            setOnClickListener { openListAt(1) } // design choice: tapping the hint opens the app list
        }
        homeLayer = FrameLayout(this).apply {
            addView(favs, FrameLayout.LayoutParams(-1, -1))
            addView(hint, FrameLayout.LayoutParams(-1, -2))
            visibility = View.INVISIBLE // until settings and favourites are loaded
        }
        root.addView(homeLayer, FrameLayout.LayoutParams(-1, -1))

        listAdapter = AppListAdapter(app.icons, callbacks, getDrawable(R.drawable.ic_settings)!!, "…", ::previewFor)
        listRv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = listAdapter
            clipToPadding = false
            itemAnimator?.apply { addDuration = 120; removeDuration = 120; moveDuration = 120 }
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) = updateHighlightFromScroll()
            })
            // Design choice: pulling down at the top of the list returns to Home.
            addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
                private var startY = 0f
                private var atTop = false
                override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> { startY = e.y; atTop = !rv.canScrollVertically(-1) }
                        MotionEvent.ACTION_MOVE -> if (atTop && !scrubbing && e.y - startY > rv.height / 8f) {
                            atTop = false
                            hideList(true)
                        }
                    }
                    return false
                }
            })
        }
        listLayer = FrameLayout(this).apply {
            setBackgroundColor(getColor(R.color.scrim_list))
            isClickable = true
            visibility = View.INVISIBLE // laid out from the start so the first jump is exact
            addView(listRv, FrameLayout.LayoutParams(-1, -1))
        }
        root.addView(listLayer, FrameLayout.LayoutParams(-1, -1))

        searchAdapter = SearchAdapter(app.icons, callbacks, ::openStoreSearch)
        searchPanel = SearchPanel(this, searchAdapter).apply {
            visibility = View.GONE
            onQueryChanged = { refreshSearch(it) }
            onGo = { goTopResult() }
        }
        root.addView(searchPanel, FrameLayout.LayoutParams(-1, -1))

        reorderPanel = ReorderPanel(this, app.icons).apply {
            visibility = View.GONE
            onOrder = { app.favourites.reorder(it) }
            onDone = { closeReorder() }
        }
        root.addView(reorderPanel, FrameLayout.LayoutParams(-1, -1))

        scrubber = ScrubberView(this).apply {
            visibility = View.GONE
            listener = object : ScrubberView.Listener {
                override fun onScrubStart(index: Int) { scrubbing = true; listRv.stopScroll(); onSelect(index) }
                override fun onScrubSelect(index: Int) = onSelect(index)
                override fun onScrubEnd(index: Int) {
                    scrubbing = false
                    if (index > 0 && listShown) updateHighlightFromScroll() else scrubber.highlightIndex = 0
                }
            }
        }
        root.addView(scrubber, FrameLayout.LayoutParams(dpi(200f), -1, Gravity.END))

        notifPanel = NotificationPanel(this, app.notifications).apply {
            onOpened = { awayFromHome = true }
        }
        root.addView(notifPanel, FrameLayout.LayoutParams(-1, -1))

        notifHint = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply { setColor(0xE6262B32.toInt()); cornerRadius = dp(16f) }
            setPadding(dpi(16f), dpi(4f), dpi(4f), dpi(4f))
            addView(TextView(context).apply { setText(R.string.notif_hint_text); setTextColor(Color.WHITE); textSize = 14f },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                setText(R.string.notif_hint_turn_on); setTextColor(getColor(R.color.accent)); minWidth = 0; minimumWidth = 0
                setOnClickListener {
                    app.settings.notifHintDone = true; updateHint()
                    startActivity(Intent(this@HomeActivity, SettingsActivity::class.java).putExtra(Intents.EXTRA_NOTIF_FLOW, true))
                }
            }, LinearLayout.LayoutParams(-2, dpi(48f)))
            addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                text = "\u2715"; contentDescription = getString(R.string.notif_hint_dismiss)
                setTextColor(Color.WHITE); minWidth = 0; minimumWidth = 0
                setOnClickListener { app.settings.notifHintDone = true; updateHint() }
            }, LinearLayout.LayoutParams(dpi(48f), dpi(48f)))
        }
        homeLayer.addView(notifHint, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        root.enabled = { mode == Mode.HOME && !listShown && !reorderShown && ready && !notifPanel.isOpen }
        root.inStrip = { x, y -> scrubber.visibility == View.VISIBLE && scrubber.hits(x - scrubber.left, y - scrubber.top) }
        root.allowed = { dir ->
            if (dir > 0) !favs.canScrollVertically(-1)
            else settings.swipeDown == SwipeDown.SHADE && !favs.canScrollVertically(1)
        }
        root.onSwipe = { dir ->
            if (dir > 0 && settings.swipeDown == SwipeDown.SHADE) expandShade() else openSearch()
        }
    }

    // ------------------------------------------------------------------ data

    private fun checkReady() {
        if (ready || !(settingsLoaded && favsLoaded)) return
        ready = true
        homeLayer.visibility = View.VISIBLE
        updateScrubberVisibility()
        maybePromptHome()
    }

    private fun updateScrubberVisibility() {
        scrubber.visibility = if (ready && mode != Mode.SEARCH && !reorderShown) View.VISIBLE else View.GONE
        updateHint()
    }

    private fun applySettings(s: Settings) {
        settings = s
        verifyAccess()
        applyPreviews()
        updateHint()
        scrubber.leftSide = s.stripLeft
        scrubber.restVisible = listShown || s.stripShownOnHome
        (scrubber.layoutParams as FrameLayout.LayoutParams).gravity = if (s.stripLeft) Gravity.START else Gravity.END
        scrubber.requestLayout()
        applyInsets()
        refreshListModel(snapshot = true)
        checkReady()
    }

    private fun onEntriesChanged() {
        refreshFavourites()
        refreshListModel(snapshot = false)
        if (mode == Mode.SEARCH) refreshSearch(searchPanel.field.text.toString())
    }

    private fun refreshFavourites() {
        val byKey = entries.associateBy { it.key }
        visibleFavs = storedFavs.mapNotNull { byKey[it.key] }
        favAdapter.submit(visibleFavs)
        hint.visibility = if (favsLoaded && storedFavs.isEmpty()) View.VISIBLE else View.GONE
        layoutFavs()
    }

    private fun refreshListModel(snapshot: Boolean) {
        if (snapshot) usageSnapshot = app.usage.counts(System.currentTimeMillis())
        model = AppListBuilder.build(entries, settings.mostUsedFirst, usageSnapshot, System.currentTimeMillis())
        scrubber.items = model.stripItems
        listAdapter.submit(model.rows, animate = listShown && !snapshot)
        if (listShown && !scrubbing) updateHighlightFromScroll()
    }

    // ------------------------------------------------------------------ layout

    private fun applyInsets() {
        val l = bars.left; val r = bars.right
        val sideL = l + if (settings.stripLeft) stripReserve else 0
        val sideR = r + if (settings.stripLeft) 0 else stripReserve
        listRv.setPadding(sideL, bars.top, sideR, bars.bottom)
        searchPanel.applyInsets(l, r, bars.top, bars.bottom, imeBottom)
        reorderPanel.applyInsets(l, bars.top, r, bars.bottom)
        notifPanel.applyInsets(l, bars.top, r, bars.bottom)
        (notifHint.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = bars.top + dpi(12f); marginStart = sideL + dpi(12f); marginEnd = sideR + dpi(12f)
        }
        notifHint.requestLayout()
        scrubber.insetTop = bars.top
        scrubber.insetBottom = bars.bottom
        layoutFavs()
    }

    /** Favourites start at about 40% of the usable height, grow upward when they need room, then scroll (spec 03 §1). */
    private fun layoutFavs(animate: Boolean = false) {
        val h = root.height
        if (h == 0) return
        val sideL = bars.left + if (settings.stripLeft) stripReserve else 0
        val sideR = bars.right + if (settings.stripLeft) 0 else stripReserve
        val usableTop = bars.top
        val usableBottom = h - bars.bottom
        val startY = usableTop + 0.40f * (usableBottom - usableTop)
        val content = favAdapter.contentHeight(this)
        val below = usableBottom - startY
        val padTop = if (content <= below) startY else max(usableTop.toFloat(), startY - (content - below))
        favPadAnim?.cancel()
        if (animate && favs.paddingTop != padTop.toInt() && favs.isAttachedToWindow) {
            favPadAnim = ValueAnimator.ofInt(favs.paddingTop, padTop.toInt()).apply {
                duration = 160
                addUpdateListener { favs.setPadding(sideL, it.animatedValue as Int, sideR, bars.bottom) }
                start()
            }
        } else favs.setPadding(sideL, padTop.toInt(), sideR, bars.bottom)
        hint.setPadding(sideL + dpi(28f), 0, sideR + dpi(16f), 0)
        hint.translationY = startY
    }

    // ------------------------------------------------------------------ strip <-> list

    private fun onSelect(index: Int) {
        if (index <= 0) { // favourites marker: Home, nothing else
            hideList(true)
            scrubber.highlightIndex = 0
            return
        }
        val wasHidden = !listShown
        if (wasHidden) showList(true)
        scrollListTo(index, jump = wasHidden)
        scrubber.highlightIndex = index
    }

    private fun showList(animate: Boolean) {
        if (listShown) return
        listShown = true
        mode = Mode.LIST
        refreshListModel(snapshot = true) // usage may reorder only when the list is (re)opened
        scrubber.restVisible = true
        listLayer.animate().cancel(); homeLayer.animate().cancel()
        listLayer.visibility = View.VISIBLE
        if (animate) {
            listLayer.alpha = 0f
            listLayer.animate().alpha(1f).setDuration(150).start()
            homeLayer.animate().alpha(0f).setDuration(150).start()
        } else {
            listLayer.alpha = 1f; homeLayer.alpha = 0f
        }
    }

    private fun hideList(animate: Boolean) {
        if (!listShown) return
        listShown = false
        if (mode == Mode.LIST) mode = Mode.HOME
        scrubber.restVisible = settings.stripShownOnHome
        scrubber.highlightIndex = 0
        listLayer.animate().cancel(); homeLayer.animate().cancel()
        if (animate) {
            homeLayer.animate().alpha(1f).setDuration(150).start()
            listLayer.animate().alpha(0f).setDuration(150).withEndAction {
                if (!listShown) listLayer.visibility = View.INVISIBLE
            }.start()
        } else {
            homeLayer.alpha = 1f; listLayer.alpha = 0f; listLayer.visibility = View.INVISIBLE
        }
    }

    private fun openListAt(stripIndex: Int) {
        showList(true)
        scrollListTo(stripIndex, jump = true)
        scrubber.highlightIndex = stripIndex
    }

    /** Puts the first row of the strip item's section at the vertical centre of the list area (spec 02 §4). */
    private fun scrollListTo(stripIndex: Int, jump: Boolean) {
        val row = model.rowForStrip(stripIndex)
        val lm = listRv.layoutManager as LinearLayoutManager
        val area = listRv.height - listRv.paddingTop - listRv.paddingBottom
        val offset = area / 2 - rowH / 2
        val far = abs(row - lm.findFirstVisibleItemPosition()) * rowH > listRv.height
        if (jump || far || listRv.height == 0) {
            listRv.stopScroll()
            lm.scrollToPositionWithOffset(row, offset)
        } else {
            lm.startSmoothScroll(CenterScroller(this, offset).also { it.targetPosition = row })
        }
    }

    private class CenterScroller(context: Context, private val offset: Int) : LinearSmoothScroller(context) {
        override fun getVerticalSnapPreference() = SNAP_TO_START
        override fun calculateDtToFit(viewStart: Int, viewEnd: Int, boxStart: Int, boxEnd: Int, snapPreference: Int) =
            boxStart + offset - viewStart
        override fun calculateTimeForDeceleration(dx: Int) = (calculateTimeForScrolling(dx) / 0.3356).toInt().coerceIn(90, 140)
    }

    /** While the list is scrolled by hand, emphasise the section at its centre on the strip (spec 02 §7). */
    private fun updateHighlightFromScroll() {
        if (!listShown || scrubbing) return
        val lm = listRv.layoutManager as LinearLayoutManager
        val centre = listRv.paddingTop + (listRv.height - listRv.paddingTop - listRv.paddingBottom) / 2f
        val v = listRv.findChildViewUnder(listRv.width / 2f, centre) ?: return
        val pos = listRv.getChildAdapterPosition(v)
        if (pos < 0) return
        var idx = model.stripForRow(pos)
        if (pos < model.extraRow && !listRv.canScrollVertically(1) && lm.findLastVisibleItemPosition() >= model.extraRow) {
            idx = model.stripItems.size - 1
        }
        scrubber.highlightIndex = idx
    }

    // ------------------------------------------------------------------ launching and options

    private fun launchEntry(e: AppEntry, v: View, fromSearch: Boolean) {
        notifPanel.close()
        val bounds = Rect().also { v.getGlobalVisibleRect(it) }
        val opts = ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width.coerceAtLeast(1), v.height.coerceAtLeast(1)).toBundle()
        if (app.repo.launch(e, bounds, opts)) {
            app.usage.record(e.key, System.currentTimeMillis(), fromSearch)
            awayFromHome = true
        } else {
            toast(R.string.launch_failed)
        }
    }

    private fun showOptions(e: AppEntry, anchor: View, source: Source) {
        notifPanel.close()
        val bounds = Rect().also { anchor.getGlobalVisibleRect(it) }
        val isFav = app.favourites.contains(e.key)
        val reorder: (() -> Unit)? =
            if (source == Source.FAVOURITE && visibleFavs.size >= 2) ({ openReorder(e.key) }) else null
        sheet?.dismiss()
        sheet = OptionsSheet.show(this, e, isFav, bars.bottom, SheetActions(
            onDetails = {
                if (app.repo.showDetails(e, bounds, null)) awayFromHome = true else toast(R.string.action_failed)
            },
            onUninstall = { uninstall(e) },
            onToggleFavourite = { toggleFavourite(e, isFav) },
            onReorder = reorder,
        ))
    }

    private fun uninstall(e: AppEntry) {
        try {
            val i = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", e.packageName, null))
            app.repo.userFor(e.key.serial)?.let { i.putExtra(Intent.EXTRA_USER, it) }
            startActivity(i)
        } catch (ex: Exception) {
            toast(R.string.action_failed)
        }
    }

    private fun toggleFavourite(e: AppEntry, isFav: Boolean) {
        if (isFav) { app.favourites.remove(e.key); return }
        val before = visibleFavs.size
        app.favourites.add(e)
        // One gentle hint each time the count crosses the suggested limit (spec 03 §7).
        if (before <= SUGGESTED_FAVOURITES && before + 1 > SUGGESTED_FAVOURITES) toast(R.string.too_many_favourites)
    }

    private fun openReorder(highlight: EntryKey) {
        reorderShown = true
        reorderPanel.open(visibleFavs, highlight)
        reorderPanel.visibility = View.VISIBLE
        updateScrubberVisibility()
    }

    private fun closeReorder() {
        if (!reorderShown) return
        reorderShown = false
        reorderPanel.visibility = View.GONE
        updateScrubberVisibility()
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    // ------------------------------------------------------------------ search

    private fun openSearch(initial: String = "") {
        if (mode == Mode.SEARCH || !ready) return
        closeReorder()
        if (listShown) hideList(false)
        mode = Mode.SEARCH
        updateScrubberVisibility()
        searchPanel.animate().cancel()
        searchPanel.visibility = View.VISIBLE
        searchPanel.alpha = 0f
        searchPanel.animate().alpha(1f).setDuration(150).start()
        searchPanel.open(initial, window)
        refreshSearch(initial)
    }

    private fun closeSearch(animate: Boolean) {
        if (mode != Mode.SEARCH) return
        mode = Mode.HOME
        searchPanel.reset()
        searchPanel.animate().cancel()
        if (animate) {
            searchPanel.animate().alpha(0f).setDuration(150).withEndAction {
                if (mode != Mode.SEARCH) searchPanel.visibility = View.GONE
            }.start()
        } else {
            searchPanel.visibility = View.GONE
        }
        updateScrubberVisibility()
    }

    private fun refreshSearch(text: String) {
        if (mode != Mode.SEARCH) return
        val now = System.currentTimeMillis()
        val q = app.search.query(text)
        val items: List<SearchItem> = if (q.isEmpty) {
            Suggestions.build(app.usage.searchHistory(), entries, now).map {
                SearchItem.Result(it.entry, getString(when (it.reason) {
                    Reason.RECENT_SEARCH -> R.string.search_reason_recent
                    Reason.FREQUENT_SEARCH -> R.string.search_reason_frequent
                    Reason.NEW_APP -> R.string.search_reason_new
                }))
            }
        } else {
            val hits = app.search.search(entries, q, app.usage.counts(now))
            if (hits.isEmpty()) {
                listOfNotNull(
                    SearchItem.Message(getString(R.string.search_no_results)),
                    if (storeIntent(text.trim()).resolveActivity(packageManager) != null) SearchItem.StoreAction(text.trim()) else null,
                )
            } else hits.mapIndexed { i, h -> SearchItem.Result(h.entry, if (i == 0) getString(R.string.search_enter_hint) else null) }
        }
        searchAdapter.submit(items)
        searchPanel.results.scrollToPosition(0)
    }

    private fun goTopResult() {
        if (mode != Mode.SEARCH || searchPanel.field.text.isBlank()) return
        val first = searchAdapter.items.firstOrNull() as? SearchItem.Result ?: return
        val v = searchPanel.results.findViewHolderForAdapterPosition(0)?.itemView ?: window.decorView
        launchEntry(first.entry, v, true)
    }

    private fun storeIntent(q: String) = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q)))

    private fun openStoreSearch(q: String) {
        try { startActivity(storeIntent(q)); awayFromHome = true } catch (e: Exception) { toast(R.string.action_failed) }
    }

    // ------------------------------------------------------------------ system interaction

    private fun onBack() {
        when {
            notifPanel.isOpen -> notifPanel.close()
            reorderShown -> closeReorder()
            mode == Mode.SEARCH -> closeSearch(true) // the keyboard, if showing, takes the first Back itself
            listShown -> hideList(true)
            else -> Unit // the launcher never exits
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            sheet?.dismiss()
            notifPanel.close()
            if (reorderShown || mode != Mode.HOME || listShown) resetToHome(animate = false)
            else favs.smoothScrollToPosition(0)
        }
    }

    private fun resetToHome(animate: Boolean) {
        closeReorder()
        closeSearch(animate)
        hideList(animate)
    }

    override fun onStop() {
        super.onStop()
        sheet?.dismiss()
        notifPanel.close()
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) { }
        if (awayFromHome) { // after launching something, coming back shows plain Home
            awayFromHome = false
            resetToHome(animate = false)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hint.setText(R.string.favourites_hint)
        searchPanel.field.hint = getString(R.string.search_hint)
        layoutFavs()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_SEARCH) { openSearch(); return true }
        if (mode == Mode.HOME && !listShown && !reorderShown && ready && event.isPrintingKey &&
            !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        ) {
            val ch = event.unicodeChar
            if (ch > 32) { openSearch(String(Character.toChars(ch))); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onSearchRequested(): Boolean { openSearch(); return true }

    /** Expands the notification shade through the status-bar service (needs EXPAND_STATUS_BAR). */
    private fun expandShade() {
        try {
            val sb = getSystemService("statusbar")
            sb.javaClass.getMethod("expandNotificationsPanel").invoke(sb)
        } catch (e: Exception) {
            toast(R.string.action_failed)
        }
    }

    // ------------------------------------------------------------------ notifications (spec 06)

    private val keyguardLocked get() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = applyPreviews()
    }

    /** What a row shows: nothing while the feature is off, the keyguard is up, or the app is unavailable (06 §9.8, §10.2). */
    private fun previewFor(e: AppEntry): RowPreview? {
        if (!settings.notificationsOn || e.dimmed || keyguardLocked) return null
        val info = previewMap[AppId(e.packageName, e.key.serial)] ?: return null
        return RowPreview(info, settings.hideNotificationText)
    }

    private fun applyPreviews() {
        if (!::favAdapter.isInitialized) return
        val changed = favAdapter.refreshPreviews()
        listAdapter.refreshPreviews()
        if (changed) layoutFavs(animate = true)
    }

    /** Access revoked in system settings: the toggle turns off and held data goes (06 §1.6). */
    private fun verifyAccess() {
        val granted = NotificationAccess.isGranted(this)
        if (settings.notificationsOn && !granted && settingsLoaded) app.settings.update { it.copy(notificationsOn = false) }
        app.notifications.checkHealth(granted)
    }

    private fun updateHint() {
        if (!::notifHint.isInitialized) return
        val show = settingsLoaded && ready && !settings.notificationsOn && !app.settings.notifHintDone && !firstRunSession &&
            mode == Mode.HOME && !listShown && !reorderShown
        notifHint.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun openPanel(e: AppEntry, v: View) {
        if (previewFor(e) == null) return
        val a = IntArray(2); val r = IntArray(2)
        v.getLocationInWindow(a); root.getLocationInWindow(r)
        val rect = Rect(a[0] - r[0], a[1] - r[1], a[0] - r[0] + v.width, a[1] - r[1] + v.height)
        notifPanel.show(AppId(e.packageName, e.key.serial), e.label, rect)
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(screenReceiver, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) },
            Context.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() {
        super.onResume()
        verifyAccess()
        applyPreviews()
        updateHint()
    }

    // ------------------------------------------------------------------ default home prompt


    private fun isDefaultHome(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) return getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(i, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
    }

    /** A single, dismissible offer to become the default home app (first launch only). */
    private fun maybePromptHome() {
        if (app.settings.homePromptShown) return
        app.settings.homePromptShown = true
        if (isDefaultHome()) return
        AlertDialog.Builder(this)
            .setTitle(R.string.home_prompt_title)
            .setMessage(R.string.home_prompt_message)
            .setPositiveButton(R.string.home_prompt_yes) { _, _ ->
                try {
                    if (Build.VERSION.SDK_INT >= 29) {
                        homeRole.launch(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME))
                    } else {
                        startActivity(Intent(SysSettings.ACTION_HOME_SETTINGS))
                    }
                } catch (e: Exception) { toast(R.string.action_failed) }
            }
            .setNegativeButton(R.string.home_prompt_no, null)
            .setOnDismissListener { ignoreTouchUntil = android.os.SystemClock.uptimeMillis() + 400 }
            .show()
    }

    /** After the first-run dialog closes, the dismiss tap must not reach Home (feedback 001, first run). */
    private var ignoreTouchUntil = 0L

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && ev.eventTime < ignoreTouchUntil) return true
        return super.dispatchTouchEvent(ev)
    }

    private companion object {
        const val SUGGESTED_FAVOURITES = 9
    }

}
