package dev.cleanroom.launcher.search

import android.content.Context
import android.content.Intent
import android.app.SearchManager

/** Task 003 C07.2: the Google app as an optional web-search target. */
object GoogleApp {
    const val PACKAGE = "com.google.android.googlequicksearchbox"

    /** True while the Google app is installed and handles the web-search action. */
    fun usable(context: Context): Boolean = try {
        context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_WEB_SEARCH).setPackage(PACKAGE).putExtra(SearchManager.QUERY, "x"), 0
        ).isNotEmpty()
    } catch (_: Exception) { false }
}
