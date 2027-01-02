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
import dev.cleanroom.launcher.ui.AppRowView
import dev.cleanroom.launcher.ui.NotificationPanel
import dev.cleanroom.launcher.ui.syncLayoutDirection
import dev.cleanroom.launcher.ui.PreviewItemAnimator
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
import android.widget.ImageView
import androidx.core.view.drawToBitmap
import android.view.View
import android.view.ViewGroup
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
import dev.cleanroom.launcher.data.AppListPreview
import dev.cleanroom.launcher.data.Fav
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.SwipeDown
import dev.cleanroom.launcher.dot.LockService
import dev.cleanroom.launcher.ui.DoubleTap
import dev.cleanroom.launcher.dot.DotController
import dev.cleanroom.launcher.dot.DotHome
import dev.cleanroom.launcher.dot.DotView
import dev.cleanroom.launcher.list.AppRow
import dev.cleanroom.launcher.list.AppListBuilder
import dev.cleanroom.launcher.list.ListModel
import dev.cleanroom.launcher.list.DAY_MS
import dev.cleanroom.launcher.list.NEW_APP_DAYS
import dev.cleanroom.launcher.list.SECTION_GAP_DP
import dev.cleanroom.launcher.list.SPOT_RETURN_MS
import dev.cleanroom.launcher.list.stripIndexAfter
import dev.cleanroom.launcher.list.SectionPlacement
import dev.cleanroom.launcher.list.StripItem
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.SearchController
import dev.cleanroom.launcher.search.SearchHost
import dev.cleanroom.launcher.ui.AppListAdapter
import dev.cleanroom.launcher.ui.FavoritesAdapter
import dev.cleanroom.launcher.ui.OptionsSheet
import dev.cleanroom.launcher.ui.ReorderPanel
import dev.cleanroom.launcher.ui.RootLayout
import dev.cleanroom.launcher.ui.RowCallbacks
import dev.cleanroom.launcher.ui.ScrubberView
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.SearchAdapter
import dev.cleanroom.launcher.ui.SearchPanel
import dev.cleanroom.launcher.ui.SheetActions
import dev.cleanroom.launcher.ui.Source
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.TopArea
import dev.cleanroom.launcher.ui.HomeDialogs
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.ui.WallpaperTone
import dev.cleanroom.launcher.ui.sdpi
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The single home activity. Three states layered over the wallpaper: Home (favorites), the app list and search,
 * plus the reorder screen as an overlay of Home. The letter strip bridges Home and the app list.
 */
open class HomeActivity : ComponentActivity(), SearchHost, dev.cleanroom.launcher.ui.Still {

    /**
     * Task 025 F: this Home is the picture behind the settings ([dev.cleanroom.launcher.preview.PreviewHome]): it shows what Home shows and does nothing.
     * It asks for nothing, counts and stores nothing, starts no request and tells the system nothing, and its changes come without a motion of their own.
     */
    protected open val inert get() = false
    override val still get() = inert

    private enum class Mode { HOME, LIST, SEARCH }

    private lateinit var app: LauncherApp
    private var mode = Mode.HOME
    private var listShown = false
    private var reorderShown = false
    private var reorderHomeFade: ValueAnimator? = null
    private var reorderEntering = false // Home stays drawn (fading out) under the reorder screen while that fades in
    private var scrubbing = false
    private var awayFromHome = false
    private var ready = false
    private var settingsLoaded = false
    private var favsLoaded = false
    private var quick: List<AppEntry>? = null
    private var stripPinned = false // strip keeps the user's own letter emphasized until the list is scrolled by hand
    private var cachedStrip: List<StripItem>? = null // letters of the last run: the strip can be drawn before the entries are read
    private var revealed = false // Home's content (favorites and strip) may be shown: both are ready, or the grace time ran out
    private var revealedOnce = false
    /** Completed once Home's first frame is on its way: work that only adds to it waits until then (011 A1). */
    private val firstFrame = kotlinx.coroutines.CompletableDeferred<Unit>()
    private var revealing = false
    private var favItemAnimator: RecyclerView.ItemAnimator? = null
    private var lastDensity = 0
    private var lastFontScale = 0f

    private var settings = Settings()
    private var entries: List<AppEntry> = emptyList()
    private var entriesLoaded = false
    private var storedFavs: List<Fav> = emptyList()
    private var visibleFavs: List<AppEntry> = emptyList()
    private var model: ListModel = AppListBuilder.build(emptyList(), false, emptyMap(), 0)
    private var searchUsage: Map<EntryKey, Int> = emptyMap()
    private var usageSnapshot: Map<EntryKey, Int> = emptyMap()
    private var bars: Insets = Insets.NONE
    private var imeBottom = 0
    private lateinit var keyboard: dev.cleanroom.launcher.ui.KeyboardEdge
    private var startedNow = false // between onStart and onStop: the launcher was visible, not brought back from another app (B5)
    private var sheet: Dialog? = null

    private lateinit var root: RootLayout
    private lateinit var homeLayer: FrameLayout
    /** Home's content, moved as one piece by the swipe that opens search (031 B); the veil in [homeLayer] stays. */
    private lateinit var homeBody: FrameLayout
    private lateinit var topScrim: View
    private lateinit var homeScrim: dev.cleanroom.launcher.ui.HomeScrim
    private lateinit var favs: dev.cleanroom.launcher.ui.RowRecyclerView
    private lateinit var topArea: TopArea
    /**
     * Task 006 B2: the slot for the media element. It sits directly above the first favorite row (below the top area, the
     * heads-up room or the hint card at the least). While it is shown ([mediaReserve] > 0) the favorites' upper limit moves down
     * by its height: on automatic height their bottom edge stays (answer 007 §1) and they may scroll; with a set height they move
     * down by its height. Positioned before every draw ([placeMediaSlot]) so it follows the rows' own slides.
     */
    private lateinit var mediaSlot: FrameLayout
    private var mediaReserve = 0
    /** The slot's height: the card's while it is shown or fading out (004 T27: it keeps its size until the fade ends). */
    private var mediaSlotH = 0
    private lateinit var media: dev.cleanroom.launcher.media.HomeMedia
    private var mediaUpper = 0
    /** Task 005 C1: the agenda sheet (a view over Home or the app list). */
    private lateinit var agendaSheet: dev.cleanroom.launcher.agenda.AgendaSheet
    private lateinit var hint: TextView
    private lateinit var listLayer: FrameLayout
    private lateinit var listRv: dev.cleanroom.launcher.ui.RowRecyclerView
    private lateinit var snack: dev.cleanroom.launcher.ui.HomeSnack
    private lateinit var listSkeleton: dev.cleanroom.launcher.ui.ListSkeleton
    private lateinit var scrubber: ScrubberView
    private lateinit var searchPanel: SearchPanel
    private lateinit var reorderPanel: ReorderPanel
    private lateinit var favAdapter: FavoritesAdapter
    private lateinit var listAdapter: AppListAdapter
    private lateinit var searchAdapter: SearchAdapter
    private lateinit var dot: DotController
    private lateinit var notifPanel: NotificationPanel
    private lateinit var notifHint: LinearLayout
    private val notifHintText by lazy { dev.cleanroom.launcher.ui.WholeWords(this, 14f) }
    private val notifHintButtons by lazy { LinearLayout(this) }
    private val notifHintOn by lazy { Button(this, null, android.R.attr.borderlessButtonStyle) }
    private val notifHintOff by lazy { Button(this, null, android.R.attr.borderlessButtonStyle) }
    /** The theme the views were last set from (task 007 B): the first value of the theme flow is skipped when it is this one. */
    private var appliedTheme: dev.cleanroom.launcher.theme.Theme = ThemeManager.current
    private var previewMap: Map<AppId, PreviewInfo> = emptyMap()
    private var firstRunSession = false
    private var favPadAnim: ValueAnimator? = null
    private var animActive = false; private var animTop = -1; private var animPad = -1; private var animArea = -1; private var hintAnimating = false
    private var topChangeHandled = false // applyTopContent already made the old look's picture for the layout pass that follows
    private var startedLifecycle = false
    private var holdUntil = 0L // Home was uncovered a moment ago: changes made while it was covered play now, not before
    private var pendingHome = false // favorites or top area changed while Home was covered: played when it is back (round 8, usability)
    private var pendingTop = false // the top area's content changed while Home was covered: swapped in (with a ghost of the old look) when Home is back

    /** Home is not what the user is looking at: stopped, under the list, search or reorder screen, or just coming back. */
    private fun homeCovered() = revealedOnce && (!startedLifecycle || listShown || mode == Mode.SEARCH || reorderShown ||
        android.os.SystemClock.uptimeMillis() < holdUntil)

    /** Called where Home becomes visible again: changes made meanwhile are played with the same motion as D1/D2 use. */
    private fun homeUncovered() {
        if (favHintPending) { root.removeCallbacks(showFavHint); root.postDelayed(showFavHint, HOME_BACK_DELAY_MS + 150) }
        if (!pendingHome) return
        // Nothing to play with system animations off: the new state is there at once, not a moment after the old one (QA r30 p1b).
        if (!Motion.enabled(this)) { holdUntil = 0L; root.removeCallbacks(flushPending); flushPending.run(); if (!pendingHome) return }
        holdUntil = android.os.SystemClock.uptimeMillis() + HOME_BACK_DELAY_MS
        root.removeCallbacks(flushPending); root.postDelayed(flushPending, HOME_BACK_DELAY_MS + 10)
    }
    /**
     * QA r20 p2: the tenth-favorite hint shown in the open app list lay over the list's lowest rows. Added from the list (or
     * search), it now waits until Home shows again and appears in the dot button's band there, clear of every row.
     */
    private var favHintPending = false
    private var hintCard: android.graphics.drawable.Drawable? = null
    private val showFavHint = Runnable {
        if (!favHintPending || homeCovered()) return@Runnable
        favHintPending = false
        toast(R.string.too_many_favorites)
    }
    private val flushPending = Runnable {
        if (!pendingHome || homeCovered()) return@Runnable
        pendingHome = false
        // Round 12 (T27): the favorites slide to their new place (refreshFavorites would otherwise lay them out at once and
        // leave nothing to animate), and the top area swaps its content only now, the old look fading out as a picture.
        if (pendingTop) { pendingTop = false; applyTopContent(settings) }
        refreshFavorites(animate = true)
        layoutFavs(animate = true)
    }

    private var ghostView: ImageView? = null

    /**
     * QA r10 visual 2: while the favorites slide to their new place the top area (new content, and the picture of the old one) is
     * only drawn above the first row's top edge, so the clock or widget never overlaps a row (answer 007 U6). [on] false lifts the clip.
     */
    private fun clipTopAboveRows(on: Boolean = true) {
        val limit = favs.top + favs.translationY + max(favs.getChildAt(0)?.top ?: 0, favs.paddingTop)
        for (v in listOfNotNull(topArea, ghostView)) {
            v.clipBounds = if (on) (limit - (v.top + v.translationY)).toInt().coerceAtLeast(0).let { Rect(-v.left, -v.top, 2 * v.width, it) } else null
        }
    }

    /** The top area's current look leaves as a picture (fade and a short rise). False when there is nothing to show or animations are off. */
    private fun ghostTop(): Boolean {
        if (!Motion.enabled(this) || topArea.visibility != View.VISIBLE || topArea.width <= 0 || topArea.height <= 0 || topArea.childCount == 0) return false
        return try {
            val g = ImageView(this).apply { setImageBitmap(topArea.drawToBitmap()); isClickable = false; isFocusable = false; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; alpha = topArea.alpha }
            homeBody.addView(g, homeBody.indexOfChild(topArea) + 1,
                FrameLayout.LayoutParams(topArea.width, topArea.height, Gravity.TOP or Gravity.LEFT).apply { leftMargin = topArea.left; topMargin = topArea.top })
            ghostView = g
            g.animate().alpha(0f).translationY(-dpi(16f).toFloat()).setDuration(Motion.EXIT).setInterpolator(Motion.decel)
                .withEndAction { homeBody.removeView(g); if (ghostView === g) ghostView = null }.start()
            true
        } catch (e: Exception) { false }
    }

