package dev.cleanroom.launcher.ui

import android.content.Context

/**
 * Task 004 B6: the "size" setting. One factor scales icon size, text size and row height together for the rows of
 * Home, the app list, search results, the action picker and the panel. The system font scale still applies on top
 * (text sizes are in px derived from dp, as before, and the font scale is applied by the views that use sp).
 *
 * Steps (DECISIONS r7): 0.90, 1.00 (about the build at 172b040), 1.15 (default, "a little larger"), 1.30, 1.50.
 */
object UiScale {
    val STEPS = floatArrayOf(0.90f, 1.00f, 1.15f, 1.30f, 1.50f)
    const val DEFAULT_STEP = 2

    /** The factor Home was built with; set before any row view is created (Home's onCreate) and on every change. */
    @Volatile var factor: Float = STEPS[DEFAULT_STEP]

    fun forStep(step: Int): Float = STEPS[step.coerceIn(0, STEPS.size - 1)]
}

/**
 * Task 012 H: rows of the app list, the search results and the action picker are about 10% lower than Home's favorites, with icons
 * 10% smaller and labels about 1 sp smaller (at the default size step). Values at size factor 1.
 */
object CompactRows {
    const val ROW = 39.6f
    const val SEARCH_ROW = 54f
    const val PICKER_ROW = 50.4f
    const val MESSAGE_ROW = 57.6f
    const val ICON = 27f
    /** Icons of the picker and of message rows (36 before). */
    const val ICON_LARGE = 32.4f
    const val LABEL = 15.1f
    /** The sender line of message rows (15 before). */
    const val LABEL_SMALL = 14.1f
}

/** A dp value scaled by the size setting. */
fun Context.sdp(v: Float): Float = dp(v) * UiScale.factor
fun Context.sdpi(v: Float): Int = (dp(v) * UiScale.factor).toInt()
fun android.view.View.sdp(v: Float): Float = context.sdp(v)
fun android.view.View.sdpi(v: Float): Int = context.sdpi(v)

/** A text size in px: sp (so the system font size applies on top) times the size setting. */
fun Context.ssp(v: Float): Float =
    android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, v * UiScale.factor, resources.displayMetrics)
