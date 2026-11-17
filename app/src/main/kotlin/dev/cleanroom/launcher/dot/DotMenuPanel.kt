package dev.cleanroom.launcher.dot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import kotlin.math.abs

/**
 * The dot button's options menu (spec 05 §6): a bottom sheet of the same kind as the entry options sheet, drawn inside
 * Home's window so that the halo (above everything) stays visible while it opens. One row per gesture, then "hide the button".
 * Back, a tap outside or a swipe down closes it without changes.
 */
@SuppressLint("ViewConstructor")
class DotMenuPanel(
    context: Context,
    private val resolve: (DotAction, (DotResolved) -> Unit) -> Unit,
) : FrameLayout(context) {

    var onGesture: (Gesture) -> Unit = {}
    var onHideButton: () -> Unit = {}
    var onChangeIcon: () -> Unit = {}
    var onOpenSettings: () -> Unit = {}
    var onClosed: () -> Unit = {}

    private val sheet = SheetLayout(context)
    private var bottomInset = 0
    /** Height from the screen's bottom (above the inset) that the button occupies: no row sits there (QA r5). */
    private var spotHeight = 0
    private val scroll = MaxHeightScroll(context)
    private val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var gen = 0
    private var closing = false
    /** Open and not on its way out: a closing menu passes touches through and counts as closed. */
    val isOpen get() = visibility == View.VISIBLE && !closing

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = if (closing) false else super.dispatchTouchEvent(ev)

    init {
        visibility = View.GONE
        setBackgroundColor(0x80000000.toInt())
        isClickable = true
        setOnClickListener { close() }
        sheet.onDismiss = { close(animate = false) }
        sheet.isClickable = true
        addView(sheet, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    fun setInsets(bottom: Int, spot: Int) { bottomInset = bottom; spotHeight = spot }

    fun open(assignments: DotMap) {
        sheet.removeAllViews()
        scroll.removeAllViews()
        sheet.translationY = 0f
        sheet.background = GradientDrawable().apply {
            setColor(context.getColor(R.color.surface))
            val r = context.dp(20f)
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        // The bottom corner where the button sits stays clear of rows: a stray tap there must not hide the button.
        sheet.setPadding(0, dpi(8f), 0, bottomInset + spotHeight)
        sheet.addView(header())
        rows.removeAllViews()
        for (g in Gesture.entries) rows.addView(row(g, assignments[g]?.action))
        rows.addView(plainRow(R.string.dot_change_icon, R.drawable.ic_sym_star) { onChangeIcon() })
        rows.addView(plainRow(R.string.dot_open_launcher_settings, R.drawable.ic_settings) { close(notify = false, animate = false); onOpenSettings() })
        rows.addView(plainRow(R.string.dot_hide_button, R.drawable.ic_dot_unset) { close(notify = false, animate = false); onHideButton() })
        (rows.parent as? ViewGroup)?.removeView(rows)
        scroll.removeAllViews(); scroll.addView(rows)
        scroll.scrollTo(0, 0)
        sheet.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        sheet.scroll = scroll
        gen++; closing = false
        visibility = View.VISIBLE
        // The scrim fades, the sheet rises a short way with a little overshoot (D2); touches act from the first frame.
        animate().cancel(); sheet.animate().cancel()
        if (Motion.enabled(context)) {
            alpha = 0f
            animate().alpha(1f).setDuration(Motion.FAST).start()
            Motion.slideFadeIn(sheet, dp(72f))
        } else { alpha = 1f; sheet.alpha = 1f }
    }

    /** [animate] false: gone at once (hand-over to another panel, Home button). */
    fun close(notify: Boolean = true, animate: Boolean = true) {
        if (!isOpen) { if (!animate && closing) finishClose(++gen); return }
        val g = ++gen
        if (notify) onClosed()
        if (!animate || !Motion.enabled(context)) { finishClose(g); return }
        closing = true
        animate().cancel()
        animate().alpha(0f).setDuration(Motion.EXIT).start()
        Motion.slideFadeOut(sheet, dp(48f)) { finishClose(g) }
    }

    private fun finishClose(g: Int) {
        if (g != gen) return // reopened meanwhile
        animate().cancel(); sheet.animate().cancel()
        closing = false
        visibility = View.GONE
        alpha = 1f; sheet.alpha = 1f; sheet.translationY = 0f
    }

    private fun header() = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpi(24f), dpi(12f), dpi(24f), dpi(12f))
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_dot_unset)
            layoutParams = LinearLayout.LayoutParams(dpi(32f), dpi(32f))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        addView(TextView(context).apply {
            setText(R.string.dot_title); textSize = 20f; setTextColor(Color.WHITE)
            textDirection = View.TEXT_DIRECTION_LOCALE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dpi(16f) } // a margin, not padding: the gap shows in both directions (QA r11 visual 2)
        })
    }

    private fun row(g: Gesture, action: DotAction?): View {
        val name = context.getString(DotButton.gestureLabel(g))
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(24f), dpi(8f), dpi(24f), dpi(8f))
            minimumHeight = dpi(56f)
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { onGesture(g) }
        }
        row.addView(ImageView(context).apply {
            setImageResource(DotButton.gestureSymbol(g))
            layoutParams = LinearLayout.LayoutParams(dpi(24f), dpi(24f))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        row.addView(TextView(context).apply {
            text = name; textSize = 16f; setTextColor(Color.WHITE)
            setPaddingRelative(dpi(16f), 0, dpi(8f), 0); textDirection = View.TEXT_DIRECTION_LOCALE
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val icon = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpi(24f), dpi(24f)).apply { marginEnd = dpi(8f) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            visibility = View.GONE
        }
        val value = TextView(context).apply {
            // A long assignment name wraps to a second line instead of being cut ("Pause or resume work ap…", QA r9 visual 3).
            textSize = 14f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(context.getColor(if (action == null) R.color.on_surface_dim else R.color.accent))
            maxWidth = dpi(200f); textDirection = View.TEXT_DIRECTION_LOCALE
            setText(R.string.dot_not_set)
        }
        row.addView(icon); row.addView(value)
        val notSet = context.getString(R.string.dot_not_set)
        // Default first: the resolver may answer at once (cached), and its answer must not be overwritten afterwards.
        row.contentDescription = rowDescription(name, null, notSet)
        if (action != null) {
            val d = resolve(action) { r ->
                value.textDirection = dev.cleanroom.launcher.text.LabelDirection.textDirection(layoutDirection == View.LAYOUT_DIRECTION_RTL)
                value.text = r.name
                icon.setImageBitmap(r.list); icon.visibility = View.VISIBLE
                if (r.listMono) icon.setColorFilter(Color.WHITE) else icon.clearColorFilter()
                row.contentDescription = rowDescription(name, r.spoken, notSet)
            }
            d
        }
        return row
    }

    companion object {
        /** What a screen reader says for a gesture row: the gesture and its assignment, "not set" only if unassigned (05 §6, §11). */
        fun rowDescription(gesture: String, spoken: String?, notSet: String) = gesture + ", " + (spoken?.takeIf { it.isNotBlank() } ?: notSet)
    }

    private fun plainRow(text: Int, symbol: Int, run: () -> Unit) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpi(24f), dpi(8f), dpi(24f), dpi(8f))
        minimumHeight = dpi(52f)
        setBackgroundResource(android.R.drawable.list_selector_background)
        setOnClickListener { run() }
        addView(ImageView(context).apply {
            setImageResource(symbol); setColorFilter(context.getColor(R.color.on_surface_dim))
            layoutParams = LinearLayout.LayoutParams(dpi(24f), dpi(24f))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        addView(TextView(context).apply {
            setText(text); textSize = 16f; setTextColor(context.getColor(R.color.on_surface_dim))
            textDirection = View.TEXT_DIRECTION_LOCALE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dpi(16f) } // a margin, not padding: the gap shows in both directions (QA r11 visual 2)
        })
        contentDescription = context.getString(text)
    }

    /** Scroll view that never grows beyond about two thirds of the screen, so that small screens can still reach every row. */
    private class MaxHeightScroll(context: Context) : ScrollView(context) {
        override fun onMeasure(w: Int, h: Int) {
            val max = (resources.displayMetrics.heightPixels * 0.62f).toInt()
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST))
        }
    }

    /** Vertical layout that closes itself when dragged down. */
    private class SheetLayout(context: Context) : LinearLayout(context) {
        var onDismiss: () -> Unit = {}
        var scroll: ScrollView? = null
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downY = 0f
        private var downX = 0f
        private var dragging = false
        private var tracker: VelocityTracker? = null

        init { orientation = VERTICAL }

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downY = e.rawY; downX = e.rawX; dragging = false; tracker?.recycle(); tracker = VelocityTracker.obtain().also { it.addMovement(e) } }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(e)
                    val dy = e.rawY - downY
                    if (dy > slop && dy > abs(e.rawX - downX) && scroll?.canScrollVertically(-1) != true) { dragging = true; return true }
                }
            }
            return false
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            tracker?.addMovement(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (dragging) translationY = (e.rawY - downY).coerceAtLeast(0f)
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
