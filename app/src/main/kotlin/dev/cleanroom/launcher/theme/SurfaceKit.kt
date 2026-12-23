package dev.cleanroom.launcher.theme

import android.content.Context
import android.os.Build
import android.view.Window
import android.view.WindowManager

/** Task 007 B: helpers for launcher surfaces that are windows of their own (the options sheet). */
object SurfaceKit {
    /** Dim behind a sheet window from the theme's sheet scrim (0..1). */
    fun dim(t: Theme): Float = ((t.colors.scrimSheet ushr 24) and 0xFF) / 255f

    /** The system bars' icons over [w]: dark on a light theme's surfaces (also where such a window dims what is behind it), else light. */
    fun bars(w: Window, t: Theme) = androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).run {
        isAppearanceLightStatusBars = !t.dark; isAppearanceLightNavigationBars = !t.dark
    }

    /** Blur behind a dialog-like window where the theme asks for it and the device can draw it (Android 12+, cross-window blur on). */
    fun blurBehind(w: Window, c: Context, t: Theme) {
        val on = t.effects.blurDp > 0f && Build.VERSION.SDK_INT >= 31 &&
            c.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
        if (on) {
            w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            w.attributes = w.attributes.apply { blurBehindRadius = (t.effects.blurDp * c.resources.displayMetrics.density).toInt() }
        } else if (Build.VERSION.SDK_INT >= 31 && (w.attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) {
            w.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }
}
