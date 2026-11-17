package dev.cleanroom.launcher.agenda

import android.content.Context
import android.view.View
import android.widget.FrameLayout

/**
 * Task 005 C1: the agenda sheet, a view over Home or the app list (not another Activity, so it opens in the same frame
 * as the gesture with the events already in it). Back, a tap outside or a swipe down closes it; a Home press closes it
 * and shows plain Home (C4). Groundwork stub (lead); the agenda worker implements it.
 */
class AgendaSheet(context: Context) : FrameLayout(context) {
    /** Set by Home. */
    var host: AgendaHost? = null

    init { visibility = View.GONE }

    val isOpen get() = visibility == View.VISIBLE

    fun open() { visibility = View.VISIBLE }

    fun close(animate: Boolean = true) { visibility = View.GONE }

    /** Back: closes when open; returns whether it handled Back. */
    fun onBack(): Boolean { if (!isOpen) return false; close(); return true }
}

/** What the agenda (sheet and top area) needs from Home. */
interface AgendaHost {
    /** Starts an activity like a launch from Home (animation, "left the launcher" bookkeeping); false if nothing can handle it. */
    fun startFromHome(i: android.content.Intent, from: View?): Boolean
    /** Short non-blocking message. */
    fun message(res: Int)
    /** Asks for the calendar permission (the result comes back to the repository through permissionChanged). */
    fun requestCalendarPermission(onResult: (Boolean) -> Unit)
    /** Bottom inset (navigation bar) and the dot button's band, so the sheet's content stays clear of both. */
    fun bottomInset(): Int
    fun onSheetClosed()
}
