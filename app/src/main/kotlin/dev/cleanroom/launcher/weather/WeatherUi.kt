package dev.cleanroom.launcher.weather

import android.app.Activity
import android.app.AlertDialog
import android.view.View
import dev.cleanroom.launcher.Intents
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.HomeDialogs

/**
 * Task 005 B1: a tap on the weather opens a small card: the place, when it was last updated, the source's credit line and a
 * button to the weather settings. It never starts a network request. The card is tracked with [HomeDialogs], so a Home press
 * closes it (task 005 C4).
 */
object WeatherUi {
    fun onTap(activity: Activity, from: View, say: (Int) -> Unit) {
        val info = (activity.application as LauncherApp).weather.info() ?: return
        val time = android.text.format.DateFormat.getTimeFormat(activity).format(java.util.Date(info.fetchedAt))
        val credit = activity.getString(if (info.source == WeatherSource.MET_NORWAY) R.string.weather_credit_met else R.string.weather_credit_om)
        val dp = activity.resources.displayMetrics.density
        val th = ThemeManager.current
        val body = android.widget.LinearLayout(activity).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((24 * dp).toInt(), (8 * dp).toInt(), (24 * dp).toInt(), 0)
            // QA r17: under force-RTL the lines stayed at the left while the title was at the right; follow the window's direction.
            layoutDirection = activity.window.decorView.layoutDirection
            addView(android.widget.TextView(activity).apply { text = activity.getString(if (info.old) R.string.weather_card_updated_old else R.string.weather_card_updated, time); textSize = 16f; textAlignment = View.TEXT_ALIGNMENT_VIEW_START; setTextColor(th.colors.textPrimary); typeface = ThemeKit.typeface(activity, th.type.body) })
            // The credit is a link to the source's site (answer 008 W3); opening it is the browser's request, not ours.
            addView(android.widget.TextView(activity).apply {
                text = credit; textSize = 16f; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
                tag = ThemeKit.LINK_TAG; setTextColor(th.colors.link); typeface = ThemeKit.typeface(activity, th.type.body)
                minHeight = (48 * dp).toInt(); gravity = android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.START
                isClickable = true
                contentDescription = credit + ", " + activity.getString(R.string.weather_link_note)
                setOnClickListener { WeatherLinks.open(activity, WeatherLinks.siteOf(info.source)) { say(R.string.weather_link_none) } }
            })
        }
        val d = AlertDialog.Builder(activity)
            .setTitle(info.placeName ?: activity.getString(R.string.weather_card_near))
            .setView(body)
            .setPositiveButton(R.string.weather_card_settings) { _, _ -> activity.startActivity(Intents.settings(activity, dev.cleanroom.launcher.settings.SettingsCategory.CLOCK_WEATHER_AGENDA, "weather")) }
            .setNeutralButton(R.string.weather_card_refresh) { _, _ ->
                // Task 006 A1: closes the card (the dialog does that) and asks for fresh weather; the limits are the repository's.
                (activity.application as LauncherApp).weather.requestManual()
            }
            .setNegativeButton(R.string.weather_card_close, null)
            .create()
        // QA r28 p4b: Home hides the status bar and brings it back as the card opens. The card is laid out as if the bar were
        // there already, so it does not move down once it is.
        if (android.os.Build.VERSION.SDK_INT >= 30) d.window?.let { w -> w.attributes = w.attributes.apply { isFitInsetsIgnoringVisibility = true } }
        d.show()
        HomeDialogs.track(HomeDialogs.styled(d))
    }
}
