package dev.cleanroom.launcher.search

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import dev.cleanroom.launcher.data.WebTarget

/**
 * Runs web searches through the platform's web-search action (task 003 C07.2). The launcher knows no search engine and builds no
 * search URLs: the browser (or the Google app) runs the search with its own default engine.
 */
class WebOpener(private val context: Context) {

    /** Where a search goes: [pkg] set means "restrict the intent to this package", null means unrestricted. */
    class Plan(val pkg: String?)

    private val pm get() = context.packageManager

    private fun searchIntent(q: String) = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q)

    private fun handles(pkg: String?): Boolean = try {
        val i = searchIntent("x"); if (pkg != null) i.setPackage(pkg)
        pm.queryIntentActivities(i, 0).isNotEmpty()
    } catch (e: Exception) { false }

    /** The default browser package (spec 07 §5.1 probe), or null when no default browser is set or none exists. */
    fun defaultBrowser(): String? {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        val r = try { pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY) } catch (e: Exception) { null } ?: return null
        val a = r.activityInfo ?: return null
        return if (a.packageName == "android" || a.name.contains("ResolverActivity")) null else a.packageName
    }

    /** Some app can handle the web-search action at all. */
    fun available() = handles(null)

    /** The Google app is installed and handles the web-search action (the setting offers it only then). */
    fun googleUsable() = GoogleApp.usable(context)

    /** Resolves the plan for the current target setting. */
    fun plan(target: WebTarget): Plan = decide(
        target, googleUsable = target == WebTarget.GOOGLE && googleUsable(),
        browser = defaultBrowser(), browserHandles = { handles(it) },
    )

    /** Short name for the row: the target's app label, or the browser's, or the generic word. */
    fun targetLabel(target: WebTarget, fallback: String): String {
        val p = plan(target).pkg ?: return fallback
        return try { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() } catch (e: Exception) { fallback }
    }

    fun search(query: String, target: WebTarget): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        val i = searchIntent(q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        plan(target).pkg?.let { i.setPackage(it) }
        return try { context.startActivity(i); true } catch (e: Exception) { false }
    }

    companion object {
        /**
         * Pure rule of C07.2: Google app target restricted to that package when it is usable; otherwise the default browser
         * when it handles the action; otherwise unrestricted.
         */
        fun decide(target: WebTarget, googleUsable: Boolean, browser: String?, browserHandles: (String) -> Boolean): Plan = when {
            target == WebTarget.GOOGLE && googleUsable -> Plan(GoogleApp.PACKAGE)
            browser != null && browserHandles(browser) -> Plan(browser)
            else -> Plan(null)
        }
    }
}
