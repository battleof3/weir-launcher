package dev.cleanroom.launcher.ui

import android.view.View
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat

/**
 * A panel's own surface or the dimmed area around it: it is clickable only so that touches don't reach what lies below. To a screen reader
 * it is no button (QA r28 p4a): it would be a stop without a name, as large as the screen. Back closes the panel there.
 */
object TouchShield : AccessibilityDelegateCompat() {
    fun on(vararg views: View) { for (v in views) ViewCompat.setAccessibilityDelegate(v, this) }

    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        info.isClickable = false; info.isLongClickable = false; info.isFocusable = false
        info.removeAction(AccessibilityActionCompat.ACTION_CLICK); info.removeAction(AccessibilityActionCompat.ACTION_FOCUS)
        info.removeAction(AccessibilityActionCompat.ACTION_LONG_CLICK)
    }
}
