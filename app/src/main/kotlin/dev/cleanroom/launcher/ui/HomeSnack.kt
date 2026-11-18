package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
        textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        background = GradientDrawable().apply { setColor(0xF2262B32.toInt()); cornerRadius = context.dp(20f) }
        setPaddingRelative(dpi(18f), dpi(10f), dpi(18f), dpi(10f))
        elevation = dp(8f)
        isClickable = false
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    /** [bottom]: space to keep free below the message (navigation area plus the button's band). */
    fun setInsets(bottom: Int, left: Int, right: Int) {
        (layoutParams as? FrameLayout.LayoutParams)?.let {
            it.bottomMargin = bottom; it.leftMargin = left + dpi(16f); it.rightMargin = right + dpi(16f); layoutParams = it
        }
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
