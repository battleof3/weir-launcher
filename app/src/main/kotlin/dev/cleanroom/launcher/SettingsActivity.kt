package dev.cleanroom.launcher

import android.Manifest
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import dev.cleanroom.launcher.ui.TopWidgets
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.SettingsStore
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.data.SwipeDown
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.data.AppListPreview
import dev.cleanroom.launcher.data.Density
import dev.cleanroom.launcher.data.GroupPreview
import dev.cleanroom.launcher.data.WebTarget
import dev.cleanroom.launcher.search.GoogleApp
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.syncLayoutDirection

/** The launcher's settings, in groups. Changes are applied by the home screen as soon as it sees them. */
class SettingsActivity : ComponentActivity() {
    private lateinit var store: SettingsStore
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private var searchGroupHeader: TextView? = null

    /** Set while the user is in the system's notification-access screen after turning the feature on (06 §1). */
    private var awaitingAccess = false

    private var permissionCallback: ((Boolean) -> Unit)? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permissionCallback?.let { permissionCallback = null; it(ok) }
        render()
    }

    /** Task 005: the settings screen's rows and dialogs for the feature sections (weather, agenda). */
    val rows = object : dev.cleanroom.launcher.ui.SettingsRows {
        override val activity get() = this@SettingsActivity
        override val store get() = this@SettingsActivity.store
        override fun row(title: Int, value: Int?, note: Int?, valueText: String?, enabled: Boolean, onClick: () -> Unit) =
            this@SettingsActivity.row(title, value, note, valueText, enabled, onClick)
        override fun switchRow(title: Int, note: Int, checked: Boolean, onChange: (Boolean) -> Unit) =
            this@SettingsActivity.switchRow(title, note, checked, onChange)
        override fun switchRowChecked(title: Int, note: Int, checked: Boolean, onChange: (Boolean) -> Boolean) =
            this@SettingsActivity.switchRowChecked(title, note, checked, onChange)
        override fun choose(title: Int, options: List<Int>, current: Int, apply: (Int) -> Unit) =
            this@SettingsActivity.choose(title, options, current, apply)
        override fun chooseText(title: Int, options: List<String>, current: Int, apply: (Int) -> Unit) =
            this@SettingsActivity.chooseText(title, options, current, apply)
        override fun requestPermission(permission: String, onResult: (Boolean) -> Unit) {
            permissionCallback = onResult
            this@SettingsActivity.permission.launch(permission)
        }
        override fun render() = this@SettingsActivity.render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = (application as LauncherApp).settings
        WindowCompat.setDecorFitsSystemWindows(window, false)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply { addView(content) }
        setContentView(scroll)
        syncLayoutDirection(resources.configuration)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        render()
        if (intent.getBooleanExtra(Intents.EXTRA_SHOW_SEARCH_GROUP, false)) {
            intent.removeExtra(Intents.EXTRA_SHOW_SEARCH_GROUP)
            scroll.post { searchGroupHeader?.let { scroll.scrollTo(0, (it.top - dpi(8f)).coerceAtLeast(0)) } }
        }
        if (intent.getBooleanExtra(Intents.EXTRA_NOTIF_FLOW, false)) {
            intent.removeExtra(Intents.EXTRA_NOTIF_FLOW)
            if (NotificationAccess.isGranted(this)) store.update { it.copy(notificationsOn = true) } else explainNotificationAccess()
        }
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

    private fun render() {
        content.removeAllViews()
        val s = store.current()
        header()

        group(R.string.group_home)
        row(R.string.setting_order, if (s.mostUsedFirst) R.string.setting_order_used else R.string.setting_order_alpha) {
            choose(R.string.setting_order, listOf(R.string.setting_order_alpha, R.string.setting_order_used), if (s.mostUsedFirst) 1 else 0) { i ->
                store.update { it.copy(mostUsedFirst = i == 1) }
            }
        }
        row(R.string.setting_strip, if (s.stripShownOnHome) R.string.setting_strip_shown else R.string.setting_strip_hidden) {
            choose(R.string.setting_strip, listOf(R.string.setting_strip_shown, R.string.setting_strip_hidden), if (s.stripShownOnHome) 0 else 1) { i ->
                store.update { it.copy(stripShownOnHome = i == 0) }
            }
        }
        row(R.string.setting_swipe, if (s.swipeDown == SwipeDown.SHADE) R.string.setting_swipe_shade else R.string.setting_swipe_search,
            if (s.swipeDown == SwipeDown.SHADE) R.string.setting_swipe_shade_note else null) {
            choose(R.string.setting_swipe, listOf(R.string.setting_swipe_search, R.string.setting_swipe_shade), if (s.swipeDown == SwipeDown.SHADE) 1 else 0) { i ->
                store.update { it.copy(swipeDown = if (i == 1) SwipeDown.SHADE else SwipeDown.SEARCH) }
            }
        }
        row(R.string.setting_side, if (s.stripLeft) R.string.setting_side_left else R.string.setting_side_right) {
            choose(R.string.setting_side, listOf(R.string.setting_side_right, R.string.setting_side_left), if (s.stripLeft) 1 else 0) { i ->
                store.update { it.copy(stripLeft = i == 1) }
            }
        }

        row(R.string.setting_size, when (s.sizeStep) {
            0 -> R.string.setting_size_0; 1 -> R.string.setting_size_1; 3 -> R.string.setting_size_3; 4 -> R.string.setting_size_4
            else -> R.string.setting_size_2
        }, R.string.setting_size_note) {
            choose(R.string.setting_size, listOf(R.string.setting_size_0, R.string.setting_size_1, R.string.setting_size_2, R.string.setting_size_3, R.string.setting_size_4),
                s.sizeStep) { i -> store.update { it.copy(sizeStep = i) } }
        }
        switchRow(R.string.setting_both_edges, R.string.setting_both_edges_note, s.stripBothEdges) { on -> store.update { it.copy(stripBothEdges = on) } }
        switchRow(R.string.setting_scrub_only, R.string.setting_scrub_only_note, s.scrubOnlySection) { on -> store.update { it.copy(scrubOnlySection = on) } }
        switchRow(R.string.setting_home_search, R.string.setting_home_search_note, s.homeOpensSearch) { on -> store.update { it.copy(homeOpensSearch = on) } }
        row(R.string.setting_top, when (s.topContent) {
            TopContent.NOTHING -> R.string.setting_top_nothing
            TopContent.CLOCK -> R.string.setting_top_clock
            TopContent.CLOCK_AGENDA -> R.string.setting_top_clock_agenda
            TopContent.WIDGET -> R.string.setting_top_widget
        }) {
            choose(R.string.setting_top, listOf(R.string.setting_top_nothing, R.string.setting_top_clock, R.string.setting_top_clock_agenda, R.string.setting_top_widget), s.topContent.ordinal) { i ->
                chooseTopContent(TopContent.entries[i])
            }
        }
        if (s.topContent == TopContent.WIDGET) {
            val info = TopWidgets.info(this, s.topWidgetId)
            if (info != null) {
                row(R.string.setting_top_widget_pick, null, valueText = getString(R.string.setting_top_widget_change, info.loadLabel(packageManager))) { pickWidget() }
            } else {
                row(R.string.setting_top_widget_pick, null, R.string.setting_top_widget_unavailable) { pickWidget() }
            }
        }
        row(R.string.setting_top_height, null, if (s.topContent == TopContent.NOTHING) R.string.setting_top_height_note else R.string.setting_top_height_note_long,
            valueText = if (s.topHeightDp == Settings.TOP_HEIGHT_AUTO) getString(R.string.setting_top_height_auto) else getString(R.string.setting_top_height_value, s.topHeightDp)) {
            chooseTopHeight(s.topHeightDp)
        }

        // Task 005: weather (B) and agenda (C) settings. Each feature renders its own rows through these hooks.
        group(R.string.group_weather_agenda)
        dev.cleanroom.launcher.weather.WeatherSettings.render(rows, s)
        dev.cleanroom.launcher.agenda.AgendaSettings.render(rows, s)

        group(R.string.group_gestures)
        switchRow(R.string.setting_dot_show, R.string.setting_dot_show_note, s.dotShown) { on -> store.update { it.copy(dotShown = on) }; render() }
        switchRow(R.string.setting_dot_with_strip, R.string.setting_dot_with_strip_note, s.dotWithStrip) { on -> store.update { it.copy(dotWithStrip = on) } }
        row(R.string.setting_dot_gestures, null, if (s.dotShown) R.string.setting_dot_gestures_note else R.string.setting_dot_gestures_off,
            enabled = s.dotShown) {
            startActivity(Intent(this, HomeActivity::class.java).putExtra(Intents.EXTRA_OPEN_DOT_MENU, true))
            finish()
        }

        group(R.string.group_notifications)
        switchRowChecked(R.string.setting_notif, R.string.setting_notif_note, s.notificationsOn) { on ->
            if (!on) { store.update { it.copy(notificationsOn = false) }; true }
            else if (NotificationAccess.isGranted(this)) { store.update { it.copy(notificationsOn = true) }; true } // checked now, no dialog
            else { explainNotificationAccess(); false } // the switch stays off until access is really granted (06 §1.3)
        }
        if (s.notificationsOn && (application as LauncherApp).notifications.broken.value) {
            row(R.string.setting_notif_broken, null) { NotificationAccess.openAccessScreen(this, checkListener = true) }
        }
        val mediaAccess = NotificationAccess.isGranted(this)
        switchRowChecked(R.string.setting_media, if (mediaAccess) R.string.setting_media_note else R.string.setting_media_needs_access, s.mediaOnHome && mediaAccess) { on ->
            if (!on) { store.update { it.copy(mediaOnHome = false) }; true }
            else if (NotificationAccess.isGranted(this)) { store.update { it.copy(mediaOnHome = true) }; render(); true }
            else { store.update { it.copy(mediaOnHome = true) }; explainNotificationAccess(forMedia = true); false } // on once access is granted
        }
        switchRow(R.string.setting_notif_hide, R.string.setting_notif_hide_note, s.hideNotificationText) { on ->
            store.update { it.copy(hideNotificationText = on) }
        }

        switchRow(R.string.setting_applist_swipes, R.string.setting_applist_swipes_note, s.appListSwipes) { on ->
            store.update { it.copy(appListSwipes = on) }
        }
        row(R.string.setting_applist_preview,
            if (s.appListPreview == AppListPreview.FULL) R.string.setting_applist_preview_full else R.string.setting_applist_preview_indicator) {
            choose(R.string.setting_applist_preview, listOf(R.string.setting_applist_preview_full, R.string.setting_applist_preview_indicator),
                if (s.appListPreview == AppListPreview.FULL) 0 else 1) { i ->
                store.update { it.copy(appListPreview = if (i == 0) AppListPreview.FULL else AppListPreview.INDICATOR) }
            }
        }
        row(R.string.setting_group_preview, when (s.groupPreview) {
            GroupPreview.SUMMARY -> R.string.setting_group_preview_summary
            GroupPreview.NEWEST -> R.string.setting_group_preview_newest
            GroupPreview.OLDEST -> R.string.setting_group_preview_oldest
        }) {
            choose(R.string.setting_group_preview, listOf(R.string.setting_group_preview_summary, R.string.setting_group_preview_newest, R.string.setting_group_preview_oldest),
                s.groupPreview.ordinal) { i -> store.update { it.copy(groupPreview = GroupPreview.entries[i]) } }
        }
        switchRow(R.string.setting_call_progress, R.string.setting_call_progress_note, s.showCallProgress) { on ->
            store.update { it.copy(showCallProgress = on) }
        }
        switchRow(R.string.setting_notif_last, R.string.setting_notif_last_note, s.showLastMessages) { on ->
            store.update { it.copy(showLastMessages = on) }
        }

        group(R.string.group_search)
        switchRow(R.string.setting_contacts, R.string.setting_contacts_note, s.searchContacts) { on ->
            store.update { it.copy(searchContacts = on) }
            if (on && !granted(Manifest.permission.READ_CONTACTS)) permission.launch(Manifest.permission.READ_CONTACTS)
        }
        switchRow(R.string.setting_device_settings, R.string.setting_device_settings_note, s.searchSettings) { on ->
            store.update { it.copy(searchSettings = on) }
        }
        if (BuildConfig.SMS_SEARCH) {
            switchRow(R.string.setting_messages, R.string.setting_messages_note, s.searchMessages) { on ->
                store.update { it.copy(searchMessages = on) }
                if (on && !granted(Manifest.permission.READ_SMS)) permission.launch(Manifest.permission.READ_SMS)
            }
        }
        switchRow(R.string.setting_web, R.string.setting_web_note, s.webSearchRow) { on -> store.update { it.copy(webSearchRow = on) } }
        // The Google app is offered only while it is installed and handles the web-search action (C07.2).
        val googleOk = GoogleApp.usable(this)
        val target = if (s.webTarget == WebTarget.GOOGLE && googleOk) WebTarget.GOOGLE else WebTarget.BROWSER
        row(R.string.setting_web_target, if (target == WebTarget.GOOGLE) R.string.setting_web_target_google else R.string.setting_web_target_browser,
            enabled = s.webSearchRow) {
            if (!googleOk) choose(R.string.setting_web_target, listOf(R.string.setting_web_target_browser), 0) { }
            else choose(R.string.setting_web_target, listOf(R.string.setting_web_target_browser, R.string.setting_web_target_google), target.ordinal) { i ->
                store.update { it.copy(webTarget = WebTarget.entries[i]) }
            }
        }
        switchRow(R.string.setting_store_row, R.string.setting_store_row_note, s.appStoreRow) { on -> store.update { it.copy(appStoreRow = on) } }
        row(R.string.setting_density, when (s.density) {
            Density.FEWEST -> R.string.setting_density_fewest
            Density.STANDARD -> R.string.setting_density_standard
            Density.MOST -> R.string.setting_density_most
        }) {
            choose(R.string.setting_density, listOf(R.string.setting_density_fewest, R.string.setting_density_standard, R.string.setting_density_most),
                s.density.ordinal) { i -> store.update { it.copy(density = Density.entries[i]) } }
        }
    }

    /** Hook for the widget picker (home worker): content "widget" starts the bind flow; the other two just store the choice. */
    private fun chooseTopContent(c: TopContent) {
        // "Widget": an already chosen widget that can still be shown is kept; otherwise the user picks one now.
        if (c == TopContent.WIDGET && TopWidgets.info(this, store.current().topWidgetId) == null) { pickWidget(); return }
        store.update { it.copy(topContent = c) }
        // Task 005 C1: the calendar permission is asked when the agenda is chosen for the top area.
        if (c == TopContent.CLOCK_AGENDA) dev.cleanroom.launcher.agenda.AgendaSettings.onAgendaChosen(rows)
    }

    // ------------------------------------------------------------------ widget choice (task 004 B4)

    private class PendingWidget(val id: Int, val info: AppWidgetProviderInfo)
    private var pendingWidget: PendingWidget? = null

    /** Lists the installed widgets; the chosen one is bound (permission screen if the platform asks) and configured if it needs to be. */
    private fun pickWidget() {
        val infos = try { AppWidgetManager.getInstance(this).installedProviders } catch (e: Exception) { emptyList() }
        if (infos.isEmpty()) { android.widget.Toast.makeText(this, R.string.widget_none_available, android.widget.Toast.LENGTH_SHORT).show(); return }
        val pm = packageManager
        val sorted = infos.sortedBy { it.loadLabel(pm).toString().lowercase() }
        val labels = sorted.map { i ->
            val app = try { pm.getApplicationLabel(pm.getApplicationInfo(i.provider.packageName, 0)).toString() } catch (e: Exception) { i.provider.packageName }
            "${i.loadLabel(pm).toString().trim()} ($app)"
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle(R.string.widget_pick_title)
            .setItems(labels) { _, which -> startWidgetBind(sorted[which]) }
            .setNegativeButton(android.R.string.cancel, null).show()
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

    private fun failWidget() = android.widget.Toast.makeText(this, R.string.widget_failed, android.widget.Toast.LENGTH_SHORT).show()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_WIDGET_BIND -> if (resultCode == RESULT_OK) afterBind() else dropPendingWidget()
            REQ_WIDGET_CONFIG -> if (resultCode == RESULT_OK) finishWidget() else dropPendingWidget() // cancelled: nothing changes
        }
    }

    /** Top area height: automatic, or a slider from none to most of the screen (task 004 B4) with the snap of answer 007 §2. */
    private fun chooseTopHeight(currentDp: Int) {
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
        AlertDialog.Builder(this).setTitle(R.string.setting_top_height).setView(box)
            .setPositiveButton(R.string.setting_top_height_ok, null).setOnDismissListener { render() }.show()
    }

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** 06 §1.3: explain first, then open the system's notification-access screen. */
    private fun explainNotificationAccess(forMedia: Boolean = false) {
        AlertDialog.Builder(this)
            .setTitle(if (forMedia) R.string.media_explain_title else R.string.notif_explain_title)
            .setMessage(if (forMedia) R.string.media_explain_message else R.string.notif_explain_message)
            .setPositiveButton(R.string.notif_explain_continue) { _, _ ->
                awaitingAccess = !forMedia // the media row needs access only; it does not turn the notifications switch on
                NotificationAccess.openAccessScreen(this, checkListener = true)
            }
            .setNeutralButton(R.string.notif_explain_details) { _, _ -> NotificationAccess.openAppDetails(this) }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { render() }
            .show()
    }

    // ------------------------------------------------------------------ building blocks

    /** Plain grey press ripple; no theme selector, so no focus/selected tint can show (round 3 visual 2). */
    private fun View.setPressBackground() {
        background = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33FFFFFF), null, android.graphics.drawable.ColorDrawable(Color.WHITE))
        defaultFocusHighlightEnabled = false
    }

    private fun header() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dpi(8f), dpi(8f), dpi(24f), dpi(8f))
        }
        bar.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_arrow_back)
            contentDescription = getString(R.string.settings_back)
            setPressBackground()
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dpi(48f), dpi(48f)))
        bar.addView(TextView(this).apply {
            setText(R.string.settings_title); textSize = 28f; setTextColor(Color.WHITE)
            setPaddingRelative(dpi(8f), 0, 0, 0); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        content.addView(bar)
    }

    private fun group(title: Int) {
        val header = TextView(this)
        if (title == R.string.group_search) searchGroupHeader = header
        content.addView(header.apply {
            setText(title); textSize = 13f; setTextColor(getColor(R.color.accent)); isAllCaps = true; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(dpi(24f), dpi(24f), dpi(24f), dpi(4f))
        })
    }

    private fun row(
        title: Int, value: Int?, note: Int? = null, valueText: String? = null, enabled: Boolean = true, onClick: () -> Unit,
    ) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(24f), dpi(14f), dpi(24f), dpi(14f))
            minimumHeight = dpi(64f)
            isClickable = true
            alpha = if (enabled) 1f else 0.45f
            setPressBackground()
            if (enabled) setOnClickListener { onClick() } else isEnabled = false
        }
        r.addView(TextView(this).apply { setText(title); textSize = 17f; setTextColor(Color.WHITE) ; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }, LinearLayout.LayoutParams(-1, -2))
        if (value != null) r.addView(TextView(this).apply { setText(value); textSize = 14f; setTextColor(getColor(R.color.accent)) ; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }, LinearLayout.LayoutParams(-1, -2))
        if (valueText != null) r.addView(TextView(this).apply { text = valueText; textSize = 14f; setTextColor(getColor(R.color.accent)) ; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }, LinearLayout.LayoutParams(-1, -2))
        if (note != null) r.addView(TextView(this).apply { setText(note); textSize = 13f; setTextColor(getColor(R.color.on_surface_dim)) ; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }, LinearLayout.LayoutParams(-1, -2))
        content.addView(r, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun switchRow(title: Int, note: Int, checked: Boolean, onChange: (Boolean) -> Unit) =
        switchRowChecked(title, note, checked) { onChange(it); true }

    /** [onChange] returns whether the new state is accepted; if not, the switch is drawn off/on as before at once. */
    private fun switchRowChecked(title: Int, note: Int, checked: Boolean, onChange: (Boolean) -> Boolean) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(24f), dpi(14f), dpi(24f), dpi(14f))
            minimumHeight = dpi(64f)
            isClickable = true
            setPressBackground()
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply { setText(title); textSize = 17f; setTextColor(Color.WHITE); textAlignment = View.TEXT_ALIGNMENT_VIEW_START }, LinearLayout.LayoutParams(-1, -2))
        texts.addView(TextView(this).apply { setText(note); textSize = 13f; setTextColor(getColor(R.color.on_surface_dim)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START }, LinearLayout.LayoutParams(-1, -2))
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw = Switch(this).apply {
            isChecked = checked
            isClickable = false // the whole row is the target
        }
        r.addView(sw)
        r.setOnClickListener {
            val on = !sw.isChecked
            sw.isChecked = on
            if (!onChange(on)) sw.isChecked = !on
        }
        content.addView(r, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun choose(title: Int, options: List<Int>, current: Int, apply: (Int) -> Unit) =
        chooseText(title, options.map { getString(it) }, current, apply)

    private fun chooseText(title: Int, options: List<String>, current: Int, apply: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(options.toTypedArray(), current) { d, which ->
                apply(which); d.dismiss(); render()
            }
            .show()
    }

    private companion object {
        const val REQ_WIDGET_BIND = 7100
        const val REQ_WIDGET_CONFIG = 7101
    }
}
