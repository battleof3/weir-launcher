package dev.cleanroom.launcher.ui

import kotlin.math.max
import kotlin.math.min

/**
 * Answer 007 §1: the favourites' low placement with the top-area height on automatic, as pure functions (unit-tested).
 * All values are px measured from the top of the full screen.
 */
object LowPlacement {
    /** The bottom edge of the last favourite row: [fraction] of the full screen height [screenH], but never below [usableBottom] minus the dot button's band. */
    fun bottomLine(screenH: Int, fraction: Float, usableBottom: Int, dotBand: Int, minTop: Int, rowH: Int): Int =
        min((screenH * fraction).toInt(), usableBottom - dotBand).coerceAtLeast(minTop + rowH)

    /** Where the first row starts: the rows (together [contentH] high) end at [bottomLine]; they stop growing upward at [upper]. */
    fun firstRowTop(upper: Int, bottomLine: Int, contentH: Int): Int = max(upper, bottomLine - contentH)

    /** The upper limit: the top area's own height when it has content, else the room the system's heads-up card takes. */
    fun upperLimit(usableTop: Int, topAreaH: Int, headsUpBottom: Int): Int =
        if (topAreaH > 0) usableTop + topAreaH else max(usableTop, headsUpBottom)
}
