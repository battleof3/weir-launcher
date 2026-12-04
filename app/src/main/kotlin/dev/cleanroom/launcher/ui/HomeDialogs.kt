package dev.cleanroom.launcher.ui

import android.app.AlertDialog
import android.app.Dialog
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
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
    /** Every launcher dialog shown from Home, styled with the theme (task 007 B): restyled when the theme changes while it is open. */
    private val themed: MutableSet<AlertDialog> = Collections.newSetFromMap(WeakHashMap())
    @Volatile var epoch = 0
        private set

    fun <D : Dialog> track(d: D): D {
        open.add(d)
        return d
    }

    /** Shows [b] styled with the current theme, remembered for live theme changes (not registered for Home presses). */
    fun showThemed(b: AlertDialog.Builder): AlertDialog = styled(b.show())

    /** Styles an already shown dialog with the current theme and remembers it for live changes. */
    fun styled(d: AlertDialog): AlertDialog { ThemeKit.style(d); themed.add(d); return d }

    /** A theme change: open launcher dialogs get the new look at once. */
    fun applyTheme(t: Theme) { for (d in themed.toList()) if (d.isShowing) ThemeKit.style(d, t) }

    fun dismissAll() {
        epoch++
        for (d in open.toList()) try { if (d.isShowing) d.dismiss() } catch (e: Exception) { }
        open.clear()
    }

    val anyShowing get() = open.any { it.isShowing }
}

/** Shows the dialog and registers it with [HomeDialogs]. */
fun AlertDialog.Builder.showOnHome(): AlertDialog = HomeDialogs.track(HomeDialogs.showThemed(this))
