package dev.cleanroom.launcher.ui

import android.content.Context
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import dev.cleanroom.launcher.R

/**
 * 02 §10: with a screen reader that explores by touch the letter strip can't be used, and it must not be the only way to the app list
 * (QA r28 p4a). While such a reader is on, this names the strip's place on Home as a button that opens the list; it draws nothing and
 * takes no touch of a finger. Without a reader it isn't there.
 */
class ListOpener(private val layer: FrameLayout, private val strip: ScrubberView, private val open: () -> Unit) {
    private val manager = layer.context.getSystemService(AccessibilityManager::class.java)
    private val listener = AccessibilityManager.TouchExplorationStateChangeListener { show(it) }
    private var view: View? = null
    private var on = false

    /** Between Home's start (after its first frames) and its stop. */
    fun start() { if (on) return; on = true; manager.addTouchExplorationStateChangeListener(listener); show(manager.isTouchExplorationEnabled) }
    fun stop() { if (!on) return; on = false; manager.removeTouchExplorationStateChangeListener(listener) }

    private fun show(want: Boolean) {
        if (want == (view != null)) return
        view = if (want) Spot(layer.context).also { layer.addView(it, FrameLayout.LayoutParams(0, 0)); place() } else { layer.removeView(view); null }
    }

    /** Over the strip's band, wherever that is now; before every draw, cheap. */
    fun place() {
        val v = view ?: return
        val r = strip.touchRect()
        val lp = v.layoutParams as FrameLayout.LayoutParams
        if (lp.width == r.width() && lp.height == r.height() && lp.leftMargin == r.left && lp.topMargin == r.top) return
        v.layoutParams = FrameLayout.LayoutParams(r.width(), r.height(), android.view.Gravity.TOP or android.view.Gravity.LEFT).apply { leftMargin = r.left; topMargin = r.top }
    }

    private inner class Spot(c: Context) : View(c) {
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES; contentDescription = c.getString(R.string.dot_b_apps) }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = Button::class.java.name
            info.isClickable = true // for the reader only: a finger's touch goes through to what lies below
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
        }

        override fun performAccessibilityAction(action: Int, args: Bundle?): Boolean {
            if (action == AccessibilityNodeInfo.ACTION_CLICK) { open(); return true }
            return super.performAccessibilityAction(action, args)
        }

        /** The reader finds what is under the finger by hover events; they end here instead of at a row behind. */
        override fun onHoverEvent(e: MotionEvent): Boolean { super.onHoverEvent(e); return true }
    }
}
