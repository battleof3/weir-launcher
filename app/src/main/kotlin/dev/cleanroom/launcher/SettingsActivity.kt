package dev.cleanroom.launcher

import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.SettingsStore
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.settings.SettingsCategory
import dev.cleanroom.launcher.settings.SettingsContext
import dev.cleanroom.launcher.settings.SettingsPages
import dev.cleanroom.launcher.settings.SettingsSearchMatcher
import dev.cleanroom.launcher.settings.SettingsViews
import dev.cleanroom.launcher.settings.SettingItem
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
 * it, follows the theme live and owns the dialogs, permission requests and system flows the rows start. Changes are applied
 * by the home screen as soon as it sees them.
 */
class SettingsActivity : ComponentActivity() {
    private lateinit var store: SettingsStore
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var messageBar: TextView
    private lateinit var views: SettingsViews
    private var renderedTheme: Theme? = null

    /** The open category; null on the first screen. */
    private var category: SettingsCategory? = null
    private var query = ""
    private var firstScrollY = 0
    /** The first screen's search results or category list, rebuilt without touching the field above it. */
    private var listBox: LinearLayout? = null
    private var searchField: android.widget.EditText? = null
    private var pendingTarget: String? = null
    private val rowViews = HashMap<String, View>()
    private val sectionViews = HashMap<String, View>()

    /** Set while the user is in the system's notification-access screen after turning the feature on (06 §1). */
    private var awaitingAccess = false