    /**
     * The new content fades in from the frame after the one that lays it out: that one takes long, and the fade's clock would already be
     * running, so that now and then nothing of the fade was seen (QA r28 p4a).
     */
    private fun fadeInTop() {
        topArea.animate().cancel()
        if (!Motion.enabled(this)) { topArea.alpha = 1f; topArea.translationY = 0f; return }
        val from = -dpi(16f).toFloat()
        topArea.alpha = 0f; topArea.translationY = from
        val turn = ++topFade
        root.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                root.viewTreeObserver.removeOnPreDrawListener(this)
                if (turn == topFade) Motion.slideFadeIn(topArea, from)
                return true
            }
        })
        root.invalidate()
    }
    private var topFade = 0

    /**
     * Task 004 B4/D2, round 12: swaps the top area's content while Home is showing. The old look leaves as a picture, the new
     * content fades in, and the favorites slide to their new position (layoutFavs). Nothing blocks input: these are plain
     * view animations, and with animations off everything is instant.
     */
    private fun applyTopContent(s: Settings) {
        if (topArea.changes(s) && ghostTop()) topChangeHandled = true
        val changed = topArea.setContent(s)
        if (changed && topArea.childCount > 0) fadeInTop() else if (changed) topArea.alpha = 1f
        layoutFavs(animate = true)
        topChangeHandled = false
    }
    /** Tasks 017, 018: whether Home or the app list is in front, for what moves by itself. */
    private val homeFront by lazy { dev.cleanroom.launcher.ui.HomeFront(this) }
    private var resumedNow = false
    /** Runs before every draw and when the focus or the activity's state changes: whatever opens over Home draws a frame. */
    private fun updateFront() {
        if (!homeFront.used) return
        homeFront.front = (!inert || seen) && lockPlayer == null && resumedNow && hasWindowFocus() && ready && revealed && mode != Mode.SEARCH && !reorderShown && !notifPanel.isOpen && !agendaSheet.isOpen &&
            !dot.overlayOpen && !choosingIcon && sheet?.isShowing != true && !HomeDialogs.anyShowing
    }
    // ---- task 017 A, C: parallax
    private var listMetrics: IntArray? = null // where each row of the app list starts, and after them the whole height
    private val parallax by lazy { dev.cleanroom.launcher.motion.Parallax(this, parallaxHost) }
    private val parallaxHost = object : dev.cleanroom.launcher.motion.Parallax.Host {
        override val root: android.view.ViewGroup get() = this@HomeActivity.root
        override val front get() = homeFront
        override fun updateFront() = this@HomeActivity.updateFront()
        override fun listPosition(): FloatArray? {
            val area = listArea()
            if (area <= 0) return null
            val starts = listMetrics ?: listAdapter.rowMetrics(this@HomeActivity, sectionGap).let { (h, g) ->
                IntArray(h.size + 1).also { for (i in h.indices) it[i + 1] = it[i] + g[i] + h[i] }
            }.also { listMetrics = it }
            val max = (starts.last() - area).coerceAtLeast(0).toFloat()
            val lm = listRv.layoutManager as LinearLayoutManager
            val first = lm.findFirstVisibleItemPosition()
            val v = if (first >= 0) lm.findViewByPosition(first) else null
            val offset = if (v != null && first < starts.size) (starts[first] - (lm.getDecoratedTop(v) - listRv.paddingTop)).toFloat() else 0f
            return floatArrayOf(offset, max, area.toFloat(), if (listRv.canScrollVertically(-1)) 1f else 0f, if (listRv.canScrollVertically(1)) 1f else 0f)
        }
        override fun redrawSurfaces() {
            for (rv in arrayOf<RecyclerView>(favs, listRv)) { for (i in 0 until rv.childCount) rv.getChildAt(i).invalidate(); rv.invalidate() }
            scrubber.invalidate()
            dot.button.redrawFace()
            // Moved panels, plates and fringes reach beyond their rows.
            for (rv in arrayOf<RecyclerView>(favs, listRv)) dev.cleanroom.launcher.ui.FacePainter.clip(rv, app.icons.plate)
        }
        override fun redrawCover() { for (v in arrayOf<View>(root, listLayer)) v.background?.invalidateSelf() }
        override fun panelRoom(spare: Float, plate: Float): Float = favoritesPanelRoom(spare, plate)
        override fun paneShown(on: Boolean, fadeMs: Long) { if (::homeScrim.isInitialized) homeScrim.shadeTop(on, fadeMs) }
    }
    /** 017 A4: the favorites' panels move together and keep every row's text, icon and plate (moved by [plate] the same way) inside with [spare] to spare. */
    private fun favoritesPanelRoom(spare: Float, plate: Float): Float {
        var room = Float.MAX_VALUE
        val board = favs.board
        for (i in 0 until favs.childCount) {
            val row = favs.getChildAt(i) as? dev.cleanroom.launcher.ui.AppRowView ?: continue
            val half = maxOf(row.contentHalf(::artShare), row.plateHalf() - plate) + spare
            if (board == null) { if (row.panelHalf() > 0f) room = minOf(room, row.panelHalf() - half) }
            else if (!board.scrolling && !board.panel.isEmpty) {
                val middle = row.y + row.height / 2f
                room = minOf(room, middle - half - board.panel.top, board.panel.bottom - middle - half)
            }
        }
        return room.coerceAtLeast(0f)
    }
    private val artShares = java.util.WeakHashMap<android.graphics.Bitmap, Float>()
    /** How much of its box's height an icon's picture fills, about the middle. */
    private fun artShare(b: android.graphics.Bitmap): Float = artShares.getOrPut(b) {
        val w = b.width; val h = w.coerceAtMost(b.height)
        val line = IntArray(w)
        var reach = 0
        for (y in 0 until h) {
            b.getPixels(line, 0, w, 0, y, w, 1)
            if (line.any { it ushr 24 > 64 }) reach = maxOf(reach, maxOf(h / 2 - y, y + 1 - h / 2))
        }
        (2f * reach / h).coerceAtMost(1f)
    }
    private fun configureParallax() {
        if (!settingsLoaded) return
        parallax.configure(settings, app.themes.shown(settings).spec.modeKey, ThemeManager.current, app.icons.plate.kind)
    }
    private fun parallaxList() = parallax.onList(listShown, mode == Mode.SEARCH)
    /** Task 018: the strip companion, built only while one is chosen, and after Home's first frames. */
    private var companion: dev.cleanroom.launcher.companion.CompanionController? = null
    private val makeCompanion = Runnable { createCompanion() }
    private fun syncCompanion() {
        if (settings.companion.isEmpty()) {
            root.removeCallbacks(makeCompanion)
            companion?.remove(forget = true); companion = null
            root.claim = null; root.claimed = null
        } else companion?.configure() ?: run {
            if (revealedOnce) { root.removeCallbacks(makeCompanion); root.postDelayed(makeCompanion, COMPANION_DELAY_MS) }
        }
    }
    private fun createCompanion() {
        if (companion != null || settings.companion.isEmpty() || isDestroyed) return
        companion = dev.cleanroom.launcher.companion.CompanionController(companionHost, root, scrubber, homeFront).also { c ->
            root.claim = c::claim; root.claimed = c::claimed
        }
    }
    private val companionHost = object : dev.cleanroom.launcher.companion.CompanionController.Host {
        override val context get() = this@HomeActivity
        override val settings get() = this@HomeActivity.settings
        override val theme get() = appliedTheme
        override fun surface() = ready && revealed && mode != Mode.SEARCH && !reorderShown && scrubber.visibility == View.VISIBLE
        override fun listShown() = listShown
        override val insetLeft get() = bars.left
        override val insetTop get() = bars.top
        override val insetRight get() = bars.right
        override val insetBottom get() = bars.bottom
        override fun buttonRect(out: android.graphics.RectF): Boolean {
            val b = dot.button
            if (!this@HomeActivity.settings.dotShown || b.width == 0) return false
            out.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
            return true
        }
        override fun topAreaBottom(x0: Float, x1: Float): Float {
            if (listShown || topArea.visibility != View.VISIBLE || topArea.height == 0) return 0f
            val below = contentBottom(x0, x1, topArea.height)
            return if (below > 0) topArea.top + below + topArea.translationY else 0f
        }
        override fun stripColumn(left: Boolean) = sideReserve(left).toFloat()
        override fun emptySpot(x: Float, y: Float): Boolean {
            if (!surface() || notifPanel.isOpen || agendaSheet.isOpen || dot.overlayOpen || choosingIcon || dot.hits(x, y) || scrubber.hits(x, y)) return false
            if (root.messageAt(x, y)) return false
            val layer: ViewGroup = if (listShown) listLayer else homeBody
            for (i in 0 until layer.childCount) {
                val v = layer.getChildAt(i)
                if (takes(v, x - v.left - v.translationX, y - layer.translationY - v.top - v.translationY)) return false
            }
            return true
        }
        override fun updateFront() = this@HomeActivity.updateFront()
    }

    /** Whether [v], or something in it, reacts to a tap or a long press at (x, y) in its own coordinates (task 018 B1). */
    private fun takes(v: View, x: Float, y: Float): Boolean {
        if (v.visibility != View.VISIBLE || v.alpha == 0f || x < 0 || y < 0 || x >= v.width || y >= v.height) return false
        if (v.isClickable || v.isLongClickable) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            val c = v.getChildAt(i)
            if (takes(c, x + v.scrollX - c.left - c.translationX, y + v.scrollY - c.top - c.translationY)) return true
        }
        return false
    }

    private lateinit var searchCtl: SearchController
    private var permCallback: ((Boolean) -> Unit)? = null
    private val permRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { permCallback?.invoke(it) }

    private var builtScale = 1f
    private val rowH get() = dev.cleanroom.launcher.ui.HomeRows.listPx(this)
    /** The free column beside the letters (03 §1, 020 C2). */
    private val stripReserve get() = dpi(if (settings.stripLarger) 48f else 40f)
    /** Task 012 G: the button's corner; the screen's own edges, or the side set for the strip. */
    private val dotLeft get() = when (settings.dotPosition) {
        dev.cleanroom.launcher.data.DotPosition.RIGHT -> false
        dev.cleanroom.launcher.data.DotPosition.LEFT -> true
        dev.cleanroom.launcher.data.DotPosition.STRIP -> settings.stripLeft
    }
    /** Button and strip on the same edge: the strip's band ends above the button and the exclusion allowance is shared. */
    private val dotWithStripEdge get() = settings.dotShown && dotLeft == settings.stripLeft
    /** Width kept free on a side for the strip and, on the button's side, for the button (favorites never sit under it). */
    private fun sideReserve(left: Boolean): Int =
        max(stripReserveFor(left), if (settings.dotShown && dotLeft == left) dot.sideColumn else 0)
    /** The strip's column, and at the rows' end a smaller margin on the second edge. Where the rows start their icons are clear of it (020 A4). */
    private fun stripReserveFor(left: Boolean): Int =
        if (settings.stripLeft == left) stripReserve else if (settings.stripBothEdges && left == rtlNow) secondEdgeReserve else 0
    private val rtlNow get() = window.decorView.layoutDirection == View.LAYOUT_DIRECTION_RTL
    /** 020 A1: from the rows' start edge to the icons: less beside the free column of the strip or the dot button. */
    private val startInset get() = dev.cleanroom.launcher.ui.HomeRows.startInset(this, sideReserve(!rtlNow) > 0)
    /** 026 A3: from the rows' start edge to where the icons start; what stands above the favorites starts there too. */
    private val iconEdge get() = startInset + dev.cleanroom.launcher.ui.HomeRows.iconShift(this)
    private val secondEdgeReserve get() = dpi(24f)
    /** The strip's band ends above the dot button whenever a strip touch area shares an edge with it. */
    private val stripSharesDotEdge get() = settings.dotShown && (dotLeft == settings.stripLeft || settings.stripBothEdges)
    /** Extra room at the list's end so that its last row clears a button on the edge opposite the strip (A05.3). */
    private val listEndExtra get() = if (settings.dotShown && !dotWithStripEdge) dot.sideColumn + dpi(4f) else 0

    private val homeRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    // ------------------------------------------------------------------ setup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The process may have been killed while launcher settings were on top: Back then recreates Home, and the
        // open search with its query comes back like after a display-size change.
        savedInstanceState?.getString(STATE_SEARCH)?.let { if (pendingRestore == null) pendingRestore = Restore(it, -1) }
        app = application as LauncherApp
        UiScale.factor = UiScale.forStep(app.settings.sizeStepNow()) // before any row view exists (task 004 B6)
        builtScale = UiScale.factor
        if (!inert) app.repo.modelBuilder = { list -> val n = System.currentTimeMillis(); val recent = app.settings.recentAppsNow(); Built(list, false, emptyMap(), n, AppListBuilder.build(list, false, emptyMap(), n, recent, ::hides), recent) }
        lastDensity = resources.configuration.densityDpi; lastFontScale = resources.configuration.fontScale
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE // task 012 H
        }
        Perf.once("activityCreate")
        if (!inert) app.themes.homeCreated() // task 014: the variant and the kept colors are known before anything is built
        appliedTheme = ThemeManager.current
        buildViews()
        Perf.once("viewsBuilt")
        app.prepareHome()
        dot.atOnce = true
        if (!inert) {
            if (!app.gpuPrograms && !homeWasBuilt) root.drawFirstAsPicture()
            homeWasBuilt = true
        }
        loadCachedStrip()
        setContentView(root)
        syncLayoutDirection(resources.configuration)
        root.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            // Task 011 A1: nothing is drawn before Home is whole (the grace times below end the wait).
            override fun onPreDraw(): Boolean {
                if (!revealedOnce && !graceOver) return false
                if (picturedBars != null && picturedBars != bars) root.dropPicture()
                Perf.once("firstDraw"); root.viewTreeObserver.removeOnPreDrawListener(this)
                root.post { app.homeDrawn(); root.firstFrameDone(); dot.atOnce = false; firstFrame.complete(Unit); parallax.firstFrame() }
                return true
            }
        })

        keyboard = dev.cleanroom.launcher.ui.KeyboardEdge(root) { followKeyboard() }
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            // Task 012 H: the bars' room is the same whether the status bar is hidden or shown, so nothing moves with it.
            val next = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            // QA r25 p1 V1: when the system changes its dark mode it builds its navigation bar anew, and for a moment reports a lower
            // one: Home must not move down and up again. A lower bar is believed once it stays.
            root.removeCallbacks(lowerBar)
            if (next.bottom < bars.bottom && startedLifecycle && revealedOnce && !barLower) {
                root.postDelayed(lowerBar, LOWER_BAR_MS)
                bars = Insets.of(next.left, next.top, next.right, bars.bottom)
                imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                keyboard.insets(bars.bottom, imeBottom)
                applyInsets()
                return@setOnApplyWindowInsetsListener WindowInsetsCompat.CONSUMED
            }
            barLower = false
            bars = next
            navButtons = bars.bottom > 0 && insets.getInsets(WindowInsetsCompat.Type.tappableElement()).bottom >= bars.bottom
            imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            keyboard.insets(bars.bottom, imeBottom)
            applyInsets()
            if (imeBottom > 0) root.post(strayKeyboard)
            WindowInsetsCompat.CONSUMED
        }
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, orr, ob -> if (b - t != ob - ot || r - l != orr - ol) { layoutFavs(); root.post { companion?.refresh() } } }

        if (!inert) onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = onBack()
        })

        lifecycleScope.launch { app.settings.state.filterNotNull().collect { settingsLoaded = true; applySettings(it) } }
        // Task 008: the settings may have been read before this Home was built: what only [applyTheme] sets (a covering theme's ground, the veil) comes now.
        if (appliedTheme !== dev.cleanroom.launcher.theme.Themes.defaultResolved) applyTheme(appliedTheme)
        // Task 007 B: a theme change (the setting, the system's light/dark mode, the wallpaper colors) applies at once, without recreating Home.
        lifecycleScope.launch { app.themes.theme.collect { if (it !== appliedTheme) applyTheme(it) } }
        lifecycleScope.launch { app.favorites.state.filterNotNull().collect { storedFavs = it; favsLoaded = true; refreshFavorites(); checkReady() } }
        lifecycleScope.launch { app.repo.quickFavorites.filterNotNull().collect { Perf.once("quickLoaded"); quick = it; refreshFavorites(); checkReady() } }
        lifecycleScope.launch { firstFrame.await(); app.repo.entries.filterNotNull().collect { onEntriesPublished(it) } }
        // Task 032 E: with an animation chosen, once, long after the first frame: whether the phone has one of its own.
        if (!inert) lifecycleScope.launch {
            firstFrame.await(); kotlinx.coroutines.delay(2000)
            if (app.settings.state.value?.lockStyle.orEmpty().isNotEmpty() && dev.cleanroom.launcher.lock.LockAnimation.own.value == null) dev.cleanroom.launcher.lock.LockAnimation.look(app)
        }
        lifecycleScope.launch { app.iconPacks.hiddenTick.drop(1).collect { if (entriesLoaded) { modelEntries = null; refreshListModel(snapshot = false); dot.onOrderChanged() } } }
        initWallpaperHint()
        // The system UI's heads-up dimensions are read off the main thread; the layout uses the fallbacks (the same values on the emulator image) until then.
        root.postDelayed({ dev.cleanroom.launcher.ui.HeadsUp.preload(this) { runOnUiThread { if (!isDestroyed) layoutFavs() } } }, 1500)
        // One build-up step: favorites and strip appear together; after the grace time whatever is ready is shown.
        // Icons still being drawn (the first start after an update or a change of look) are waited for a little longer, so that no row
        // appears with a blank disc (QA r25 p3 F1).
        root.postDelayed({ graceOver = true; updateScrubberVisibility() }, REVEAL_GRACE_MS)
        root.postDelayed({ revealed = true; updateScrubberVisibility() }, ICON_GRACE_MS)
        lifecycleScope.launch { app.dot.state.filterNotNull().collect { dot.onAssignments(it) } }
        lifecycleScope.launch { app.dot.icon.collect { dot.onIcon(it) } }
        if (inert) { app.icons.restyleListeners += drawIcons }
        if (!inert) app.onDotPackageTouched = { dot.onPackageTouched(it) }
        if (!inert) app.icons.onFirstKey = { if (!revealed) updateScrubberVisibility(); if (entriesLoaded) app.icons.keepOnDisk(visibleFavs) } // task 010 E2: the icon style is known now
        firstRunSession = !app.settings.homePromptShown
        lifecycleScope.launch { app.notifications.previews.collect { if (samples == null) { previewMap = it; applyPreviews() } } }
        // Task 005: weather and the agenda's next events in the top area (served from memory; Home never waits for them).
        lifecycleScope.launch { app.weather.display.collect { topArea.setWeather(it) } }
        // Task 006 A: the working sign, the short animation after a manual refresh, and the brief sign when it failed.
        if (!inert) lifecycleScope.launch { app.weather.manual.collect { ev ->
            val here = !dev.cleanroom.launcher.weather.WeatherCard.isOpen // else the card says it
            if (here) dev.cleanroom.launcher.weather.WeatherUi.say(arrow, ev)
            if (ev is dev.cleanroom.launcher.weather.ManualEvent.Finished) {
                topArea.playWeatherRefresh()
                if (here && ev.outcome == dev.cleanroom.launcher.weather.ManualOutcome.FAILED) snack.show(getString(R.string.weather_refresh_failed))
            }
        } }
        // Task 029 C: the arrow turns; where Home has none, the symbol shows that a refresh is under way.
        lifecycleScope.launch { app.weather.refreshing.collect { arrow.turning = it; topArea.setWeatherWorking(it && arrow.visibility != View.VISIBLE) } }
        lifecycleScope.launch { app.agenda.state.collect { st ->
            topArea.agendaMasked = keyguardLocked // task 011 C3: before the rows are there
            topArea.setAgenda(if (st.status == dev.cleanroom.launcher.agenda.AgendaState.Status.READY) st.events else emptyList())
            if (topArea.agendaMasked) applyPreviews() // looks again until the keyguard is gone
        } }
        lifecycleScope.launch { app.notifications.revision.collect { notifPanel.refresh() } }
    }

    private fun topFade(t: dev.cleanroom.launcher.theme.Theme) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(dev.cleanroom.launcher.theme.Contrast.withAlpha(t.colors.homeVeil, 0x73), dev.cleanroom.launcher.theme.Contrast.withAlpha(t.colors.homeVeil, 0)))

    /** The hint under the favorites (a plain text view over the wallpaper). */
    private fun applyHomeText(t: dev.cleanroom.launcher.theme.Theme) {
        // Task 016 B3: with the leather panel gone the hint stands on a card, as other cards look in that theme.
        hintCard = if (t.look.materials?.leather == null) null else dev.cleanroom.launcher.theme.HomeKit.surface(this, t, t.colors.hintCard, dp(t.shapes.hintDp))
        hint.setTextColor(if (hintCard != null) t.colors.textPrimary else t.colors.homeText)
        if (hintCard != null) hint.setShadowLayer(0f, 0f, 0f, 0) else hint.setShadowLayer(dp(4f), 0f, dp(1f), t.colors.homeShadow)
        if (hintCard == null) hint.background = null
        hint.typeface = ThemeKit.typeface(this, t.type.body)
    }

    private fun styleNotifHint(t: dev.cleanroom.launcher.theme.Theme) {
        notifHint.background = dev.cleanroom.launcher.theme.HomeKit.surface(this, t, t.colors.hintCard, dp(t.shapes.hintDp))
        notifHintText.setTextColor(t.colors.textPrimary); notifHintText.typeface = ThemeKit.typeface(this, t.type.body)
        notifHintOn.setTextColor(t.colors.accent); notifHintOn.typeface = ThemeKit.typeface(this, t.type.medium)
        notifHintOff.setTextColor(t.colors.textPrimary); notifHintOff.typeface = ThemeKit.typeface(this, t.type.medium)
    }

    /**
     * Task 007 B3: the theme changed. Every surface re-reads it, open ones included; nothing is recreated and no layout geometry
     * changes (the shown frame goes straight from the old look to the new one). The bars' icons stay as they are (over the wallpaper).
     */
    private fun applyTheme(t: dev.cleanroom.launcher.theme.Theme) {
        appliedTheme = t
        applyHomeText(t)
        styleNotifHint(t)
        topScrim.background = topFade(t)
        homeScrim.applyTheme(t)
        // Task 008 A4/A6: Pure black and Paper cover the wallpaper (the root draws the cover behind every layer, so no
        // transition shows the wallpaper); the list layer gets the cover too, other themes keep the list's scrim.
        root.background = dev.cleanroom.launcher.theme.HomeKit.cover(this, t)
        listLayer.background = dev.cleanroom.launcher.theme.HomeKit.layer(this, t, t.colors.scrimList)
        updateVeil()
        updateBarAppearance()
        listSkeleton.applyTheme(t)
        scrubber.applyTheme(t)
        topArea.applyTheme(t)
        styleArrow()
        applyBoard(t)
        media.applyTheme(t)
        for (rv in arrayOf<RecyclerView>(favs, listRv)) {
            for (i in 0 until rv.childCount) (rv.getChildAt(i) as? dev.cleanroom.launcher.ui.AppRowView)?.applyTheme(t)
            rv.recycledViewPool.clear()
        }
        searchPanel.applyTheme(t)
        notifPanel.applyTheme(t)
        agendaSheet.applyTheme(t)
        reorderPanel.applyTheme(t)
        iconChooser?.applyTheme(t)
        dot.applyTheme(t)
        snack.applyTheme(t)
        dev.cleanroom.launcher.ui.OptionsSheet.applyTheme(t)
        dev.cleanroom.launcher.ui.HomeDialogs.applyTheme(t)
        configureParallax()
        companion?.configure()
    }

    /**
     * Design choice (01 §5, 04 §9): pulling down at a list's top closes it, after an eighth of [span] of finger movement. The
     * finger's own place on the screen counts (017 B1: a stretched list sees less movement than the finger makes).
     */
    private fun pullToClose(span: () -> Int, allowed: () -> Boolean, close: () -> Unit) = object : RecyclerView.SimpleOnItemTouchListener() {
        private var startY = 0f
        private var atTop = false
        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startY = e.rawY; atTop = !rv.canScrollVertically(-1) }
                MotionEvent.ACTION_MOVE -> if (atTop && allowed() && e.rawY - startY > span() / 8f) {
                    atTop = false
                    close()
                }
                // QA r19 p1: a quick flick down (released within PULL_FLICK_MS, a sixteenth of the height or more) returns as
                // well, however few move events the drag delivered.
                MotionEvent.ACTION_UP -> if (atTop && allowed() && e.rawY - startY > span() / 16f && e.eventTime - e.downTime < PULL_FLICK_MS) {
                    atTop = false
                    close()
                }
            }
            return false
        }
    }

    private fun loadCachedStrip() {
        val letters = dev.cleanroom.launcher.list.cachedStripLetters(app.stripLetters)
        if (letters.isEmpty()) return
        val items = listOf<StripItem>(StripItem.Favorites) + letters.map { StripItem.Letter(it) } + StripItem.More
        cachedStrip = items
        scrubber.items = items
    }

    private fun saveStrip(items: List<StripItem>) {
        val letters = items.filterIsInstance<StripItem.Letter>().joinToString("") { it.letter }
        if (letters.isEmpty() || cachedStrip?.filterIsInstance<StripItem.Letter>()?.joinToString("") { it.letter } == letters) return
        cachedStrip = items
        app.saveStrip(letters)
    }

    private fun buildViews() {
        val callbacks = RowCallbacks(
            onClick = { e, v -> launchEntry(e, v, mode == Mode.SEARCH) },
            onLongClick = { e, v, s -> showOptions(e, v, s) },
            onSettings = { startActivity(Intents.settings(this)) },
            onExpand = { e, v -> openPanel(e, v) },
            onDismissPreview = { _, keys -> app.notifications.dismiss(keys) },
        )
        root = RootLayout(this).apply { clipChildren = false } // the dot button's shadow reaches past its bounds (QA r29 p1)

        favAdapter = FavoritesAdapter(app.icons, callbacks) { previewFor(it, list = false) }.also { it.animatePreviews = { previewAnimNow } }
        favs = dev.cleanroom.launcher.ui.RowRecyclerView(this).apply {
            defaultFocusHighlightEnabled = false // the platform focus highlight would veil the whole screen after key events
            layoutManager = LinearLayoutManager(context)
            adapter = favAdapter
            // rows stay clear of the status bar and the navigation area (vertical clip only, see RowRecyclerView)
            cutTouches = true
            itemAnimator = PreviewItemAnimator(slide = true)
            favItemAnimator = itemAnimator
            itemAnimator = null // the first fill must not fade its rows in a second time; restored once Home is revealed
            // Task 008 A7: Glass's plates cost more to blend than Default's rows. While the favorites scroll, each row is
            // painted once into a layer and only moved; the look is the same. Other themes draw their rows as before.
            fun layerWhileScrolling(v: View) {
                val on = scrollState != RecyclerView.SCROLL_STATE_IDLE && ThemeManager.current.look.let { it.plate != null || it.materials?.row != null }
                val type = if (on) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE
                if (v.layerType != type) v.setLayerType(type, null)
            }
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(rv: RecyclerView, state: Int) { for (i in 0 until rv.childCount) layerWhileScrolling(rv.getChildAt(i)) }
            })
            addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(v: View) = layerWhileScrolling(v)
                override fun onChildViewDetachedFromWindow(v: View) {}
            })
        }
        favs.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> noteFavTop() }
        // Task 017 B1: a downward swipe on Home has its own use; an upward one too where it opens search.
        favs.stretch.top = { false }
        favs.stretch.bottom = { settings.swipeDown != SwipeDown.SHADE }
        hint = TextView(this).apply {
            setText(R.string.favorites_hint_tap)
            textSize = 16f
            visibility = View.GONE
            setOnClickListener { dev.cleanroom.launcher.favorites.FavoritesActivity.open(this@HomeActivity, fromHome = true) } // 024 A2
        }
        topArea = TopArea(this).apply {
            visibility = View.GONE
            launch = { i, from -> startTopIntent(i, from) }
            onLongPress = { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); startActivity(Intents.settings(this@HomeActivity, dev.cleanroom.launcher.settings.SettingsCategory.HOME, "top_content")) }
            onContentChanged = { layoutFavs(animate = homeLayer.isShown && revealedOnce) }
            onWeatherTap = { v -> notifPanel.close(); dev.cleanroom.launcher.weather.WeatherUi.onTap(this@HomeActivity, v, { awayFromHome = true }) { toast(it) } }
            onWeatherHold = { v ->
                root.cancelGesture() // the long press ended this gesture: moving on must not swipe Home
                notifPanel.close()
                dev.cleanroom.launcher.weather.WeatherCard.show(this@HomeActivity, v, { awayFromHome = true }) { toast(it) }
            }
            onAgendaEventTap = { e, v -> dev.cleanroom.launcher.agenda.AgendaActions.openEvent(agendaHost, e, v) }
            onAgendaAreaTap = { openAgenda() }
        }
        homeScrim = dev.cleanroom.launcher.ui.HomeScrim(this)
        homeBody = object : FrameLayout(this) {
            /** Tab goes from the top down: the media controls stand above the rows, but the list behind both starts farther out, so it came first (QA r31 p2 O5). */
            override fun addFocusables(views: ArrayList<View>, direction: Int, mode: Int) {
                val from = views.size
                super.addFocusables(views, direction, mode)
                if (direction != View.FOCUS_FORWARD && direction != View.FOCUS_BACKWARD || mediaSlot.visibility != View.VISIBLE) return
                val mine = views.subList(from, views.size)
                val controls = mine.filter { v -> generateSequence(v.parent) { it.parent }.contains(mediaSlot) }
                val at = mine.indexOfFirst { v -> generateSequence(v.parent) { it.parent }.contains(favs) }
                if (controls.isEmpty() || at < 0 || mine.indexOf(controls[0]) < at) return
                mine.removeAll(controls.toSet()); mine.addAll(at, controls)
            }
            /** The first press of a key only leaves touch mode and gives the focus to the first child that takes it: the controls, not a row (QA r32 O3). */
            override fun onRequestFocusInDescendants(direction: Int, previouslyFocusedRect: Rect?): Boolean =
                (direction == View.FOCUS_DOWN || direction == View.FOCUS_FORWARD) && mediaSlot.visibility == View.VISIBLE && mediaSlot.requestFocus(direction, previouslyFocusedRect) ||
                    super.onRequestFocusInDescendants(direction, previouslyFocusedRect)
        }.apply {
            clipChildren = false
            addView(favs, FrameLayout.LayoutParams(-1, -1))
            addView(topArea, FrameLayout.LayoutParams(-1, 0, Gravity.TOP)) // above the list view, which spans the whole layer (padding only)
            addView(weatherTarget, FrameLayout.LayoutParams(0, 0, Gravity.TOP or Gravity.LEFT))
            addView(arrow, FrameLayout.LayoutParams(0, 0, Gravity.TOP or Gravity.LEFT))
            weatherTarget.beside = arrow; arrow.beside = weatherTarget
            weatherTarget.id = View.generateViewId(); arrow.id = View.generateViewId()
            arrow.accessibilityTraversalAfter = weatherTarget.id
            addView(hint, FrameLayout.LayoutParams(-1, -2))
            mediaSlot = FrameLayout(context).apply { visibility = View.GONE; clipChildren = false }
            addView(mediaSlot, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        }
        homeLayer = FrameLayout(this).apply {
            addView(homeScrim, FrameLayout.LayoutParams(-1, -1))
            addView(homeBody, FrameLayout.LayoutParams(-1, -1))
            visibility = View.INVISIBLE // until settings and favorites are loaded
        }
        root.addView(homeLayer, FrameLayout.LayoutParams(-1, -1))
        media = dev.cleanroom.launcher.media.HomeMedia(this, mediaSlot, ::setMediaReserve, { settings.mediaPauseSwiped }) { awayFromHome = true }
        // The veil follows the favorites' real extent (rows added, previews growing, hint): checked before every draw, redrawn only when it moved.
        watch(android.view.ViewTreeObserver.OnPreDrawListener { updateScrim(); placeMediaSlot(); placeWeatherTarget(); updateStatusBar(); updateFront(); quickWay?.look(); if (timeListening) listOpener.place(); true })
        watch(android.view.ViewTreeObserver.OnGlobalLayoutListener { syncStack() })
        topScrim = View(this).apply {
            background = topFade(ThemeManager.current)
            isClickable = false
        }
        root.addView(topScrim, FrameLayout.LayoutParams(-1, dpi(48f), Gravity.TOP))

        listAdapter = AppListAdapter(app.icons, callbacks, getDrawable(R.drawable.ic_settings)!!, "…") { previewFor(it, list = true) }.also { it.animatePreviews = { previewAnimNow } }
        listRv = dev.cleanroom.launcher.ui.RowRecyclerView(this).apply {
            defaultFocusHighlightEnabled = false // the platform focus highlight would veil the whole screen after key events
            layoutManager = LinearLayoutManager(context)
            adapter = listAdapter
            itemAnimator = PreviewItemAnimator().apply { addDuration = 120; removeDuration = 120; moveDuration = 120 }
            // Answer 006 S1: a visible gap above the first row of every section (the `#` and the extra section included).
            addItemDecoration(object : RecyclerView.ItemDecoration() {
                override fun getItemOffsets(out: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                    if (listAdapter.isSectionStart(parent.getChildAdapterPosition(view))) out.top = sectionGap
                }
            })
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    updateHighlightFromScroll()
                    if (dy != 0) parallax.onListScroll(byHand = rv.scrollState != RecyclerView.SCROLL_STATE_IDLE) else parallax.onListChanged()
                }
                override fun onScrollStateChanged(rv: RecyclerView, state: Int) {
                    if (state == RecyclerView.SCROLL_STATE_DRAGGING) { stripPinned = false; updateHighlightFromScroll() }
                }
            })
            // Design choice: pulling down at the top of the list returns to Home.
            addOnItemTouchListener(pullToClose({ height }, { !scrubbing }) { stretch.hold(); hideList(true) })
            stretch.onStretch = { parallax.onStretch(it / resources.displayMetrics.density) }
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> listMetrics = null; parallax.onListChanged() }
        }
        listAdapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() { listMetrics = null }
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int) { listMetrics = null }
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) { listMetrics = null }
            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) { listMetrics = null }
            override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) { listMetrics = null }
        })
        listLayer = object : FrameLayout(this) {
            /** While the list is only being drawn once invisibly (warm-up), touches pass through to Home behind it (round 8); while it fades out too. */
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean =
                if (warming || !listShown && ev.actionMasked == MotionEvent.ACTION_DOWN) false else super.dispatchTouchEvent(ev)
        }.apply {
            setBackgroundColor(ThemeManager.current.colors.scrimList)
            isClickable = true; defaultFocusHighlightEnabled = false
            isFocusable = false // takes touches, not a stop for the keyboard
            dev.cleanroom.launcher.ui.TouchShield.on(this)
            visibility = View.INVISIBLE // laid out from the start so the first jump is exact
            addView(listRv, FrameLayout.LayoutParams(-1, -1))
            listSkeleton = dev.cleanroom.launcher.ui.ListSkeleton(context).apply {
                visibility = View.GONE; contentDescription = getString(R.string.list_loading)
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
            addView(listSkeleton, FrameLayout.LayoutParams(-1, -1))
        }
        root.addView(listLayer, FrameLayout.LayoutParams(-1, -1))

        searchCtl = SearchController(this, app, this)
        searchAdapter = SearchAdapter(app.icons, searchCtl)
        searchPanel = SearchPanel(this, searchAdapter).apply {
            visibility = View.GONE
            onQueryChanged = { refreshSearch(it) }
            onGo = { goTopResult() }
            onMore = { startActivity(Intents.settings(this@HomeActivity, dev.cleanroom.launcher.settings.SettingsCategory.SEARCH)) }
        }
        searchCtl.attach(searchAdapter, searchPanel)
        // 04 §9: pulled down at the top of the results (017 T12).
        searchPanel.results.addOnItemTouchListener(pullToClose({ root.height }, { mode == Mode.SEARCH }) { searchPanel.results.stretch.hold(); closeSearch(true) })
        root.addView(searchPanel, FrameLayout.LayoutParams(-1, -1))

        reorderPanel = ReorderPanel(this, app.icons).apply {
            visibility = View.GONE
            onOrder = { app.favorites.reorder(it) }
            onDone = { closeReorder() }
        }
        root.addView(reorderPanel, FrameLayout.LayoutParams(-1, -1))

        scrubber = ScrubberView(this).apply {
            moves = true
            visibility = View.GONE
            listener = object : ScrubberView.Listener {
                override fun onScrubStart(index: Int) {
                    scrubbing = true; refreshDot(); listRv.stopScroll()
                    if (scrubber.drawnLeft != rtlNow) listAdapter.fadeMarkers(false, 100, this@HomeActivity) // drawn over the section letters
                    listAdapter.cancelSpotFade()
                    spotActive = settings.scrubOnlySection
                    parallax.onScrub(index, items.size) // before the list jumps: only the selected item counts
                    onSelect(index)
                }
                override fun onScrubSelect(index: Int) { parallax.onScrub(index, items.size); onSelect(index) }
                override fun onScrubEnd(rawIndex: Int) {
                    val index = releaseIndex(rawIndex)
                    scrubbing = false
                    listAdapter.fadeMarkers(true, SPOT_RETURN_MS, this@HomeActivity)
                    refreshDot()
                    val spot = spotActive
                    endSpotlight()
                    if (!spot) applyHeldModel()
                    if (index > 0 && listShown) { stripPinned = true; scrubber.highlightIndex = index } else scrubber.highlightIndex = 0
                    parallax.onScrub(-1, items.size)
                    app.tidyMemory() // the pictures a scrub leaves behind
                }
            }
        }
        root.addView(scrubber, FrameLayout.LayoutParams(-1, -1)) // full width: the strip can be drawn on, and started from, either edge (B1)
        fadeInPlace()
        dot = DotController(dotHome, app)
        dot.attach(root)
        watch(android.view.ViewTreeObserver.OnGlobalLayoutListener { applyModalA11y() })

        notifPanel = NotificationPanel(this, app.notifications).apply {
            showLastMessages = { settings.showLastMessages }
            onOpened = { awayFromHome = true }
            bottomReserve = { if (settings.dotShown) dot.bandReserve else 0 }
            onClose = { applyModalA11y() }
        }
        root.addView(notifPanel, FrameLayout.LayoutParams(-1, -1))
        agendaSheet = dev.cleanroom.launcher.agenda.AgendaSheet(this).apply { host = agendaHost }
        root.addView(agendaSheet, FrameLayout.LayoutParams(-1, -1))

        notifHint = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; isClickable = true; defaultFocusHighlightEnabled = false // touches on the card never reach a row behind it
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPaddingRelative(dpi(16f), dpi(4f), dpi(4f), dpi(4f))
            addView(notifHintText.apply { setText(R.string.notif_hint_text) },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(notifHintButtons, LinearLayout.LayoutParams(-2, -2))
            notifHintButtons.addView(notifHintOn.apply {
                setText(R.string.notif_hint_turn_on); minWidth = 0; minimumWidth = 0
                setOnClickListener {
                    app.settings.notifHintDone = true; updateHint()
                    if (NotificationAccess.isGranted(this@HomeActivity)) { // already allowed: just switch on, no dialog (answer 10)
                        app.settings.update { it.copy(notificationsOn = true) }
                        return@setOnClickListener
                    }
                    startActivity(Intents.settings(this@HomeActivity).putExtra(Intents.EXTRA_NOTIF_FLOW, true))
                }
            }, LinearLayout.LayoutParams(-2, dpi(48f)))
            notifHintButtons.addView(notifHintOff.apply {
                text = "\u2715"; contentDescription = getString(R.string.notif_hint_dismiss)
                minWidth = 0; minimumWidth = 0
                setOnClickListener { app.settings.notifHintDone = true; updateHint() }
            }, LinearLayout.LayoutParams(dpi(48f), dpi(48f)))
        }
        styleNotifHint(ThemeManager.current)
        homeBody.addView(notifHint, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        notifHint.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot && notifHint.visibility == View.VISIBLE) layoutFavs() }

        snack = dev.cleanroom.launcher.ui.HomeSnack(this)
        notifPanel.onMessage = { snack.show(it) }
        searchCtl.onMessage = { snack.show(it) }
        applyHomeText(ThemeManager.current)
        root.addView(snack, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        root.enabled = { mode == Mode.HOME && !listShown && !reorderShown && ready && !dot.overlayOpen && !notifPanel.isOpen && !agendaSheet.isOpen && !choosingIcon }
        // A sideways drag that began on the strip's second edge goes to the rows underneath (QA r13/r14, see ScrubberView.forward).
        scrubber.startsAbove = { listShown }
        scrubber.forward = { e ->
            val target: View = if (listShown) listLayer else homeBody
            val c = MotionEvent.obtain(e); c.offsetLocation((scrubber.left - target.left).toFloat(), scrubber.top - target.top - target.translationY)
            target.dispatchTouchEvent(c); c.recycle()
        }
        root.inStrip = { x, y -> dot.hits(x, y) || (scrubber.visibility == View.VISIBLE && scrubber.hits(x - scrubber.left, y - scrubber.top)) }
        fun quick(x: Float) = settings.quickSettingsSide && dev.cleanroom.launcher.ui.QuickWay.inZone(x, root.width, settings.stripLeft, dp(dev.cleanroom.launcher.ui.QuickWay.ZONE_DP))
        // 031: the direction that opens search is the swipe's, which decides as the finger lifts; the shade and the quick settings open during the drag.
        root.allowed = { dir, x -> dir > 0 && (settings.swipeDown == SwipeDown.SHADE || quick(x)) && !favs.canScrollVertically(-1) }
        root.onSwipe = { _, x -> if (quick(x)) openQuickSettings() else expandShade() }
        root.listDrags = { favs.scrollState == RecyclerView.SCROLL_STATE_DRAGGING }
        root.listMoves = { favs.scrollState != RecyclerView.SCROLL_STATE_IDLE }
        root.swipe = dev.cleanroom.launcher.ui.HomeSwipe(root, object : dev.cleanroom.launcher.ui.HomeSwipe.Host {
            override fun mayBegin(ev: MotionEvent) = root.mayBegin(ev) && !topArea.widgetScrolls(ev.rawX, ev.rawY)
            override fun plain() = root.enabled()
            override fun direction(x: Float) = if (settings.swipeDown == SwipeDown.SHADE) -1 else if (quick(x)) 0 else 1
            override fun canScroll(dir: Int) = favs.canScrollVertically(-dir)
            override fun scrolled() = favs.stretch.scrolled
            override fun dragged() = root.listDrags()
            override val shift get() = motion.s
            override fun hold() = motion.hold()
            override fun pullBegins() { root.post(prepareSearch) }
            override fun pull(px: Float) { if (Motion.enabled(this@HomeActivity)) motion.pull(px) }
            override fun release(open: Boolean) { if (open) openSearch(swiped = true) else { motion.springBack(); dropPrepared() } }
        })
    }

    /**
     * QA r42: Home and search fade as single drawings, not each through a picture of the whole screen of its own: two of those took most of the first
     * frames after the lift. Where drawings lie over each other the fade differs by a little for the tenth of a second it lasts.
     */
    private fun fadeInPlace() { for (v in listOf(homeLayer, topScrim, scrubber, searchPanel)) v.forceHasOverlappingRendering(false) }

    /** Task 031: Home under the finger, and search coming in. */
    private val motion by lazy { dev.cleanroom.launcher.ui.HomeMotion(resources.displayMetrics.density, object : dev.cleanroom.launcher.ui.HomeMotion.Host {
        override fun shift(px: Float) { homeBody.translationY = px }
        override fun homeAlpha(a: Float) { homeLayer.alpha = a; scrubber.alpha = a; topScrim.alpha = a; dot.leave(a) }
        override fun search(alpha: Float, px: Float) { searchPanel.alpha = alpha; searchPanel.enter(if (settings.resultsFromBottom) px else -px) }
        override fun arrived() { hint.visibility = View.GONE; dot.left(); updateScrubberVisibility() }
    }) }
    /** 031 B: during the pull search is made ready out of sight, a little in each frame: what the lift would have to wait for. It asks nobody for anything. */
    private val prepareSearch = Runnable {
        if (mode != Mode.HOME || root.swipe?.pulling != true) return@Runnable
        endWarmSearch()
        searchCtl.prepare()
        root.post(layOutSearch)
    }
    private val layOutSearch = Runnable {
        if (mode != Mode.HOME || root.swipe?.pulling != true || searchPanel.visibility != View.GONE) return@Runnable
        searchPanel.applyInsets(bars.left, bars.right, bars.top, bars.bottom, keyboard.edge)
        searchPanel.visibility = View.INVISIBLE
    }
    private fun dropPrepared() {
        root.removeCallbacks(prepareSearch); root.removeCallbacks(layOutSearch)
        if (mode != Mode.SEARCH && searchPanel.visibility == View.INVISIBLE) searchPanel.visibility = View.GONE
    }
    private val searchClosed get() = mode != Mode.SEARCH || motion.leaving

    // ------------------------------------------------------------------ data

    private fun checkReady() {
        // Home appears once the favorites can be drawn: the stored ones resolved quickly, or the full list.
        if (ready || !(settingsLoaded && favsLoaded && (storedFavs.isEmpty() || quick != null || entriesLoaded))) return
        ready = true
        updateScrubberVisibility()
        maybePromptHome()
        tryRestore()
    }

    /** After a display-size change the Activity is recreated; the list or search that was open comes back (item 6). */
    private fun tryRestore() {
        val r = pendingRestore ?: return
        if (!ready || !entriesLoaded) return
        pendingRestore = null
        if (r.search != null) openSearch(r.search)
        else if (r.stripIndex >= 1) { showList(false); scrollListTo(r.stripIndex, jump = true); scrubber.highlightIndex = r.stripIndex; stripPinned = true }
        else if (r.stripIndex == 0) showList(false)
        settle()
    }

    /**
     * Answer 007 §3: on the first launch after a fresh install (or cleared data) the launcher does not know the installed apps yet
     * and has no saved letters. Home then does not wait for the list and does not draw a strip that cannot work: the strip, and the
     * parts of Home that need the app list (the empty-state hint names the strip), fade in once the apps are known
     * ([STRIP_FADE_MS]); they take touches from the first frame of the fade. Set when Home is revealed without a strip.
     */
    private var freshFade = false

    /** A view that appears because the app list is ready: a brief fade (instant with animations off). */
    private fun fadeInWhenReady(v: View) {
        v.animate().cancel()
        if (!Motion.enabled(this)) { v.alpha = 1f; return }
        v.alpha = 0f
        v.animate().alpha(1f).setDuration(STRIP_FADE_MS).setInterpolator(Motion.decel).start()
    }

    private fun updateScrubberVisibility() {
        // Home's content is fully hidden under search and reorder. The strip needs its letters (cached from an earlier run, or the
        // loaded list); on a fresh install Home does not wait for them (see [freshFade]).
        val stripKnown = entriesLoaded || cachedStrip != null
        revealed = revealed || (ready && (favIconsReady() || (graceOver && favIconsSettled())))
        val showStrip = ready && revealed && stripKnown && searchClosed && !reorderShown
        val stripWas = scrubber.visibility == View.VISIBLE
        scrubber.visibility = if (showStrip) View.VISIBLE else View.GONE
        scrubber.passive = mode == Mode.SEARCH
        if (showStrip && !stripWas && freshFade) { freshFade = false; fadeInWhenReady(scrubber) }
        val homeVisible = ready && revealed && searchClosed && (!reorderShown || reorderEntering)
        if (homeVisible && !revealedOnce) {
            revealedOnce = true
            freshFade = !stripKnown
            if (!listShown) fadeInHome()
        }
        homeLayer.visibility = if (homeVisible) View.VISIBLE else View.INVISIBLE
        homeA11yVisible = homeVisible && mode != Mode.SEARCH
        applyModalA11y()
        updateBarAppearance()
        refreshDot()
        updateHint()
        warmList()
        companion?.refresh() ?: run { if (revealedOnce && settings.companion.isNotEmpty()) syncCompanion() }
    }

    private var homeA11yVisible = false
    /** Held weakly, as [focusHeld]: the companion's trail is a child of the root for a moment only, and every one of them stayed (QA r28 p1, the slow rise of the Java heap). */
    private val a11yBase = java.util.WeakHashMap<View, Int>()

    /**
     * Screen readers: whatever sits under an open full-screen panel (list, search, reorder, dot menu, dot picker,
     * notification panel) is hidden from them while it is open, and restored when it closes. Z-order of the root's
     * children decides what is "under". Called on every layout pass of the root (cheap: about a dozen children).
     */
    private fun applyModalA11y() {
        if (!::root.isInitialized || !::notifPanel.isInitialized || !::dot.isInitialized) return
        fun open(v: View) = v.visibility == View.VISIBLE
        val modal = HashSet<View>()
        if (listShown && open(listLayer)) modal.add(listLayer)
        if (mode == Mode.SEARCH && open(searchPanel)) modal.add(searchPanel)
        if (reorderShown && open(reorderPanel)) modal.add(reorderPanel)
        if (dot.menu.isOpen) modal.add(dot.menu)
        if (dot.picker.isOpen) modal.add(dot.picker)
        iconChooser?.let { if (it.isOpen) modal.add(it) }
        if (dot.chooser.isOpen) modal.add(dot.chooser)
        if (notifPanel.isOpen && open(notifPanel)) modal.add(notifPanel)
        if (::agendaSheet.isInitialized && agendaSheet.isOpen) modal.add(agendaSheet)
        var topModal = -1
        for (i in 0 until root.childCount) if (root.getChildAt(i) in modal) topModal = i
        for (i in 0 until root.childCount) {
            val v = root.getChildAt(i)
            val base = a11yBase.getOrPut(v) { v.importantForAccessibility }
            val want = when {
                v === homeLayer && !homeA11yVisible -> View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                i < topModal && base != View.IMPORTANT_FOR_ACCESSIBILITY_NO -> View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                else -> base
            }
            if (v.importantForAccessibility != want) v.importantForAccessibility = want
            holdFocus(v, behind = i < topModal || (v === homeLayer && !homeA11yVisible))
        }
    }

    /** The keyboard too: nothing under an open panel takes the focus (QA r23 part 2, usability 2). What each view had is put back. */
    private val focusHeld = java.util.WeakHashMap<View, Pair<Int, Int>>()
    private fun holdFocus(v: View, behind: Boolean) {
        if (behind && v !in focusHeld) {
            focusHeld[v] = v.focusable to ((v as? ViewGroup)?.descendantFocusability ?: 0)
            val had = v.hasFocus()
            if (v is ViewGroup) v.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            v.isFocusable = false
            if (had) (v.findFocus() ?: v).clearFocus()
        } else if (!behind) focusHeld.remove(v)?.let { (focusable, descendants) ->
            v.focusable = focusable
            if (v is ViewGroup) v.descendantFocusability = descendants
        }
    }

    private var warmed = false
    private var warming = false
    /**
     * The first touch on the strip must not pay for the first draw of the list: once Home has appeared and the list rows
     * exist, the list layer is drawn once at an alpha that cannot be seen (about 1/255), then hidden again.
     */
    private fun warmList() {
        if (inert || warmed || !revealedOnce || !entriesLoaded || !::listLayer.isInitialized) return
        warmed = true
        root.postDelayed({
            if (listShown || mode != Mode.HOME) return@postDelayed
            warming = true
            listLayer.alpha = 0.004f; listLayer.visibility = View.VISIBLE
            warmStrip()
            root.postDelayed({
                warming = false
                if (!listShown) { listLayer.visibility = View.INVISIBLE; listLayer.alpha = 0f }
                root.postDelayed(warmSearch, 60)
            }, 150)
        }, 700)
    }

    /**
     * QA r42: nor must the first swipe pay for the first draw of search, nor for the GPU's programs that draw it and Home while they fade: with its
     * rows for an empty query it is drawn for a moment, unseen, and takes no touch.
     */
    private val warmSearch = Runnable {
        if (mode != Mode.HOME || listShown || root.swipe?.pulling == true || motion.opening || searchPanel.visibility != View.GONE || homeLayer.alpha != 1f) return@Runnable
        searchCtl.prepare()
        searchPanel.applyInsets(bars.left, bars.right, bars.top, bars.bottom, keyboard.edge)
        searchPanel.warming = true
        // As the opening draws them: between two pixels, and none of them whole.
        searchPanel.enter(-10.5f); searchPanel.alpha = UNSEEN; searchPanel.visibility = View.VISIBLE
        homeBody.translationY = -0.25f
        for (v in listOf(homeLayer, scrubber, topScrim)) v.alpha = ALL_BUT
        root.postDelayed(warmSearchEnd, 80)
    }
    private val warmSearchEnd = Runnable { endWarmSearch() }
    private fun endWarmSearch() {
        if (!searchPanel.warming) return
        root.removeCallbacks(warmSearchEnd)
        searchPanel.warming = false
        searchPanel.enter(0f); searchPanel.alpha = 1f; searchPanel.visibility = View.GONE
        homeBody.translationY = motion.s
        homeLayer.alpha = 1f; scrubber.alpha = 1f; topScrim.alpha = 1f
    }

    /** Warms the magnified glyphs on a hidden copy of the strip; the visible strip is not touched (it must stay drawn). */
    private fun warmStrip() {
        if (scrubber.width == 0) return
        val twin = scrubber.warmCopy()
        root.addView(twin, root.indexOfChild(scrubber), FrameLayout.LayoutParams(-1, -1))
        twin.postDelayed({ twin.warmUp() }, 60)
        root.postDelayed({ root.removeView(twin) }, 600)
    }

    private fun fadeInHome() {
        Perf.once("favsReveal")
        root.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean { Perf.once("revealPreDraw"); root.viewTreeObserver.removeOnPreDrawListener(this); return true }
        })
        root.viewTreeObserver.addOnDrawListener(object : android.view.ViewTreeObserver.OnDrawListener {
            private var told = false
            override fun onDraw() {
                Perf.once("revealDraw")
                if (!told) { told = true; val me = this; android.os.Handler(mainLooper).postAtFrontOfQueue { root.viewTreeObserver.removeOnDrawListener(me); app.themes.homeDrawn() } } // 014 T18
            }
        })
        previewAnimOk = true // a preview arriving after this point grows its row smoothly
        if (!firstFrame.isCompleted) { // a start: Home is in the first frame (011 A1)
            homeLayer.alpha = 1f; scrubber.alpha = 1f
            root.post { favs.itemAnimator = favItemAnimator }
            return
        }
        revealing = true
        homeLayer.alpha = 0f; scrubber.alpha = 0f
        scrubber.animate().alpha(1f).setDuration(REVEAL_FADE_MS).start()
        homeLayer.animate().alpha(1f).setDuration(REVEAL_FADE_MS).withEndAction { revealing = false; favs.itemAnimator = favItemAnimator }.start()
    }

    /**
     * Puts every fade-driven view into the state its mode implies. Run when Home comes back (resume, new intent, focus)
     * and when the Activity stops, so a fade cut short by a launch can never leave a veil behind (item 2).
     */
    private fun settle() {
        if (!::searchPanel.isInitialized || revealing) return
        endWarmSearch()
        motion.finish()
        listLayer.animate().cancel(); homeLayer.animate().cancel(); searchPanel.animate().cancel()
        listLayer.alpha = if (listShown) 1f else 0f
        listLayer.visibility = if (listShown) View.VISIBLE else View.INVISIBLE
        homeLayer.alpha = if (listShown) 0f else 1f
        scrubber.alpha = 1f
        val searching = mode == Mode.SEARCH
        searchPanel.alpha = 1f; searchPanel.enter(0f)
        searchPanel.visibility = if (searching) View.VISIBLE else View.GONE
        updateScrubberVisibility()
    }

    /** Dark status-bar icons when the wallpaper asks for dark text and Home itself is showing. */
    private fun updateBarAppearance() {
        // Home's labels are white, so the veil behind them darkens the top and the status-bar icons stay light on every wallpaper.
        // Task 008: a light theme (Daylight, Paper) has dark text and a light veil or cover: the icons are dark there.
        val light = !ThemeManager.current.dark
        if (light != barsLight && !inert) { barsLight = light; dev.cleanroom.launcher.theme.SurfaceKit.bars(window, ThemeManager.current) }
        // White icons need a soft darkening behind them unless the wallpaper is known to be dark at the top (DECISIONS r2 #1).
        if (::topScrim.isInitialized) topScrim.visibility = if ((mode == Mode.HOME || motion.leaving) && !listShown && !reorderShown) View.VISIBLE else View.GONE
    }

    /**
     * Task 012 H: the status bar is hidden while Home is at rest with its favorites at their top; the list, search, panels and sheets
     * bring it back, the options sheet and cards in windows of their own too. Checked before every draw and when the window's focus changes; the system is only told about changes.
     */
    private fun updateStatusBar() {
        if (inert || lockPlayer != null) return
        val plain = hasWindowFocus() && plainHome()
        if (plain != homePlain) { homePlain = plain; if (plain) homeSince = android.os.SystemClock.uptimeMillis() }
        val rest = mode == Mode.HOME && !listShown && !reorderShown && !scrubbing && !notifPanel.isOpen && !agendaSheet.isOpen && !dot.overlayOpen && !choosingIcon &&
            sheet?.isShowing != true && !HomeDialogs.anyShowing && !favs.canScrollVertically(-1)
        if (rest == statusHidden) return
        statusHidden = rest
        val ctl = WindowCompat.getInsetsController(window, window.decorView)
        if (rest) ctl.hide(WindowInsetsCompat.Type.statusBars()) else ctl.show(WindowInsetsCompat.Type.statusBars())
    }
    private var statusHidden = false

    private var barsLight = false // as onCreate sets them
    private var wpDarkText = false
    private var wpColors: List<Int>? = null

    /** The veil's strength from the wallpaper's colors and the theme (task 008 A1: light themes lay a light veil; covered Homes none). */
    private fun updateVeil() {
        if (!::homeScrim.isInitialized) return
        val cols = wpColors
        val t = ThemeManager.current
        // Default's rule, unchanged: no colors reported keeps the veil at its lightest.
        if (t.look.veilOnDark < 0 && t.look.cover == null) {
            homeScrim.strength = if (cols == null) WallpaperTone.SCRIM_MIN else WallpaperTone.scrimAlpha(wpDarkText, cols.getOrNull(0), cols.getOrNull(1), cols.getOrNull(2))
            scrubber.overLight = homeScrim.strength > (WallpaperTone.SCRIM_MIN + WallpaperTone.SCRIM_MAX) / 2
            return
        }
        scrubber.overLight = false
        homeScrim.strength = dev.cleanroom.launcher.theme.HomeKit.veilAlpha(t, wpDarkText, cols) {
            WallpaperTone.scrimAlpha(wpDarkText, cols?.getOrNull(0), cols?.getOrNull(1), cols?.getOrNull(2))
        }
    }

    /** The wallpaper's colors ([dev.cleanroom.launcher.theme.ThemeManager.colors], listened to there): the veil follows them. */
    private fun initWallpaperHint() {
        lifecycleScope.launch { app.themes.colors.collect { if (!parallax.covered) lieOver(it) } }
    }
    private fun lieOver(c: dev.cleanroom.launcher.theme.WallpaperTones?) {
        wpDarkText = c?.darkText == true
        wpColors = c?.let { listOfNotNull(it.primary, it.secondary, it.tertiary) }
        updateVeil()
        updateBarAppearance()
    }

    /** Task 021 C2: one frame of the keyboard's movement, or a new place at once. */
    private fun followKeyboard() {
        if (mode != Mode.SEARCH) return
        searchPanel.follow(keyboard.edge)
        placeSnack()
    }

    private fun placeSnack() {
        val l = bars.left; val r = bars.right
        when {
            // 021 C1: from the bottom the best match is above the field; the message takes the other end of the list's room.
            mode == Mode.SEARCH && settings.resultsFromBottom -> snack.setInsets(0, l, r, top = bars.top + dpi(12f))
            // 031 A2: with the field at the top the message stands at the lower end of the list's room.
            mode == Mode.SEARCH -> snack.setInsets(keyboard.edge + dpi(12f), l, r)
            imeBottom > 0 -> snack.setInsets(imeBottom + max(searchPanel.field.height, dpi(56f)) + dpi(24f), l, r)
            else -> snack.setInsets(bars.bottom, l, r, band = dot.bandReserve, sideExtra = dot.sideColumn, buttonLeft = dot.onLeft)
        }
    }

    /** The dot button shows on plain Home only, and fades while the strip is touched (spec 05 §1). */
    private fun refreshDot() {
        if (!::dot.isInitialized) return
        // On Home and in the app list, not in search or the reorder screen (003 A05.3).
        dot.setShown(settings.dotShown && ready && revealed && (mode == Mode.HOME || mode == Mode.LIST) && !reorderShown && !scrubbing, withHome = motion.leaving)
    }

    /** The settings the previews were last built with. */
    private var previewRules: List<Any>? = null

    private fun applySettings(s: Settings) {
        val oldTopHeight = settings.topHeightDp
        settings = s
        if (inert && UiScale.forStep(s.sizeStep) != builtScale) { outdated = true; return } // the host makes another one
        media.onSetting(s.mediaOnHome)
        if (s.topHeightDp != oldTopHeight && homeCovered()) pendingHome = true
        if (UiScale.forStep(s.sizeStep) != builtScale && !isDestroyed) { // size changed: rows are rebuilt (no process restart)
            pendingRestore = Restore(
                if (mode == Mode.SEARCH) searchPanel.field.text.toString() else null,
                if (listShown) scrubber.highlightIndex else -1,
            )
            builtScale = UiScale.forStep(s.sizeStep)
            recreate(); return
        }
        verifyAccess()
        media.recheck()
        // Nobody sees this Home but through the settings: its previews follow their own settings only, not each step of a slider.
        val rules = listOf(s.notificationsOn, s.hideNotificationText, s.appListPreview, s.groupPreview, s.showCallProgress, s.showLastMessages, s.appListSwipes)
        if (rules != previewRules || !(inert || homeCovered())) { previewRules = rules; applyPreviews() }
        root.removeCallbacks(enableAnim); root.postDelayed(enableAnim, 400)
        updateHint()
        if (!inert && app.takeDotMenuAsk()) openDotMenu() // settings asked for it, and Home was made anew or came without an intent
        if (inert) root.post { restand() }
        else if (mode == Mode.SEARCH) searchCtl.refresh(searchPanel.field.text.toString())
        scrubber.leftSide = s.stripLeft
        scrubber.bothEdges = s.stripBothEdges
        scrubber.larger = s.stripLarger; scrubber.tilt = s.letterTilt; scrubber.travel = s.letterTravel; scrubber.distance = s.letterDistance
        scrubber.companionRoom = s.companion.isNotEmpty()
        dot.picker.applyStripSettings()
        if (!revealedOnce) topArea.setContent(s)
        else if (homeCovered()) { if (topArea.changes(s)) { pendingHome = true; pendingTop = true } }
        else applyTopContent(s)
        scrubber.restVisible = listShown || s.stripShownOnHome
        refreshDot()
        applyInsets(animate = true)
        refreshListModel(snapshot = true)
        checkReady()
        configureParallax()
        syncCompanion()
    }

    /**
     * The first list of entries is sorted into the app-list model on a worker thread (about 100-200 ms of main thread
     * otherwise, right while Home fades in); later changes are applied at once.
     */
    private fun onEntriesPublished(list: List<AppEntry>) {
        Perf.once("entriesPublished")
        if (entriesLoaded) { entries = list; onEntriesChanged(null); return }
        val now = System.currentTimeMillis()
        val mostUsed = settings.mostUsedFirst
        val pre = app.repo.prebuilt?.takeIf { it.first === list }?.second as? Built
        if (pre != null && !mostUsed && now - pre.now < 60_000) { // built on the loader thread, usage plays no part in alphabetical order
            entries = list; entriesLoaded = true; Perf.once("entriesLoaded")
            onEntriesChanged(pre)
            return
        }
        val usage = app.usage.counts(now)
        val recent = app.settings.recentAppsNow()
        Thread({
            val m = AppListBuilder.build(list, mostUsed, usage, now, recent, ::hides)
            runOnUiThread {
                if (isDestroyed || entriesLoaded) return@runOnUiThread
                Perf.once("entriesLoaded")
                entries = list; entriesLoaded = true
                onEntriesChanged(Built(list, mostUsed, usage, now, m, recent))
            }
        }, "list-model").start()
    }

    private class Built(val entries: List<AppEntry>, val mostUsed: Boolean, val usage: Map<EntryKey, Int>, val now: Long, val model: ListModel, val recent: Boolean)

    private fun onEntriesChanged(built: Built?) {
        app.icons.retryFailed()
        refreshFavorites()
        checkReady()
        updateScrubberVisibility()
        dot.onEntriesChanged()
        if (built != null && settings.mostUsedFirst == built.mostUsed && app.settings.recentAppsNow() == built.recent) { usageSnapshot = built.usage; applyModel(built.model, built.entries, built.now, snapshot = true) }
        else refreshListModel(snapshot = false)
        applyPendingSelect()
        updateLoadingState(animate = true)
        tryRestore()
        if (mode == Mode.SEARCH && !inert) refreshSearch(searchPanel.field.text.toString())
        // Rows that were showing a placeholder (or a just-evicted icon) draw again and reload it; warm the rest.
        for (rv in listOf(favs, listRv, searchPanel.results)) for (i in 0 until rv.childCount) rv.getChildAt(i).invalidate()
        if (!inert) app.icons.onChanged = { for (i in 0 until favs.childCount) favs.getChildAt(i).invalidate() }
        if (!inert) app.icons.onRetry = { for (rv in listOf(favs, listRv, searchPanel.results, reorderPanel.list)) for (i in 0 until rv.childCount) rv.getChildAt(i).invalidate() }
        app.icons.prefetch(visibleFavs + model.rows.mapNotNull { (it as? AppRow)?.entry })
    }

    /** Home is revealed with the favorites' real icons (persisted from the last run); the grace time covers a failure. */
    private fun favIconsReady() = visibleFavs.all { app.icons.cached(it) != null }
    private var graceOver = false
    /** Nothing more to wait for: every icon is there or could not be drawn. */
    private fun favIconsSettled() = visibleFavs.all { app.icons.cached(it) != null || app.icons.failedNow(it) }

    /** The rows go to their new places by themselves in the coming layout, so the list as a whole does not slide. */
    private var rowsMove = false
    private fun refreshFavorites(animate: Boolean = false) {
        val byKey = (if (entriesLoaded) entries else quick ?: emptyList()).associateBy { it.key }
        visibleFavs = storedFavs.mapNotNull { byKey[it.key] }
        if (homeCovered() && visibleFavs.map { it.key } != favAdapter.items.map { it.key }) { pendingHome = true; return }
        if (!revealed) for (e in visibleFavs) if (app.icons.cached(e) == null) app.icons.load(e) { if (!revealed) updateScrubberVisibility() }
        // Home is back with other favorites: the rows' own animation and the list's slide to its new place would both make up for the same
        // way, and the rows would first go a row too far (QA r28 p4b). With rows only added below, the list slides; else the rows do.
        rowsMove = false
        if (animate && Motion.enabled(this)) {
            val was = favAdapter.items.map { it.key }; val now = visibleFavs.map { it.key }
            if (was != now && was.isNotEmpty()) { if (now.size > was.size && now.subList(0, was.size) == was) favAdapter.previewsChanging() else rowsMove = true }
        }
        favAdapter.submit(visibleFavs)
        if (entriesLoaded) app.icons.keepOnDisk(visibleFavs)
        // Shown when no favorite is on Home: none saved, or all saved ones are temporarily unavailable (DECISIONS r2 #5).
        hint.setText(if (storedFavs.isEmpty()) R.string.favorites_hint_tap else R.string.favorites_unavailable_hint)
        // The hint names the letter strip, so on a fresh install it appears with the strip (answer 007 §3).
        val showHint = favsLoaded && visibleFavs.isEmpty() && (storedFavs.isEmpty() || entriesLoaded) && (entriesLoaded || cachedStrip != null)
        if (showHint && hint.visibility != View.VISIBLE && freshFade) fadeInWhenReady(hint)
        hint.visibility = if (showHint) View.VISIBLE else View.GONE
        layoutFavs(animate)
    }

    /**
     * Task 011 A1, T2: after a start the agenda's lines and the weather come later than the first frame, and must not move the favorites.
     * The top area has the height it last had with everything in it until Home has been out of sight once, or more where that moves no
     * row (up to [free]); from then on it follows.
     */
    private var topHeld = true
    private fun heldTop(natural: Int, width: Int, free: Int): Int {
        if (!settings.topContent.hasClock) return natural
        val s = settings; val c = resources.configuration
        val what = listOf(s.topContent, s.clockLayout, s.sizeStep, s.weatherOn, s.showAlarm, s.showBattery, s.showSteps, s.showScreenTime, width, c.densityDpi, c.fontScale, c.locales.toLanguageTags(),
            appliedTheme.id, s.favoritesInBlock).joinToString(" ")
        val held = if (topHeld) app.topHeight.split('\t').let { p -> if (p.size == 2 && p[0] == what) p[1].toIntOrNull()?.takeIf { it in 1..root.height } else null } else null
        val top = dev.cleanroom.launcher.ui.LowPlacement.heldHeight(natural, topArea.clockHeight(), held, free)
        if (top > 0 && !inert) app.saveTopHeight("$what\t$top")
        return top
    }

    private var modelEntries: List<AppEntry>? = null
    private var modelMostUsed = false
    private var modelRecent = true
    private var modelExpires = 0L // when the first app now in the "new" section ages out

    /** A model that arrived while the strip was touched; applied after release (spec 02 §9, answer 006 §2: nothing else may appear mid-scrub). */
    private class HeldModel(val m: ListModel, val forEntries: List<AppEntry>, val now: Long)
    private var heldModel: HeldModel? = null

    private fun applyHeldModel() {
        val h = heldModel ?: return
        if (scrubbing) return
        heldModel = null
        applyModel(h.m, h.forEntries, h.now, snapshot = false)
    }

    private fun applyModel(m: ListModel, forEntries: List<AppEntry>, now: Long, snapshot: Boolean) {
        // While the strip is touched, the rows, the section indexes and the strip's letters must all stay as the user sees them:
        // a package change in another section would otherwise be dispatched as animated inserts/changes that drew rows of the hidden sections.
        if (scrubbing && modelEntries != null) { heldModel = HeldModel(m, forEntries, now); return }
        heldModel = null
        model = m
        modelEntries = forEntries; modelMostUsed = settings.mostUsedFirst; modelRecent = app.settings.recentAppsNow()
        modelExpires = forEntries.filter { it.firstInstallTime > now - NEW_APP_DAYS * DAY_MS }.minOfOrNull { it.firstInstallTime + NEW_APP_DAYS * DAY_MS } ?: Long.MAX_VALUE
        if (entriesLoaded) { scrubber.items = model.stripItems; saveStrip(model.stripItems) }
        listAdapter.submit(model.rows, animate = listShown && !snapshot && pendingSelect == null)
        if (spotActive && listShown && spotIndex >= 1) placeSpotlight(spotIndex.coerceAtMost(model.stripItems.size - 1))
        if (listShown && !scrubbing) updateHighlightFromScroll()
    }

    /** Task 012 E: Arcticons' own entries, unless the setting shows them. */
    private fun hides(e: AppEntry) = app.iconPacks.hidesEntries(e.packageName)

    private fun refreshListModel(snapshot: Boolean) {
        val now = System.currentTimeMillis()
        var usageChanged = false
        if (snapshot) { val c = app.usage.counts(now); usageChanged = c != usageSnapshot; usageSnapshot = c }
        // Opening the list again must not sort ~1,000 rows on the main thread (150 ms on the first touch after a start)
        // when nothing that the order depends on changed (entries, order setting, usage in most-used mode, a new app aging out).
        val unchanged = entries === modelEntries && settings.mostUsedFirst == modelMostUsed && app.settings.recentAppsNow() == modelRecent && now < modelExpires &&
            !(usageChanged && settings.mostUsedFirst)
        if (!unchanged || !snapshot) applyModel(AppListBuilder.build(entries, settings.mostUsedFirst, usageSnapshot, now, app.settings.recentAppsNow(), ::hides), entries, now, snapshot)
        if (listShown && !scrubbing) updateHighlightFromScroll()
    }

    // ------------------------------------------------------------------ layout

    /** Space the rows keep free at their end edge for the strip's touch area: only when the strip is on that screen side (right-to-left flips the end). */
    private fun endInsetFor(sideL: Int, sideR: Int): Int {
        val rtl = window.decorView.layoutDirection == View.LAYOUT_DIRECTION_RTL
        return if (settings.stripLeft == rtl || settings.stripBothEdges) max(0, scrubber.touchWidth + dpi(4f) - (if (rtl) sideL else sideR)) else 0
    }

    private fun applyInsets(animate: Boolean = false) {
        val l = bars.left; val r = bars.right
        val sideL = l + sideReserve(true)
        val sideR = r + sideReserve(false)
        listRv.setPadding(sideL, bars.top, sideR, bars.bottom + listEndExtra)
        for (rv in listOf(favs, listRv)) {
            val shown = rv === listRv || settings.stripShownOnHome
            // The second edge (B1) shows no letters at rest: nothing is cut there.
            rv.stripLeft = shown && settings.stripLeft
            rv.stripRight = shown && !settings.stripLeft
        }
        listRv.clipVertical = listEndExtra == 0
        listSkeleton.setPadding(sideL, bars.top, sideR, bars.bottom)
        listAdapter.endInset = endInsetFor(sideL, sideR)
        listAdapter.startInset = startInset; listSkeleton.startInset = startInset
        searchPanel.applyInsets(l, r, bars.top, bars.bottom, keyboard.edge)
        reorderPanel.applyInsets(l, bars.top, r, bars.bottom)
        iconChooser?.applyInsets(l, bars.top, r, bars.bottom, imeBottom)
        notifPanel.applyInsets(l, bars.top, r, bars.bottom)
        notifPanel.applyIme(imeBottom)
        (notifHint.layoutParams as FrameLayout.LayoutParams).apply { leftMargin = sideL + if (rtlNow) dpi(12f) else iconEdge - dpi(12f); rightMargin = sideR + if (rtlNow) iconEdge - dpi(12f) else dpi(12f) }
        // Beside its buttons the text broke inside a word on a screen 320 dp wide (QA r31 p1): there they go below it.
        val hintBelow = root.width > 0 && root.width - sideL - sideR - iconEdge < dpi(HINT_ONE_ROW_DP * resources.configuration.fontScale)
        notifHint.orientation = if (hintBelow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        notifHint.gravity = if (hintBelow) Gravity.END else Gravity.CENTER_VERTICAL
        (notifHintText.layoutParams as LinearLayout.LayoutParams).apply { width = if (hintBelow) -1 else 0; weight = if (hintBelow) 0f else 1f; topMargin = if (hintBelow) dpi(8f) else 0; marginEnd = if (hintBelow) dpi(12f) else 0 }
        notifHint.requestLayout()
        scrubber.insetTop = bars.top
        // QA r14 001 38: with the keyboard up (search) the message sits above the search field, never behind the keyboard.
        // QA r15 part 1: on Home it sits in the band below the last favorite row (beside the dot button), not over the rows.
        placeSnack()
        topScrim.layoutParams.height = bars.top + dpi(24f); topScrim.requestLayout()
        scrubber.insetBottom = bars.bottom
        dot.applyInsets(bars, dotLeft)
        scrubber.extraBottom = if (settings.dotShown) dot.bandReserve else 0 // the band is shortened only on the button's own edge (scrubber.reserveLeft, 003 A05.2)
        scrubber.buttonBottom = if (stripSharesDotEdge) dot.bandReserve else 0
        scrubber.reserveLeft = dotLeft
        scrubber.exclusionReserve = if (stripSharesDotEdge) dot.exclusionHeight else 0
        layoutFavs(animate)
        if (companion != null) root.post { companion?.refresh() }
    }

    /** Task 016 B3: Skeuomorphic's leather panel behind the favorites. */
    private fun applyBoard(t: dev.cleanroom.launcher.theme.Theme) {
        (favs as dev.cleanroom.launcher.ui.RowRecyclerView).board = t.look.materials?.leather?.let { dev.cleanroom.launcher.ui.FavoritesBoard(it, resources.displayMetrics.density) { room ->
            val face = if (settings.dotShown) dot.button else null
            room.buttonR = 0f
            if (face != null && face.width > 0) {
                val at = IntArray(2); val list = IntArray(2)
                face.getLocationInWindow(at); favs.getLocationInWindow(list)
                room.buttonX = at[0] - list[0] + face.width / 2f; room.buttonY = at[1] - list[1] + homeBody.translationY + face.height / 2f
                room.buttonR = face.faceSize / 2f
            }
            room.bottom = favs.height - bars.bottom - dp(4f)
            room.clear = if (mediaSlot.visibility == View.VISIBLE) mediaSlot.y + mediaSlot.height - favs.y else 0f
            room.top = maxOf(if (mediaSlot.visibility == View.VISIBLE) mediaSlot.y + mediaSlot.height else 0f,
                if (notifHint.visibility == View.VISIBLE) notifHint.y + notifHint.height else 0f)
        } }
    }

    /** The veil behind the white labels reaches the end of the favorites (or the hint, when there are none). */
    private fun updateScrim() {
        if (!::homeScrim.isInitialized) return
        val n = favAdapter.itemCount
        val limit = root.height - bars.bottom
        val content = if (n == 0) padCur + dpi(96f)
            else (favs.layoutManager as LinearLayoutManager).findViewByPosition(n - 1)?.let { favs.top + favs.translationY.toInt() + it.bottom + dpi(8f) } ?: limit // last row not on screen: the list fills it
        // Task 008: the six themes' veil goes on under the navigation bar, so its icons (dark in a light theme) stay visible there.
        homeScrim.navHeight = if (navButtons && ThemeManager.current.look.veilOnDark < 0 && ThemeManager.current.look.cover == null) bars.bottom else 0
        val down = max(0f, homeBody.translationY).toInt() // 031 B: under content that is pulled down the veil reaches as far
        homeScrim.topAreaBottom = if (topArea.visibility == View.VISIBLE) topArea.top + topArea.height + down else 0
        homeScrim.contentBottom = if (ThemeManager.current.look.veilOnDark < 0) (content + down).coerceAtMost(limit) else root.height
    }

    /** Search closed in the moment in which it opened: the keyboard it had asked for comes all the same, and nobody types any more (031 F). */
    private val strayKeyboard = Runnable {
        if (imeBottom > 0 && mode != Mode.SEARCH && hasWindowFocus() && root.findFocus() !is android.widget.EditText)
            getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(root.windowToken, 0)
    }

    private var barLower = false
    private val lowerBar = Runnable { barLower = true; ViewCompat.requestApplyInsets(root) }

    /** The navigation bar has buttons (3-button navigation). */
    private var navButtons = false
    private var topCur = -1 // top area height now on screen (px); -1 before the first layout
    private var padCur = -1
    private var favTopCur = -1 // where the first favorite row started at the last layout (px), for the slide when the placement changes

    /**
     * [layoutFavs] can only estimate where the first row will start: rows whose preview just came or went still have their old
     * height then. Every layout pass puts the real place in, or the next change would slide all rows by one preview and back.
     */
    private fun noteFavTop() {
        val first = favs.layoutManager?.findViewByPosition(0) ?: return
        if (topCur >= 0 && !favs.canScrollVertically(-1)) favTopCur = favs.top + first.top
    }
    private var lowMode = false

    /** Height of the favorites' rows as they are now (an estimate from the attached rows when not all of them are). */
    private fun favContentHeight(): Int {
        val n = favAdapter.itemCount
        if (n == 0) return 0
        var sum = 0; val c = favs.childCount
        for (i in 0 until c) sum += favs.getChildAt(i).height
        // A row not there yet counts with its plain height: the others may be taller for a preview (QA r30 p1c).
        return if (c >= n) sum else sum + (n - c) * rowH
    }

    /**
     * In the low placement the rows stack from the bottom (so the list grows upward and the bottom row stays put); when they do
     * not fit between the upper limit and the bottom line the list scrolls and starts at its first row, as everywhere else.
     */
    private fun syncStack() {
        val lm = favs.layoutManager as? LinearLayoutManager ?: return
        val overflow = favs.canScrollVertically(-1) || favs.canScrollVertically(1)
        val want = lowMode && !overflow
        if (lm.stackFromEnd != want) { lm.stackFromEnd = want; if (!want) favs.scrollToPosition(0) }
    }

    /** With the first placement: [syncStack] only knows after a layout pass, and the rows were seen at the top for a frame, or longer on a busy start. */
    private fun stackEarly(room: Int) {
        val lm = favs.layoutManager as? LinearLayoutManager ?: return
        if (favContentHeight() <= room) lm.stackFromEnd = true
    }

    /**
     * Task 004 B4: the top area sits at the top of the usable area, the favorites start below it (just below the status bar
     * when it is empty) and scroll in the space that is left. A height the user set is kept; automatic is the content's.
     */
    /** The most the top area may take: it never reaches the dot button's band, and the favorites always keep at least a row. */
    private fun topMost(): Int = (root.height - bars.bottom - bars.top).let { room -> (room * 0.85f).toInt().coerceAtMost(room - (if (settings.dotShown) dot.bandReserve else 0) - rowH) }
    /** The favorites' bottom edge: 90 % of the full screen height, but never below the top of the dot button's band (and the system bar). */
    private fun lowest(minTop: Int): Int = dev.cleanroom.launcher.ui.LowPlacement.bottomLine(root.height, LOW_BOTTOM_FRACTION, root.height - bars.bottom, if (settings.dotShown) dot.bandReserve else 0, minTop, rowH)
    /** In the block: from the content's last drawn line to the first row. */
    private fun blockAfter(): Int = dev.cleanroom.launcher.ui.BlockPlacement.let { b ->
        b.rowsAfter(dev.cleanroom.launcher.ui.HomeRows.px(this, b.GAP), (rowH - sdpi(dev.cleanroom.launcher.ui.CompactRows.ICON)) / 2, dpi(b.PANEL_GAP), rowPanelTop()) }
    /** The block's height [top] with a row's room left below it; [ink]: what its content draws. */
    private fun blockTop(top: Int, ink: IntArray, padTop: Int): Int = min(top, lowest(0) - rowH - blockAfter() - (bars.top + padTop)).coerceAtLeast(0)
    /** Where the block's content and the first row are; [later]: room kept for lines to come. */
    private fun blockPlace(top: Int, ink: IntArray, padTop: Int, later: Int): dev.cleanroom.launcher.ui.BlockPlacement.Place {
        val shown = top > 0
        val least = if (shown) bars.top + padTop + ink[0] else dev.cleanroom.launcher.ui.HeadsUp.bottomPx(this, bars.top)
        val end = if (shown) min(ink[1] + later, top) else 0
        return dev.cleanroom.launcher.ui.BlockPlacement.place(root.height, if (shown) end - ink[0] else 0, blockAfter(), favAdapter.itemCount * rowH, lowest(0), least)
    }

    private fun layoutFavs(animate: Boolean = false) {
        val h = root.height
        if (h == 0) return
        if (homeCovered() && pendingHome) return // the new height is played when Home is back
        val sideL = bars.left + sideReserve(true)
        val sideR = bars.right + sideReserve(false)
        favAdapter.endInset = endInsetFor(sideL, sideR)
        favAdapter.startInset = startInset
        val usableTop = bars.top
        val usableBottom = h - bars.bottom
        val maxTop = topMost()
        // Answer 009 §1: the clock (and a widget) uses the width, with equal sides, so that centered content is centered on the screen. The strip's band and
        // the dot button are below the top area, so their columns take nothing from it, on whichever edges they are (QA r27 p1 V3).
        val clockTop = settings.topContent.hasClock
        val block = settings.favoritesInBlock
        // 020 B2: in the block the content goes from the icons' edge to the rows' end. Elsewhere both sides are equal, for a widget too
        // (QA r28 p4a, a calendar off center).
        val topL = if (block) sideL + (if (rtlNow) 0 else iconEdge) else max(bars.left, bars.right)
        val topR = if (block) sideR + (if (rtlNow) iconEdge else 0) else topL
        val topW = root.width - topL - topR
        (application as LauncherApp).topAreaWidthPx = root.width - 2 * max(bars.left, bars.right)
        topArea.block = block
        // Answer 007 §1: on automatic the favorites sit low (bottom edge at 90 % of the screen height, growing upward, DECISIONS r14).
        val low = !block && settings.topHeightDp == Settings.TOP_HEIGHT_AUTO
        val belowTop = max(if (clockTop) dpi(BELOW_CLOCK_DP) else 0, if (notifHint.visibility == View.VISIBLE) dpi(20f) + (if (notifHint.height > 0) notifHint.height else dpi(64f)) else 0) +
            (if (mediaReserve > 0) mediaReserve + mediaGap else 0)
        val free = dev.cleanroom.launcher.ui.LowPlacement.bottomLine(h, LOW_BOTTOM_FRACTION, usableBottom, if (settings.dotShown) dot.bandReserve else 0, 0, rowH) -
            favContentHeight() - belowTop - usableTop
        val natural = topArea.autoHeight(topW)
        val auto = heldTop(natural, topW, if (block) Int.MAX_VALUE else free)
        contentBoxes = topArea.boxes(topL)
        val want = if (!block && settings.topHeightDp >= 0) dpi(settings.topHeightDp.toFloat()) else auto
        // A height the user set is kept (004 B4); the clock shrinks to it and is hidden when it cannot fit (DECISIONS r13-home).
        var topTarget = want.coerceIn(0, maxTop.coerceAtLeast(0))
        var areaTop = usableTop
        var blockRows = 0
        if (block) {
            val shown = topTarget > 0
            if (shown) topArea.ink(blockInk) else blockInk.fill(0)
            // Lines of the agenda that come later keep their room ([heldTop]); what leaves no row below it gives up lines ([TopArea.fit]).
            if (shown) topTarget = blockTop(topTarget, blockInk, topArea.padTop)
            val at = blockPlace(topTarget, blockInk, topArea.padTop, (auto - natural).coerceAtLeast(0))
            if (shown) areaTop = at.inkTop - blockInk[0]
            blockRows = at.firstRow
        }
        val upper = if (low) dev.cleanroom.launcher.ui.LowPlacement.upperLimit(usableTop, topTarget, dev.cleanroom.launcher.ui.HeadsUp.bottomPx(this, bars.top))
            else if (block) blockRows else usableTop + topTarget
        // Task 012 H: a little more room between a clock and the first favorite.
        val belowClock = if (clockTop && topTarget > 0 && !block) dpi(BELOW_CLOCK_DP) else 0
        // While the notification hint card is shown, the favorites' scroll area starts below it: no row lies under the card.
        val cardTop = areaTop + topTarget + dpi(12f)
        val cardBottom = if (notifHint.visibility == View.VISIBLE) cardTop + (if (notifHint.height > 0) notifHint.height else dpi(64f)) + dpi(8f) else usableTop
        // Task 006 B2: the media element, while shown, counts as content above the favorites (their upper limit moves down by it).
        mediaUpper = max(upper + belowClock, cardBottom)
        val padTarget = mediaUpper + (if (mediaReserve > 0) mediaReserve + mediaGap else 0)
        val bottomLine = lowest(padTarget) // 026 B: the same lower edge in every placement
        val padBottomTarget = h - bottomLine
        lowMode = low
        areaLeft = topL; areaWide = topW
        findArrowPlace()
        val favTopTarget = if (low) dev.cleanroom.launcher.ui.LowPlacement.firstRowTop(padTarget, bottomLine, favContentHeight()) else padTarget // where the first row is expected to start
        val hintDown = if (block) 0 else dpi(16f)
        val atTop = !favs.canScrollVertically(-1)
        val cardLp = notifHint.layoutParams as FrameLayout.LayoutParams
        val topCur0 = topCur
        fun place(top: Int, pad: Int) {
            topCur = top; padCur = pad; favTopCur = favTopTarget
            val m = areaTop + top + dpi(12f)
            if (cardLp.topMargin != m) { cardLp.topMargin = m; notifHint.requestLayout() }
            val lp = topArea.layoutParams as FrameLayout.LayoutParams
            if (lp.height != top || lp.topMargin != areaTop || lp.leftMargin != topL || lp.rightMargin != topR) {
                lp.height = top; lp.topMargin = areaTop; lp.leftMargin = topL; lp.rightMargin = topR
                topArea.layoutParams = lp
            }
            topArea.visibility = if (top > 0) View.VISIBLE else View.GONE
            stripBelow(if (top > 0) areaTop else 0, top)
            if (top > 0) topArea.fit(top)
            if (topCur0 < 0 && low) stackEarly(h - pad - padBottomTarget)
            favs.setPadding(sideL, pad, sideR, padBottomTarget)
            val mlp = mediaSlot.layoutParams as FrameLayout.LayoutParams
            // 019 A4: the controls start where the favorites' icons do and end before the strip's touch area; neither edge's is entered.
            fun clear(left: Boolean) = max(0, (if (left == settings.stripLeft) scrubber.touchWidth + dpi(4f) else if (settings.stripBothEdges) scrubber.secondTouchWidth else 0) - (if (left) sideL - bars.left else sideR - bars.right))
            val ml = sideL
            val mr = sideR
            if (::media.isInitialized) {
                val rtl = window.decorView.layoutDirection == View.LAYOUT_DIRECTION_RTL
                // QA r32 O2: where no strip or button keeps the end free, the last button stays as far from the screen's edge as a row's end.
                media.setRoom(root.width - sideL - sideR, favIconLine(), startInset - Math.round((iconEdge - favIconLine()) * dev.cleanroom.launcher.ui.HomeRows.SQUARE_TO_ICON), clear(!rtl), max(clear(rtl), dpi(ROW_END_DP) - (if (rtl) sideL - bars.left else sideR - bars.right)), rtl)
            }
            val slotH = (if (mediaReserve > 0 || mediaSlot.visibility != View.GONE) mediaSlotH else 0).coerceAtLeast(1)
            if (mlp.leftMargin != ml || mlp.rightMargin != mr || mlp.height != slotH) {
                mlp.leftMargin = ml; mlp.rightMargin = mr; mlp.height = slotH; mediaSlot.layoutParams = mlp
            }
            updateScrim()
            if (atTop) favs.scrollToPosition(0)
        }
        // Round 12 (T27/D2): the new layout is applied at once (one layout pass) and the favorites, the hint card and the
        // empty-state hint are shifted back by the difference with translationY, which then runs to 0: a slide that costs the
        // render thread only, so no frame of it can be late because of a layout pass. The top area's old look leaves as a
        // picture (ghostTop) and the new one fades in.
        val running = animActive
        if (!(running && topTarget == animTop && padTarget == animPad && areaTop == animArea)) {
            val listMoves = topCur >= 0 && !rowsMove
            val favWas = favTopCur + favs.translationY
            var offFav0 = if (listMoves) favWas - favTopTarget else 0f
            rowsMove = false
            val offCard0 = if (topCur >= 0) (cardLp.topMargin + notifHint.translationY - cardTop) else 0f
            val t0 = topCur
            // The block moves as a whole: its content slides with the rows, unless new content fades in.
            var offTop0 = if (t0 > 0 && topTarget > 0) (topArea.layoutParams as FrameLayout.LayoutParams).topMargin + topArea.translationY - areaTop else 0f
            favPadAnim?.cancel(); favPadAnim = null; animActive = false
            val can = animate && topCur >= 0 && (offFav0 != 0f || offCard0 != 0f || offTop0 != 0f || t0 != topTarget) && favs.isAttachedToWindow &&
                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) && Motion.enabled(this)
            if (can) {
                if (topChangeHandled) { topChangeHandled = false; offTop0 = 0f }
                else if (t0 != topTarget && t0 > 0 && ghostTop() && topTarget > 0) { fadeInTop(); offTop0 = 0f }
                place(topTarget, padTarget)
                animTop = topTarget; animPad = padTarget; animArea = areaTop
                if (offTop0 != 0f) topArea.translationY = offTop0
                favs.translationY = offFav0; notifHint.translationY = offCard0
                animActive = true
                val anim = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = Motion.ENTER; interpolator = Motion.spring
                    addUpdateListener { f ->
                        val k = 1f - (f.animatedValue as Float)
                        favs.translationY = offFav0 * k; notifHint.translationY = offCard0 * k
                        if (offTop0 != 0f) topArea.translationY = offTop0 * k
                        hint.translationY = (padTarget + hintDown) + offFav0 * k
                        clipTopAboveRows()
                        updateScrim()
                    }
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        private var canceled = false
                        override fun onAnimationCancel(a: android.animation.Animator) { canceled = true }
                        override fun onAnimationEnd(a: android.animation.Animator) {
                            if (!canceled) animActive = false
                            if (!canceled) { if (offTop0 != 0f) topArea.translationY = 0f; favs.translationY = 0f; notifHint.translationY = 0f; hint.translationY = (padTarget + hintDown).toFloat(); clipTopAboveRows(false); updateScrim() }
                        }
                    })
                }
                favPadAnim = anim
                // The layout pass of the new state is the heavy frame; the slide's clock starts after it (pre-draw), so that frame
                // does not eat the first part of the motion. Until then the old picture stays, held by the translations.
                favs.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        favs.viewTreeObserver.removeOnPreDrawListener(this)
                        if (favPadAnim === anim) {
                            // The first row's place was a guess until now; with the real one the rows start exactly where they were (QA r30 p1c).
                            val first = favs.layoutManager?.findViewByPosition(0)
                            if (listMoves && first != null && !favs.canScrollVertically(-1)) { offFav0 = favWas - (favs.top + first.top); favs.translationY = offFav0 }
                            clipTopAboveRows(); anim.start()
                        }
                        return true
                    }
                })
                hintAnimating = true
            } else {
                hintAnimating = false
                topChangeHandled = false
                favs.translationY = 0f; notifHint.translationY = 0f; if (offTop0 != 0f) topArea.translationY = 0f
                place(topTarget, padTarget)
            }
        }
        val hintRtl = window.decorView.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val hintL = sideL + if (hintRtl) dpi(16f) else iconEdge; val hintR = sideR + if (hintRtl) iconEdge else dpi(16f)
        hintCard?.let { hint.background = android.graphics.drawable.InsetDrawable(it, hintL - dpi(12f), 0, hintR - dpi(12f), 0) } // before the padding: a background brings its own
        val hintV = if (hintCard != null) dpi(12f) else 0
        hint.setPadding(hintL, hintV, hintR, hintV)
        if (!hintAnimating || !animActive) hint.translationY = (padTarget + hintDown).toFloat() // empty state: just below the top area (or the status bar)
    }

    /** At its own height the clock and the agenda end in an empty margin (px). */

    private val blockInk = IntArray(2)
    /** 020 B2: where the theme's panel begins, from the first favorite's top (px); null without one. */
    private fun rowPanelTop(): Int? = appliedTheme.look.let { l ->
        l.materials?.leather?.let { -dpi(it.paddingDp) } ?: if (l.plate != null || l.materials?.row != null) (dp(dev.cleanroom.launcher.theme.HomeKit.rowGapDp(appliedTheme)) / 2f).toInt() else null
    }

    /** Task 020 C3: tells the strip where the top area's content ends in the column of each edge. The area is [height] high from [top]. */
    private fun stripBelow(top: Int, height: Int) {
        fun end(x0: Int, x1: Int) = if (height == 0) 0 else contentBottom(x0.toFloat(), x1.toFloat(), height).let { if (it > 0) top + it else 0 }
        scrubber.contentLeft = end(0, bars.left + stripReserve)
        scrubber.contentRight = end(root.width - bars.right - stripReserve, root.width)
    }
    /** What the top area draws, across the screen, and down from its own top; null: a widget, which fills it. */
    private var contentBoxes: IntArray? = null
    private fun contentBottom(x0: Float, x1: Float, height: Int): Int =
        contentBoxes?.let { min(dev.cleanroom.launcher.ui.Ink.bottomBetween(it, x0, x1), height) } ?: if (topArea.left < x1 && topArea.right > x0) height else 0

    private val mediaGap get() = dpi(8f)

    /** From the rows' start edge to where the favorites' icons, or the plates under them, start. */
    private fun favIconLine(): Int {
        for (i in 0 until favs.childCount) (favs.getChildAt(i) as? dev.cleanroom.launcher.ui.AppRowView)?.let { return it.iconStart }
        return iconEdge
    }

    /**
     * Task 006 B2: reserve [heightPx] for the media element above the favorites (0: hidden). The slot itself is shown/hidden by
     * the caller (with its own fade); this only moves the favorites' upper limit, with the usual slide when [animate].
     */
    fun setMediaReserve(heightPx: Int, animate: Boolean) {
        if (heightPx == mediaReserve) return
        mediaReserve = heightPx
        if (heightPx > 0) mediaSlotH = heightPx
        layoutFavs(animate = animate && homeLayer.isShown && revealedOnce)
    }

    /** Task 025 M1: what takes the touches for the weather: a view of its own over it, at least 48 dp each way where its neighbors leave the room. */
    private val weatherTarget by lazy {
        dev.cleanroom.launcher.ui.TouchTarget(this).apply {
            visibility = View.INVISIBLE
            setOnClickListener { topArea.weatherView?.let { topArea.onWeatherTap(it) } }
            dev.cleanroom.launcher.weather.WeatherUi.holdOpensCard(this) { topArea.weatherView?.let { topArea.onWeatherHold(it) } }
        }
    }

    /** Task 029 A: the refresh arrow at the weather, its view being its touch target. */
    private val arrow by lazy {
        dev.cleanroom.launcher.weather.RefreshArrow(this).apply {
            visibility = View.INVISIBLE
            setOnClickListener { notifPanel.close(); app.weather.requestManual() }
            dev.cleanroom.launcher.weather.WeatherUi.holdOpensCard(this) { topArea.weatherView?.let { topArea.onWeatherHold(it) } }
        }
    }
    private fun styleArrow() = arrow.applyTheme(topArea.clockTheme, topArea.weatherOnTile)

    /** The top area's left edge and width of the last [layoutFavs]. */
    private var areaLeft = 0
    private var areaWide = 0
    /** What [arrowSpot] was worked out for. */
    private var arrowLook = ""
    /** Where the arrow stands with the settings in force; null: nowhere, there is no room, or it isn't known yet. */
    private var arrowSpot: dev.cleanroom.launcher.weather.ArrowPlace.Spot? = null
    private val searchArrowPlace = Runnable { workOutArrowPlace() }
    /** [searchArrowPlace] is waiting. Before Home's first frame it isn't left to wait: the arrow is there from that frame on (answer 025), at the cost of the one start after an update. */
    private var arrowUnknown = false

    /** Task 029 A2: the arrow's corner depends on nothing but this, so it is worked out once for each and kept. */
    private fun findArrowPlace() {
        if (!settings.weatherOn || !settings.topContent.hasClock) return
        val s = settings; val c = resources.configuration
        val look = listOf(dev.cleanroom.launcher.BuildConfig.VERSION_CODE, s.topContent, s.clockLayout, s.clockLook, s.sizeStep, s.showAlarm, s.showBattery, s.showSteps, s.showScreenTime,
            s.favoritesInBlock, s.topHeightDp, favAdapter.itemCount, s.notificationsOn, s.mediaOnHome, s.stripLeft, s.stripBothEdges, s.stripShownOnHome, s.dotShown, root.height, areaLeft, areaWide,
            bars, c.densityDpi, c.fontScale, c.locales.toLanguageTags(), rtlNow, android.text.format.DateFormat.is24HourFormat(this), appliedTheme.id, appliedTheme.dark).joinToString(" ")
        if (look == arrowLook) return
        arrowLook = look
        root.removeCallbacks(searchArrowPlace)
        val known = app.arrowPlace(look)
        arrowSpot = known?.let { k -> dev.cleanroom.launcher.weather.ArrowPlace.Spot.entries.firstOrNull { it.name == k } }
        styleArrow()
        arrowUnknown = known == null
        if (arrowUnknown) root.post(searchArrowPlace) // after this layout
    }

    /**
     * Lays the clock out off the screen with a long and a short temperature, with and without the next alarm and the agenda's lines, whatever of them
     * shows now, and takes the first corner that has the room each time. Below the clock stand the favorites, and the media controls where they may show.
     */
    private fun workOutArrowPlace() {
        arrowUnknown = false
        if (isDestroyed || root.height == 0) return
        val s = settings
        val probe = TopArea(this)
        probe.layoutDirection = window.decorView.layoutDirection
        probe.block = s.favoritesInBlock
        probe.setContent(s)
        val now = System.currentTimeMillis()
        val lines = List(dev.cleanroom.launcher.agenda.AgendaTopList.MAX_ROWS) { k ->
            dev.cleanroom.launcher.agenda.AgendaEvent(-1L - k, now + (k + 1) * 3_600_000L, now + (k + 2) * 3_600_000L, false, "M".repeat(60), 0, 0)
        }
        val scenes = ArrayList<dev.cleanroom.launcher.weather.ArrowPlace.Scene>()
        var symbol = 0
        for (t in listOf(-23.0, 5.0)) for (alarm in if (s.showAlarm) listOf(true, false) else listOf(false)) for (agenda in if (s.topContent == dev.cleanroom.launcher.data.TopContent.CLOCK_AGENDA) listOf(lines, emptyList()) else listOf(emptyList())) {
            val high = getString(R.string.clock_hi_lo, "23°", "-23°")
            val text = dev.cleanroom.launcher.weather.WeatherFormat.text(t, false, resources.configuration.locales[0])
            var top = 0; var areaTop = bars.top; var below = 0
            probe.pretend(dev.cleanroom.launcher.weather.WeatherDisplay(text, dev.cleanroom.launcher.weather.WeatherCondition.CLEAR, true, false, "", high), alarm, agenda, areaWide) { natural ->
                top = (if (!s.favoritesInBlock && s.topHeightDp >= 0) dpi(s.topHeightDp.toFloat()) else natural).coerceIn(0, topMost().coerceAtLeast(0))
                if (s.favoritesInBlock) {
                    val ink = IntArray(2); probe.ink(ink)
                    top = blockTop(top, ink, probe.padTop)
                    val at = blockPlace(top, ink, probe.padTop, 0)
                    if (top > 0) areaTop = at.inkTop - ink[0]
                    below = at.firstRow
                } else {
                    val media = if (s.mediaOnHome) mediaGap + (if (mediaSlotH > 0) mediaSlotH else sdpi(MEDIA_DP)) else 0
                    below = areaTop + top + dpi(BELOW_CLOCK_DP)
                    // Previews of notifications make the rows higher: with them they can reach up to the clock.
                    if (s.topHeightDp == Settings.TOP_HEIGHT_AUTO && !s.notificationsOn) below = max(below, lowest(below) - favAdapter.itemCount * rowH - media)
                }
                top
            }
            if (top == 0) continue
            fun Box(l: Int, t0: Int, r: Int, b: Int) = dev.cleanroom.launcher.ui.Box(l - areaLeft, t0 - areaTop, r - areaLeft, b - areaTop)
            val around = arrayListOf(Box(bars.left, below, root.width - bars.right, root.height))
            for (r in stripBoxes()) around += Box(r.l, r.t, r.r, r.b)
            symbol = probe.symbolPx(probe)
            probe.arrowScene(probe, around, Box(bars.left, bars.top, root.width - bars.right, root.height - bars.bottom))?.let { scenes += it }
        }
        val d = resources.displayMetrics.density
        val spot = if (scenes.isEmpty()) null else dev.cleanroom.launcher.weather.ArrowPlace.choose(scenes, dev.cleanroom.launcher.weather.RefreshArrow.size(symbol, d), dpi(dev.cleanroom.launcher.weather.RefreshArrow.GAP_DP), targetLeast)
        probe.stopData()
        if (!inert) app.saveArrowPlace(arrowLook, spot?.name ?: "-")
        arrowSpot = spot
        homeLayer.invalidate() // placed before the next draw
    }

    private val targetLeast get() = Math.ceil(48.0 * resources.displayMetrics.density).toInt()

    /** Where the strip takes touches on Home. */
    private fun stripBoxes(): List<dev.cleanroom.launcher.ui.Box> = if (scrubber.visibility != View.VISIBLE) emptyList() else
        listOf(true, false).filter { it == settings.stripLeft || settings.stripBothEdges }.map { left ->
            scrubber.touchRect(left).let { dev.cleanroom.launcher.ui.Box(it.left + scrubber.left, it.top + scrubber.top, it.right + scrubber.left, it.bottom + scrubber.top) }
        }

    /** Lays [weatherTarget] and [arrow] over the weather as it is about to be drawn; runs before every draw, and does nothing while no weather shows. */
    private fun placeWeatherTarget() {
        val v = weatherTarget
        if (arrowUnknown && !firstFrame.isCompleted) { root.removeCallbacks(searchArrowPlace); workOutArrowPlace() }
        val scene = if (visibleOnHome(topArea) && topArea.alpha > 0f) topArea.arrowScene(homeBody, aroundClock(),
            dev.cleanroom.launcher.ui.Box(bars.left, bars.top, homeBody.width - bars.right, homeBody.height - bars.bottom)) else null
        if (scene == null) { for (x in listOf(v, arrow)) if (x.visibility != View.INVISIBLE) x.visibility = View.INVISIBLE; return }
        val least = targetLeast
        val at = arrowSpot?.let { spot ->
            val size = dev.cleanroom.launcher.weather.RefreshArrow.size(topArea.symbolPx(homeBody), resources.displayMetrics.density)
            dev.cleanroom.launcher.weather.ArrowPlace.fit(scene, spot, size, dpi(dev.cleanroom.launcher.weather.RefreshArrow.GAP_DP), least, anyway = true)
        }
        put(v, at?.weatherTarget ?: dev.cleanroom.launcher.weather.ArrowPlace.alone(scene, least).first)
        if (v.contentDescription != topArea.weatherSpoken) v.contentDescription = topArea.weatherSpoken
        if (at == null) { if (arrow.visibility != View.INVISIBLE) arrow.visibility = View.INVISIBLE; return }
        put(arrow, at.arrowTarget)
        arrow.place(at.arrow.let { a -> dev.cleanroom.launcher.ui.Box(a.l - at.arrowTarget.l, a.t - at.arrowTarget.t, a.r - at.arrowTarget.l, a.b - at.arrowTarget.t) })
        if (arrow.alpha != topArea.alpha) arrow.alpha = topArea.alpha
    }

    /** [v] shows on Home as far as Home decides it. `isShown` says no while the first frame is drawn ahead: there is no window yet ([layOutAhead]). */
    private fun visibleOnHome(v: View): Boolean = v.visibility == View.VISIBLE && (v === root || (v.parent as? View)?.let { visibleOnHome(it) } == true)

    /** Placed by hand, right before the draw; a later layout pass finds the same place in its parameters. */
    private fun put(v: View, at: dev.cleanroom.launcher.ui.Box) {
        if (v.left != at.l || v.top != at.t || v.right != at.r || v.bottom != at.b) {
            (v.layoutParams as FrameLayout.LayoutParams).let { it.leftMargin = at.l; it.topMargin = at.t; it.width = at.w; it.height = at.h }
            v.measure(View.MeasureSpec.makeMeasureSpec(at.w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(at.h, View.MeasureSpec.EXACTLY))
            v.layout(at.l, at.t, at.r, at.b)
        }
        if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
    }

    /** What can be touched around the clock, besides its own parts, as it is about to be drawn. */
    private fun aroundClock(): List<dev.cleanroom.launcher.ui.Box> {
        val near = ArrayList<dev.cleanroom.launcher.ui.Box>()
        val listTop = favs.top + (favs.translationY).toInt() + favs.paddingTop // rows that scrolled away are cut there
        for (i in 0 until favs.childCount) favs.getChildAt(i).let { r ->
            val top = favs.top + Math.floor((favs.translationY + r.top + r.translationY).toDouble()).toInt()
            if (r.height > 0 && top + r.height > listTop) near += dev.cleanroom.launcher.ui.Box(favs.left + r.left, max(top, listTop), favs.left + r.right, top + r.height)
        }
        for (n in listOf(mediaSlot, notifHint, hint)) if (n.visibility == View.VISIBLE && n.height > 0) dev.cleanroom.launcher.ui.TouchRoom.of(n, homeBody)?.let { near += it }
        near += stripBoxes()
        return near
    }

    /** Keeps the media slot right above the first favorite row (never above [mediaUpper]); runs before every draw, cheap. */
    private fun placeMediaSlot() {
        if (!::mediaSlot.isInitialized || mediaSlot.visibility == View.GONE || mediaSlotH == 0) return
        val lm = favs.layoutManager as LinearLayoutManager
        val first = lm.findViewByPosition(0)
        // First row scrolled away: the list's top. A row on its way to its place counts where it is drawn (QA r28 p4b, the card lay over it).
        val rowsTop = favs.top + favs.translationY + (first?.let { it.top + it.translationY } ?: favs.paddingTop.toFloat())
        val y = if (favAdapter.itemCount == 0) mediaUpper.toFloat() else max(mediaUpper.toFloat(), rowsTop - mediaGap - mediaSlotH)
        if (mediaSlot.translationY != y) mediaSlot.translationY = y
        // QA r25 p1 V2: while the rows make room for the card (or take it back) it is only drawn above them, never over one.
        val rows = if (favAdapter.itemCount == 0) Float.MAX_VALUE else max(rowsTop, favs.top + favs.translationY + favs.paddingTop)
        val over = mediaSlot.top + y + mediaSlotH - rows
        val clip = if (over > 0.5f) Rect(-root.width, -dpi(32f), 2 * root.width, (mediaSlotH - over).toInt().coerceAtLeast(-dpi(32f))) else null
        if (mediaSlot.clipBounds != clip) mediaSlot.clipBounds = clip
    }

    // ------------------------------------------------------------------ strip <-> list

    private var pendingSelect: StripItem? = null // touch on the strip (cached letters) before the entries are read

    /** The entries have arrived: put the list where the last strip touch during the load asked for (spec 02 §2 item 1). */
    private fun applyPendingSelect() {
        val item = pendingSelect ?: return
        pendingSelect = null
        val idx = model.stripItems.indexOf(item).let { i ->
            if (i >= 0) i else if (item is StripItem.Favorites) 0 else nextSectionAfter(item) // letter gone: the next section after it
        }
        if (idx <= 0) { if (listShown) { hideList(true); scrubber.highlightIndex = 0 } }
        else {
            if (!listShown) showList(false)
            scrollListTo(idx, jump = true)
            scrubber.highlightIndex = idx
            if (!scrubbing) stripPinned = true
        }
    }

    /** Strip index of the first section after the letter [item] (which the loaded list does not have), else the more marker. */
    private fun nextSectionAfter(item: StripItem, items: List<StripItem> = model.stripItems) = stripIndexAfter(items, item)

    /** The strip item the finger last selected; the strip's letters may have been replaced (entries loaded) before the release. */
    private var touchedItem: StripItem? = null
    private fun releaseIndex(index: Int): Int {
        val item = touchedItem ?: return index
        val items = scrubber.items
        if (items.getOrNull(index) == item) return index
        val i = items.indexOf(item)
        return if (i >= 0) i else if (item is StripItem.Favorites) 0 else nextSectionAfter(item, items)
    }

    private fun onSelect(index: Int) {
        touchedItem = scrubber.items.getOrNull(index)
        if (!entriesLoaded) {
            // Strip drawn from the cached letters; the list is not there yet. Open the list layer at once (empty, with the
            // bulge on the strip) and scroll to the section when the entries arrive.
            val item = scrubber.items.getOrNull(index) ?: return
            pendingSelect = item
            if (item == StripItem.Favorites) { hideList(true); scrubber.highlightIndex = 0 }
            else { showList(true); scrubber.highlightIndex = index }
            return
        }
        if (index <= 0) { // favorites marker: Home, nothing else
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
        endWarmSearch()
        listShown = true
        warming = false
        listRv.stretch.drop()
        mode = Mode.LIST
        Perf.once("showList")
        listLayer.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean { Perf.once("listDrawn"); listLayer.viewTreeObserver.removeOnPreDrawListener(this); return true }
        })
        updateBarAppearance()
        refreshListModel(snapshot = true) // usage may reorder only when the list is (re)opened
        scrubber.restVisible = true
        refreshDot()
        listLayer.animate().cancel(); homeLayer.animate().cancel()
        companion?.refresh()
        listLayer.visibility = View.VISIBLE
        updateLoadingState()
        if (animate) {
            listLayer.alpha = 0f
            listLayer.animate().alpha(1f).setDuration(150).start()
            homeLayer.animate().alpha(0f).setDuration(150).start()
        } else {
            listLayer.alpha = 1f; homeLayer.alpha = 0f
        }
        parallaxList()
    }

    /**
     * A strip touch before the entries are read opens the list over a skeleton (not the half-empty list with only the settings row);
     * when the entries arrive the rows replace it with a short cross-fade, already at the touched section.
     */
    private fun updateLoadingState(animate: Boolean = false) {
        val loading = !entriesLoaded
        listSkeleton.animate().cancel(); listRv.animate().cancel()
        if (loading) {
            listRv.alpha = 0f
            listSkeleton.alpha = 1f; listSkeleton.visibility = View.VISIBLE
            return
        }
        if (listSkeleton.visibility != View.VISIBLE) { listRv.alpha = 1f; return }
        if (animate && listShown) {
            listRv.alpha = 0f
            listRv.animate().alpha(1f).setDuration(140).start()
            listSkeleton.animate().alpha(0f).setDuration(140).withEndAction { listSkeleton.visibility = View.GONE }.start()
        } else { listRv.alpha = 1f; listSkeleton.visibility = View.GONE }
    }

    private fun hideList(animate: Boolean) {
        if (!listShown) return
        listShown = false
        homeUncovered()
        stripPinned = false
        if (mode == Mode.LIST) mode = Mode.HOME
        updateBarAppearance()
        scrubber.restVisible = settings.stripShownOnHome
        scrubber.highlightIndex = 0
        refreshDot()
        companion?.refresh()
        listLayer.animate().cancel(); homeLayer.animate().cancel()
        if (animate) {
            homeLayer.animate().alpha(1f).setDuration(150).start()
            listLayer.animate().alpha(0f).setDuration(150).withEndAction {
                if (!listShown) listLayer.visibility = View.INVISIBLE
            }.start()
        } else {
            homeLayer.alpha = 1f; listLayer.alpha = 0f; listLayer.visibility = View.INVISIBLE
        }
        parallaxList()
    }

    /** 02 §10: with a screen reader on, a button in the strip's place opens the list and the reader goes on at its first row. */
    private val listOpener by lazy {
        dev.cleanroom.launcher.ui.ListOpener(homeLayer, scrubber) {
            openListAt(1)
            listRv.postDelayed({ listRv.layoutManager?.findViewByPosition(0)?.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }, 250) // after the fade
        }
    }

    private fun openListAt(stripIndex: Int) {
        showList(true)
        scrollListTo(stripIndex, jump = true)
        scrubber.highlightIndex = stripIndex
        stripPinned = true
    }

    // ---- answer 006: space between sections, only the selected section while scrubbing
    private var spotActive = false // the setting is on and a strip touch is in progress
    private var spotIndex = -1
    private val sectionGap get() = sdpi(SECTION_GAP_DP)

    /** The list's visible area (its height without the padding that keeps rows clear of the bars). */
    private fun listArea() = listRv.height - listRv.paddingTop - listRv.paddingBottom

    /** The layout offset that places the first entry of [row]'s section as 02 §4 says (shared by the spotlight and the release position). */
    private fun placementOffset(row: Int, toEnd: Boolean = false, stripIndex: Int = -1): Int {
        val (h, g) = listAdapter.rowMetrics(this, sectionGap)
        val letter = stripIndex in 1 until model.stripItems.size - 1
        return SectionPlacement.layoutOffset(h, g, row, listArea(), toEnd || (letter && stripIndex >= model.stripItems.size - 3 && stripIndex > 1), listEndExtra, stayTop = stripIndex == 1 || (stripIndex == 2 && model.sections.firstOrNull()?.letter == "#"), alphaEnd = if (letter) model.extraRow else -1)
    }

    /**
     * Scrubbing with the setting on: the list is jumped to the section's final position (no animation) and every row outside
     * the section is hidden. On release the same list simply shows its other rows again: nothing moves.
     */
    private fun placeSpotlight(stripIndex: Int) {
        spotIndex = stripIndex
        val row = model.rowForStrip(stripIndex)
        val lm = listRv.layoutManager as LinearLayoutManager
        listRv.stopScroll()
        lm.scrollToPositionWithOffset(row, placementOffset(row, stripIndex >= model.stripItems.size - 1, stripIndex))
        val starts = model.sections.map { it.firstRow } + model.extraRow
        listAdapter.setSpotlight(SectionPlacement.sectionRange(starts, model.rows.size, row))
        if (stripIndex >= model.stripItems.size - 1) keepAtEnd()
    }

    private fun endSpotlight() {
        if (!spotActive) return
        spotActive = false; spotIndex = -1
        listAdapter.endSpotlight(SPOT_RETURN_MS) { applyHeldModel() }
    }

    /** Puts the first row of the strip item's section at the placement line of the list area (spec 02 §4, answer 009 §2). */
    private fun scrollListTo(stripIndex: Int, jump: Boolean) {
        if (spotActive) { placeSpotlight(stripIndex); return }
        val row = model.rowForStrip(stripIndex)
        val lm = listRv.layoutManager as LinearLayoutManager
        val offset = placementOffset(row, stripIndex >= model.stripItems.size - 1, stripIndex)
        val far = abs(row - lm.findFirstVisibleItemPosition()) * rowH > listRv.height
        if (jump || far || listRv.height == 0) {
            listRv.stopScroll()
            lm.scrollToPositionWithOffset(row, offset)
        } else {
            lm.startSmoothScroll(CenterScroller(this, offset).also { it.targetPosition = row })
        }
        if (stripIndex >= model.stripItems.size - 1) keepAtEnd()
    }

    /**
     * The more marker means the true end of the list (spec 02 §2a/§4): the centering above can stop short when the layout
     * changed under it (insets, row heights settling), so once the layout has settled any remaining distance is scrolled.
     */
    private val endFix = Runnable {
        if (listShown && scrubber.highlightIndex >= model.stripItems.size - 1 && listRv.canScrollVertically(1) &&
            listRv.scrollState == RecyclerView.SCROLL_STATE_IDLE) listRv.scrollBy(0, listRv.height)
    }
    private fun keepAtEnd() {
        listRv.removeCallbacks(endFix)
        for (d in longArrayOf(0, 50, 200, 450)) listRv.postDelayed(endFix, d)
    }

    private class CenterScroller(context: Context, private val offset: Int) : LinearSmoothScroller(context) {
        override fun getVerticalSnapPreference() = SNAP_TO_START
        override fun calculateDtToFit(viewStart: Int, viewEnd: Int, boxStart: Int, boxEnd: Int, snapPreference: Int) =
            boxStart + offset - viewStart
        override fun calculateTimeForDeceleration(dx: Int) = (calculateTimeForScrolling(dx) / 0.3356).toInt().coerceIn(90, 140)
    }

    /**
     * While the list is scrolled by hand, emphasize the section at the placement line on the strip (spec 02 §7, answer 009 §2):
     * the same line scrubbing places a section's first entry at, so the letter just scrubbed to stays current after release.
     */
    private fun updateHighlightFromScroll() {
        if (!listShown || scrubbing || stripPinned) return
        val lm = listRv.layoutManager as LinearLayoutManager
        val lineY = listRv.paddingTop + SectionPlacement.line(listArea(), listEndExtra) + 1f
        // The line may fall into the gap above a section (no child there): the row just above the gap still belongs to the previous section.
        val v = listRv.findChildViewUnder(listRv.width / 2f, lineY) ?: run {
            var best: View? = null
            for (i in 0 until listRv.childCount) { val c = listRv.getChildAt(i); if (c.bottom <= lineY && (best == null || c.bottom > best!!.bottom)) best = c }
            best
        } ?: return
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
        // A dimmed row (paused work profile) is launched like any other: the platform answers with its own unpause prompt
        // and the launcher adds nothing of its own (spec 01 §5 and §7).
        if (app.repo.launch(e, bounds, opts)) {
            if (!e.dimmed) app.usage.record(e.key, System.currentTimeMillis(), fromSearch)
            awayFromHome = true
        } else {
            toast(R.string.launch_failed)
        }
    }

    private fun showOptions(e: AppEntry, anchor: View, source: Source) {
        root.cancelGesture() // the long press ended this gesture: moving on must not swipe Home (spec 03 §6)
        notifPanel.close()
        val bounds = Rect().also { anchor.getGlobalVisibleRect(it) }
        val isFav = app.favorites.contains(e.key)
        val reorder: (() -> Unit)? =
            if (source == Source.FAVORITE && visibleFavs.size >= 2) ({ openReorder(e.key) }) else null
        sheet?.dismiss()
        sheet = OptionsSheet.show(this, e, isFav, 0, SheetActions( // the dialog window already sits above the navigation bar
            onDetails = {
                // QA r14 part 1: Back from the details page opened from the app list returns to the list (search likewise keeps
                // its query); only from Home's favorites does coming back mean plain Home.
                if (app.repo.showDetails(e, bounds, null)) { if (source == Source.FAVORITE) awayFromHome = true } else toast(R.string.action_failed)
            },
            onUninstall = { uninstall(e) },
            onToggleFavorite = if (!isFav && hides(e)) null else ({ toggleFavorite(e, isFav) }),
            onReorder = reorder,
            onIcon = { openIconChooser(e) },
        ))
    }

    /** Task 013 A2: made on first use, above everything else, so that closing it shows Home, the list or search as they were. */
    private var iconChooser: dev.cleanroom.launcher.icons.IconChooser? = null
    private val choosingIcon get() = iconChooser?.isOpen == true

    private fun openIconChooser(e: AppEntry) {
        if (!app.iconPacks.ready) return
        if (mode == Mode.SEARCH) searchPanel.hideKeyboard()
        val c = iconChooser ?: dev.cleanroom.launcher.icons.IconChooser(this, app).also { n ->
            iconChooser = n
            n.onDone = { n.close(true); refreshDot() }
            n.onIconsScreen = { startActivity(Intent(this, dev.cleanroom.launcher.icons.IconsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            root.addView(n, FrameLayout.LayoutParams(-1, -1))
        }
        c.applyInsets(bars.left, bars.top, bars.right, bars.bottom, imeBottom)
        c.open(e)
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

    private fun toggleFavorite(e: AppEntry, isFav: Boolean) {
        if (isFav) { app.favorites.remove(e.key); return }
        val before = visibleFavs.size
        app.favorites.add(e)
        // One gentle hint each time the count crosses the suggested limit (spec 03 §7).
        if (dev.cleanroom.launcher.data.FavoritesLogic.crosses(before, before + 1)) {
            if (homeCovered()) favHintPending = true else toast(R.string.too_many_favorites)
        }
    }

    private fun openReorder(highlight: EntryKey) {
        reorderShown = true
        reorderPanel.open(visibleFavs, highlight)
        reorderPanel.passThrough = false
        reorderPanel.visibility = View.VISIBLE
        Motion.slideFadeIn(reorderPanel, dpi(24f).toFloat()) // task 004 D2: the reorder screen rises and fades in
        if (Motion.enabled(this)) {
            reorderEntering = true
            reorderHomeFade?.cancel()
            reorderHomeFade = ValueAnimator.ofFloat(1f, 0f).apply {
                duration = Motion.ENTER
                addUpdateListener { homeLayer.alpha = it.animatedValue as Float }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: android.animation.Animator) {
                        if (reorderHomeFade === a) reorderHomeFade = null
                        reorderEntering = false; homeLayer.alpha = 1f; updateScrubberVisibility()
                    }
                })
                start()
            }
        }
        updateScrubberVisibility()
    }

    private fun closeReorder() {
        if (!reorderShown) return
        reorderShown = false
        reorderHomeFade?.cancel(); reorderHomeFade = null
        if (reorderEntering) { reorderEntering = false; homeLayer.alpha = 1f }
        homeUncovered()
        // D2: it fades out with a short drop; touches already go through to Home (input is never held up by the motion).
        reorderPanel.passThrough = true
        Motion.slideFadeOut(reorderPanel, dpi(24f).toFloat()) { if (!reorderShown) { reorderPanel.visibility = View.GONE; reorderPanel.alpha = 1f; reorderPanel.translationY = 0f } }
        updateScrubberVisibility()
        // A new order leaves the favorites list wherever the moves put it: Home comes back with the list at its top.
        favs.stopScroll(); favs.scrollToPosition(0)
        favs.post { favs.scrollToPosition(0) }
    }

    private fun toast(res: Int) { if (!inert) snack.show(getString(res)) }

    // ------------------------------------------------------------------ search

    /** [swiped]: the finger has just lifted from the swipe that opens search (031 D); every other way opens it with a fade, the field in its place. */
    private fun openSearch(initial: String = "", swiped: Boolean = false) {
        searchPanel.results.stretch.drop()
        if (mode == Mode.SEARCH || !ready) return
        endWarmSearch()
        val moves = swiped && Motion.enabled(this)
        if (!moves) { root.swipe?.giveUp(); motion.drop() }
        root.removeCallbacks(prepareSearch); root.removeCallbacks(layOutSearch)
        closeReorder()
        if (listShown) hideList(false)
        mode = Mode.SEARCH
        keyboard.watching = true
        searchPanel.applyInsets(bars.left, bars.right, bars.top, bars.bottom, keyboard.edge); placeSnack()
        searchUsage = app.usage.counts(System.currentTimeMillis()) // once per search session, not per keystroke
        searchPanel.animate().cancel()
        if (moves) motion.open()
        updateScrubberVisibility()
        searchPanel.visibility = View.VISIBLE
        if (!moves) {
            searchPanel.enter(0f)
            searchPanel.alpha = 0f
            searchPanel.animate().alpha(1f).setDuration(150).start()
            hint.visibility = View.GONE // the favorites hint must not shine through the result list
        }
        searchCtl.onOpen()
        searchPanel.open(initial, window)
        refreshSearch(initial)
        parallaxList()
    }

    private fun closeSearch(animate: Boolean) {
        if (mode != Mode.SEARCH) return
        mode = Mode.HOME
        motion.turnBack()
        keyboard.watching = false
        placeSnack()
        homeUncovered()
        searchCtl.onClose()
        refreshFavorites()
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
        parallaxList()
    }

    private fun refreshSearch(text: String) {
        if (mode != Mode.SEARCH) return
        searchCtl.refresh(text)
    }

    private fun goTopResult() {
        if (mode != Mode.SEARCH) return
        searchCtl.go()
    }

    // SearchHost -------------------------------------------------------------

    override fun entries() = entries
    override fun launchApp(e: AppEntry, v: View) = launchEntry(e, v, true)
    override fun appOptions(e: AppEntry, v: View) = showOptions(e, v, Source.SEARCH)
    override fun opened(closeNow: Boolean) {
        awayFromHome = true
        if (closeNow) resetToHome(animate = false)
    }
    override fun requestPermission(permission: String, onResult: (Boolean) -> Unit) {
        permCallback = onResult
        permRequest.launch(permission)
    }
    override fun openLauncherSettings() { startActivity(Intents.settings(this)) }

    // ------------------------------------------------------------------ system interaction

    private fun onBack() {
        when {
            lockPlayer != null -> Unit
            choosingIcon -> iconChooser?.goBack()
            dot.onBack() -> Unit
            agendaSheet.onBack() -> Unit
            notifPanel.isOpen -> notifPanel.close()
            root.swipe?.giveUp() == true -> Unit
            reorderShown -> closeReorder()
            mode == Mode.SEARCH -> closeSearch(true) // the keyboard, if showing, takes the first Back itself
            listShown -> hideList(true)
            else -> Unit // the launcher never exits
        }
    }

    /** Task 014 D3: the cross-fade after a wallpaper change. */
    private val lookFade by lazy { dev.cleanroom.launcher.theme.LookFade(window, root, seeThrough = true) }

    override fun onStart() {
        super.onStart()
        lookFade.register()
        startedNow = true; startedLifecycle = true
        homeFront.started = true
        parallax.start()
        if (pendingHome) { holdUntil = android.os.SystemClock.uptimeMillis() + HOME_BACK_DELAY_MS + 250; root.removeCallbacks(flushPending); root.postDelayed(flushPending, HOME_BACK_DELAY_MS + 260) }
        registerReceiver(screenReceiver, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) },
            Context.RECEIVER_NOT_EXPORTED)
        topArea.start()
        media.onStart(settingsLoaded && settings.mediaOnHome)
        if (!inert) { app.weather.onHomeStarted(); app.agenda.onHomeStarted() }
        // Not on the start-up path: the listeners are registered once the first frames are out (cold start must not get slower).
        root.removeCallbacks(registerTime); root.postDelayed(registerTime, 350)
        refreshTimes()
        if (!topHeld) layoutFavs()
        favs.scrollToPosition(0) // whenever Home is shown again, favorites rest at the top so a swipe down opens search
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (lockPlayer != null) return // 032 C: Home does nothing meanwhile
        calendarNext = null // Home was asked for meanwhile
        if (app.takeDotMenuAsk()) { openDotMenu(); return }
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            // 031 F: Home pressed during the pull takes it back, and opens nothing.
            if (root.swipe?.let { it.giveUp() || it.spent && mode == Mode.HOME || android.os.SystemClock.uptimeMillis() - it.gaveUpAt < GAVE_UP_MS } == true) return
            if (dot.menuPending) { settle(); return } // the system's own HOME intent as settings end, not a press
            // Back from the launcher's own settings: the system resumes Home with a HOME intent. Not a Home press: whatever
            // was open before settings (search with its query) stays (QA r10 part 4 obs. 1).
            if (android.os.SystemClock.uptimeMillis() - app.settingsFinishedAt < SETTINGS_RETURN_MS) { settle(); return }
            // B5: a Home press while plain Home is already in front opens search. A press that brings the launcher back
            // from an app arrives while the Activity is stopped or paused (not resumed with the window focus): plain Home only.
            // (The system pauses and resumes the Activity around this intent even when it is already in front, so the
            // resumed state says nothing; "started and focused" does: coming back from an app arrives while stopped.)
            val wasPlainFront = startedNow && hasWindowFocus() && plainHome()
            if (wasPlainFront && settings.homeOpensSearch) { openSearch(); return }
            sheet?.dismiss()
            iconChooser?.close(animate = false)
            HomeDialogs.dismissAll() // number picker, contact menu, panel chooser, dot explanations (QA r10 part 4 FAIL)
            agendaSheet.close(animate = false) // task 005 C4: the agenda sheet counts as "something else open"
            dot.dismissAll() // the Home button in the picker or menu: plain Home, no menu (spec 05 §9)
            notifPanel.close()
            if (reorderShown || mode != Mode.HOME || listShown) resetToHome(animate = false)
            else favs.smoothScrollToPosition(0)
            settle()
        }
    }

    /** Nothing else open: no list, search, panel, sheet, menu, picker, reorder screen (settings is another Activity). */
    private fun plainHome() = ready && mode == Mode.HOME && !listShown && !reorderShown && sheet?.isShowing != true &&
        !dot.overlayOpen && !notifPanel.isOpen && !HomeDialogs.anyShowing && !agendaSheet.isOpen && !choosingIcon

    /** A tap on the top area (clock, date): starts the intent like a launch from a row. A missing app does nothing. */
    private fun startTopIntent(i: Intent, from: View): Boolean = try {
        startActivity(i, ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.width.coerceAtLeast(1), from.height.coerceAtLeast(1)).toBundle())
        awayFromHome = true
        true
    } catch (e: Exception) { android.util.Log.w("TopArea", "tap intent failed: ${e.javaClass.simpleName}"); false }

    private fun openDotMenu() {
        sheet?.dismiss()
        dot.openMenuFromSettings(settings.dotShown)
    }

    private fun resetToHome(animate: Boolean) {
        closeReorder()
        closeSearch(animate)
        hideList(animate)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (mode == Mode.SEARCH && !awayFromHome) outState.putString(STATE_SEARCH, searchPanel.field.text.toString())
    }

    override fun onStop() {
        super.onStop()
        lockPlayer?.left()
        openCalendarNext("covered")
        lockedFrom?.let { lockedFrom = null; showAgain(it) } // task 024 B3: unlocking shows what was there before the first tap
        lookFade.unregister()
        startedNow = false; startedLifecycle = false
        topHeld = false
        favs.stretch.drop(); listRv.stretch.drop(); motion.drop()
        homeFront.started = false
        parallax.stop()
        topArea.stop()
        topArea.cancelWeatherAnim()
        media.onStop()
        favHintPending = false // the hint belongs to the moment of adding; not shown after the user left
        if (!inert) { app.weather.onHomeStopped(); app.agenda.onHomeStopped() }
        agendaSheet.close(animate = false)
        settle()
        sheet?.dismiss()
        notifPanel.close()
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) { }
        root.removeCallbacks(registerTime); root.removeCallbacks(timeTimer)
        if (timeListening) {
            timeListening = false
            listOpener.stop()
            try { unregisterReceiver(timeReceiver) } catch (_: Exception) { }
            timeWatch.stop(contentResolver)
        }
        root.removeCallbacks(enableAnim); root.removeCallbacks(keyguardPoll)
        previewAnimOk = false
        if (awayFromHome) { // after launching something, coming back shows plain Home
            awayFromHome = false
            resetToHome(animate = false)
        }
    }

    /**
     * Listeners that stay as long as this Home does. When Home is built again for a new font, size or display, the platform gives the
     * next one the same window, listeners included, so they are taken off by hand: a Home that is gone would run on in every frame.
     */
    private val watching = ArrayList<Any>()
    private fun watch(l: Any) {
        watching += l
        val o = root.viewTreeObserver
        if (l is android.view.ViewTreeObserver.OnPreDrawListener) o.addOnPreDrawListener(l) else if (l is android.view.ViewTreeObserver.OnGlobalLayoutListener) o.addOnGlobalLayoutListener(l)
    }
    private fun unwatch() {
        val o = root.viewTreeObserver
        for (l in watching) if (l is android.view.ViewTreeObserver.OnPreDrawListener) o.removeOnPreDrawListener(l) else if (l is android.view.ViewTreeObserver.OnGlobalLayoutListener) o.removeOnGlobalLayoutListener(l)
        watching.clear()
    }

    private val turn = if (inert) -1 else ++turns
    override fun onDestroy() {
        unwatch()
        app.icons.restyleListeners -= drawIcons
        if (turn == turns) { // no newer Home has put its own there
            app.onDotPackageTouched = null
            app.icons.onChanged = null; app.icons.onRetry = null; app.icons.onFirstKey = null; app.repo.modelBuilder = null
        }
        parallax.destroy()
        companion?.remove(); companion = null
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); parallax.trim() }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        lockPlayer?.let { if (inert) Unit else if (hasFocus) it.returned() else it.interrupted() }
        if (!hasFocus && ::root.isInitialized) root.swipe?.giveUp()
        quickWay?.focusChanged(hasFocus)
        if (::homeLayer.isInitialized) updateFront()
        if (::homeLayer.isInitialized) updateStatusBar() // a sheet or card in a window of its own came or went (QA r24 p2, 012 T16)
        if (inert) return
        if (hasFocus) {
            settle(); applyPreviews()
            // Asked again with the focus: a request made while the window was still coming up was once seen without effect.
            if (statusHidden) WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.statusBars())
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        syncLayoutDirection(newConfig)
        if (newConfig.densityDpi != lastDensity || newConfig.fontScale != lastFontScale) {
            // Display size or font size changed: every pixel size is derived from them, so rebuild the views (item 6).
            pendingRestore = Restore(
                if (mode == Mode.SEARCH) searchPanel.field.text.toString() else null,
                if (listShown) scrubber.highlightIndex else -1,
            )
            lastDensity = newConfig.densityDpi; lastFontScale = newConfig.fontScale
            recreate()
            return
        }
        refreshFavorites()
        topArea.applyFormats()
        // QA r10 FAIL (004 C1): the rows' and the panel's time words ("now", "1m") were made again only at the next minute change after a live
        // language switch. The locale broadcast can arrive before this activity's resources have the new language, so the texts are made
        // again here, where the configuration is new.
        refreshTimes()
        searchPanel.field.hint = getString(R.string.search_hint)
        dot.onConfigurationChanged()
        layoutFavs()
        root.post { parallax.checkArt() } // 017 A3: a new resolution takes the art layer away
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_SEARCH) { openSearch(); return true }
        if (mode == Mode.HOME && !listShown && !reorderShown && !choosingIcon && ready && event.isPrintingKey &&
            !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        ) {
            val ch = event.unicodeChar
            if (ch > 32) { openSearch(String(Character.toChars(ch))); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onSearchRequested(): Boolean { openSearch(); return true }

    /** Expands the notification shade through the status-bar service (needs EXPAND_STATUS_BAR). */
    private fun expandShade() { quickWay?.elseOpened(); statusBarShade() }
    private fun statusBarShade() { if (!statusBar("expandNotificationsPanel")) toast(R.string.action_failed) }

    /** Whether the call went through; that says nothing about what opened. */
    private fun statusBar(method: String): Boolean = try {
        val sb = getSystemService("statusbar")
        sb.javaClass.getMethod(method).invoke(sb)
        true
    } catch (e: Exception) { false }

    // ---- task 024 B2, answer 022: the quick settings
    /** Made by the first request. The swipe and the dot button's action share it. */
    private var quickWay: dev.cleanroom.launcher.ui.QuickWay? = null
    private fun openQuickSettings() {
        (quickWay ?: dev.cleanroom.launcher.ui.QuickWay(quickHost, dev.cleanroom.launcher.ui.QuickMemory.of(this)).also { quickWay = it }).request()
    }
    private val quickHost = object : dev.cleanroom.launcher.ui.QuickWay.Host {
        override fun now() = android.os.SystemClock.uptimeMillis()
        override fun after(ms: Long, run: () -> Unit) { root.postDelayed(run, ms) }
        // The queue looks for a new focus event before each message and puts the change itself behind those that wait: one turn to find it, one for the change.
        override fun settled(run: () -> Unit) { root.post { root.post { root.post(run) } } }
        override fun ordinary(failed: () -> Unit) = late(DebugAids.quickLate) {
            val fake = DebugAids.quickRouteFails
            if (fake == "error" || fake == null && !statusBar("expandSettingsPanel")) failed()
        }
        override fun fallback() = late(DebugAids.quickFallbackLate) {
            val service = LockService.quickSettings()
            log(if (service) "fallback: quick settings by the service" else "fallback: the notifications")
            if (!service) statusBarShade()
        }
        private fun late(ms: Long, run: () -> Unit) { if (ms > 0) root.postDelayed(run, ms) else run() }
        override val access get() = LockService.enabled(this@HomeActivity)
        override val resumed get() = resumedNow
        override val focused get() = hasWindowFocus()
        override val opened: Int get() {
            var bits = 0
            fun add(open: Boolean) { bits = bits shl 1 or (if (open) 1 else 0) }
            add(mode == Mode.SEARCH); add(listShown); add(reorderShown); add(dot.overlayOpen); add(notifPanel.isOpen); add(agendaSheet.isOpen)
            add(choosingIcon); add(sheet?.isShowing == true); add(HomeDialogs.anyShowing); add(awayFromHome)
            return bits
        }
        override fun log(text: String) = DebugAids.log("WeirQuick") { text }
    }

    @Deprecated("The platform's own ways to start an activity all end here")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        @Suppress("DEPRECATION") super.startActivityForResult(intent, requestCode, options)
        quickWay?.elseOpened()
    }

    // ---- task 024 B3: double tap to lock

    private val doubleTap by lazy {
        val c = android.view.ViewConfiguration.get(this)
        DoubleTap(c.scaledTouchSlop.toFloat(), c.scaledDoubleTapSlop.toFloat(), android.view.ViewConfiguration.getDoubleTapTimeout().toLong(), android.view.ViewConfiguration.getLongPressTimeout().toLong())
    }
    private val touchReader by lazy { getSystemService(android.view.accessibility.AccessibilityManager::class.java) }
    private var homeSince = 0L
    private var homePlain = false
    /** What was on the screen before the pair's first tap; [lockedFrom]: to be shown again after unlocking. */
    private var tapFrom: Shown? = null
    private var lockedFrom: Shown? = null
    private class Shown(val list: Boolean, val position: Int, val offset: Int, val highlight: Int, val pinned: Boolean)

    private fun viewNow(): Shown {
        val lm = listRv.layoutManager as LinearLayoutManager
        val p = lm.findFirstVisibleItemPosition()
        return Shown(listShown, p, (lm.findViewByPosition(p)?.let { lm.getDecoratedTop(it) } ?: 0) - listRv.paddingTop, scrubber.highlightIndex, stripPinned)
    }

    private fun showAgain(v: Shown) {
        if (!v.list) { if (listShown) hideList(false); return }
        if (!listShown) showList(false)
        listRv.stopScroll()
        if (v.position >= 0) (listRv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(v.position, v.offset)
        scrubber.highlightIndex = v.highlight; stripPinned = v.pinned
    }

    /** Where a double tap that begins at (x, y) would lock the screen now; null: nowhere. */
    private fun tapArea(x: Float, y: Float): DoubleTap.Area? {
        val s = settings
        if (!s.tapEmpty && !s.tapStrip && !s.tapEdge || LockService.instance == null || !ready || touchReader.isTouchExplorationEnabled) return null
        val home = plainHome()
        if (!home && (!listShown || mode != Mode.LIST || dot.overlayOpen || notifPanel.isOpen || agendaSheet.isOpen || choosingIcon || sheet?.isShowing == true || HomeDialogs.anyShowing)) return null
        if (statusHidden && y < statusHeight()) return if (home && s.tapEdge) DoubleTap.Area.EDGE else null
        if (dot.hits(x, y)) return null
        if (scrubber.visibility == View.VISIBLE && scrubber.hits(x - scrubber.left, y - scrubber.top)) return if (s.tapStrip) DoubleTap.Area.STRIP else null
        return if (home && s.tapEmpty && free(x, y)) DoubleTap.Area.EMPTY else null
    }

    /** Whether (x, y) on Home is a place where a tap does nothing: no row (over the whole width), nothing to tap, no widget, media controls, companion or message. */
    private fun free(x: Float, onScreen: Float): Boolean {
        if (companion?.covers(x, onScreen) == true) return false
        if (snack.visibility == View.VISIBLE && inside(snack, x, onScreen)) return false
        val y = onScreen - homeBody.translationY
        for (i in 0 until favs.childCount) favs.getChildAt(i).let { v ->
            val top = favs.top + favs.translationY + v.top + v.translationY
            if (v !== mediaSlot && v.height > 0 && y >= top && y < top + v.height) return false
        }
        for (i in 0 until homeBody.childCount) {
            val v = homeBody.getChildAt(i)
            if (taps(v, x - v.left - v.translationX, y - v.top - v.translationY)) return false
        }
        return true
    }
    private fun inside(v: View, x: Float, y: Float) = x >= v.left + v.translationX && x < v.right + v.translationX && y >= v.top + v.translationY && y < v.bottom + v.translationY

    private fun taps(v: View, x: Float, y: Float): Boolean {
        if (v.visibility != View.VISIBLE || v.alpha == 0f || x < 0 || y < 0 || x >= v.width || y >= v.height) return false
        if (v === mediaSlot || v is android.appwidget.AppWidgetHostView || v.isClickable && y >= topArea.tapsFrom(v)) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            val c = v.getChildAt(i)
            if (taps(c, x + v.scrollX - c.left - c.translationX, y + v.scrollY - c.top - c.translationY)) return true
        }
        return false
    }

    /** Watches one event for [doubleTap]; [after]: Home has had it already. */
    private fun watchTaps(ev: MotionEvent, after: Boolean) {
        val a = ev.actionMasked
        if (a == MotionEvent.ACTION_UP != after) return
        when (a) {
            MotionEvent.ACTION_DOWN -> {
                val area = tapArea(ev.x, ev.y)
                val still = favs.scrollState == RecyclerView.SCROLL_STATE_IDLE && listRv.scrollState == RecyclerView.SCROLL_STATE_IDLE
                doubleTap.down(ev.x, ev.y, ev.eventTime, area, still, if (listShown) 0L else homeSince)
                if (doubleTap.first) tapFrom = viewNow()
                DebugAids.log("WeirTap") { "down $area still=$still home=${ev.eventTime - homeSince} list=${listRv.scrollState} favorites=${favs.scrollState}" }
            }
            MotionEvent.ACTION_MOVE -> doubleTap.move(ev.x, ev.y)
            MotionEvent.ACTION_UP -> {
                val done = doubleTap.up(ev.eventTime, stripTapKey()) ?: return
                val from = tapFrom
                if (!lockScreen(ev.x, ev.y)) return
                root.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                DebugAids.log("WeirTap") { "locked by $done" }
                lockedFrom = from
            }
            else -> doubleTap.other()
        }
    }

    // ---- task 032: the animation before the lock

    /** From the gesture until Home is whole again. */
    private var lockPlayer: dev.cleanroom.launcher.lock.LockPlayer? = null

    /** Locks now, or after the chosen animation, which closes on (x, y). False: the access is missing. */
    private fun lockScreen(x: Float, y: Float): Boolean {
        if (settings.lockStyle.isEmpty() || LockService.instance == null) return LockService.lock(this)
        if (lockPlayer != null) return true
        val (style, ms) = dev.cleanroom.launcher.lock.LockAnimation.now(this, settings) ?: return LockService.lock(this)
        val p = lockPicture(style, ms, x, y)
        favs.stopScroll(); listRv.stopScroll()
        if (DebugAids.lockStop >= 0) { p.still(DebugAids.lockStop); return true }
        p.lock({ dev.cleanroom.launcher.lock.LockAnimation.request(this) }) {
            lockedFrom = null
            if (LockService.instance == null) dot.lockMissing() else toast(R.string.lock_failed)
        }
        return true
    }

    private fun lockPicture(style: dev.cleanroom.launcher.lock.LockStyle, ms: Long, x: Float, y: Float) = dev.cleanroom.launcher.lock.LockPlayer(window, root, style, ms, x, y).also {
        lockPlayer = it
        updateFront()
        it.onDark = { if (!inert) dev.cleanroom.launcher.lock.LockPlayer.darkBars(window) }
        it.onWhole = {
            lockPlayer = null
            if (!inert) { dev.cleanroom.launcher.theme.SurfaceKit.bars(window, ThemeManager.current); updateStatusBar() }
            updateFront()
        }
    }

    /** D3: for the settings' preview, closing on the dot button or the middle of the screen. */
    internal fun lockPicture(style: dev.cleanroom.launcher.lock.LockStyle, ms: Long) = lockFrom(null).let { (x, y) -> lockPicture(style, ms, x, y) }

    /** A: the place touched a moment ago ([at]), else the middle of the dot button, else of the screen. */
    private fun lockFrom(at: Pair<Float, Float>?): Pair<Float, Float> = at
        ?: dot.button.takeIf { it.visibility == View.VISIBLE && it.width > 0 }?.let { it.x + it.width / 2f to it.y + it.height / 2f } ?: (root.width / 2f to root.height / 2f)
    private var touchX = 0f; private var touchY = 0f; private var touchAt = 0L

    /** C: touches reach nothing until Home is whole, and a finger that is down then stays without effect until it lifts. */
    private var lockTouch = false
    private fun lockTakes(ev: MotionEvent): Boolean {
        if (lockPlayer == null && !lockTouch) return false
        val a = ev.actionMasked
        if (!lockTouch && a != MotionEvent.ACTION_DOWN) MotionEvent.obtain(ev).let { it.action = MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(it); it.recycle() }
        lockTouch = a != MotionEvent.ACTION_UP && a != MotionEvent.ACTION_CANCEL
        return true
    }

    @android.annotation.SuppressLint("RestrictedApi") // the platform's own method, which androidx has marked
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (lockPlayer != null && !(event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE)) return true
        return super.dispatchKeyEvent(event)
    }

    private fun stripTapKey(): Any? = if (doubleTap.on == DoubleTap.Area.STRIP) touchedItem else null

    /** Task 005 C1: opens the agenda sheet over the current view (Home or the app list). */
    private fun openAgenda() {
        notifPanel.close()
        agendaSheet.open()
        applyModalA11y()
    }

    /** What the agenda needs from Home (task 005 C). */
    private val agendaHost = object : dev.cleanroom.launcher.agenda.AgendaHost {
        override fun startFromHome(i: Intent, from: View?): Boolean = try {
            if (from != null) startActivity(i, ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.width.coerceAtLeast(1), from.height.coerceAtLeast(1)).toBundle())
            else startActivity(i)
            awayFromHome = true
            true
        } catch (e: Exception) { false }
        override fun openInCalendar(i: Intent, from: View?): Boolean {
            val (start, plan) = dev.cleanroom.launcher.agenda.CalendarStack.of(this@HomeActivity, i) ?: return startFromHome(i, from)
            DebugAids.log("WeirCal") { "start screen beneath, $plan" }
            if (plan == dev.cleanroom.launcher.agenda.CalendarStack.Plan.TOGETHER) return try {
                startActivities(arrayOf(start, i), from?.let { ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width.coerceAtLeast(1), it.height.coerceAtLeast(1)).toBundle() })
                awayFromHome = true
                true
            } catch (e: Exception) { startFromHome(i, from) }
            if (!startFromHome(start, from)) return startFromHome(i, from)
            calendarNext = i
            root.removeCallbacks(calendarLate); root.postDelayed(calendarLate, CALENDAR_WAIT_MS)
            return true
        }
        override fun message(res: Int) = toast(res)
        override fun requestCalendarPermission(onResult: (Boolean) -> Unit) =
            requestPermission(android.Manifest.permission.READ_CALENDAR) { ok -> app.agenda.permissionChanged(); onResult(ok) }
        // QA r15 part 3: the sheet lies over the dot button (which is under it anyway), so its list uses the button's band too
        // instead of leaving that band as empty sheet above the navigation bar.
        override fun bottomInset(): Int = bars.bottom
        override fun topInset(): Int = bars.top
        override fun messageOverApps(res: Int) = android.widget.Toast.makeText(applicationContext, res, android.widget.Toast.LENGTH_LONG).show()
        override fun onSheetClosed() = applyModalA11y()
    }

    /** Task 030 item 2: a day or an event that waits for the calendar's start screen to cover Home, so that it comes to stand on top of it. */
    private var calendarNext: Intent? = null
    private val calendarLate = Runnable { openCalendarNext("late") }
    private fun openCalendarNext(why: String) {
        val i = calendarNext ?: return
        calendarNext = null
        root.removeCallbacks(calendarLate)
        DebugAids.log("WeirCal") { "now the day or the event: $why" }
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
    }

    /** What the dot button needs from Home (spec 05). */
    private val dotHome = object : DotHome {
        override val context: Context get() = this@HomeActivity
        override fun entries() = entries
        override fun orderedEntries() = model.rows.filterIsInstance<AppRow>().map { it.entry }
        override fun launchApp(e: AppEntry, from: View) = launchEntry(e, from, false)
        override fun openSearch() = this@HomeActivity.openSearch()
        override fun openAgenda() = this@HomeActivity.openAgenda()
        override fun requestCalendarPermission(onResult: (Boolean) -> Unit) = agendaHost.requestCalendarPermission(onResult)
        override fun openAppListTop() {
            // QA r14 part 3: always the list's very top (it was seen opening at the extra section's end block after earlier use).
            openListAt(1)
            listRv.removeCallbacks(endFix)
            listRv.stopScroll()
            (listRv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(0, 0)
            listRv.post { if (listShown) (listRv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(0, 0) }
        }
        override fun expandShade() = this@HomeActivity.expandShade()
        override fun expandQuickSettings() = this@HomeActivity.openQuickSettings()
        override fun openSettings() = startActivity(Intents.settings(this@HomeActivity))
        override fun startExternal(i: Intent, from: View): Boolean = try {
            startActivity(i, ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.width.coerceAtLeast(1), from.height.coerceAtLeast(1)).toBundle())
            awayFromHome = true
            true
        } catch (e: Exception) { false }
        override fun markAway() { awayFromHome = true }
        override fun toast(res: Int) = this@HomeActivity.toast(res)
        override fun resetToHome() = this@HomeActivity.resetToHome(animate = false)
        override fun homeShowing() = ready && mode == Mode.HOME && !listShown && !reorderShown
        override fun currentView() = when {
            !ready || reorderShown || mode == Mode.SEARCH -> DotView.OTHER
            mode == Mode.LIST || listShown -> DotView.LIST
            else -> DotView.HOME
        }
        override fun lockScreen() = lockFrom((touchX to touchY).takeIf { android.os.SystemClock.uptimeMillis() - touchAt < 1000 }).let { (x, y) -> this@HomeActivity.lockScreen(x, y) }
        override fun openAccessibilitySettings() = launchSystem(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
        override fun openAppInfo() = launchSystem(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null)))
        private fun launchSystem(i: Intent) { try { startActivity(i); awayFromHome = true } catch (e: Exception) { toast(R.string.action_failed) } }
    }

    // ------------------------------------------------------------------ notifications (spec 06)

    private val keyguardLocked get() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** Notification times ("now", "5m", clock time) follow the minute, the clock, the time zone, the language and the 12/24-hour setting (task 004 T23). */
    private var timeListening = false
    private val registerTime = Runnable {
        if (timeListening || !startedLifecycle) return@Runnable
        timeListening = true
        registerReceiver(timeReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_LOCALE_CHANGED)
        }, Context.RECEIVER_NOT_EXPORTED)
        timeWatch.start(contentResolver)
        listOpener.start()
        refreshTimes() // anything that changed before the listeners were on
    }
    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = refreshTimes()
    }
    private val timeWatch = dev.cleanroom.launcher.ui.SettingWatch(android.provider.Settings.System.getUriFor(android.provider.Settings.System.TIME_12_24)) { refreshTimes() }

    private fun refreshTimes() {
        if (!::favs.isInitialized) return
        for (rv in listOf(favs, listRv)) for (i in 0 until rv.childCount) (rv.getChildAt(i) as? AppRowView)?.refreshTime()
        notifPanel.refreshTimes()
        scheduleTimes()
    }

    /**
     * Round 12: the rows and the panel change their time at the same instants, the minute boundaries of each
     * notification's own age (not on the system's free-running minute tick, which fell up to a minute behind the panel
     * opened later). One timer, set for the earliest change among everything on screen; the minute tick stays as a safety net.
     */
    private val timeTimer = Runnable { refreshTimes() }
    private fun scheduleTimes() {
        if (!::favs.isInitialized) return
        root.removeCallbacks(timeTimer)
        if (!startedLifecycle) return
        val now = System.currentTimeMillis()
        var next = notifPanel.nextTimeChange(now)
        for (rv in listOf(favs, listRv)) for (i in 0 until rv.childCount) (rv.getChildAt(i) as? AppRowView)?.let { next = minOf(next, it.nextTimeChange(now)) }
        if (next == Long.MAX_VALUE) return
        root.postDelayed(timeTimer, (next - now + 40).coerceAtLeast(200)) // a few ms past the boundary, never early
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = applyPreviews()
    }

    /** What a row shows: nothing while the feature is off, the keyguard is up, or the app is unavailable (06 §9.8, §10.2). */
    private fun previewFor(e: AppEntry, list: Boolean = false): RowPreview? {
        if (!settings.notificationsOn || e.dimmed) return null
        val info = previewMap[AppId(e.packageName, e.key.serial)] ?: return null
        // Favorites always use the sideways swipes and the full preview; the app list follows its two settings (003 B06.1, B06.2).
        return RowPreview(info, settings.hideNotificationText,
            indicatorOnly = list && settings.appListPreview == AppListPreview.INDICATOR,
            split = !list || settings.appListSwipes, masked = keyguardLocked)
    }

    /** Row height changes animate only while Home has been in front for a moment (06 §9.6: on return, one frame). */
    private var previewAnimOk = false
    private var previewAnimNow = false
    private val enableAnim = Runnable { previewAnimOk = true }
    private val keyguardPoll = Runnable { applyPreviews() }

    /**
     * The first published set of notifications of this process (cold start) and the end of the keyguard are not
     * "a preview arriving while the user looks": rows then appear at full height in one frame (QA r4, N1/N2).
     */
    private var lastKeyguard = false

    private fun applyPreviews() {
        if (!::favAdapter.isInitialized) return
        val kg = keyguardLocked
        // Rows grow smoothly whenever the user can see Home: a preview arriving late after a cold start, or the end of the
        // keyguard (r5: no plain-then-jump). Only a return from the background shows the current state in one frame (§9.6).
        val calm = (previewAnimOk && revealedOnce) || (lastKeyguard && !kg)
        lastKeyguard = kg
        topArea.agendaMasked = kg // task 011 C3: the agenda by the same rule and at the same time as the previews
        previewAnimNow = calm
        val changed = favAdapter.refreshPreviews()
        listAdapter.refreshPreviews()
        if (changed) layoutFavs(animate = calm)
        scheduleTimes()
        // While the platform still reports the keyguard (unlock animation), look again soon: the end of it must show
        // the previews at once even if no broadcast reaches us (06 §10.2).
        root.removeCallbacks(keyguardPoll)
        if (keyguardLocked && (settings.notificationsOn || (startedLifecycle && topArea.agendaShown))) root.postDelayed(keyguardPoll, 150)
    }

    /** Access revoked in system settings: the toggle turns off and held data goes (06 §1.6). */
    private fun verifyAccess() {
        if (inert) return
        val granted = NotificationAccess.isGranted(this)
        if (settings.notificationsOn && !granted && settingsLoaded) app.settings.update { it.copy(notificationsOn = false) }
        app.notifications.checkHealth(granted)
    }

    private fun updateHint() {
        if (!::notifHint.isInitialized || inert) return
        if (settingsLoaded && settings.notificationsOn && !app.settings.notifHintDone) app.settings.notifHintDone = true // data from before: on once = done
        val show = settingsLoaded && ready && !settings.notificationsOn && !app.settings.notifHintDone && !firstRunSession &&
            (mode == Mode.HOME || motion.leaving) && !listShown && !reorderShown
        val was = notifHint.visibility == View.VISIBLE
        notifHint.visibility = if (show) View.VISIBLE else View.GONE
        if (was != show) layoutFavs(animate = homeLayer.isShown)
    }

    private fun openPanel(e: AppEntry, v: View) {
        if (previewFor(e) == null) return
        val a = IntArray(2); val r = IntArray(2)
        v.getLocationInWindow(a); root.getLocationInWindow(r)
        val rect = Rect(a[0] - r[0], a[1] - r[1], a[0] - r[0] + v.width, a[1] - r[1] + v.height)
        notifPanel.show(AppId(e.packageName, e.key.serial), e.label, rect)
        root.post { scheduleTimes() }
        applyModalA11y() // Home behind the panel is hidden from screen readers at once, not on the next layout pass
    }

    /** Task 010 D5: Home is in front: the weekly check for icon pack updates (its conditions are in the installer). */
    private val packCheck = Runnable { dev.cleanroom.launcher.ui.QuickMemory.of(this) /* drops what earlier versions stored */; if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) app.packInstaller?.onHomeResumed() }

    override fun onPause() {
        super.onPause()
        root.swipe?.giveUp()
        quickWay?.paused()
        resumedNow = false
        updateFront()
    }

    override fun onResume() {
        super.onResume()
        resumedNow = true
        lockPlayer?.returned()
        openCalendarNext("the start screen went away by itself")
        updateFront()
        topArea.refreshClock() // 12/24-hour or locale may have changed while away
        settle()
        verifyAccess()
        applyPreviews()
        root.removeCallbacks(enableAnim); root.postDelayed(enableAnim, 400)
        updateHint()
        if (inert) return
        if (app.takeDotMenuAsk()) openDotMenu() // settings asked for it, and Home was made anew or came without an intent
        if (mode == Mode.SEARCH) searchCtl.onResume() // permission or settings may have changed meanwhile
        root.removeCallbacks(packCheck); root.postDelayed(packCheck, 2500) // well after Home's first frames
        if (root.picturing && revealedOnce && !firstFrame.isCompleted) layOutAhead()
    }

    /**
     * A view that asked for a layout during the pass just done: outside a window nobody passes that on, so its parents are marked here.
     * Whether there was one.
     */
    private fun askAgain(v: View): Boolean {
        if (v.visibility == View.GONE) return false
        var any = v.isLayoutRequested
        if (v is ViewGroup) for (i in 0 until v.childCount) if (askAgain(v.getChildAt(i))) any = true
        if (any) v.forceLayout()
        return any
    }

    /**
     * Task 011 A1: where the first frame is a picture, Home is laid out and drawn into it before its window exists, with the size and the
     * bars the platform names already: the GPU is being connected meanwhile, and the main thread would only wait for it afterward.
     */
    private fun layOutAhead() {
        if (Build.VERSION.SDK_INT < 30) return
        val m = windowManager.currentWindowMetrics
        ViewCompat.dispatchApplyWindowInsets(root, WindowInsetsCompat.toWindowInsetsCompat(m.windowInsets))
        val w = m.bounds.width(); val h = m.bounds.height()
        for (i in 0 until 6) {
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, w, h)
            syncStack()
            if (!askAgain(root)) break
        }
        updateScrim(); placeMediaSlot(); placeWeatherTarget()
        root.takePicture()
        picturedBars = bars
        Perf.once("pictureDrawn")
    }
    private var picturedBars: Insets? = null

    // ------------------------------------------------------------------ task 025 F3: what stands behind the settings

    /** What the picture shows. */
    internal enum class Scene { HOME, LIST, LIST_END, STRIP, STRIP_LINE, SEARCH, NOTICE, NOTICE_LIST }
    private var scene = Scene.HOME
    /** Sample notifications in place of the real ones, while they are asked for. */
    private var samples: dev.cleanroom.launcher.preview.Samples.Notice? = null
    /** The picture is on the screen. */
    internal var seen = false
        set(v) { if (field == v) return; field = v; updateFront(); if (v) { topArea.refreshClock(); applyPreviews() } }
    /** It was built for another size of text and icons. */
    internal var outdated = false
        private set
    /** It shows Home as it will stay: nothing it needs is still being read or drawn. */
    internal val settled get() = ready && revealed && entriesLoaded && favIconsSettled() && root.width > 0
    /** What the first favorites look like, to see whether a change of icons can be seen. */
    internal fun iconsShown(): List<Any?> = visibleFavs.map { app.icons.cached(it) }
    /** A look that isn't stored yet: a finger is choosing a color (028 C). */
    internal fun wear(t: dev.cleanroom.launcher.theme.Theme) { if (inert && ::root.isInitialized) applyTheme(t) }
    /** Task 025 G4: as it will look in [t] over a wallpaper with the colors [c]; [t] null: as it is. */
    internal fun over(t: dev.cleanroom.launcher.theme.Theme?, c: dev.cleanroom.launcher.theme.WallpaperTones?) {
        if (!inert || !::root.isInitialized) return
        parallax.covered = t != null
        applyTheme(t ?: ThemeManager.current)
        lieOver(if (t != null) c else app.themes.colors.value)
    }
    internal val hasFavorites get() = visibleFavs.isNotEmpty()
    internal val mediaShown get() = mediaReserve > 0
    private val drawIcons: () -> Unit = { redrawIcons() }
    private fun redrawIcons() { for (rv in listOf(favs, listRv, searchPanel.results)) for (i in 0 until rv.childCount) rv.getChildAt(i).invalidate() }

    internal fun stand(s: Scene, notice: dev.cleanroom.launcher.preview.Samples.Notice? = null) {
        val list = s != Scene.HOME && s != Scene.SEARCH && s != Scene.NOTICE
        scrubber.letGo(); scrubbing = false
        if (spotActive) endSpotlight()
        if (mode == Mode.SEARCH && s != Scene.SEARCH) { mode = Mode.HOME; searchCtl.endSample(); searchPanel.visibility = View.GONE }
        if (!list) hideList(false) else if (!listShown) showList(false)
        scene = s
        samples = notice
        if (notice != null) previewMap = notice.previews(settings.groupPreview, settings.showCallProgress, if (list) listOfNotNull(firstOfList()) else visibleFavs.take(1)) else previewMap = app.notifications.previews.value
        applyPreviews()
        homeLayer.alpha = if (list) 0f else 1f; scrubber.alpha = 1f
        when (s) {
            Scene.LIST, Scene.NOTICE_LIST -> { listRv.stopScroll(); (listRv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(0, 0); scrubber.highlightIndex = 1 }
            Scene.LIST_END -> { listRv.stopScroll(); scrollListTo(scrubber.items.size - 1, jump = true); scrubber.highlightIndex = scrubber.items.size - 1 }
            Scene.STRIP, Scene.STRIP_LINE -> hold(s == Scene.STRIP_LINE)
            Scene.SEARCH -> {
                mode = Mode.SEARCH
                searchPanel.applyInsets(bars.left, bars.right, bars.top, bars.bottom, bars.bottom)
                searchPanel.enter(0f); searchPanel.alpha = 1f; searchPanel.visibility = View.VISIBLE
                searchCtl.showSample()
                updateScrubberVisibility()
            }
            else -> { favs.stopScroll(); favs.scrollToPosition(0) }
        }
        updateScrubberVisibility(); refreshDot()
        if (pendingHome && !homeCovered()) flushPending.run()
        parallaxList()
    }
    private fun restand() { if (!isDestroyed && ready) stand(scene, samples) }
    private fun firstOfList() = model.rows.firstNotNullOfOrNull { (it as? AppRow)?.entry }

    /** Where the control in front begins (px in the window), while the strip is held for it: the letters it changes stay above. 0: nothing in front. */
    internal var coveredFrom = 0

    /**
     * The strip as under a finger at mid-height, at the bulge's limit or on the letters' line. Where a control would lie over the letter (the strip
     * reaches farther down without the dot button in its corner), the finger is higher (QA r42 part A, F1).
     */
    private fun hold(onLine: Boolean) {
        val items = scrubber.items
        val at = IntArray(2).also(scrubber::getLocationInWindow)
        val i = dev.cleanroom.launcher.ui.StripGeometry.clearItem(items.size, if (coveredFrom > 0) (coveredFrom - at[1]).toFloat() else Float.MAX_VALUE, scrubber::stillFoot)
        scrubbing = true; refreshDot()
        spotActive = settings.scrubOnlySection
        touchedItem = items.getOrNull(i)
        if (entriesLoaded && i > 0) scrollListTo(i, jump = true)
        scrubber.highlightIndex = i
        scrubber.showStill(i, onLine, mark = onLine)
    }

    /** Movement shows itself once (F3). */
    internal fun moveOnce(what: String) {
        when (what) {
            "parallax_scroll" -> { listRv.smoothScrollBy(0, dpi(220f)); listRv.postDelayed({ if (listShown) listRv.smoothScrollBy(0, -dpi(220f)) }, 700) }
            "springy_ends" -> { listRv.scrollToPosition(0); listRv.post { listRv.stretch.show(dp(72f)) } }
            "companion_animate" -> root.postDelayed({ companion?.playOnce() }, 200)
        }
    }

    // ------------------------------------------------------------------ default home prompt


    private fun isDefaultHome() = Intents.isHomeApp(this)

    /** A single, dismissible offer to become the default home app (first launch only). */
    private fun maybePromptHome() {
        if (inert || app.settings.homePromptShown) return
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
            .let { dev.cleanroom.launcher.ui.HomeDialogs.showThemed(it) }
    }

    /** After the first-run dialog closes, the dismiss tap must not reach Home (feedback 001, first run). */
    private var ignoreTouchUntil = 0L

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (lockTakes(ev)) return true
        touchX = ev.x; touchY = ev.y; touchAt = ev.eventTime
        app.themes.onTouch(ev)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) parallax.touched()
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && ev.eventTime < ignoreTouchUntil) return true
        // Task 012 H: while the status bar is hidden, a touch that starts where it would be stays the system's (it brings the bar back), as when the bar is shown.
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) edgeTouch = statusHidden && ev.y < statusHeight()
        watchTaps(ev, after = false)
        val taken = if (edgeTouch) true else { companion?.anyTouch(ev); super.dispatchTouchEvent(ev) }
        watchTaps(ev, after = true)
        return taken
    }

    private var edgeTouch = false
    private fun statusHeight(): Int = androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())?.top ?: 0

    private class Restore(val search: String?, val stripIndex: Int)

    private companion object {
        private var turns = 0
        private var homeWasBuilt = false // in this process
        /** The space every row leaves free at its end. */
        const val ROW_END_DP = 12f
        /** Task 012 H: extra room between a clock above the favorites and the first favorite. */
        const val BELOW_CLOCK_DP = 8f
        /** About as high as the media controls, before they have shown once. */
        const val MEDIA_DP = 96f
        /** A HOME intent this soon after the settings screen finished itself is its return, not a Home press. */
        const val SETTINGS_RETURN_MS = 1500L
        /** The pull down at the list's top: a release within this time counts as a flick (DECISIONS, app list). */
        const val PULL_FLICK_MS = 300L
        const val STATE_SEARCH = "search_query"
        /** Drawn, but not seen; and nearly all there. */
        const val UNSEEN = 0.004f
        const val ALL_BUT = 0.996f
        /** A HOME intent this soon after a pull was taken back belongs to the press that did it. */
        const val GAVE_UP_MS = 700L
        const val REVEAL_GRACE_MS = 600L
        /** The longest wait for favorites' icons that are being drawn anew. */
        const val ICON_GRACE_MS = 2500L
        /** A lower navigation bar counts once it has stayed this long. */
        const val LOWER_BAR_MS = 500L
        /** Task 018 B6: the companion is built this long after Home is revealed. */
        const val COMPANION_DELAY_MS = 180L
        /** The notification hint is a single row from this width on, at the usual font size. */
        const val HINT_ONE_ROW_DP = 240f
        /** Task 030 item 2: the longest wait for a calendar's start screen that doesn't cover Home. */
        const val CALENDAR_WAIT_MS = 3000L
        /** Answer 007 §3: the brief fade-in of the strip (and the hint) when the app list becomes known after a fresh install. */
        const val STRIP_FADE_MS = 220L
        /** Answer 007 §1: the low placement's bottom edge as a fraction of the full screen height. */
        const val LOW_BOTTOM_FRACTION = dev.cleanroom.launcher.ui.HomeRows.LOW_BOTTOM
        const val REVEAL_FADE_MS = 150L
        const val HOME_BACK_DELAY_MS = 160L
        var pendingRestore: Restore? = null
    }

}
