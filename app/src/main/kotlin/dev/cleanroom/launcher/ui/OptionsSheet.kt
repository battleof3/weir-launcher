package dev.cleanroom.launcher.ui

import android.app.Dialog
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.theme.SurfaceKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.sheetBackground
import kotlin.math.abs

class SheetActions(
    val onDetails: () -> Unit,
    val onUninstall: () -> Unit,
    /** Null: not offered (an entry hidden from the app list is no candidate for the favorites, task 012 E). */
    val onToggleFavorite: (() -> Unit)?,
    val onReorder: (() -> Unit)?,
    /** Task 013 A1. */
    val onIcon: () -> Unit,
)

/** The options sheet (spec 01 §5): header with icon and label, then action rows. Swipe down, Back or tap outside closes it. */
object OptionsSheet {
    /** Restyles the sheet that is open (task 007 B: a theme change applies at once to open sheets); null when none is. */
    private var restyleOpen: ((Theme) -> Unit)? = null

    fun applyTheme(t: Theme) { restyleOpen?.invoke(t) }

    fun show(context: Context, entry: AppEntry, isFavorite: Boolean, bottomInset: Int, actions: SheetActions): Dialog {
        val app = context.applicationContext as LauncherApp
        lateinit var root: SheetLayout
        val th = ThemeManager.current
        val titles = ArrayList<TextView>(); val dims = ArrayList<TextView>(); val rows = ArrayList<View>()
        var frame: android.widget.FrameLayout? = null
        lateinit var dialog: Dialog
        dialog = object : Dialog(context, R.style.Theme_Launcher_Sheet) {
            private var leaving = false
            /** Task 004 D2: leaves with a short slide down and a fade; at once with animations off. Idempotent. */
            override fun dismiss() {
                if (leaving) return
                val owner = context as? android.app.Activity
                // Home is going (a new font or display size while the sheet is open): its windows go with it, before the slide could end.
                val going = owner != null && (owner.isFinishing || owner.isDestroyed || owner.isChangingConfigurations)
                if (!isShowing || going || !Motion.enabled(context) || !root.isAttachedToWindow) { super.dismiss(); return }
                leaving = true
                Motion.slideFadeOut(root, root.height * 0.5f) { if (root.isAttachedToWindow) super.dismiss() }
                animateDim(window, SurfaceKit.dim(ThemeManager.current), 0f, Motion.EXIT)
            }
            override fun onStart() { super.onStart(); fade = dev.cleanroom.launcher.theme.LookFade(window!!, frame ?: root, seeThrough = true).also { it.register() } }
            override fun onStop() { super.onStop(); restyleOpen = null; fade?.unregister() }
            private var fade: dev.cleanroom.launcher.theme.LookFade? = null
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean { app.themes.onTouch(ev); return super.dispatchTouchEvent(ev) }
        }
        root = SheetLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = th.sheetBackground(context)
            setPadding(0, dpi(8f), 0, bottomInset + dpi(8f))
            onDismiss = { dialog.dismiss() }
            // QA r15 part 3: the sheet takes the direction Home is actually laid out in (a dialog window may resolve its own
            // direction from a configuration Home handles itself), so under force-RTL its rows mirror like the rows behind it.
            (context as? android.app.Activity)?.window?.decorView?.layoutDirection?.let { layoutDirection = it }
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(24f), dpi(12f), dpi(24f), dpi(12f))
        }
        // The space before the name is the icon's margin: as the name's own relative padding it was lost in right-to-left
        // under 3-button navigation (QA r23 visual 1).
        val icon = ImageView(context)
        val showIcon: () -> Unit = {
            app.icons.cached(entry)?.let { icon.showFace(it, context.sdpi(44f), entry.key.id) } ?: app.icons.load(entry) {
                app.icons.cached(entry)?.let { b -> icon.showFace(b, context.sdpi(44f), entry.key.id) }
            }
        }
        header.clipChildren = false; header.clipToPadding = false // a plate reaches a little beyond the icon's place
        showIcon()
        // Task 010 B1: a new icon style reaches the open sheet too.
        icon.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { app.icons.restyleListeners.add(showIcon) }
            override fun onViewDetachedFromWindow(v: View) { app.icons.restyleListeners.remove(showIcon) }
        })
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val title = TextView(context).apply {
            text = entry.label; textSize = 20f * UiScale.factor; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        titles.add(title)
        // Task 024 F1: the icon is the button that opens the icon choice; a pencil on its upper corner at the end side says so.
        val iconSize = context.sdpi(44f)
        val touch = maxOf(context.dpi(48f), iconSize + context.dpi(8f))
        val edge = (touch - iconSize) / 2
        val pencil = PencilBadge(context)
        val change = android.widget.FrameLayout(context).apply {
            clipChildren = false; clipToPadding = false
            isFocusable = true; defaultFocusHighlightEnabled = false
            foreground = dev.cleanroom.launcher.theme.FocusRing(dp(1f)) { box, w, h -> box.set(0f, 0f, w, h); dp(12f) }
            contentDescription = context.getString(R.string.sheet_change_icon)
            ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.Button"
                }
            })
            setOnClickListener { dialog.dismiss(); actions.onIcon() }
            addView(icon, android.widget.FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))
            val badge = pencil.size
            addView(pencil, android.widget.FrameLayout.LayoutParams(badge, badge, Gravity.TOP or Gravity.END).apply {
                topMargin = (edge - badge / 4).coerceAtLeast(0); marginEnd = topMargin
            })
        }
        // The button reaches [edge] beyond the icon on each side: the header's spaces are that much smaller, so nothing moves.
        header.setPaddingRelative(context.dpi(24f) - edge, context.dpi(12f) - edge, context.dpi(24f), context.dpi(12f) - edge)
        header.addView(change, LinearLayout.LayoutParams(touch, touch).apply { marginEnd = context.dpi(16f) - edge })
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)

        fun action(text: Int, sub: Int? = null, enabled: Boolean = true, run: () -> Unit) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpi(24f), dpi(6f), dpi(24f), dpi(6f))
                minimumHeight = HomeRows.rowPx(context, if (sub != null) HomeRows.SEARCH_PITCH_TWO_LINES else HomeRows.SEARCH_PITCH) // 020 A3
                gravity = Gravity.CENTER_VERTICAL
                isEnabled = enabled
                alpha = if (enabled) 1f else 0.45f
                // Subtle pressed state that suits the panel (no platform selector colors).
                background = ThemeKit.ripple(th.colors.rippleSubtle)
            }
            rows.add(row)
            row.addView(TextView(context).apply { setText(text); textSize = 16f * UiScale.factor; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }.also { titles.add(it) }, LinearLayout.LayoutParams(-1, -2))
            if (sub != null) row.addView(TextView(context).apply { setText(sub); textSize = 13f * UiScale.factor; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }.also { dims.add(it) }, LinearLayout.LayoutParams(-1, -2))
            if (enabled) row.setOnClickListener { dialog.dismiss(); run() } else row.isClickable = false
            root.addView(row)
        }
        action(R.string.sheet_app_info) { actions.onDetails() }
        if (entry.canUninstall) action(R.string.sheet_uninstall) { actions.onUninstall() }
        else action(R.string.sheet_uninstall, R.string.sheet_uninstall_system, enabled = false) {}
        actions.onToggleFavorite?.let { f -> action(if (isFavorite) R.string.sheet_remove_favorite else R.string.sheet_add_favorite) { f() } }
        actions.onReorder?.let { r -> action(R.string.sheet_reorder) { r() } }

        dialog.setCanceledOnTouchOutside(true)
        if (Motion.enabled(context)) {
            dialog.setContentView(root)
            dialog.window?.apply {
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.BOTTOM)
                setDimAmount(SurfaceKit.dim(th))
            }
        } else {
            // QA r14 part 3: with animations off the platform's dim still ramped up over about 0.3 s. Here the sheet draws its own
            // scrim, at full strength from the first frame; a tap on it closes the sheet like a tap outside.
            frame = android.widget.FrameLayout(context).apply {
                setBackgroundColor(th.colors.scrimSheet)
                setOnClickListener { dialog.cancel() }
                root.isClickable = true; root.defaultFocusHighlightEnabled = false
                TouchShield.on(this, root)
                addView(root, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            }
            dialog.setContentView(frame!!)
            dialog.window?.apply {
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                setGravity(Gravity.BOTTOM)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setWindowAnimations(0)
            }
        }
        // QA r16: under the 3-button bar the floating window ended above the bar and left a strip of the bar's own color. A floating
        // window is laid out above the bars, so with the bar showing it is moved down by the bar's height and the sheet's bottom
        // padding grows by the same amount: the sheet's surface then reaches the screen's bottom edge, behind the bar.
        val navH = (context as? android.app.Activity)?.window?.decorView?.let { androidx.core.view.ViewCompat.getRootWindowInsets(it) }
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        // (the frame of the no-animation branch is laid out to the full display height below)
        if (navH > 0) {
            root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom + navH - bottomInset.coerceAtMost(navH))
            dialog.window?.let { w ->
                w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                w.attributes = w.attributes.apply { y = -navH }
                if (!Motion.enabled(context)) w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, context.resources.displayMetrics.heightPixels + navH)
            }
        }
        val restyle = { t: Theme ->
            root.background = t.sheetBackground(context)
            frame?.setBackgroundColor(t.colors.scrimSheet)
            for (v in titles) { v.setTextColor(t.colors.textPrimary); v.typeface = ThemeKit.typeface(context, t.type.body) }
            for (v in dims) { v.setTextColor(t.colors.textSecondary); v.typeface = ThemeKit.typeface(context, t.type.body) }
            change.background = ThemeKit.ripple(t.colors.rippleSubtle)
            pencil.invalidate()
            for (v in rows) v.background = ThemeKit.ripple(t.colors.rippleSubtle)
            dialog.window?.let { w -> if (frame == null) w.setDimAmount(SurfaceKit.dim(t)); SurfaceKit.blurBehind(w, context, t); SurfaceKit.bars(w, t) }
            Unit
        }
        restyle(th)
        restyleOpen = restyle
        dialog.show()
        // Task 004 D2: arrives with a short slide up and fade with a slight overshoot. Taps work at once (the views are hit where they are drawn).
        if (Motion.enabled(context)) {
            root.alpha = 0f
            root.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    root.viewTreeObserver.removeOnPreDrawListener(this)
                    Motion.slideFadeIn(root, root.height * 0.35f)
                    return true
                }
            })
            animateDim(dialog.window, 0f, SurfaceKit.dim(th), Motion.ENTER)
        }
        return dialog
    }

    private fun animateDim(w: android.view.Window?, from: Float, to: Float, ms: Long) {
        w ?: return
        w.setDimAmount(from)
        android.animation.ValueAnimator.ofFloat(from, to).apply {
            duration = ms
            addUpdateListener { w.setDimAmount(it.animatedValue as Float) }
            start()
        }
    }

    /** Vertical layout that closes itself when dragged down. */
    private class SheetLayout(context: Context) : LinearLayout(context) {
        var onDismiss: () -> Unit = {}
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downY = 0f
        private var downX = 0f
        private var dragging = false
        private var tracker: VelocityTracker? = null

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(e)
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(e)
                    if (startDrag(e)) return true
                }
            }
            return false
        }

        private fun begin(e: MotionEvent) {
            downY = e.rawY; downX = e.rawX; dragging = false
            tracker?.recycle()
            tracker = VelocityTracker.obtain().also { it.addMovement(e) }
        }

        private fun startDrag(e: MotionEvent): Boolean {
            val dy = e.rawY - downY
            if (!dragging && dy > slop && dy > abs(e.rawX - downX)) dragging = true
            return dragging
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            // A touch that no child consumed (header, padding) arrives here directly, without an intercept pass.
            if (e.actionMasked == MotionEvent.ACTION_DOWN) begin(e) else tracker?.addMovement(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (startDrag(e)) translationY = (e.rawY - downY).coerceAtLeast(0f)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    tracker?.recycle(); tracker = null
                    if (dragging && (translationY > height / 4f || vy > 1500f)) onDismiss()
                    else animate().translationY(0f).setDuration(150).start()
                    dragging = false
                }
            }
            return true
        }
    }
}
