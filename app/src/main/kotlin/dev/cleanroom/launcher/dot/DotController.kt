package dev.cleanroom.launcher.dot

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.Insets
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.theme.LightDark
import dev.cleanroom.launcher.theme.Variants
import dev.cleanroom.launcher.ui.dpi

/** What the controller needs from Home. */
interface DotHome {
    val context: Context
    fun entries(): List<AppEntry>
    /** All apps in the app list's order. */
    fun orderedEntries(): List<AppEntry>
    /** Launches like a tap in the app list (not a search launch); opening animation from [from]. */
    fun launchApp(e: AppEntry, from: View)
    fun openSearch()
    /** Task 005 C1: the built-in agenda sheet. */
    fun openAgenda()
    /** Task 005 C1: asked when the agenda action is assigned (spec 05 §2's rule for actions that need a permission). */
    fun requestCalendarPermission(onResult: (Boolean) -> Unit)
    fun openAppListTop()
    fun expandShade()
    fun expandQuickSettings()
    fun openSettings()
    /** Locks, after the chosen animation (032); false: the access is missing. */
    fun lockScreen(): Boolean
    /** Starts an external activity from [from]; false if it could not be started. */
    fun startExternal(i: Intent, from: View): Boolean
    fun markAway()
    fun toast(res: Int)
    fun resetToHome()
    /** True when plain Home is showing (not the list, search, reorder). */
    fun homeShowing(): Boolean
    /** Which of the views that carry the button is showing (003 A05.3). */
    fun currentView(): DotView
    fun openAccessibilitySettings()
    fun openAppInfo()
}

/** The views that show the button (Home and the app list); [OTHER] is search, reorder or not ready. */
enum class DotView { HOME, LIST, OTHER }

/**
 * Glue of the dot button: owns its views, the assignments' icons, launching of assigned actions, the options menu and
 * the picker, and the return-to-menu logic of spec 05 §9.
 */
class DotController(private val home: DotHome, private val app: LauncherApp) : DotHost {
    private val ctx = home.context
    private val handler = Handler(Looper.getMainLooper())
    private var assignments: DotMap = emptyMap()
    /** False until the stored assignments are read: the button is not drawn before (it would show the wrong state). */
    private var loaded = false
    private var wantShown = false
    /** The button sits in the bottom-left corner (it follows a left letter strip, or not: Home decides). */
    var onLeft = false
        private set
    private var shown = false
    /** The chosen button symbol id, or null to follow the tap action (003 A05.4). */
    private var iconChoice: String? = null

    val effects = DotEffectsView(ctx)
    val button = DotButton(ctx, this)
    val menu = DotMenuPanel(ctx) { a, cb -> app.dotResolver.load(a, entryMap(), cb) }
    val picker = DotPicker(ctx, app, app.dotShortcuts)
    val chooser = DotIconChooser(ctx, app.dotResolver.pictures)
    val snack = DotSnack(ctx)
    val torch = DotTorch(ctx)

    private var pickerFromMenu = false
    private var pickerOpenedAt = 0L
    private val unsetIcon: DotIcon get() = app.dotResolver.pictures.ownForButton(R.drawable.ic_dot_unset)
    private var returnToMenu: Runnable? = null
    /** The view (Home or app list) the menu was opened in; the return after the picker or chooser goes back there (A05.3). */
    private var origin = DotView.HOME

    private fun entryMap(): Map<EntryKey, AppEntry> = home.entries().associateBy { it.key }

    /** Adds the views to Home's root, in the right z-order (menu and picker above the content, the halo above everything). */
    /** Task 007 B: every surface of the dot button takes the new theme at once (the open menu, picker and chooser too). */
    fun applyTheme(t: dev.cleanroom.launcher.theme.Theme) {
        button.applyTheme(t); menu.applyTheme(t); picker.applyTheme(t); chooser.applyTheme(t); snack.applyTheme(t)
    }

