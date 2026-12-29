package dev.cleanroom.launcher.ui

import android.app.Dialog
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.SurfaceKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.sheetBackground
import kotlin.math.abs

/**
 * The window of a bottom sheet (the options sheet, and the weather card of task 024 D2): the theme's sheet surface, dim and blur,
 * closed by swipe down, Back or a tap outside. The caller fills [root] and calls [show].
 */
class SheetWindow(private val context: Context, private val bottomInset: Int = 0) {
    /** Restyles the sheet's own content when the theme changes while it is open. */
    private var frame: FrameLayout? = null
    private var onClosed: () -> Unit = {}
    private val app = context.applicationContext as LauncherApp

    val dialog: Dialog = object : Dialog(context, R.style.Theme_Launcher_Sheet) {
        private var leaving = false
        /** Task 004 D2: leaves with a short slide down and a fade; at once with animations off. Idempotent. */
        override fun dismiss() {
            if (leaving) return
            val owner = context as? android.app.Activity
            // Home is going (a new font or display size while the sheet is open): its windows go with it, before the slide could end.
            val going = owner != null && (owner.isFinishing || owner.isDestroyed || owner.isChangingConfigurations)
            if (!isShowing || going || !Motion.enabled(context) || !root.isAttachedToWindow) { super.dismiss(); return }
            leaving = true
            onClosed()
            Motion.slideFadeOut(root, root.height * 0.5f) { if (root.isAttachedToWindow) super.dismiss() }
            animateDim(window, SurfaceKit.dim(ThemeManager.current), 0f, Motion.EXIT)
        }
        override fun onStart() { super.onStart(); fade = dev.cleanroom.launcher.theme.LookFade(window!!, frame ?: root, seeThrough = true).also { it.register() } }
        override fun onStop() { super.onStop(); restyleOpen = null; fade?.unregister(); onClosed() }
        private var fade: dev.cleanroom.launcher.theme.LookFade? = null
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean { app.themes.onTouch(ev); return super.dispatchTouchEvent(ev) }
    }

    val root = SheetLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = ThemeManager.current.sheetBackground(context)
        setPadding(0, dpi(8f), 0, bottomInset + dpi(8f))
        onDismiss = { dialog.dismiss() }
        // QA r15 part 3: the sheet takes the direction Home is actually laid out in (a dialog window may resolve its own
        // direction from a configuration Home handles itself), so under force-RTL its rows mirror like the rows behind it.
        (context as? android.app.Activity)?.window?.decorView?.layoutDirection?.let { layoutDirection = it }
    }

    /** [restyle] colors the content; it runs now and on every theme change. [closed] runs once when the sheet starts to leave. */
    fun show(restyle: (Theme) -> Unit, closed: () -> Unit = {}) {
        var done = false
        onClosed = { if (!done) { done = true; closed() } }
        val th = ThemeManager.current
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
            val f = FrameLayout(context).apply {
                setBackgroundColor(th.colors.scrimSheet)
                setOnClickListener { dialog.cancel() }
                root.isClickable = true; root.defaultFocusHighlightEnabled = false
                TouchShield.on(this, root)
                addView(root, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            }
            frame = f
            dialog.setContentView(f)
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
        val apply = { t: Theme ->
            root.background = t.sheetBackground(context)
            frame?.setBackgroundColor(t.colors.scrimSheet)
            restyle(t)
            dialog.window?.let { w -> if (frame == null) w.setDimAmount(SurfaceKit.dim(t)); SurfaceKit.blurBehind(w, context, t); SurfaceKit.bars(w, t) }
            Unit
        }
        apply(th)
        restyleOpen = apply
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

    companion object {
        /** Restyles the sheet that is open (task 007 B: a theme change applies at once to open sheets); null when none is. */
        private var restyleOpen: ((Theme) -> Unit)? = null

        fun applyTheme(t: Theme) { restyleOpen?.invoke(t) }
    }

    /** Vertical layout that closes itself when dragged down. */
    class SheetLayout(context: Context) : LinearLayout(context) {
        var onDismiss: () -> Unit = {}
        /** Content that scrolls takes a downward drag itself while it isn't at its top. */
        var scrolled: () -> Boolean = { false }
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
            if (!dragging && dy > slop && dy > abs(e.rawX - downX) && !scrolled()) dragging = true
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
