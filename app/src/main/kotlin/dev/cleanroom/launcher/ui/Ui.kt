package dev.cleanroom.launcher.ui

import android.content.Context
import android.view.View

fun Context.dp(v: Float): Float = v * resources.displayMetrics.density
fun Context.dpi(v: Float): Int = (v * resources.displayMetrics.density).toInt()
fun View.dp(v: Float): Float = context.dp(v)
fun View.dpi(v: Float): Int = context.dpi(v)

/**
 * Sets the window's layout direction from the first locale of [cfg]. The direction field of a configuration can be stale
 * after the launcher's own language is reset to the system language (it then says left-to-right for a right-to-left
 * system language), and an activity that handles language changes itself would keep that. The locale is the truth.
 */
fun android.app.Activity.syncLayoutDirection(cfg: android.content.res.Configuration) {
    val dir = androidx.core.text.TextUtilsCompat.getLayoutDirectionFromLocale(cfg.locales.get(0) ?: java.util.Locale.getDefault())
    if (window.decorView.layoutDirection != dir) window.decorView.layoutDirection = dir
}
