package dev.cleanroom.launcher.theme

import android.app.Activity
import android.app.Dialog
import android.graphics.PixelFormat
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.core.view.ViewCompat
import java.util.WeakHashMap

/**
 * QA r25 p1 (014 T2): while a dialog that doesn't reach the navigation bar dims or blurs what is behind it, the system draws that bar's
 * icons white, whatever the windows ask for. In a light variant an empty panel over the whole screen, between the screen and the
 * dialog, does both instead: it reaches the bars, so its wish for dark icons counts.
 */
internal object DialogScrim {
    private class Shade(val panel: View, val gone: View.OnAttachStateChangeListener)
    private val shades = WeakHashMap<Dialog, Shade>()

    /** [d] is shown over [a], or restyled while it is. [blur] in px, 0 for none. */
    fun show(d: Dialog, a: Activity, dim: Float, blur: Int) {
        val w = d.window ?: return
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (Build.VERSION.SDK_INT >= 31) w.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val token = a.window.decorView.windowToken ?: return
        val old = shades[d]
        val lp = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
            PixelFormat.TRANSLUCENT)
        lp.token = token
        lp.title = "DialogScrim"
        lp.dimAmount = dim
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = 0
        if (Build.VERSION.SDK_INT >= 31 && blur > 0) { lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND; lp.blurBehindRadius = blur }
        if (old != null) { a.windowManager.updateViewLayout(old.panel, lp); return }
        val panel = View(a)
        panel.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        @Suppress("DEPRECATION")
        panel.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        a.windowManager.addView(panel, lp)
        ViewCompat.getWindowInsetsController(panel)?.apply { isAppearanceLightStatusBars = true; isAppearanceLightNavigationBars = true }
        val gone = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) = drop(d)
        }
        shades[d] = Shade(panel, gone)
        w.decorView.addOnAttachStateChangeListener(gone)
    }

    fun drop(d: Dialog) {
        val s = shades.remove(d) ?: return
        d.window?.decorView?.removeOnAttachStateChangeListener(s.gone)
        // Immediate: the dialog may be closing because its screen is.
        try { s.panel.context.getSystemService(WindowManager::class.java).removeViewImmediate(s.panel) } catch (_: IllegalArgumentException) { }
    }
}
