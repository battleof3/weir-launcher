package dev.cleanroom.launcher.ui

import kotlin.math.max
import kotlin.math.min

/**
 * Answer 007 §1: the favorites' low placement with the top-area height on automatic, as pure functions (unit-tested).
 * All values are px measured from the top of the full screen.
 */
object LowPlacement {
    /** The bottom edge of the last favorite row: [fraction] of the full screen height [screenH], but never below [usableBottom] minus the dot button's band. */
    fun bottomLine(screenH: Int, fraction: Float, usableBottom: Int, dotBand: Int, minTop: Int, rowH: Int): Int =
        min((screenH * fraction).toInt(), usableBottom - dotBand).coerceAtLeast(minTop + rowH)

    /** Where the first row starts: the rows (together [contentH] high) end at [bottomLine]; they stop growing upward at [upper]. */
    fun firstRowTop(upper: Int, bottomLine: Int, contentH: Int): Int = max(upper, bottomLine - contentH)

    /**
     * Task 011 A1, T2: how high the top area is until Home has been out of sight once after a start. [held] is its height of last time
     * (null: not known), kept so that what comes after the first frame doesn't move the favorites. What needs more than that gets it
     * when no row has to move for it ([free] is the height up to which none does); else the agenda's lines wait, but the clock with what
     * belongs to it ([clock]) is never drawn smaller for it (QA r28 p2 F3, QA r29 p1 usability 6).
     */
    fun heldHeight(natural: Int, clock: Int, held: Int?, free: Int): Int = when {
        held == null || natural <= free && natural > held -> natural
        else -> max(held, min(clock, natural))
    }

    /** The upper limit: the top area's own height when it has content, else the room the system's heads-up card takes. */
    fun upperLimit(usableTop: Int, topAreaH: Int, headsUpBottom: Int): Int =
        if (topAreaH > 0) usableTop + topAreaH else max(usableTop, headsUpBottom)
}