    fun attach(root: FrameLayout) {
        root.addView(button, FrameLayout.LayoutParams(button.touchSize, button.touchSize, Gravity.BOTTOM or Gravity.RIGHT))
        root.addView(effects, FrameLayout.LayoutParams(-1, -1)) // below the menu and picker: no halo over their rows
        root.addView(menu, FrameLayout.LayoutParams(-1, -1))
        root.addView(chooser, FrameLayout.LayoutParams(-1, -1))
        root.addView(picker, FrameLayout.LayoutParams(-1, -1))
        root.addView(snack, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        button.visibility = View.GONE
        picker.builtins = { DotBuiltins.available(ctx, torch) }
        menu.onGesture = { g -> menu.close(notify = false, animate = false); openPicker(g, fromMenu = true) }
        menu.onHideButton = {
            app.settings.update { it.copy(dotShown = false) }
            snack.show(ctx.getString(R.string.dot_hide_msg, ctx.getString(R.string.cat_dot)), ctx.getString(R.string.dot_hide_open)) {
                ctx.startActivity(dev.cleanroom.launcher.Intents.settings(ctx, dev.cleanroom.launcher.settings.SettingsCategory.DOT))
            }
        }
        menu.onChangeIcon = { menu.close(notify = false, animate = false); chooser.open(iconChoice); pickerOpenedAt = SystemClock.elapsedRealtime() }
        menu.onOpenSettings = { cancelPending(); home.openSettings() }
        chooser.onChoose = { id -> app.dot.setIcon(id); closeChooser() }
        chooser.onBack = { closeChooser() }
        picker.onChoose = { a ->
            app.dot.assign(pickerGesture, a)
            if (a is DotAction.Builtin && a.builtinId == DotAction.Builtin.FLASHLIGHT) torch.start()
            if (a is DotAction.Builtin && a.builtinId == DotAction.Builtin.LOCK_SCREEN && !LockService.enabled(ctx)) askLockAccess()
            else if (a is DotAction.Builtin && a.builtinId == DotAction.Builtin.AGENDA && needsCalendarAsk()) askCalendar()
            else closePicker(wantMenu = true)
        }
        picker.onClear = { app.dot.clear(pickerGesture); closePicker(wantMenu = true) }
        picker.onBack = { closePicker(wantMenu = true) }
    }

    private var pickerGesture = Gesture.TAP

    // ---- geometry shared with Home

    private val margin get() = ctx.dpi(12f)
    /** Space the strip's band must leave above the nav inset: margin, the touch target and a gap. */
    val bandReserve get() = margin + button.touchSize + ctx.dpi(8f)
    /** Width of the side column the button occupies (03 §1: favorites never sit under it). */
    val sideColumn get() = margin + button.touchSize
    /** Height the button's touch area takes from the gesture-exclusion allowance of its edge. */
    val exclusionHeight get() = button.touchSize

    private var lastBars: Insets = Insets.NONE

    /** Density, font scale or screen layout changed: re-size the button and re-apply the margins. */
    private var lastLocales = ctx.resources.configuration.locales.toLanguageTags()

    private var lastDpi = ctx.resources.configuration.densityDpi

    fun onConfigurationChanged() {
        val loc = ctx.resources.configuration.locales.toLanguageTags()
        if (loc != lastLocales) { lastLocales = loc; app.dotResolver.localeChanged(); ensureResolved(); refreshButton(animate = false) }
        // The icons keep their size in dp and are drawn again, sharp, for the new density.
        val dpi = ctx.resources.configuration.densityDpi
        if (dpi != lastDpi) { lastDpi = dpi; app.dotResolver.invalidate("*"); ensureResolved(); refreshButton(animate = false) }
        button.onDensityChanged()
        val lp = button.layoutParams as FrameLayout.LayoutParams
        lp.width = button.touchSize; lp.height = button.touchSize
        button.layoutParams = lp
        applyInsets(lastBars, onLeft)
        menu.requestLayout()
    }

    /** [buttonLeft]: the button sits in the bottom-left corner (setting "move the button with the strip" and a left strip). */
    fun applyInsets(bars: Insets, buttonLeft: Boolean) {
        this.onLeft = buttonLeft
        lastBars = bars
        val lp = button.layoutParams as FrameLayout.LayoutParams
        lp.gravity = Gravity.BOTTOM or if (buttonLeft) Gravity.LEFT else Gravity.RIGHT
        lp.bottomMargin = bars.bottom + margin
        lp.leftMargin = if (buttonLeft) bars.left + margin else 0
        lp.rightMargin = if (buttonLeft) 0 else bars.right + margin
        button.layoutParams = lp
        picker.setInsets(bars.left, bars.top, bars.right, bars.bottom)
        menu.setInsets(bars.bottom, margin + button.touchSize + ctx.dpi(8f))
        chooser.setInsets(bars.bottom, margin + button.touchSize + ctx.dpi(8f))
        snack.setInsets(bars.bottom, bars.left, bars.right, band = bandReserve, sideExtra = sideColumn, buttonLeft = buttonLeft)
    }

    /** True when the point (in Home's root coordinates) is on the visible button. */
    fun hits(x: Float, y: Float): Boolean =
        button.visibility == View.VISIBLE && button.alpha > 0.05f &&
            x >= button.left && x <= button.right && y >= button.top && y <= button.bottom

    // ---- visibility

    /** Fades the button in or out (about 150 ms, spec 05 §1). */
    /** Before Home's first frame: the button is in it, without a fade (task 011 A1). */
    var atOnce = false

    /** Task 031 D: the button leaves with Home, by [leave] and [left], and not by a fade of its own. */
    private var led = false
    fun leave(a: Float) { if (led) button.alpha = a }
    fun left() { if (led) { led = false; button.visibility = View.GONE } }

    /** [withHome]: a hidden button leaves by [leave]. */
    fun setShown(show: Boolean, withHome: Boolean = false) {
        wantShown = show
        if (show && !tapFaceReady()) return // appears with the right face (see onAssignments / refreshButton)
        if (show == shown && (show == (button.visibility == View.VISIBLE))) return
        shown = show
        led = !show && withHome
        button.passive = !show
        button.animate().cancel()
        if (show) {
            button.resetTouch()
            refreshButton(animate = false)
            if (button.visibility != View.VISIBLE) button.alpha = 0f
            button.visibility = View.VISIBLE
            if (atOnce) button.alpha = 1f else button.animate().alpha(1f).setDuration(FADE_MS).start()
        } else {
            button.resetTouch()
            if (!led) button.animate().alpha(0f).setDuration(FADE_MS).withEndAction { if (!shown) button.visibility = View.GONE }.start()
        }
    }

    // ---- assignments and icons

    /** The icon choice changed (or was read): the button shows it at once. */
    fun onIcon(id: String?) {
        iconChoice = id?.takeIf { DotSymbols.find(it) != null }
        if (loaded) { refreshButton(animate = true); if (wantShown) setShown(true) }
    }

    fun onAssignments(m: DotMap) {
        assignments = m
        iconChoice = app.dot.icon.value?.takeIf { DotSymbols.find(it) != null }
        if (m.values.any { (it.action as? DotAction.Builtin)?.builtinId == DotAction.Builtin.FLASHLIGHT }) torch.start()
        loaded = true
        ensureResolved()
        refreshButton(animate = true)
        if (wantShown) setShown(true)
    }

    /** Assignments are known and, if tap is assigned, its icon is (from memory, the saved copy or a direct lookup). */
    private fun tapFaceReady(): Boolean {
        if (!loaded) return false
        if (iconChoice != null) return true // a chosen symbol needs no lookup
        val tap = assignments[Gesture.TAP]?.action ?: return true
        return app.dotResolver.cached(tap) != null || tap.id in attempted
    }
    /** Actions whose lookup finished without a result (the generic symbol is then the best face there is). */
    private val attempted = HashSet<String>()

    fun onEntriesChanged() { ensureResolved() }

    fun onPackageTouched(pkg: String) {
        app.dotResolver.invalidate(pkg)
        ensureResolved()
    }

    private fun ensureResolved() {
        val em by lazy { entryMap() }
        fun look(act: DotAction, then: () -> Unit = {}) = app.dotResolver.load(act, em) { attempted.add(act.id); refreshButton(animate = true); if (wantShown) setShown(true); then() }
        // The icon at rest first: with none saved yet the button waits for it, the previews' icons can follow (027 B).
        val rest = assignments[Gesture.TAP]?.action
        val others = assignments.filterKeys { it != Gesture.TAP }.values.map { it.action }
        if (rest == null) others.forEach { look(it) }
        else if (iconChoice == null && !tapFaceReady()) look(rest) { others.forEach { look(it) } }
        else { look(rest); others.forEach { look(it) } }
    }

    private fun refreshButton(animate: Boolean) {
        button.refreshNormal(animate && shown) // before it shows there is nothing to fade from
        val tap = assignments[Gesture.TAP]?.action
        val r = tap?.let { app.dotResolver.cached(it) }
        button.setLabel(r?.spoken ?: ctx.getString(R.string.dot_label_unset))
    }

    override fun isAssigned(g: Gesture) = assignments.containsKey(g)
    override fun iconFor(g: Gesture): DotIcon? = assignments[g]?.action?.let { app.dotResolver.cached(it)?.buttonIcon }
    // Task 010 C1: following the tap action, the face is the app's icon in the pack's style (previews keep [iconFor]).
    override fun normalIcon(): DotIcon = iconChoice?.let { symbolIcon(it) }
        ?: assignments[Gesture.TAP]?.action?.let { app.dotResolver.cached(it)?.normalIcon } ?: unsetIcon

    private fun symbolIcon(id: String): DotIcon? = DotSymbols.find(id)?.let { app.dotResolver.pictures.ownForButton(it.drawable) }
    override fun spokenName(g: Gesture): String? = assignments[g]?.action?.let { app.dotResolver.cached(it)?.spoken }

    override fun halo(button: DotButton, strength: HaloStrength) {
        val a = IntArray(2); val b = IntArray(2)
        button.getLocationOnScreen(a); effects.getLocationOnScreen(b)
        effects.halo(a[0] - b[0] + button.width / 2f, a[1] - b[1] + button.height / 2f, button.haloInnerRadius, strength)
    }

    // ---- running

    override fun run(g: Gesture) {
        val a = assignments[g]
        if (a == null) {
            if (g == Gesture.TAP) openPicker(Gesture.TAP, fromMenu = false)
            return
        }
        execute(a.action)
    }

    private fun execute(a: DotAction) {
        effects.fadeOutNow() // the halo belongs to the button: it must not linger over the screen the action opens
        when (a) {
            is DotAction.App -> {
                // Straight to the platform for this one app: works before the full app list has loaded (spec 05 §5, §10).
                val e = home.entries().firstOrNull { it.key.component == a.component && it.key.serial == a.serial }
                    ?: app.repo.resolveDirect(a.component, a.serial)
                if (e == null) home.toast(R.string.dot_unavailable) else home.launchApp(e, button)
            }
            is DotAction.Shortcut -> {
                val bounds = Rect().also { button.getGlobalVisibleRect(it) }
                val opts = ActivityOptions.makeScaleUpAnimation(button, 0, 0, button.width, button.height).toBundle()
                if (app.dotShortcuts.start(a.packageName, a.shortcutId, a.serial, bounds, opts)) home.markAway()
                else home.toast(R.string.dot_unavailable)
            }
            is DotAction.Builtin -> when (a.builtinId) {
                DotAction.Builtin.SEARCH -> home.openSearch()
                DotAction.Builtin.AGENDA -> home.openAgenda()
                DotAction.Builtin.APP_LIST -> home.openAppListTop()
                DotAction.Builtin.SHADE -> home.expandShade()
                DotAction.Builtin.QUICK_SETTINGS -> home.expandQuickSettings()
                DotAction.Builtin.SETTINGS -> home.openSettings()
                DotAction.Builtin.FLIP_LIGHT_DARK -> flipLightDark()
                DotAction.Builtin.CAMERA -> if (!home.startExternal(Intent(MediaStore.ACTION_IMAGE_CAPTURE), button)) home.toast(R.string.dot_unavailable)
                DotAction.Builtin.FLASHLIGHT -> if (torch.toggle() == DotTorch.Result.UNAVAILABLE) home.toast(R.string.dot_msg_flash_unavailable)
                DotAction.Builtin.LOCK_SCREEN -> if (!home.lockScreen()) lockMissing()
                DotAction.Builtin.WORK_PROFILE -> when (DotWork.toggle(ctx)) {
                    DotWork.Result.NONE -> home.toast(R.string.dot_msg_no_work)
                    DotWork.Result.REFUSED -> home.toast(R.string.dot_msg_work_refused)
                    else -> Unit
                }
                else -> Unit
            }
        }
    }

    fun lockMissing() { snack.show(ctx.getString(R.string.dot_msg_lock_missing), ctx.getString(R.string.dot_msg_open_system)) { home.openAccessibilitySettings() } }

    /** Task 014 B1/B2: the open view stays. Leaving "Follow the system" or "Day and night" is said, with one tap back. */
    private fun flipLightDark() {
        val before = app.themes.flip()
        val (message, back) = when (before) {
            LightDark.SYSTEM -> R.string.flip_left_system to R.string.flip_left_system_back
            LightDark.DAY_NIGHT -> R.string.flip_left_day_night to R.string.flip_left_day_night_back
            else -> return snack.hideNow() // a second flip: the offer no longer applies
        }
        snack.show(ctx.getString(message), ctx.getString(back)) { app.settings.update { Variants.setMode(it, before, BuildConfig.DEBUG) } }
    }

    // ---- menu and picker

    override fun openMenu() {
        if (picker.isOpen || menu.isOpen || chooser.isOpen) return
        cancelPending()
        origin = home.currentView()
        menu.open(assignments)
    }

    /** Settings entry (spec 05 §9): show Home, then open the menu after about 400 ms. */
    /** Settings asked for the menu and it is about to open. */
    var menuPending = false; private set

    fun openMenuFromSettings(enabled: Boolean) {
        if (!enabled) return
        dismissAll()
        home.resetToHome()
        // A Home that had to be made anew (the launcher was ended meanwhile) may need longer than one that was there.
        var tries = 40
        returnToMenu = object : Runnable {
            override fun run() {
                if (!home.homeShowing() && --tries > 0) { handler.postDelayed(this, 250); return }
                returnToMenu = null; menuPending = false
                app.settingsFinishedAt = SystemClock.uptimeMillis() // the system's own HOME intent may still come: it must not close the menu (QA r26 p1)
                if (home.homeShowing()) openMenu()
            }
        }
        menuPending = true
        handler.postDelayed(returnToMenu!!, 400)
    }

    private fun openPicker(g: Gesture, fromMenu: Boolean) {
        cancelPending()
        pickerGesture = g
        pickerFromMenu = fromMenu
        pickerOpenedAt = SystemClock.elapsedRealtime()
        if (!fromMenu) origin = home.currentView()
        picker.open(g, assignments[g]?.action, home.orderedEntries(), tip = !fromMenu)
    }

    /** After a choice, removal or Back: close the picker and, once and within 5 minutes, reopen the menu 250 ms later. */
    private fun closePicker(wantMenu: Boolean) {
        picker.close()
        val back = pickerFromMenu && wantMenu && SystemClock.elapsedRealtime() - pickerOpenedAt <= RETURN_WINDOW_MS
        pickerFromMenu = false
        if (!back) return
        scheduleMenuReturn()
    }

    /** About 250 ms later the menu comes back, in the view it was opened from (A05.3). */
    private fun scheduleMenuReturn() {
        returnToMenu = Runnable { returnToMenu = null; if (home.currentView() == origin && !picker.isOpen && !chooser.isOpen) openMenu() }
        handler.postDelayed(returnToMenu!!, 250)
    }

    private fun closeChooser() {
        chooser.close()
        if (SystemClock.elapsedRealtime() - pickerOpenedAt <= RETURN_WINDOW_MS) scheduleMenuReturn() else Unit
    }

    /** First assignment of the lock action: say what the access is for and offer the system screen (A05.5). */
    private fun askLockAccess() {
        picker.hideKeyboard() // typed in the search field: the dialog must not open over the keyboard
        android.app.AlertDialog.Builder(ctx)
            .setTitle(R.string.dot_lock_dialog_title)
            .setMessage(R.string.dot_lock_dialog_message)
            .setPositiveButton(R.string.dot_lock_dialog_open) { _, _ -> home.openAccessibilitySettings() }
            .setNeutralButton(R.string.dot_lock_dialog_info) { _, _ -> home.openAppInfo() }
            .setNegativeButton(R.string.dot_lock_dialog_later, null)
            .setOnDismissListener { closePicker(wantMenu = true) }
            .let { dev.cleanroom.launcher.ui.HomeDialogs.track(dev.cleanroom.launcher.ui.HomeDialogs.showThemed(it)) }
    }

    /** Task 005 C1: the agenda needs the calendar permission; it is asked when the action is assigned, not when the gesture is made. */
    private fun needsCalendarAsk() = ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
        !app.agenda.blockedForever(ctx as? android.app.Activity)

    private fun askCalendar() {
        picker.hideKeyboard()
        home.requestCalendarPermission { closePicker(wantMenu = true) }
    }

    private fun cancelPending() { returnToMenu?.let { handler.removeCallbacks(it) }; returnToMenu = null; menuPending = false }

    /** Home button, reset: plain Home, without the menu (spec 05 §9). */
    fun dismissAll() {
        cancelPending()
        pickerFromMenu = false
        picker.close(animate = false)
        chooser.close()
        menu.close(notify = false, animate = false)
    }

    /** Back: closes the picker (returning to the menu) or the menu. True if something was closed. */
    fun onBack(): Boolean {
        if (chooser.isOpen) { closeChooser(); return true }
        if (picker.isOpen) { closePicker(wantMenu = true); return true }
        if (menu.isOpen) { menu.close(); return true }
        return false
    }

    val overlayOpen get() = picker.isOpen || menu.isOpen || chooser.isOpen

    fun onOrderChanged() { if (picker.isOpen) picker.updateApps(home.orderedEntries()) }

    companion object {
        const val FADE_MS = 150L
        const val RETURN_WINDOW_MS = 5 * 60 * 1000L
    }
}
