package dev.cleanroom.launcher.weather

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import dev.cleanroom.launcher.R

/**
 * Credit links (answer 008 W3). Opening one hands the address to the user's browser; the launcher itself makes no request.
 */
object WeatherLinks {
    const val OPEN_METEO = "https://open-meteo.com/"
    const val MET_NORWAY = "https://www.met.no/en"
    const val LICENCE = "https://creativecommons.org/licenses/by/4.0/"

    fun siteOf(source: WeatherSource) = if (source == WeatherSource.MET_NORWAY) MET_NORWAY else OPEN_METEO

    /** [onNone] runs when no browser exists (default: a toast; the settings screen shows its own themed message). */
    fun open(activity: Activity, url: String, onNone: (() -> Unit)? = null) {
        try { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch (e: ActivityNotFoundException) { onNone?.invoke() ?: Toast.makeText(activity, R.string.weather_link_none, Toast.LENGTH_SHORT).show() }
    }
}
