package dev.cleanroom.launcher.weather

import android.app.Activity
import android.app.AlertDialog
import android.view.View
import dev.cleanroom.launcher.Intents
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.ui.HomeDialogs

/**
 * Task 005 B1: a tap on the weather opens a small card: the place, when it was last updated, the source's credit line and a
 * button to the weather settings. It never starts a network request. The card is tracked with [HomeDialogs], so a Home press
 * closes it (task 005 C4).
 */
object WeatherUi {
    fun onTap(activity: Activity, from: View) {
        val info = (activity.application as LauncherApp).weather.info() ?: return
        val time = android.text.format.DateFormat.getTimeFormat(activity).format(java.util.Date(info.fetchedAt))
        val credit = activity.getString(if (info.source == WeatherSource.MET_NORWAY) R.string.weather_credit_met else R.string.weather_credit_om)
        val d = AlertDialog.Builder(activity)
            .setTitle(info.placeName ?: activity.getString(R.string.weather_card_near))
            .setMessage(activity.getString(R.string.weather_card_updated, time) + "\n" + credit)
            .setPositiveButton(R.string.weather_card_settings) { _, _ -> activity.startActivity(Intents.settings(activity)) }
            .setNegativeButton(R.string.weather_card_close, null)
            .create()
        HomeDialogs.track(d).show()
    }
}
