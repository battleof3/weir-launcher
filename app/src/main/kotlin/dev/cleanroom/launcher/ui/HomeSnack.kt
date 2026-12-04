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
 * The launcher's own transient message (replaces system toasts on Home): a pill centred above the navigation area and the dot
 * button's band, so it never covers the button or the bar. Touches pass through it.
 */
class HomeSnack(context: Context) : TextView(context) {
    private val hide = Runnable { animate().alpha(0f).setDuration(150).withEndAction { visibility = View.GONE }.start() }

    init {
        visibility = View.GONE
        textSize = 14f; gravity = Gravity.CENTER
        setPaddingRelative(dpi(18f), dpi(10f), dpi(18f), dpi(10f))
        applyTheme(ThemeManager.current)
        isClickable = false
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    fun applyTheme(t: Theme) {
        setTextColor(t.colors.textPrimary)
        typeface = ThemeKit.typeface(context, t.type.body)
        background = ThemeKit.rounded(t.colors.card, dp(t.shapes.buttonDp))
        elevation = dp(t.effects.elevationDp)
    }

    /** Height of the free band the message is centred in (0: it simply sits [bottom] above the screen's bottom). */
    private var band = 0

    /**
     * [bottom]: space to keep free below the message. [band] > 0: the message is centred in a band of that height above
     * [bottom] (on Home: the dot button's band below the last favourite row, QA r15 part 1, so it never covers a row), with
     * [sideExtra] kept free on both sides (the button's column). A message taller than the band grows upward from it.
     */
    fun setInsets(bottom: Int, left: Int, right: Int, band: Int = 0, sideExtra: Int = 0) {
        this.band = band
        (layoutParams as? FrameLayout.LayoutParams)?.let {
            it.bottomMargin = bottom; it.leftMargin = left + sideExtra + dpi(16f); it.rightMargin = right + sideExtra + dpi(16f); layoutParams = it
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        translationY = if (band > 0) -maxOf(0, (band - height) / 2).toFloat() else 0f
    }

    fun show(message: CharSequence) {
        removeCallbacks(hide)
        text = message
        animate().cancel()
        alpha = 0f; visibility = View.VISIBLE
        animate().alpha(1f).setDuration(150).start()
        announceForAccessibility(message)
        if (dev.cleanroom.launcher.BuildConfig.DEBUG) android.util.Log.i("HomeSnack", "shown: $message") // test aid (launcher's own texts only)
        postDelayed(hide, 2500)
    }
}