    private var permissionCallback: ((Boolean) -> Unit)? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permissionCallback?.let { permissionCallback = null; it(ok) }
        render()
    }

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { goBack() }
    }

    /** What the pages need from this screen (A2). */
    private val ctx = object : SettingsContext {
        override val activity get() = this@SettingsActivity
        override val settings get() = store.current()
        override val store get() = this@SettingsActivity.store
        override fun render() = this@SettingsActivity.render()
        override fun requestPermission(permission: String, onResult: (Boolean) -> Unit) {
            permissionCallback = onResult
            this@SettingsActivity.permission.launch(permission)
        }
        override fun open(category: SettingsCategory, target: String?) = openCategory(category, target)
        override fun message(res: Int) = showMessage(res)
        override fun explainNotificationAccess(forMedia: Boolean) = this@SettingsActivity.explainNotificationAccess(forMedia)
        override fun chooseTopContent(c: TopContent) = this@SettingsActivity.chooseTopContent(c)
        override fun pickWidget() = this@SettingsActivity.pickWidget()
        override fun chooseTopHeight(currentDp: Int) = this@SettingsActivity.chooseTopHeight(currentDp)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = (application as LauncherApp).settings
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val t = ThemeManager.current
        renderedTheme = t
        views = SettingsViews(this, t)
        ThemeKit.applyWindow(this, t)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply {
            addView(content)
            defaultFocusHighlightEnabled = false // after a key press the list itself may hold the focus: the mark would gray the whole screen (QA r22 p1)
        }
        messageBar = views.messageBar()
        root = FrameLayout(this).apply {
            addView(scroll, FrameLayout.LayoutParams(-1, -1))
            addView(messageBar, views.messageParams())
        }
        setContentView(root)
        syncLayoutDirection(resources.configuration)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        onBackPressedDispatcher.addCallback(this, backCallback)

        if (savedInstanceState != null) {
            category = SettingsCategory.byKey(savedInstanceState.getString(STATE_CATEGORY))
            query = savedInstanceState.getString(STATE_QUERY).orEmpty()
        } else {
            val cat = SettingsCategory.byKey(intent.getStringExtra(Intents.EXTRA_CATEGORY))
            category = cat
            pendingTarget = intent.getStringExtra(Intents.EXTRA_TARGET)
            intent.removeExtra(Intents.EXTRA_CATEGORY); intent.removeExtra(Intents.EXTRA_TARGET)
            if (intent.getBooleanExtra(Intents.EXTRA_NOTIF_FLOW, false)) {
                intent.removeExtra(Intents.EXTRA_NOTIF_FLOW)
                category = SettingsCategory.NOTIFICATIONS
                if (NotificationAccess.isGranted(this)) store.update { it.copy(notificationsOn = true) } else explainNotificationAccess()
            }
        }
        render()

        // B2: the open screen re-renders at once when the theme changes; A1: summaries and rows follow the settings.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { (application as LauncherApp).themes.theme.drop(1).collect { render() } }
                launch { store.state.filterNotNull().drop(1).collect { render() } }
                // Task 010 B1/B4/D5: icon messages show when settings are opened; the loss of the pack also at once while they are open.
                launch { showIconNotices(opening = true); (application as LauncherApp).iconPacks.notices.collect { if (it.isNotEmpty()) showIconNotices(opening = false) } }
                launch { (application as LauncherApp).iconPacks.packagesTick.drop(1).collect { render() } }
                launch { (application as LauncherApp).iconPacks.style.drop(1).collect { render() } }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_CATEGORY, category?.key)
        outState.putString(STATE_QUERY, query)
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) (application as LauncherApp).settingsFinishedAt = android.os.SystemClock.uptimeMillis()
    }

    override fun onResume() {
        super.onResume()
        if (awaitingAccess) { // back from the system screen: on if access was granted, otherwise nothing more happens
            awaitingAccess = false
            if (NotificationAccess.isGranted(this)) store.update { it.copy(notificationsOn = true) }
        } else if (store.current().notificationsOn && !NotificationAccess.isGranted(this)) {
            store.update { it.copy(notificationsOn = false) } // access was revoked in system settings (06 §1.6)
        }
        render()
    }

    // ------------------------------------------------------------------ navigation

    /** Back: a category returns to the first screen; there a search is cleared first; then settings is left. */
    private fun goBack() {
        when {
            category != null -> { category = null; pendingTarget = null; render(); scroll.post { scroll.scrollTo(0, firstScrollY) } }
            query.isNotEmpty() -> searchField?.setText("")
            else -> finish()
        }
    }

    private fun openCategory(c: SettingsCategory, target: String?) {
        if (category == null) firstScrollY = scroll.scrollY
        category = c
        pendingTarget = target
        scroll.scrollTo(0, 0)
        render()
    }

    // ------------------------------------------------------------------ rendering

    private fun render() {
        val t = ThemeManager.current
        if (t !== renderedTheme) {
            renderedTheme = t
            views = SettingsViews(this, t)
            ThemeKit.applyWindow(this, t)
            root.removeView(messageBar)
            messageBar = views.messageBar().also { root.addView(it, views.messageParams()) }
            listBox = null // the first screen is built again in the new look
        }
        backCallback.isEnabled = category != null || query.isNotEmpty()
        val c = category
        if (c == null) renderFirst() else renderCategory(c)
    }

    private fun renderFirst() {
        if (listBox == null || content.getChildAt(0) == null || searchField == null || searchField?.parent !== content) {
            val hadFocus = searchField?.hasFocus() == true
            content.removeAllViews()
            content.addView(views.titleBar(getString(R.string.settings_title)) { goBack() })
            searchField = views.searchField(query) { q -> query = q; backCallback.isEnabled = true; fillFirstList() }
            content.addView(searchField, views.searchFieldParams())
            listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            content.addView(listBox, LinearLayout.LayoutParams(-1, -2))
            if (hadFocus) searchField?.requestFocus()
        }
        fillFirstList()
    }

    /** The categories with their summaries, or the search results while the field has text. */
    private fun fillFirstList() {
        val box = listBox ?: return
        backCallback.isEnabled = category != null || query.isNotEmpty()
        box.removeAllViews()
        val pages = SettingsPages.all
        if (query.isBlank()) {
            for (p in pages) box.addView(views.categoryRow(p.category, p.summary(ctx)) { openCategory(p.category, null) })
            return
        }
        val hits = SettingsSearchMatcher.search(query, pages.map { it.build(ctx) }) { getString(it.titleRes) }
        if (hits.isEmpty()) box.addView(views.message(getString(R.string.settings_search_none)))
        for (h in hits) box.addView(views.hitRow(h) { openCategory(h.category, h.item.id) })
    }

    private fun renderCategory(c: SettingsCategory) {
        listBox = null; searchField = null
        content.removeAllViews()
        rowViews.clear(); sectionViews.clear()
        content.addView(views.titleBar(getString(c.titleRes)) { goBack() })
        val page = SettingsPages.of(c).build(ctx)
        for (s in page.sections) {
            sectionViews[s.id] = views.sectionHeader(s.title).also { content.addView(it) }
            for (i in s.items) rowViews[i.id] = views.itemRow(i) { showChoice(it) }.also { content.addView(it, ViewGroup.LayoutParams(-1, -2)) }
        }
        pendingTarget?.let { target ->
            pendingTarget = null
            scroll.post {
                val row = rowViews[target]
                val v = row ?: sectionViews[target] ?: return@post
                scroll.scrollTo(0, (v.top - (if (row != null) scroll.height / 3 else dpi(8f))).coerceAtLeast(0))
                if (row != null) views.highlight(row)
            }
        }
    }

    /** A choice among several values: every value listed, the current one marked (A2). */
    private fun showChoice(item: SettingItem.Choice) {
        if (item.optionArt != null) { dev.cleanroom.launcher.settings.PictureChoice.show(this, item) { render() }; return }
        ThemeKit.show(AlertDialog.Builder(this)
            .setTitle(item.title)
            .setSingleChoiceItems(item.options.map { it.toString() }.toTypedArray(), item.current) { d, which ->
                item.onChoose(which); d.dismiss(); render()
            })
    }

    private fun showIconNotices(opening: Boolean) {
        val packs = (application as LauncherApp).iconPacks
        if (!packs.ready) return
        val n = packs.takeNotices(opening)
        if (n.isNotEmpty()) showMessage(n.joinToString("\n") { dev.cleanroom.launcher.icons.IconNoticeText.of(this, it) })
    }

    private var hideMessage: Runnable? = null
    private fun showMessage(res: Int) = showMessage(getString(res))
    private fun showMessage(text: CharSequence) {
        messageBar.text = text
        messageBar.visibility = View.VISIBLE
        hideMessage?.let { messageBar.removeCallbacks(it) }
        hideMessage = Runnable { messageBar.visibility = View.GONE }.also { messageBar.postDelayed(it, 3500) }
    }

    /** Hook for the widget picker (home worker): content "widget" starts the bind flow; the other two just store the choice. */
    private fun chooseTopContent(c: TopContent) {
        // "Widget": an already chosen widget that can still be shown is kept; otherwise the user picks one now.
        if (c == TopContent.WIDGET && TopWidgets.info(this, store.current().topWidgetId) == null) { pickWidget(); return }
        store.update { it.copy(topContent = c) }
        // Task 005 C1: the calendar permission is asked when the agenda is chosen for the top area.
        if (c == TopContent.CLOCK_AGENDA) dev.cleanroom.launcher.agenda.AgendaSettings.onAgendaChosen(ctx)
    }

    // ------------------------------------------------------------------ widget choice (task 004 B4)

    private class PendingWidget(val id: Int, val info: AppWidgetProviderInfo)
    private var pendingWidget: PendingWidget? = null

    /** Lists the installed widgets; the chosen one is bound (permission screen if the platform asks) and configured if it needs to be. */
    fun pickWidget() {
        val infos = try { AppWidgetManager.getInstance(this).installedProviders } catch (e: Exception) { emptyList() }
        if (infos.isEmpty()) { showMessage(R.string.widget_none_available); return }
        val pm = packageManager
        val sorted = infos.sortedBy { it.loadLabel(pm).toString().lowercase() }
        val labels = sorted.map { i ->
            val app = try { pm.getApplicationLabel(pm.getApplicationInfo(i.provider.packageName, 0)).toString() } catch (e: Exception) { i.provider.packageName }
            "${i.loadLabel(pm).toString().trim()} ($app)"
        }.toTypedArray()
        ThemeKit.show(AlertDialog.Builder(this).setTitle(R.string.widget_pick_title)
            .setItems(labels) { _, which -> startWidgetBind(sorted[which]) }
            .setNegativeButton(android.R.string.cancel, null))
    }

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
        try { @Suppress("DEPRECATION") TopWidgets.host(this).startAppWidgetConfigureActivityForResult(this, p.id, 0, REQ_WIDGET_CONFIG, null) }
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
            REQ_WIDGET_CONFIG -> if (resultCode == RESULT_OK) finishWidget() else dropPendingWidget() // cancelled: nothing changes
        }
    }

    /** Top area height: automatic, or a slider from none to most of the screen (task 004 B4) with the snap of answer 007 §2. */
    fun chooseTopHeight(currentDp: Int) {
        val dm = resources.displayMetrics
        val maxDp = ((dm.heightPixels / dm.density) * 0.8f).toInt()
        val s0 = store.state.value ?: Settings()
        // The snap point: the height the content needs in full (the clock's; the widget's own default); none for "nothing".
        val app = application as LauncherApp
        val ag = app.agenda.state.value
        val point = dev.cleanroom.launcher.ui.TopArea.snapPointDp(this, s0, app.weather.display.value,
            if (ag.status == dev.cleanroom.launcher.agenda.AgendaState.Status.READY) ag.events else emptyList(), app.topAreaWidthPx)?.takeIf { it in 1..maxDp }
        val autoDp = point ?: 0
        var auto = currentDp == Settings.TOP_HEIGHT_AUTO
        // While on automatic the control shows the height the content has by itself (DECISIONS r14); unticking keeps that height.
        var value = if (auto) autoDp else currentDp.coerceIn(0, maxDp)
        var touching = false
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dpi(24f), dpi(8f), dpi(24f), 0) }
        val snapName = getString(when (s0.topContent) {
            TopContent.CLOCK -> R.string.setting_top_height_snap_clock
            TopContent.CLOCK_AGENDA -> R.string.setting_top_height_snap_agenda
            else -> R.string.setting_top_height_snap_widget
        })
        val label = TextView(this).apply { textSize = 16f }
        fun showLabel() {
            label.text = getString(R.string.setting_top_height_value, value) + if (point != null && value == point && !auto) " · $snapName" else ""
        }
        showLabel()
        val bar = dev.cleanroom.launcher.ui.TickSeekBar(this).apply {
            max = maxDp; progress = value; isEnabled = !auto; tickAt = point ?: -1
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                private var busy = false
                override fun onProgressChanged(sb: android.widget.SeekBar, p: Int, fromUser: Boolean) {
                    if (busy || !fromUser) return
                    val prev = value
                    val v = dev.cleanroom.launcher.ui.HeightSnap.step(prev, p, point, touching)
                    if (v != p) { busy = true; sb.progress = v; busy = false }
                    value = v; showLabel()
                    if (point != null && v == point && prev != point) sb.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    store.update { it.copy(topHeightDp = value) } // live: Home behind follows once it is resumed
                }
                override fun onStartTrackingTouch(sb: android.widget.SeekBar) { touching = true }
                override fun onStopTrackingTouch(sb: android.widget.SeekBar) { touching = false }
            })
        }
        val cb = android.widget.CheckBox(this).apply {
            setText(R.string.setting_top_height_dialog_auto); isChecked = auto
            setOnCheckedChangeListener { _, on ->
                auto = on; bar.isEnabled = !on
                if (on) { value = autoDp; bar.progress = value }
                showLabel()
                store.update { it.copy(topHeightDp = if (on) Settings.TOP_HEIGHT_AUTO else value) }
            }
        }
        box.addView(cb); box.addView(label); box.addView(bar)
        ThemeKit.show(AlertDialog.Builder(this).setTitle(R.string.setting_top_height).setView(box)
            .setPositiveButton(R.string.setting_top_height_ok, null).setOnDismissListener { render() })
    }

    /** 06 §1.3: explain first, then open the system's notification-access screen. */
    private fun explainNotificationAccess(forMedia: Boolean = false) {
        ThemeKit.show(AlertDialog.Builder(this)
            .setTitle(if (forMedia) R.string.media_explain_title else R.string.notif_explain_title)
            .setMessage(if (forMedia) R.string.media_explain_message else R.string.notif_explain_message)
            .setPositiveButton(R.string.notif_explain_continue) { _, _ ->
                awaitingAccess = !forMedia // the media row needs access only; it does not turn the notifications switch on
                NotificationAccess.openAccessScreen(this, checkListener = true)
            }
            .setNeutralButton(R.string.notif_explain_details) { _, _ -> NotificationAccess.openAppDetails(this) }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { render() })
    }

    private companion object {
        const val REQ_WIDGET_BIND = 7100
        const val REQ_WIDGET_CONFIG = 7101
        const val STATE_CATEGORY = "category"
        const val STATE_QUERY = "query"
    }
}
