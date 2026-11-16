package dev.cleanroom.launcher.search

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/** Opens web addresses in the user's default browser (spec 07 §5.1). */
class WebOpener(private val context: Context) {

    private fun probe() = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com"))
        .addCategory(Intent.CATEGORY_BROWSABLE)

    /** The browser package, [CHOOSER] when no default is set, or null when nothing can open web pages. */
    fun resolve(): String? {
        val r = try { context.packageManager.resolveActivity(probe(), PackageManager.MATCH_DEFAULT_ONLY) } catch (e: Exception) { null }
            ?: return null
        val pkg = r.activityInfo?.packageName ?: return null
        return if (pkg == "android" || r.activityInfo.name.contains("ResolverActivity")) CHOOSER else pkg
    }

    fun available() = resolve() != null

    fun open(url: String): Boolean {
        val pkg = resolve() ?: return false
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (pkg != CHOOSER) i.setPackage(pkg)
        return try { context.startActivity(i); true } catch (e: Exception) { false }
    }

    companion object { const val CHOOSER = "*chooser*" }
}
