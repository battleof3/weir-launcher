package dev.cleanroom.launcher.dot

import android.annotation.SuppressLint
import android.content.Context
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.SwipeAway

/**
 * A short message above the button's corner, with an optional action (for example "Open settings"). It never blocks touches elsewhere; a touch on it stays on it,
 * and a finger can swipe it away without running the action (task 024 F2).
 */
@SuppressLint("ViewConstructor")
class DotSnack(context: Context) : LinearLayout(context), dev.cleanroom.launcher.ui.MessageSurface {
    /** Where [onLayout] puts the message; a swipe moves it from there. */
    private var restY = 0f
    private val text = TextView(context).apply { textSize = 14f; textDirection = View.TEXT_DIRECTION_LOCALE }
    private val action = Button(context, null, android.R.attr.borderlessButtonStyle).apply {
        minWidth = 0; minimumWidth = 0
    }
    private val hide = Runnable { animate().alpha(0f).setDuration(150).withEndAction { visibility = View.GONE }.start() }
    private val swipe: SwipeAway = SwipeAway(this, expire = { hide.run() }, swiped = { visibility = View.GONE },
        place = { x, y -> translationX = x; translationY = restY + y })

    init {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
        setPaddingRelative(dpi(16f), dpi(4f), dpi(8f), dpi(4f))
        applyTheme(ThemeManager.current)
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        addView(text, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(action, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpi(48f)))
        swipe.dismissAction(this, text, action)
    }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean = swipe.intercept(ev)
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean = swipe.touch(event)

    fun applyTheme(t: Theme) {
        text.setTextColor(t.colors.textPrimary); text.typeface = ThemeKit.typeface(context, t.type.body)
        action.setTextColor(t.colors.accent); action.typeface = ThemeKit.typeface(context, t.type.medium)
        background = dev.cleanroom.launcher.theme.HomeKit.surface(context, t, t.colors.card, dp(t.shapes.hintDp))
        elevation = dp(t.effects.elevationDp)
    }

    /** Height of the band the message is centered in (the dot button's band below the last row; 0: it sits [bottom] above the edge). */
    private var band = 0

    /**
     * Like the Home message (QA r15 part 1): centered in the dot button's band below the last favorite row, with [sideExtra]
     * (the button's column) kept free on the button's side, so it covers neither a row nor the button. Taller messages grow upward.
     */
    fun setInsets(bottom: Int, left: Int, right: Int, band: Int = 0, sideExtra: Int = 0, buttonLeft: Boolean = false) {
        this.band = band
        (layoutParams as? FrameLayout.LayoutParams)?.let {
            it.bottomMargin = bottom; it.leftMargin = left + (if (buttonLeft) sideExtra else 0) + dpi(16f); it.rightMargin = right + (if (buttonLeft) 0 else sideExtra) + dpi(16f); layoutParams = it
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        restY = if (band > 0) -maxOf(0, (band - height) / 2).toFloat() else 0f
        translationY = restY + swipe.offsetY
    }

    /** Takes the message away at once (what it offered no longer applies). */
    fun hideNow() { swipe.stop(); animate().cancel(); visibility = View.GONE }

    fun show(message: String, actionLabel: String? = null, run: (() -> Unit)? = null) {
        text.text = message
        if (actionLabel != null && run != null) {
            action.visibility = View.VISIBLE; action.text = actionLabel
            action.setOnClickListener { swipe.stop(); visibility = View.GONE; run() }
        } else action.visibility = View.GONE
        animate().cancel()
        alpha = 0f; visibility = View.VISIBLE
        animate().alpha(1f).setDuration(150).start()
        announceForAccessibility(if (actionLabel != null) "$message. $actionLabel" else message)
        // QA r14 part 2: a message with a control stays long enough to read and reach (and while touched, see SwipeAway).
        swipe.stay(if (actionLabel != null) 9000 else 4000)
    }
}
