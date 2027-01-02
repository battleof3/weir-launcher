package dev.cleanroom.launcher.report

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri

/** Task 035 C1: the apps that open any https address. One that only takes the addresses of certain sites isn't among them. */
object Browsers {
    class Browser(val component: ComponentName, val label: CharSequence, val icon: () -> Drawable?)

    /** An address no app can have claimed for itself. */
    private val ANY: Uri = Uri.parse("https://any-address.invalid/")
    private fun view(uri: Uri) = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)

    fun all(c: Context): List<Browser> {
        val pm = c.packageManager
        return pm.queryIntentActivities(view(ANY), PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_ALL).filter { it.activityInfo.exported }
            .distinctBy { it.activityInfo.packageName }.map { r -> Browser(ComponentName(r.activityInfo.packageName, r.activityInfo.name), r.loadLabel(pm)) { try { r.loadIcon(pm) } catch (e: Exception) { null } } }
            .sortedBy { it.label.toString().lowercase() }
    }

    /** The one the phone uses for addresses, or the only one; null: the user has to choose. */
    fun default(c: Context, all: List<Browser>): Browser? {
        if (all.size == 1) return all[0]
        val p = c.packageManager.resolveActivity(view(ANY), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        return all.firstOrNull { it.component.packageName == p }
    }

    fun open(c: Context, b: Browser, url: String): Boolean = try { c.startActivity(view(Uri.parse(url)).setComponent(b.component)); true }
        catch (e: android.content.ActivityNotFoundException) { false } catch (e: SecurityException) { false }
}
