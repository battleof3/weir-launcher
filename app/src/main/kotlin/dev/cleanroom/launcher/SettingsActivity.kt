package dev.cleanroom.launcher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.cleanroom.launcher.data.DotPosition
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.SettingsStore
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.preview.LivePreview
import dev.cleanroom.launcher.preview.Samples
import dev.cleanroom.launcher.settings.ExpandBox
import dev.cleanroom.launcher.settings.PanelScope
import dev.cleanroom.launcher.settings.SettingsCategory
import dev.cleanroom.launcher.settings.SettingsContext
import dev.cleanroom.launcher.settings.SettingsPages
import dev.cleanroom.launcher.settings.SettingsScroll
import dev.cleanroom.launcher.settings.SettingsHit
import dev.cleanroom.launcher.settings.SettingsIndex
import dev.cleanroom.launcher.settings.SettingsPage
import dev.cleanroom.launcher.settings.SettingsTable
import dev.cleanroom.launcher.settings.SettingsViews
import dev.cleanroom.launcher.settings.SettingItem
import dev.cleanroom.launcher.settings.Shown
import dev.cleanroom.launcher.settings.expands
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.TopWidgets
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.syncLayoutDirection
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * The launcher's settings (task 007 A): a first screen of categories with live summaries and a search of the settings, and one
 * screen per category with sections. What each category holds is described in `settings/SettingsPages`; this activity shows
 * it, follows the theme live and owns the permission requests and system flows the rows start. Changes are applied by the home
 * screen as soon as it sees them.
 *
 * Task 012 C: values, free values and explanations open in place below their row ([expand]), one at a time, never as a dialog. The
 * rows are updated one by one ([syncCategory]), so an open section keeps its state (typed text, a slider under the finger) while
 * settings change. Task 012 D: settings are a task of their own in the recent apps, which removes itself on Back.
 */
class SettingsActivity : ComponentActivity() {
    private lateinit var store: SettingsStore
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var scroll: SettingsScroll
    private lateinit var messageBar: dev.cleanroom.launcher.ui.MessageText
    private lateinit var views: SettingsViews
    /** Task 025 F: the page turns transparent over Home while a setting changes. */
    internal lateinit var live: LivePreview
        private set
    private var renderedTheme: Theme? = null

    /** The open category; null on the first screen. */
    private var category: SettingsCategory? = null
    private var query = ""
    private var firstScrollY = 0
    /** The first screen's search results or category list, rebuilt without touching the field above it. */
    private var listBox: LinearLayout? = null
    private var searchField: android.widget.EditText? = null
    private var pendingTarget: String? = null
    private var pendingExpand = false
    /** What the search looks in, until a setting changes (task 025 C). */
    private var index: SettingsIndex? = null

    /** Task 025 B1: what is shown. */
    private val advanced get() = store.advanced.value
    /** C3: rows that Simple leaves out but that a result or a link shows on the open page, until it is left. */
    private val extra = LinkedHashSet<String>()

    /** A card on the open page: its heading and the surface with its rows. */
    private class Card(val heading: View, val box: LinearLayout)
    private val cards = HashMap<String, Card>()
    /** The row last touched; when rows come or go it stays where it is on the screen (B3). */
    private var touched: String? = null

