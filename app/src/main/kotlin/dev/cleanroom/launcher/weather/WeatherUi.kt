package dev.cleanroom.launcher.weather

import android.app.Activity
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.cleanroom.launcher.R

/** Task 024 D1: what a tap and a long press on the weather do. */
object WeatherUi {
    /** The long press on the weather [view] opens the card, and a screen reader has it under that name. */
    fun holdOpensCard(view: View, open: (View) -> Unit) {
        view.setOnLongClickListener { open(it); true }
        ViewCompat.replaceAccessibilityAction(view, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK,
            view.context.getString(R.string.weather_card_open), null)
    }

    /** Task 029 C: what a screen reader hears of a refresh by hand, once each; that one failed is in the message that shows. */
    fun say(from: View, ev: ManualEvent) {
        val text = when (ev) {
            is ManualEvent.Started -> R.string.weather_refreshing
            is ManualEvent.Finished -> when (ev.outcome) { ManualOutcome.NEW -> R.string.weather_refreshed; ManualOutcome.LIMITED -> R.string.weather_fresh; ManualOutcome.FAILED -> return }
        }
        @Suppress("DEPRECATION") from.announceForAccessibility(from.context.getString(text)) // nothing on the screen says it
    }

    /**
     * The tap: opens the weather app, else the card. [left] is told that an app was started; [say] shows a message. No request is
     * made and nothing counts as a use.
     */
    fun onTap(activity: Activity, from: View, left: () -> Unit, say: (Int) -> Unit) {
        val target = WeatherApps.tapTarget(activity)
        if (target != null && WeatherApps.open(activity, target, from)) left()
        else WeatherCard.show(activity, from, left, say)
    }
}
