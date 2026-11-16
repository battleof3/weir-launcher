package dev.cleanroom.launcher.dot

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.Insets
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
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
    fun openAppListTop()
    fun expandShade()
    fun expandQuickSettings()
    fun openSettings()
    /** Starts an external activity from [from]; false if it could not be started. */
    fun startExternal(i: Intent, from: View): Boolean
    fun markAway()
    fun toast(res: Int)
    fun resetToHome()
    /** True when plain Home is showing (not the list, search, reorder). */
    fun homeShowing(): Boolean
}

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
    private var stripLeft = false
    private var shown = false

    val effects = DotEffectsView(ctx)
    val button = DotButton(ctx, this)
    val menu = DotMenuPanel(ctx) { a, cb -> app.dotResolver.load(a, entryMap(), cb) }
    val picker = DotPicker(ctx, app, app.dotShortcuts)

    private var pickerFromMenu = false
    private var pickerOpenedAt = 0L
    private val unsetIcon: DotIcon by lazy {
        val px = ctx.dpi(48f)
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        ctx.getDrawable(R.drawable.ic_dot_unset)!!.also { it.setBounds(0, 0, px, px); it.draw(Canvas(b)) }
        DotIcon(b, true)
    }
    private var returnToMenu: Runnable? = null

    private fun entryMap(): Map<EntryKey, AppEntry> = home.entries().associateBy { it.key }

    /** Adds the views to Home's root, in the right z-order (menu and picker above the content, the halo above everything). */
    fun attach(root: FrameLayout) {
        root.addView(button, FrameLayout.LayoutParams(button.touchSize, button.touchSize, Gravity.BOTTOM or Gravity.RIGHT))
        root.addView(effects, FrameLayout.LayoutParams(-1, -1)) // below the menu and picker: no halo over their rows
        root.addView(menu, FrameLayout.LayoutParams(-1, -1))
        root.addView(picker, FrameLayout.LayoutParams(-1, -1))
        button.visibility = View.GONE
        menu.onGesture = { g -> menu.close(notify = false); openPicker(g, fromMenu = true) }
        menu.onHideButton = { app.settings.update { it.copy(dotShown = false) }; home.toast(R.string.dot_hide_note) }
        picker.onChoose = { a ->
            app.dot.assign(pickerGesture, a)
            closePicker(wantMenu = true)
        }
        picker.onClear = { app.dot.clear(pickerGesture); closePicker(wantMenu = true) }
        picker.onBack = { closePicker(wantMenu = true) }
    }

    private var pickerGesture = Gesture.TAP

    // ---- geometry shared with Home

    private val margin get() = ctx.dpi(12f)
    /** Space the strip's band must leave above the nav inset: margin, the touch target and a gap. */
    val bandReserve get() = margin + button.touchSize + ctx.dpi(8f)
    /** Width of the side column the button occupies (03 §1: favourites never sit under it). */
    val sideColumn get() = margin + button.touchSize
    /** Height the button's touch area takes from the gesture-exclusion allowance of its edge. */
    val exclusionHeight get() = button.touchSize

    private var lastBars: Insets = Insets.NONE

    /** Density, font scale or screen layout changed: re-size the button and re-apply the margins. */
    fun onConfigurationChanged() {
        button.onDensityChanged()
        val lp = button.layoutParams as FrameLayout.LayoutParams
        lp.width = button.touchSize; lp.height = button.touchSize
        button.layoutParams = lp
        applyInsets(lastBars, stripLeft)
        menu.requestLayout()
    }

    fun applyInsets(bars: Insets, stripLeft: Boolean) {
        this.stripLeft = stripLeft
        lastBars = bars
        val lp = button.layoutParams as FrameLayout.LayoutParams
        lp.gravity = Gravity.BOTTOM or if (stripLeft) Gravity.LEFT else Gravity.RIGHT
        lp.bottomMargin = bars.bottom + margin
        lp.leftMargin = if (stripLeft) bars.left + margin else 0
        lp.rightMargin = if (stripLeft) 0 else bars.right + margin
        button.layoutParams = lp
        picker.setInsets(bars.left, bars.top, bars.right, bars.bottom)
        menu.setInsets(bars.bottom)
    }

    /** True when the point (in Home's root coordinates) is on the visible button. */
    fun hits(x: Float, y: Float): Boolean =
        button.visibility == View.VISIBLE && button.alpha > 0.05f &&
            x >= button.left && x <= button.right && y >= button.top && y <= button.bottom

    // ---- visibility

    /** Fades the button in or out (about 150 ms, spec 05 §1). */
    fun setShown(show: Boolean) {
        wantShown = show
        if (show && !tapFaceReady()) return // appears with the right face (see onAssignments / refreshButton)
        if (show == shown && (show == (button.visibility == View.VISIBLE))) return
        shown = show
        button.animate().cancel()
        if (show) {
            button.resetTouch()
            refreshButton(animate = false)
            if (button.visibility != View.VISIBLE) button.alpha = 0f
            button.visibility = View.VISIBLE
            button.animate().alpha(1f).setDuration(FADE_MS).start()
        } else {
            button.resetTouch()
            button.animate().alpha(0f).setDuration(FADE_MS).withEndAction { if (!shown) button.visibility = View.GONE }.start()
        }
    }

    // ---- assignments and icons

    fun onAssignments(m: DotMap) {
        assignments = m
        loaded = true
        ensureResolved()
        refreshButton(animate = true)
        if (wantShown) setShown(true)
    }

    /** Assignments are known and, if tap is assigned, its icon is (from memory, the saved copy or a direct lookup). */
    private fun tapFaceReady(): Boolean {
        if (!loaded) return false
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
        for (a in assignments.values) {
            val act = a.action
            app.dotResolver.load(act, em) { attempted.add(act.id); refreshButton(animate = true); if (wantShown) setShown(true) }
        }
    }

    private fun refreshButton(animate: Boolean) {
        button.refreshNormal(animate)
        val tap = assignments[Gesture.TAP]?.action
        val r = tap?.let { app.dotResolver.cached(it) }
        button.setLabel(r?.spoken ?: ctx.getString(R.string.dot_label_unset))
    }

    override fun isAssigned(g: Gesture) = assignments.containsKey(g)
    override fun iconFor(g: Gesture): DotIcon? = assignments[g]?.action?.let { app.dotResolver.cached(it)?.buttonIcon }
    override fun normalIcon(): DotIcon = iconFor(Gesture.TAP) ?: unsetIcon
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
                DotAction.Builtin.APP_LIST -> home.openAppListTop()
                DotAction.Builtin.SHADE -> home.expandShade()
                DotAction.Builtin.QUICK_SETTINGS -> home.expandQuickSettings()
                DotAction.Builtin.SETTINGS -> home.openSettings()
                DotAction.Builtin.CAMERA -> if (!home.startExternal(Intent(MediaStore.ACTION_IMAGE_CAPTURE), button)) home.toast(R.string.dot_unavailable)
            }
        }
    }

    // ---- menu and picker

    override fun openMenu() {
        if (picker.isOpen || menu.isOpen) return
        cancelPending()
        menu.open(assignments)
    }

    /** Settings entry (spec 05 §9): show Home, then open the menu after about 400 ms. */
    fun openMenuFromSettings(enabled: Boolean) {
        if (!enabled) return
        dismissAll()
        home.resetToHome()
        returnToMenu = Runnable { returnToMenu = null; if (home.homeShowing()) openMenu() }
        handler.postDelayed(returnToMenu!!, 400)
    }

    private fun openPicker(g: Gesture, fromMenu: Boolean) {
        cancelPending()
        pickerGesture = g
        pickerFromMenu = fromMenu
        pickerOpenedAt = SystemClock.elapsedRealtime()
        picker.open(g, assignments[g]?.action, home.orderedEntries())
    }

    /** After a choice, removal or Back: close the picker and, once and within 5 minutes, reopen the menu 250 ms later. */
    private fun closePicker(wantMenu: Boolean) {
        picker.close()
        val back = pickerFromMenu && wantMenu && SystemClock.elapsedRealtime() - pickerOpenedAt <= RETURN_WINDOW_MS
        pickerFromMenu = false
        if (!back) return
        returnToMenu = Runnable { returnToMenu = null; if (home.homeShowing() && !picker.isOpen) openMenu() }
        handler.postDelayed(returnToMenu!!, 250)
    }

    private fun cancelPending() { returnToMenu?.let { handler.removeCallbacks(it) }; returnToMenu = null }

    /** Home button, reset: plain Home, without the menu (spec 05 §9). */
    fun dismissAll() {
        cancelPending()
        pickerFromMenu = false
        picker.close()
        menu.close(notify = false)
    }

    /** Back: closes the picker (returning to the menu) or the menu. True if something was closed. */
    fun onBack(): Boolean {
        if (picker.isOpen) { closePicker(wantMenu = true); return true }
        if (menu.isOpen) { menu.close(); return true }
        return false
    }

    val overlayOpen get() = picker.isOpen || menu.isOpen

    fun onOrderChanged() { if (picker.isOpen) picker.updateApps(home.orderedEntries()) }

    companion object {
        const val FADE_MS = 150L
        const val RETURN_WINDOW_MS = 5 * 60 * 1000L
    }
}