    /** One setting on the open category's screen: its row and the section below it. */
    private inner class Slot(var item: SettingItem) {
        val box = ExpandBox(this@SettingsActivity)
        val view = LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.VERTICAL }
        lateinit var row: View
        var sig = ""
        var bodySig = ""
        /** What the row says when it doesn't say that it is being prepared. */
        var value: CharSequence? = null
        init { view.addView(box, LinearLayout.LayoutParams(-1, -2)) }
    }
    private val slots = LinkedHashMap<String, Slot>()
    private var shownCategory: SettingsCategory? = null

    /** The row whose section is open (task 012 C); at most one. */
    private var openId: String? = null
    private var openScope: PanelScope? = null
    private val closing = HashSet<String>()

    /** Set while the user is in the system's notification-access screen after turning the feature on (06 §1). */
    private var awaitingAccess = false

    private var permissionCallback: ((Boolean) -> Unit)? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permissionCallback?.let { permissionCallback = null; it(ok) }
        render()
        asked?.let { asked = null; if (ok) onGranted(it) }
    }

    /** Always on: also on the first screen, where Back must remove the task from the recent apps (task 012 D). */
    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() { goBack() }
    }

    /** What the pages need from this screen (A2). */
    private val ctx = object : SettingsContext {
        override val activity get() = this@SettingsActivity
        override val settings get() = store.current()
        override val store get() = this@SettingsActivity.store
        override fun render() = this@SettingsActivity.render()
        override fun full(id: String) = advanced || id in extra
        override val accentOffer = dev.cleanroom.launcher.theme.AccentOffer.Memory()
        override val picker = dev.cleanroom.launcher.settings.PickerState()
        override fun previewAccent(color: Int?, shown: (Int) -> Unit) = preview.ask(color, shown)
        override fun previewLock() = this@SettingsActivity.previewLock()
        override fun picking(picker: View) {
            val slot = slots["accent"] ?: return
            present(slot, "accent", { picker.takeIf { it.isAttachedToWindow } }, true, null, null, isRow = false, spotOf(slot.view), around = dpi(12f))
        }
        override fun lower(id: String): Boolean {
            val slot = slots[id] ?: return false
            val to = lowPlace(slot, foot = true) ?: return false
            val from = scroll.place
            val long = scroll.length - slot.box.height + slot.box.fullHeight
            if (!dev.cleanroom.launcher.ui.Motion.enabled(this@SettingsActivity)) scroll.placeAt(to, long)
            else android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = dev.cleanroom.launcher.ui.Motion.ROW; interpolator = dev.cleanroom.launcher.ui.Motion.decel
                addUpdateListener { if (openId == id) scroll.placeAt(from + ((to - from) * (it.animatedValue as Float)).toInt(), long) }
                start()
            }
            return true
        }
        override fun requestPermission(permission: String, onResult: (Boolean) -> Unit) {
            permissionCallback = onResult
            asked = using
            this@SettingsActivity.permission.launch(permission)
        }
        override fun open(category: SettingsCategory, target: String?) = openCategory(category, target)
        override fun message(res: Int) = showMessage(res)
        override fun expand(id: String?) = this@SettingsActivity.expand(if (id != null && id == openId && slots[id]?.item is SettingItem.Toggle) null else id)
        override fun expanded(id: String) = id == openId || id in closing
        override fun chooseTopContent(c: TopContent) = this@SettingsActivity.chooseTopContent(c)
        override val pickingWidget get() = this@SettingsActivity.pickingWidget
        override fun pickWidget() { this@SettingsActivity.pickingWidget = true; this@SettingsActivity.render() }
        override fun widgetList(p: PanelScope) = this@SettingsActivity.widgetList(p)
        override fun openNotificationAccess(turnOn: Boolean) {
            awaitingAccess = turnOn // the media row needs access only; it does not turn the notifications switch on
            NotificationAccess.openAccessScreen(this@SettingsActivity, checkListener = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = (application as LauncherApp).settings
        DebugAids.settingsOpened(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val t = ThemeManager.current
        renderedTheme = t
        views = newViews(t)
        ThemeKit.applyWindow(this, t)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = SettingsScroll(this).apply {
            addView(content)
            defaultFocusHighlightEnabled = false // after a key press the list itself may hold the focus: the mark would gray the whole screen (QA r22 p1)
        }
        messageBar = views.messageBar()
        root = FrameLayout(this).apply {
            addView(scroll, FrameLayout.LayoutParams(-1, -1))
            addView(messageBar, views.messageParams())
        }
        live = LivePreview(this, root, scroll) { ThemeManager.current }
        live.ground(t)
        dev.cleanroom.launcher.ui.roomForMessage(content) { messageBar }
        setContentView(live.stage)
        syncLayoutDirection(resources.configuration)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        onBackPressedDispatcher.addCallback(this, backCallback)

        if (savedInstanceState != null) { // the same screen, position and open section, also after the process was ended (task 012 D)
            category = SettingsCategory.byKey(savedInstanceState.getString(STATE_CATEGORY))
            query = savedInstanceState.getString(STATE_QUERY).orEmpty()
            openId = savedInstanceState.getString(STATE_OPEN)
            firstScrollY = savedInstanceState.getInt(STATE_FIRST_Y)
            savedInstanceState.getStringArrayList(STATE_EXTRA)?.let { extra.addAll(it) }
            awaitingAccess = savedInstanceState.getBoolean(STATE_AWAITING)
            ctx.accentOffer.restore(savedInstanceState.getStringArrayList(STATE_ACCENTS))
            ctx.picker.restore(savedInstanceState.getBundle(STATE_PICKER))
            (application as LauncherApp).report.restore(savedInstanceState)
            val y = savedInstanceState.getInt(STATE_Y)
            scroll.post { scroll.scrollTo(0, y) }
        } else takeIntent(intent)
        render()

        // B2: the open screen re-renders at once when the theme changes; A1: summaries and rows follow the settings.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { (application as LauncherApp).themes.theme.drop(1).collect { render() } }
                launch { store.state.filterNotNull().drop(1).collect { render() } }
                launch { store.advanced.drop(1).collect { render() } }
                launch { (application as LauncherApp).themes.colors.drop(1).collect { render() } } // task 014 D3: an open accent section shows the new swatches
                // Task 010 B1/B4/D5: icon messages show when settings are opened; the loss of the pack also at once while they are open.
                launch { showIconNotices(opening = true); (application as LauncherApp).iconPacks.notices.collect { if (it.isNotEmpty()) showIconNotices(opening = false) } }
                launch { (application as LauncherApp).crashes.state.drop(1).collect { if (category == SettingsCategory.ABOUT) render() } } // task 035
                launch { (application as LauncherApp).iconPacks.packagesTick.drop(1).collect { render() } }
                launch { (application as LauncherApp).iconPacks.style.drop(1).collect { render() } }
            }
        }
    }

    /** Task 014 D3: the cross-fade after a wallpaper change. */
    private val lookFade by lazy { dev.cleanroom.launcher.theme.LookFade(window, root, seeThrough = false) }
    override fun onStart() { super.onStart(); lookFade.register() }
    override fun onStop() { super.onStop(); lookFade.unregister(); live.onStop() }
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) closingTouch = endClosing()
        if (closingTouch) return true
        (application as LauncherApp).themes.onTouch(ev); return if (live.onTouch(ev)) true else super.dispatchTouchEvent(ev) }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_CATEGORY, category?.key)
        outState.putString(STATE_QUERY, query)
        outState.putString(STATE_OPEN, openId)
        outState.putInt(STATE_Y, scroll.scrollY)
        outState.putInt(STATE_FIRST_Y, firstScrollY)
        outState.putBoolean(STATE_AWAITING, awaitingAccess)
        outState.putStringArrayList(STATE_EXTRA, ArrayList(extra))
        outState.putStringArrayList(STATE_ACCENTS, ctx.accentOffer.save())
        outState.putBundle(STATE_PICKER, ctx.picker.save())
        (application as LauncherApp).report.save(outState)
    }

    /** Settings were opened again while their task exists: it came to the front, now to the requested place (task 012 D). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openId = null; closing.clear(); extra.clear(); shownCategory = null; pendingTarget = null; query = ""; listBox = null; firstScrollY = 0
        ctx.accentOffer.clear()
        ctx.picker.clear()
        scroll.noRoom()
        takeIntent(intent)
        render()
        scroll.scrollTo(0, 0)
    }

    private fun takeIntent(intent: Intent) {
        category = SettingsCategory.byKey(intent.getStringExtra(Intents.EXTRA_CATEGORY))
        val target = intent.getStringExtra(Intents.EXTRA_TARGET)
        // The page a setting is on now, also for a link that an earlier build wrote (task 025 A6).
        val place = target?.let(SettingsTable::place)
        if (place != null) { category = place.page; showRow(place.row) }
        pendingTarget = place?.row ?: target
        pendingExpand = intent.getBooleanExtra(Intents.EXTRA_EXPAND, false)
        if (intent.getBooleanExtra(Intents.EXTRA_NOTIF_FLOW, false)) {
            category = SettingsCategory.NOTIFICATIONS
            if (NotificationAccess.isGranted(this)) store.update { it.copy(notificationsOn = true) } else openId = "notif" // the explanation, below its switch
        }
        intent.removeExtra(Intents.EXTRA_CATEGORY); intent.removeExtra(Intents.EXTRA_TARGET); intent.removeExtra(Intents.EXTRA_EXPAND); intent.removeExtra(Intents.EXTRA_NOTIF_FLOW)
    }

    override fun onPause() {
        super.onPause()
        endClosing()
        live.onPause()
        if (isFinishing) (application as LauncherApp).settingsFinishedAt = android.os.SystemClock.uptimeMillis()
    }

    override fun onResume() {
        super.onResume()
        live.onResume()
        if (awaitingAccess) { // back from the system screen: on if access was granted, otherwise nothing more happens
            awaitingAccess = false
            if (NotificationAccess.isGranted(this)) { store.update { it.copy(notificationsOn = true) }; onGranted("notif") }
        } else if (store.current().notificationsOn && !NotificationAccess.isGranted(this)) {
            store.update { it.copy(notificationsOn = false) } // access was revoked in system settings (06 §1.6)
        }
        render()
        lookForOwnAnimation()
        if (category != null) live.prepare()
    }

    // ------------------------------------------------------------------ navigation

    /** Back: an open section closes first; a category returns to the first screen; there a search is cleared; then settings is left. */
    private fun goBack() {
        when {
            endClosing() -> Unit
            live.back() -> Unit // task 025 F2: only the page comes back
            openId != null -> if (openScope?.back?.invoke() != true) expand(null)
            category != null -> leaveCategory()
            query.isNotEmpty() -> searchField?.setText("")
            else -> finishAndRemoveTask() // the platform would keep the entry in the recent apps (task 012 D)
        }
    }

    private fun leaveCategory() {
        scroll.noRoom()
        category = null; pendingTarget = null; openId = null; touched = null; closing.clear(); extra.clear()
        ctx.picker.clear()
        live.leave()
        render(); scroll.post { scroll.scrollTo(0, firstScrollY) }
    }

    /** The arrow at the top leaves the screen at once, whatever is open. */
    private fun goUp() { if (category != null) leaveCategory() else { query = ""; goBack() } }

    private fun openCategory(c: SettingsCategory, target: String?, expand: Boolean = false) {
        if (category == null) firstScrollY = scroll.scrollY
        val place = target?.let(SettingsTable::place)
        category = place?.page ?: c
        openId = null; touched = null; closing.clear(); extra.clear(); shownCategory = null
        ctx.picker.clear()
        pendingTarget = place?.row ?: target; pendingExpand = expand
        pendingTarget?.let(::showRow)
        scroll.noRoom()
        scroll.scrollTo(0, 0)
        render()
    }

    /** C3: row [id] shows until the page is left, in its full form, if Simple would leave it out. */
    private fun showRow(id: String) { if (!advanced) extra += id }

    /** Task 025 B1/B2: the other mode, on the page that is open, at the same place. */
    private fun setMode(on: Boolean) {
        if (on == advanced) return
        touched = null
        extra.clear()
        if (openId != null) expand(null)
        store.setAdvanced(on)
        render()
    }

    // ------------------------------------------------------------------ rendering

    private fun render() {
        val t = ThemeManager.current
        var keep: Any? = null // task 014: a change of variant keeps the keyboard or screen reader on its control
        val before = renderedTheme
        if (t !== before && before != null && openId == "accent" && onlyAccent(before, t)) accentInPlace(t)
        else if (t !== renderedTheme) {
            keep = focusedKeepTag(root)
            renderedTheme = t
            views = newViews(t)
            ThemeKit.applyWindow(this, t)
            live.ground(t)
            root.removeView(messageBar)
            messageBar = views.messageBar().also { root.addView(it, views.messageParams()) }
            listBox = null; shownCategory = null // built again in the new look
        }
        val c = category
        index = null
        if (c == SettingsCategory.ABOUT && shownCategory != c) (application as LauncherApp).crashes.look() // task 035 D: only now
        if (c == null) renderFirst() else syncCategory(c)
        openScope?.takeIf { openId != null }?.changed?.invoke()
        keep?.let { tag -> focus { root.findViewWithTag(tag) } }
    }

    /** Task 028: whether two looks differ in their accent alone. */
    private fun onlyAccent(a: Theme, b: Theme) = a.id == b.id && a.dark == b.dark &&
        a.colors.background == b.colors.background && a.colors.textPrimary == b.colors.textPrimary && a.colors.surface == b.colors.surface

    /**
     * Task 028: a picked color changes the accent while its picker is in use, so the page is not built again: what is drawn in
     * the accent takes the new one where it stands. Rows built later come from [views] of the new look.
     */
    private fun accentInPlace(t: Theme) {
        renderedTheme = t
        views = newViews(t)
        views.follow(content)
    }

    /**
     * Task 028: the look of the color under a dragging finger, worked out off the main thread, the latest one first, and put
     * on the page only: nothing is stored, and Home has the color when it is.
     */
    private inner class AccentPreview {
        private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
        private var wanted: Int? = null
        private var shown: (Int) -> Unit = {}
        private var busy = false

        fun ask(color: Int?, then: (Int) -> Unit) {
            wanted = color; shown = then
            if (color != null && !busy) next(color)
        }

        private fun next(color: Int) {
            val themes = (application as LauncherApp).themes
            val now = themes.shown()
            // The theme uses no accent: the color shows as it is.
            if (now.spec.accentRule != dev.cleanroom.launcher.theme.AccentRule.FOLLOWS) { shown(color); return }
            val wallpaper = themes.colors.value
            busy = true
            worker.execute {
                val t = themes.picking(now.spec, now.dark, color, wallpaper)
                runOnUiThread {
                    busy = false
                    if (wanted == null || isDestroyed) return@runOnUiThread
                    if (openId == "accent") { accentInPlace(t); live.wear(t) }
                    shown(t.colors.accent)
                    wanted?.takeIf { it != color }?.let(::next)
                }
            }
        }

        fun close() { worker.shutdown() }
    }
    private val preview = AccentPreview()

    override fun onDestroy() { if (isFinishing) (application as LauncherApp).report.clear(); preview.close(); super.onDestroy() }

    // ------------------------------------------------------------------ the live preview (task 025 F)

    /** The part whose control is changing something right now, and the one that asked for a permission meanwhile. */
    private var using: String? = null
    private var asked: String? = null

    /** Everything a page can change, wherever it is stored. */
    private fun stored(): List<Any?> = (application as LauncherApp).let { listOf(store.current(), it.iconPacks.settings.current, it.dot.icon.value) }

    /**
     * A control of the page changes something ([change]). Where that can be seen on Home, the page turns transparent and [then] runs once it
     * can't be seen; else at once.
     */
    private fun use(v: View?, part: String?, slider: Boolean, then: (() -> Unit)?, change: () -> Unit) {
        val slot = v?.let { x -> slots.values.firstOrNull { it.view === x || within(x, it.view) } } ?: slots[part]
        val id = part ?: slot?.item?.id
        val before = stored()
        val icons = live.home?.iconsShown()
        val at = slot?.let { spotOf(it.view) } ?: 0
        val own = v != null && v === slot?.row
        val outer = using
        using = id
        try { change() } finally { using = outer }
        if (slot == null || id == null || before == stored() || asked != null || awaitingAccess) { then?.invoke(); return }
        val slotId = slot.item.id
        // The control where it is now: its row may have been built again with the new value.
        val control: () -> View? = {
            val s = slots[slotId]
            if (s == null) null
            else if (v != null && v.isAttachedToWindow && within(v, s.view)) v
            else if (own || v != null && id == slotId && openId != slotId) s.row
            else (v?.tag as? String)?.let { s.box.findViewWithTag<View>(it) } ?: s.box.findViewWithTag<View>(SettingsViews.CURRENT)?.let(::line)
        }
        present(slot, id, control, slider, then, icons, isRow = own, at)
    }

    private fun within(x: View, box: View): Boolean { var p: View? = x; while (p != null) { if (p === box) return true; p = p.parent as? View }; return false }
    /** The line of buttons or circles that [v] belongs to. */
    private fun line(v: View): View = if (v is dev.cleanroom.launcher.settings.Swatch || v is dev.cleanroom.launcher.settings.CustomCircle || v.parent is dev.cleanroom.launcher.settings.WrapRow) v.parent as View else v

    /** An access or a place came first (F3): its setting shows itself now, if the user is still on its page. */
    private fun onGranted(id: String) {
        val row = SettingsTable.place(id)?.row ?: id
        root.post { slots[row]?.let { s -> present(s, id, { slots[row]?.let { x -> x.box.findViewWithTag<View>(id) ?: x.row } }, false, null, null, isRow = true, spotOf(s.view)) } }
    }

    private fun present(slot: Slot, id: String, control: () -> View?, slider: Boolean, then: (() -> Unit)?, icons: List<Any?>?, isRow: Boolean, at: Int, around: Int = 0) {
        val slotId = slot.item.id
        val s = store.current()
        val app = application as LauncherApp
        val moving = dev.cleanroom.launcher.ui.Motion.enabled(this)
        val behind = SettingsTable.behind(id)
        val samples = if (behind.startsWith("Notice")) Samples.Notice(this, progress = id == "notif_call") else null
        val scene = when (behind) {
            "Home" -> HomeActivity.Scene.HOME
            "List" -> if (id == "recent_apps") HomeActivity.Scene.LIST_END else HomeActivity.Scene.LIST
            "Strip" -> if (id == "letter_distance") HomeActivity.Scene.STRIP_LINE else HomeActivity.Scene.STRIP
            "Search" -> HomeActivity.Scene.SEARCH
            "Notice, Home" -> HomeActivity.Scene.NOTICE
            "Notice, list" -> HomeActivity.Scene.NOTICE_LIST
            else -> { then?.invoke(); return }
        }
        if (id in dev.cleanroom.launcher.settings.LockAnimationSettings.ROWS) { // 032 D3
            if (!moving || s.lockStyle.isEmpty()) { then?.invoke(); return }
            live.changed(LivePreview.Use(key = id, scene = scene, control = control, caption = item(slot, control, isRow), anchor = { slots[slotId]?.view }, at = at, slider = slider,
                lock = ::closes, hold = if (slider && !live.byFinger) 600 else 0, then = then))
            return
        }
        // F6 and F3: a movement with nothing that moves, or a value that Home can't show now.
        val motion = id in MOVEMENTS
        val hasClock = s.topContent.hasClock
        if (motion && !moving || id == "accent" && !dev.cleanroom.launcher.settings.ThemeSettings.accentWorks(s) ||
            (id == "weather_unit" || id == "weather_show") && (!hasClock || id == "weather_unit" && app.weather.display.value == null)) { then?.invoke(); return }
        val once = if (!motion) null else when (id) {
            "parallax_scroll" -> id.takeIf { app.themes.shown(s).spec.modeKey in s.parallaxThemes }
            "springy_ends" -> id.takeIf { s.springyEnds }
            "companion_animate" -> id.takeIf { s.companionAnimate }
            else -> null
        }
        val media = live.home?.mediaShown
        val picture = id in PICTURES
        val item = slot.item
        val head: () -> View? = {
            val r = slots[slotId]?.row; val c = control()
            // The setting's own row right above its buttons or its slider belongs to them.
            if (isRow || r == null || c == null || c === r || behind == "Strip" || slotId == "accent" || !(slider || c is dev.cleanroom.launcher.settings.WrapRow)) null
            else if (gap(r, c) in 0..dpi(24f)) r else null
        }
        val check = isRow || (item is SettingItem.Panel && !slider) || item is SettingItem.Toggle && !slider && slot.box.findViewWithTag<View>("keep:$id") != null
        live.changed(LivePreview.Use(key = id, scene = scene, control = control, head = head, caption = if (check) null else item.title, anchor = { slots[slotId]?.view }, at = at, slider = slider, around = around,
            hold = if (slider && live.byFinger) LivePreview.SLIDER_MS else if (id == "parallax_tilt" && s.parallaxTilt || id == "tilt_strength") LivePreview.TILT_MS else LivePreview.CHOICE_MS,
            notice = samples, once = once, then = then,
            give = if (picture) 600 else 0,
            ready = { !picture || app.iconPacks.drawn },
            slow = { on -> slots[slotId]?.let { x -> preparing(x, on) } },
            worth = { h ->
                when {
                    id == "media" -> h.mediaShown || media == true
                    picture && scene == HomeActivity.Scene.HOME -> icons == null || h.iconsShown() != icons
                    scene == HomeActivity.Scene.NOTICE -> h.hasFavorites && !(id == "notif_group" && s.hideNotificationText)
                    else -> true
                }
            }))
    }

    /** What stands above the control in use: the setting's name, unless the row with it is drawn itself. */
    private fun item(slot: Slot, control: () -> View?, isRow: Boolean): CharSequence? = if (isRow || control() === slot.row) null else slot.item.title

    /** 032 E: looked at whenever the page Home opens. */
    private fun lookForOwnAnimation() {
        if (category != SettingsCategory.HOME) return
        lifecycleScope.launch {
            val before = dev.cleanroom.launcher.lock.LockAnimation.own.value
            dev.cleanroom.launcher.lock.LockAnimation.look(applicationContext)
            if (dev.cleanroom.launcher.lock.LockAnimation.own.value != (before ?: false)) render()
        }
    }

    private fun closes() = dev.cleanroom.launcher.lock.LockAnimation.now(this, store.current(), preview = true)
    /** Task 032 D3: the button's preview where the page stays opaque: in this window. */
    private var windowPlayer: dev.cleanroom.launcher.lock.LockPlayer? = null
    private var closingTouch = false
    private fun endClosing(): Boolean = windowPlayer?.let { windowPlayer = null; it.whole(); true } ?: false
    private fun previewLock() {
        if (windowPlayer != null) return
        val row = slots["lock_preview"]?.view ?: return
        if (live.changed(LivePreview.Use(key = "lock_preview", scene = HomeActivity.Scene.HOME, control = { null }, anchor = { slots["lock_preview"]?.view }, at = spotOf(row), lock = ::closes, hold = 0))) return
        val (style, ms) = closes() ?: return
        windowPlayer = dev.cleanroom.launcher.lock.LockPlayer(window, live.stage, style, ms, live.stage.width / 2f, live.stage.height / 2f).also { p ->
            p.onDark = { dev.cleanroom.launcher.lock.LockPlayer.darkBars(window) }
            p.onWhole = { dev.cleanroom.launcher.theme.SurfaceKit.bars(window, ThemeManager.current) }
            p.show { windowPlayer = null }
        }
    }

    /** F2: the row of [slot] says that its value is being prepared, until Home can show it. */
    private fun preparing(slot: Slot, on: Boolean) {
        val v = slot.row.findViewWithTag<android.widget.TextView>(SettingsViews.VALUE) ?: return
        if (on) { slot.value = v.text; v.text = getString(R.string.setting_preparing) }
        else if (slot.value != null) { v.text = slot.value; slot.value = null }
    }

    private fun gap(a: View, b: View): Int { a.getLocationInWindow(spot); val end = spot[1] + a.height; b.getLocationInWindow(spot); return spot[1] - end }
    private val spot = IntArray(2)
    private fun spotOf(v: View): Int { v.getLocationInWindow(spot); return spot[1] }

    /** F5: where the page has to stand so that the open section of [slot] is in the lower part of the screen; null: the preview isn't used for it. [foot]: what was opened is at its end. */
    private fun lowPlace(slot: Slot, foot: Boolean = false): Int? {
        val id = slot.item.id
        if (!live.may()) return null
        val behind = SettingsTable.of(id).map { it.behind }
        val dot = id == "dot_position" || id == "dot_icon"
        if (behind.none { it == "Home" || it == "Strip" || it.startsWith("Notice") }) return null
        val view = scroll.height - scroll.paddingTop - scroll.paddingBottom
        if (view <= 0) return null
        slot.box.measure(View.MeasureSpec.makeMeasureSpec(slot.view.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val tall = slot.row.height + slot.box.fullHeight
        val rowTop = scroll.topOf(slot.row) - (scroll.scrollY - scroll.place) // in the page's own measure
        val now = rowTop - scroll.place
        // Room for the dot button: its own settings, and the strip's where it is in the strip's corner. Without it there the letters reach farther down, and so does the control.
        val inCorner = store.current().let { it.dotShown && (it.dotPosition == DotPosition.STRIP || (it.dotPosition == DotPosition.LEFT) == it.stripLeft) }
        val end = view - dpi(if (dot || inCorner && behind.any { it == "Strip" }) DOT_ROOM_DP else END_ROOM_DP)
        val half = view / 2
        val top = when {
            behind.any { it == "Notice, Home" } -> 0 // the sample stands on the favorites, which are low themselves
            foot && tall > end -> end - tall // its lower end matters
            behind.any { it == "Strip" } -> maxOf(0, end - tall) // below the bulge
            tall >= end - half -> maxOf(0, end - tall).coerceAtMost(half) // as low as it goes
            now < half -> half
            now + tall > end -> end - tall
            else -> now
        }
        return rowTop - top
    }

    /** The page gives back the room above its first card while [slot]'s section closes. */
    private fun glideBack(slot: Slot) {
        val from = scroll.place
        if (from >= 0) return
        val rest = scroll.length - slot.box.height
        slot.box.onStep = { p -> scroll.placeAt((from * p).toInt(), rest + (slot.box.fullHeight * p).toInt()) }
    }

    /** The page moves to [to] while [slot]'s section opens. */
    private fun glide(slot: Slot, to: Int) {
        val from = scroll.place
        val before = scroll.length - slot.box.height
        slot.box.onStep = { p -> scroll.placeAt(from + ((to - from) * p).toInt(), before + (slot.box.fullHeight * p).toInt()) }
    }

    private fun focusedKeepTag(v: View): Any? {
        if ((v.isFocused || v.isAccessibilityFocused) && (v.tag as? String)?.startsWith("keep:") == true) return v.tag
        if (v is ViewGroup) for (n in 0 until v.childCount) focusedKeepTag(v.getChildAt(n))?.let { return it }
        return null
    }

    private fun renderFirst() {
        if (listBox == null || content.getChildAt(0) == null || searchField == null || searchField?.parent !== content) {
            val hadFocus = searchField?.hasFocus() == true
            content.removeAllViews()
            shownCategory = null; slots.clear(); cards.clear()
            content.addView(views.titleBar(getString(R.string.settings_title)) { goUp() })
            searchField = views.searchField(query) { q -> query = q; fillFirstList() }
            // The index is there before the first letter, so that this one is as quick as the others.
            searchField?.setOnFocusChangeListener { _, on -> if (on) scroll.postDelayed({ if (category == null && !isDestroyed && index == null) index = buildIndex() }, 50) }
            content.addView(searchField, views.searchFieldParams())
            listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            content.addView(listBox, LinearLayout.LayoutParams(-1, -2))
            if (hadFocus) searchField?.requestFocus()
        }
        fillFirstList()
    }

    private fun newViews(t: Theme) = SettingsViews(this, t, pad = 16f).apply { used = SettingsViews.Used { v, part, slider, change -> use(v, part, slider, null, change) } }

    /** The mode and the pages in their groups, or the search results while the field has text. */
    private fun fillFirstList() {
        val box = listBox ?: return
        val keep = focusedKeepTag(box)
        box.removeAllViews()
        if (query.isBlank()) {
            box.addView(views.modeSwitch(advanced, ::setMode))
            for (g in SettingsCategory.Group.entries) {
                box.addView(views.sectionHeader(getString(g.titleRes)))
                val card = views.card()
                for (p in SettingsPages.all) if (p.category.group == g) card.addView(views.categoryRow(p.category, p.summary(ctx)) { openCategory(p.category, null) })
                box.addView(card, views.cardParams())
            }
            box.addView(View(this), LinearLayout.LayoutParams(-1, dpi(24f)))
            keep?.let { tag -> focus { box.findViewWithTag(tag) } }
            return
        }
        val hits = (index ?: buildIndex().also { index = it }).search(query)
        if (hits.isEmpty()) { box.addView(views.message(getString(R.string.settings_search_none))); return }
        val card = views.card()
        for (h in hits) card.addView(views.hitRow(h, advanced) { openHit(h) })
        box.addView(card, views.cardParams())
        box.addView(View(this), LinearLayout.LayoutParams(-1, dpi(24f)))
    }

    private fun openHit(h: SettingsHit) = openCategory(h.category, h.item.id, expand = true)

    /** Every page with all rows in their full form, whatever the mode (C1). */
    private fun allPages(): List<SettingsPage> {
        val all = object : SettingsContext by ctx { override fun full(id: String) = true }
        return SettingsPages.all.map { it.build(all) }
    }

    private fun buildIndex() = SettingsIndex(allPages()) { getString(it.titleRes) }

    /** For the debug helper (task 025 K): the pages as a mode shows them, or with all rows. */
    internal fun describe(all: Boolean): List<SettingsPage> = if (all) allPages() else SettingsPages.all.map { p ->
        Shown.page(p.build(ctx), advanced, if (p.category == category) extra else emptySet())
    }

    /** Everything a row shows (its clicks read the latest item, see [Slot.item]). A switch's position is set in place. */
    private fun sig(i: SettingItem): String = buildString {
        append(i.javaClass.simpleName).append('|').append(i.title).append('|').append(i.line).append('|').append(i.usable).append('|').append(Shown.marked(i, advanced)).append('|')
        when (i) {
            is SettingItem.Choice -> append(i.value)
            is SettingItem.Panel -> append(i.value)
            is SettingItem.Action -> append(i.value).append(i.link)
            is SettingItem.Info -> append(i.text)
            is SettingItem.Toggle -> append(i.inside != null && i.checked)
        }
    }

    private fun bodySig(i: SettingItem) = if (i is SettingItem.Choice) i.options.joinToString("|") + "#" + i.optionNotes.joinToString("|") + "#" + (if (i.inPlace) "" else i.current) + "#" + i.belowKey else if (i is SettingItem.Toggle) i.insideKey.toString() + (i.inside != null && i.checked) else ""

    /**
     * Shows [c] as it is now: rows that did not change stay the same views, so an open section, the focus and the scroll position
     * survive every change of a setting. Built from scratch when another category opens or the theme changed; a section that was
     * opening or closing then goes on from where it was.
     */
    private fun syncCategory(c: SettingsCategory) {
        val fresh = shownCategory != c
        val moving = HashMap<String, Float>()
        if (fresh) {
            for ((id, s) in slots) if (s.box.body != null) moving[id] = s.box.progress
            scroll.follow = null
            listBox = null; searchField = null; shownCategory = c
            content.removeAllViews(); slots.clear(); cards.clear()
            content.addView(views.titleBar(getString(c.titleRes)) { goUp() })
            live.prepare()
            root.post { lookForOwnAnimation() }
        }
        val built = SettingsPages.of(c).build(ctx)
        val more = if (advanced) null else Shown.more(built)
        val page = Shown.page(built, advanced, extra)
        val before = slots.keys.toList()
        val anchor = if (fresh) null else anchor()
        val want = ArrayList<View>()
        val ids = HashSet<String>()
        // A page of one card needs no heading: the title says it.
        val headings = built.sections.size > 1
        fun fillCard(card: Card, rows: List<View>) {
            for (n in card.box.childCount - 1 downTo 0) if (card.box.getChildAt(n) !in rows) card.box.removeViewAt(n)
            for ((n, v) in rows.withIndex()) if (card.box.getChildAt(n) !== v) { (v.parent as? ViewGroup)?.removeView(v); card.box.addView(v, n, LinearLayout.LayoutParams(-1, -2)) }
        }
        for (s in page.sections) {
            val card = cards.getOrPut(s.id) { Card(views.sectionHeader(s.title), views.card()) }
            if (headings) want += card.heading
            want += card.box
            fillCard(card, s.items.map { i -> ids += i.id; val slot = slots.getOrPut(i.id) { Slot(i) }; update(slot, i); slot.view })
        }
        if (more != null) { // B2: the page's last line
            val i = SettingItem.Action(MORE, getString(R.string.more_advanced), if (more == 0) null else resources.getQuantityString(R.plurals.more_advanced_changed, more, more), null) { setMode(true) }
            ids += MORE
            val slot = slots.getOrPut(MORE) { Slot(i) }
            update(slot, i)
            val card = cards.getOrPut(MORE) { Card(View(this), views.card()) }
            fillCard(card, listOf(slot.view))
            want += card.box
        }
        slots.keys.retainAll(ids)
        for (n in content.childCount - 1 downTo 1) if (content.getChildAt(n) !in want) content.removeViewAt(n)
        for ((n, v) in want.withIndex()) if (content.getChildAt(n + 1) !== v) {
            (v.parent as? ViewGroup)?.removeView(v)
            val isCard = cards.values.any { it.box === v }
            content.addView(v, n + 1, if (isCard) views.cardParams().apply { if (!headings || v === cards[MORE]?.box) topMargin = dpi(16f); if (n == want.size - 1) bottomMargin = dpi(24f) } else ViewGroup.LayoutParams(-1, -2))
        }
        // A card that is the last one now, or isn't any more.
        for ((n, v) in want.withIndex()) (v.layoutParams as? LinearLayout.LayoutParams)?.let { val m = if (n == want.size - 1) dpi(24f) else 0; if (it.bottomMargin != m) { it.bottomMargin = m; v.requestLayout() } }
        if (anchor != null && before != slots.keys.toList()) holdStill(anchor)
        if (fresh) {
            val open = openId
            for (id in closing.toList()) {
                val slot = slots[id]; val p = moving[id]
                if (slot == null || p == null) { closing.remove(id); continue }
                fill(slot); slot.box.jumpTo(p); close(slot, id)
            }
            if (open != null) {
                val slot = slots[open]
                if (slot == null) openId = null
                else { fill(slot); slot.box.jumpTo(moving[open] ?: 1f); views.turnArrow(slot.row, true); if ((moving[open] ?: 1f) < 1f) slot.box.open(true) }
            }
        }
        pendingTarget?.let { target ->
            pendingTarget = null
            val expand = pendingExpand; pendingExpand = false
            scroll.post {
                val slot = slots[target]
                val v = slot?.view ?: cards[target]?.let { if (it.heading.parent != null) it.heading else it.box } ?: return@post
                scroll.scrollTo(0, (scroll.topOf(v) - (if (slot != null) scroll.height / 3 else dpi(8f))).coerceAtLeast(0))
                if (slot == null) return@post
                val i = slot.item
                touched = target
                if (expand && i.expands && ((i as? SettingItem.Panel)?.ready?.invoke() != false)) expand(target, animate = false)
                views.highlight(slot.row)
            }
        }
    }

    /** The row to keep in place while others come and go: the one last touched, else the first one on the screen; with where it is now. */
    private fun anchor(): Pair<Slot, Int>? {
        val slot = touched?.let { slots[it] }?.takeIf { it.view.isLaidOut }
            ?: slots.values.filter { it.view.isLaidOut && it.view.isAttachedToWindow }.firstOrNull { scroll.topOf(it.view) >= scroll.scrollY } ?: return null
        return slot to scroll.topOf(slot.view) - scroll.scrollY
    }

    /** B3: right before the next draw the row is put back to where it was on the screen. */
    private fun holdStill(at: Pair<Slot, Int>) {
        scroll.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                scroll.viewTreeObserver.removeOnPreDrawListener(this)
                if (at.first.view.isAttachedToWindow && scroll.follow == null) scroll.topOf(at.first.view).minus(at.second).let { if (it != scroll.scrollY) scroll.scrollTo(0, it) }
                return true
            }
        })
    }

    private fun update(slot: Slot, i: SettingItem) {
        slot.item = i
        val now = sig(i)
        if (slot.sig != now) {
            val focused = slot.sig.isNotEmpty() && slot.row.hasFocus()
            if (slot.sig.isNotEmpty()) slot.view.removeView(slot.row)
            slot.sig = now
            slot.row = views.itemRow(i, { touched = slot.item.id; slot.item }, { openId == slot.item.id }, Shown.marked(i, advanced)) { tapped(slot) }
            slot.view.addView(slot.row, 0, LinearLayout.LayoutParams(-1, -2))
            if (focused) slot.row.requestFocus()
        }
        if (i is SettingItem.Toggle) views.setToggle(slot.row, i.checked)
        if (slot.box.body != null && !slot.box.closing && slot.bodySig != bodySig(i)) refill(slot)
    }

    /** An open section is built again (an option that leaves it open changed something): the keyboard's focus stays at its place. */
    private fun refill(slot: Slot) {
        fun focusables() = slot.box.getFocusables(View.FOCUS_FORWARD)
        val at = slot.box.findFocus()?.let { focusables().indexOf(it) } ?: -1
        fill(slot)
        if (at >= 0) slot.box.post { focusables().getOrNull(at)?.requestFocus() } // after the new body was laid out
    }

    // ------------------------------------------------------------------ sections that open in place (task 012 C)

    private fun tapped(slot: Slot) {
        val i = slot.item
        touched = i.id
        if (i.id == openId) { expand(null); return }
        if (i is SettingItem.Panel && !i.ready()) return
        expand(i.id)
    }

    /** Opens the section below row [id] and closes the open one; null only closes. */
    private fun expand(id: String?, animate: Boolean = true) {
        val old = openId
        if (id == old) return
        val hadFocus = old?.let { slots[it]?.box?.hasFocus() } == true
        openId = id
        if (id == "accent") ctx.picker.open = null // task 028 C: the picker is open with the row only where the custom color is chosen
        if (id != "top_content") pickingWidget = false
        if (old != null) slots[old]?.let { closing.add(old); close(it, old, animate || id != null) }
        if (old != null && hadFocus) getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(root.windowToken, 0)
        category?.let { syncCategory(it) } // rows that exist only while they are used
        val slot = id?.let { slots[it] }
        if (slot == null && animate && old != null) slots[old]?.let(::glideBack)
        if (slot == null) { openId = null; if (old != null) focus { slots[old]?.row }; return }
        scroll.follow = null; slot.box.onStep = null
        fill(slot)
        views.turnArrow(slot.row, true)
        val low = lowPlace(slot)
        val follow = { scroll.keepVisible(slot.row, slot.box) }
        if (low == null) scroll.follow = follow
        else if (animate) glide(slot, low) else scroll.post { slots[id]?.let { s -> lowPlace(s)?.let { scroll.placeAt(it, scroll.length) } } }
        slot.box.open(animate) {
            slot.box.onStep = null
            scroll.postDelayed({ if (scroll.follow === follow) scroll.follow = null }, 50) // after the last layout pass
            focus { if (openId != id) null else slots[id]?.box?.let { b -> b.findViewWithTag<View>(SettingsViews.CURRENT) ?: firstFocusable(b) } }
        }
    }

    /** While [box] opens below [row] inside a section. */
    private fun keepInView(row: View, box: View) {
        val follow = { scroll.keepVisible(row, box) }
        scroll.follow = follow
        scroll.postDelayed({ if (scroll.follow === follow) scroll.follow = null }, dev.cleanroom.launcher.ui.Motion.ROW + 100L)
    }

    private fun close(slot: Slot, id: String, animate: Boolean = true) {
        if (openId == null) openScope = null // it holds the section's views
        views.turnArrow(slot.row, false)
        slot.box.onStep = null
        slot.box.close(animate) { if (closing.remove(id) && !isDestroyed) scroll.post { if (category != null) render() } }
    }

    private fun fill(slot: Slot) {
        val i = slot.item
        val p = PanelScope(this, ThemeManager.current, views, { if (openId == i.id) expand(null) }, { openId == i.id }, ::keepInView) { v -> slots[i.id]?.row?.findViewWithTag<android.widget.TextView>(SettingsViews.VALUE)?.text = v }
        openScope = p
        slot.bodySig = bodySig(i)
        slot.box.setBody(when (i) {
            is SettingItem.Choice -> {
                val pick = { n: Int ->
                    val now = slot.item as? SettingItem.Choice
                    val stays = now?.stays?.invoke(n) == true
                    // Task 025 F2: a section that closes does so while the page can't be seen, or at once where the page stays.
                    use(null, i.id, false, then = if (stays) null else { { if (openId == i.id) expand(null, animate = !live.showing) } }) { now?.onChoose?.invoke(n); render() }
                    // Task 014 A4: the section stays open and was built again; the focus stays on the value chosen.
                    if (stays) focus { slot.box.body?.findViewWithTag(SettingsViews.CURRENT) ?: slots[i.id]?.box?.body?.findViewWithTag(SettingsViews.CURRENT) }
                }
                val body = i.body?.invoke(p, pick) ?: views.optionList(i, pick)
                val more = i.below?.invoke(p)
                val above = i.above?.invoke(p)
                if (more == null && above == null) body else LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; if (above != null) addView(above, LinearLayout.LayoutParams(-1, -2)); addView(body, LinearLayout.LayoutParams(-1, -2)); if (more != null) addView(more, LinearLayout.LayoutParams(-1, -2)) }
            }
            is SettingItem.Panel -> i.body(p)
            is SettingItem.Toggle -> (if (i.checked && i.inside != null) i.inside.invoke(p) else i.panel?.invoke(p)) ?: View(this)
            else -> View(this)
        })
    }

    private fun firstFocusable(v: View): View? {
        if (v.isFocusable && v.visibility == View.VISIBLE) return v
        if (v is ViewGroup) for (n in 0 until v.childCount) firstFocusable(v.getChildAt(n))?.let { return it }
        return null
    }

    /** Moves the keyboard's or the screen reader's focus (nothing for touch): into a section that opened, back to its row when it closed. */
    private fun focus(target: () -> View?) {
        val am = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        val reader = am?.isTouchExplorationEnabled == true
        if (!reader && root.isInTouchMode) return
        scroll.post {
            val v = target() ?: return@post
            if (!root.isInTouchMode) v.requestFocus()
            if (reader) v.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }

    private fun showIconNotices(opening: Boolean) {
        val packs = (application as LauncherApp).iconPacks
        if (!packs.ready) return
        val n = packs.takeNotices(opening)
        if (n.isNotEmpty()) showMessage(n.joinToString("\n") { dev.cleanroom.launcher.icons.IconNoticeText.of(this, it) })
    }

    private fun showMessage(res: Int) = showMessage(getString(res))
    private fun showMessage(text: CharSequence) = messageBar.show(text, 3500)

    /** Hook for the widget picker (home worker): content "widget" starts the bind flow; the other two just store the choice. */
    private fun chooseTopContent(c: TopContent) {
        // "Widget": an already chosen widget that can still be shown is kept; otherwise the user picks one now.
        if (c == TopContent.WIDGET && TopWidgets.info(this, store.current().topWidgetId) == null) { pickingWidget = true; return }
        pickingWidget = false
        store.update { it.copy(topContent = c) }
        // Task 005 C1: the calendar permission is asked when the agenda is chosen for the top area.
        if (c == TopContent.CLOCK_AGENDA) dev.cleanroom.launcher.agenda.AgendaSettings.onAgendaChosen(ctx)
    }

    // ------------------------------------------------------------------ widget choice (task 004 B4)

    /** Widgets are offered in the section of "Top of Home"; ends with the section. */
    private var pickingWidget = false
    private class PendingWidget(val id: Int, val info: AppWidgetProviderInfo)
    private var pendingWidget: PendingWidget? = null

    /** The chosen widget is bound (permission screen if the platform asks) and configured if it needs to be. */
    private fun widgetList(p: PanelScope): View = dev.cleanroom.launcher.settings.WidgetPicker(ctx, p) { p.close(); startWidgetBind(it) }.view()

    private fun startWidgetBind(info: AppWidgetProviderInfo) {
        val host = TopWidgets.host(this)
        val id = try { host.allocateAppWidgetId() } catch (e: Exception) { failWidget(); return }
        pendingWidget = PendingWidget(id, info)
        val mgr = AppWidgetManager.getInstance(this)
        if (mgr.bindAppWidgetIdIfAllowed(id, info.provider)) { afterBind(); return }
        // The platform asks the user for the binding permission (only when it requires one).
        val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
        try { @Suppress("DEPRECATION") startActivityForResult(i, REQ_WIDGET_BIND) } catch (e: Exception) { dropPendingWidget(); failWidget() }
    }

    private fun afterBind() {
        val p = pendingWidget ?: return
        if (p.info.configure == null) { finishWidget(); return }
        // From Android 14 on the system starts the widget's own setup screen only where the asking app says that it may use its place in front.
        val options = if (android.os.Build.VERSION.SDK_INT < 34) null else android.app.ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
        try { @Suppress("DEPRECATION") TopWidgets.host(this).startAppWidgetConfigureActivityForResult(this, p.id, 0, REQ_WIDGET_CONFIG, options) }
        catch (e: Exception) { dropPendingWidget(); failWidget() }
    }

    private fun finishWidget() {
        val p = pendingWidget ?: return
        pendingWidget = null
        val old = store.current().topWidgetId
        store.update { it.copy(topContent = TopContent.WIDGET, topWidgetProvider = p.info.provider.flattenToString(), topWidgetId = p.id) }
        if (old >= 0 && old != p.id) try { TopWidgets.host(this).deleteAppWidgetId(old) } catch (e: Exception) { }
        render()
    }

    private fun dropPendingWidget() {
        pendingWidget?.let { try { TopWidgets.host(this).deleteAppWidgetId(it.id) } catch (e: Exception) { } }
        pendingWidget = null
    }

    private fun failWidget() = showMessage(R.string.widget_failed)

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_WIDGET_BIND -> if (resultCode == RESULT_OK) afterBind() else dropPendingWidget()
            REQ_WIDGET_CONFIG -> if (resultCode == RESULT_OK) finishWidget() else dropPendingWidget() // canceled: nothing changes
        }
    }

    internal companion object {
        /** The line "More in Advanced" (B2). */
        const val MORE = "more_advanced"
        /** Settings that only move something (025 F6), and those that change the icons (F3). */
        val MOVEMENTS = setOf("parallax_scroll", "parallax_tilt", "tilt_strength", "springy_ends", "companion_animate")
        val PICTURES = setOf("icon_color", "icons_uncovered", "icon_plate", "plate_shape", "note_color", "note_mixed")
        const val END_ROOM_DP = 16f
        /** The dot button's place in the corner. */
        const val DOT_ROOM_DP = 104f
        const val REQ_WIDGET_BIND = 7100
        const val REQ_WIDGET_CONFIG = 7101
        const val STATE_CATEGORY = "category"
        const val STATE_QUERY = "query"
        const val STATE_OPEN = "open_section"
        const val STATE_Y = "scroll"
        const val STATE_FIRST_Y = "first_scroll"
        const val STATE_EXTRA = "extra_rows"
        const val STATE_AWAITING = "awaiting_access"
        const val STATE_ACCENTS = "accent_offer"
        const val STATE_PICKER = "accent_picker"
    }
}
