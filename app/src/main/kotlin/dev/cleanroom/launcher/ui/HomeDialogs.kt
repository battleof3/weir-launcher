package dev.cleanroom.launcher.ui

import android.app.AlertDialog
import android.app.Dialog
import java.util.Collections
import java.util.WeakHashMap

/**
 * Spec 00 "Pressing the system Home button from any state returns to plain Home": every small dialog Home shows (the
 * contact's number picker and long-press menu, the panel's chooser, the dot button's explanations, the agenda's prompts)
 * is registered here, and a Home press dismisses all of them (QA r10 part 4 FAIL: the number picker stayed over Home).
 *
 * [epoch] advances on every [dismissAll]; work that shows a dialog after an asynchronous step (the number lookup) checks
 * that the epoch it started in is still current, so a dialog never appears after the Home press that should have closed it.
 */
object HomeDialogs {
    private val open: MutableSet<Dialog> = Collections.newSetFromMap(WeakHashMap())
    @Volatile var epoch = 0
        private set

    fun <D : Dialog> track(d: D): D {
        open.add(d)
        return d
    }

    fun dismissAll() {
        epoch++
        for (d in open.toList()) try { if (d.isShowing) d.dismiss() } catch (e: Exception) { }
        open.clear()
    }

    val anyShowing get() = open.any { it.isShowing }
}

/** Shows the dialog and registers it with [HomeDialogs]. */
fun AlertDialog.Builder.showOnHome(): AlertDialog = HomeDialogs.track(show())
