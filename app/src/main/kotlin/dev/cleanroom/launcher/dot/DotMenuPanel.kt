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
    var onClosed: () -> Unit = {}

    private val sheet = SheetLayout(context)
    private var bottomInset = 0
    val isOpen get() = visibility == View.VISIBLE

    init {
        visibility = View.GONE
        setBackgroundColor(0x80000000.toInt())
        isClickable = true
        setOnClickListener { close() }
        sheet.onDismiss = { close() }
        sheet.isClickable = true
        addView(sheet, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    fun setInsets(bottom: Int) { bottomInset = bottom }

    fun open(assignments: DotMap) {
        sheet.removeAllViews()
        sheet.translationY = 0f
        sheet.background = GradientDrawable().apply {
            setColor(context.getColor(R.color.surface))
            val r = context.dp(20f)
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        sheet.setPadding(0, dpi(8f), 0, bottomInset + dpi(8f))
        sheet.addView(header())
        for (g in Gesture.entries) sheet.addView(row(g, assignments[g]?.action))
        sheet.addView(plainRow(R.string.dot_hide_button) { close(notify = false); onHideButton() })
        visibility = View.VISIBLE
        alpha = 0f
        animate().cancel(); animate().alpha(1f).setDuration(120).start()
    }

    fun close(notify: Boolean = true) {
        if (!isOpen) return
        animate().cancel()
        visibility = View.GONE
        if (notify) onClosed()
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
            setPadding(dpi(16f), 0, 0, 0)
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
            setPadding(dpi(16f), 0, dpi(8f), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val icon = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpi(24f), dpi(24f)).apply { marginEnd = dpi(8f) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            visibility = View.GONE
        }
        val value = TextView(context).apply {
            textSize = 14f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setTextColor(context.getColor(if (action == null) R.color.on_surface_dim else R.color.accent))
            maxWidth = dpi(170f)
            setText(R.string.dot_not_set)
        }
        row.addView(icon); row.addView(value)
        val notSet = context.getString(R.string.dot_not_set)
        // Default first: the resolver may answer at once (cached), and its answer must not be overwritten afterwards.
        row.contentDescription = rowDescription(name, null, notSet)
        if (action != null) {
            val d = resolve(action) { r ->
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

    private fun plainRow(text: Int, run: () -> Unit) = TextView(context).apply {
        setText(text); textSize = 16f; setTextColor(context.getColor(R.color.on_surface_dim))
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpi(24f + 40f), dpi(8f), dpi(24f), dpi(8f))
        minimumHeight = dpi(52f)
        setBackgroundResource(android.R.drawable.list_selector_background)
        setOnClickListener { run() }
    }

    /** Vertical layout that closes itself when dragged down. */
    private class SheetLayout(context: Context) : LinearLayout(context) {
        var onDismiss: () -> Unit = {}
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
                    if (dy > slop && dy > abs(e.rawX - downX)) { dragging = true; return true }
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
