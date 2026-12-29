package dev.cleanroom.launcher.ui

import android.content.Context
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView

/**
 * The launcher's own transient message (replaces system toasts on Home): a pill centered above the navigation area and the dot
 * button's band, so it never covers the button or the bar. A touch on it stays on it, and a finger can swipe it away (task 024 F2).
 */
class HomeSnack(context: Context) : TextView(context), dev.cleanroom.launcher.ui.MessageSurface {
    /** Where [onLayout] puts the message; a swipe moves it from there. */
    private var restX = 0f
    private var restY = 0f
    private val hide = Runnable { animate().alpha(0f).setDuration(150).withEndAction { visibility = View.GONE }.start() }
    private val swipe: SwipeAway = SwipeAway(this, expire = { hide.run() }, swiped = { visibility = View.GONE },
        place = { x, y -> translationX = restX + x; translationY = restY + y })

    init {
        visibility = View.GONE
        textSize = TEXT_SP; gravity = Gravity.CENTER
        setPaddingRelative(dpi(18f), dpi(10f), dpi(18f), dpi(10f))
        applyTheme(ThemeManager.current)
        isClickable = false
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        swipe.dismissAction(this)
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean = swipe.touch(event)

    fun applyTheme(t: Theme) {
        setTextColor(t.colors.textPrimary)
        typeface = ThemeKit.typeface(context, t.type.body)
        background = dev.cleanroom.launcher.theme.HomeKit.surface(context, t, t.colors.card, dp(t.shapes.buttonDp))
        elevation = dp(t.effects.elevationDp)
    }

    /** Height of the free band the message is centered in (0: it simply sits [bottom] above the screen's bottom). */
    private var band = 0

    /**
     * [bottom]: space to keep free below the message. [band] > 0: the message is centered in a band of that height above
     * [bottom], or with [top] > 0 that far below the screen's top (on Home: the dot button's band below the last favorite row, QA r15 part 1, so it never covers a row), with
     * [sideExtra] kept free on the button's side ([buttonLeft]). A message taller than the band grows upward from it.
     */
    fun setInsets(bottom: Int, left: Int, right: Int, band: Int = 0, sideExtra: Int = 0, buttonLeft: Boolean = false, top: Int = 0) {
        this.band = band
        // QA r19 p1: only the button's side keeps its column free, so a longer message stays on one line inside the band
        // instead of growing upward over the last favorite row.
        (layoutParams as? FrameLayout.LayoutParams)?.let {
            it.bottomMargin = bottom; it.topMargin = top
            it.leftMargin = left + (if (buttonLeft) sideExtra else 0) + dpi(16f)
            it.rightMargin = right + (if (buttonLeft) 0 else sideExtra) + dpi(16f)
            it.gravity = (if (top > 0) Gravity.TOP else Gravity.BOTTOM) or Gravity.LEFT // centered in the free width by onLayout (margins differ)
            layoutParams = it
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // A message taller than the band would cover the row above it: the text gets smaller (down to MIN_SP) first.
        // Decided once per text, width and band (setting the size requests a layout, so it is not redone every pass).
        val key = Triple(text.toString(), widthMeasureSpec, band)
        if (key == fitKey) { super.onMeasure(widthMeasureSpec, heightMeasureSpec); return }
        fitKey = key
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        var sp = TEXT_SP
        while (band > 0 && measuredHeight > band && sp > MIN_SP) {
            sp -= 1f
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }
    private var fitKey: Triple<String, Int, Int>? = null

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        restY = if (band > 0) -maxOf(0, (band - height) / 2).toFloat() else 0f
        val lp = layoutParams as? FrameLayout.LayoutParams
        val parentW = (parent as? View)?.width ?: 0
        restX = if (lp == null || parentW == 0) 0f else maxOf(0, (parentW - lp.leftMargin - lp.rightMargin - width) / 2).toFloat()
        translationX = restX + swipe.offsetX; translationY = restY + swipe.offsetY
    }

    private companion object {
        const val TEXT_SP = 14f
        const val MIN_SP = 12f
    }

    fun show(message: CharSequence) {
        text = message
        animate().cancel()
        swipe.stay(2500)
        alpha = 0f; visibility = View.VISIBLE
        animate().alpha(1f).setDuration(150).start()
        announceForAccessibility(message)
        dev.cleanroom.launcher.DebugAids.log("HomeSnack") { "a message is shown" } // not its words: they can name an app or a shortcut
    }
}
