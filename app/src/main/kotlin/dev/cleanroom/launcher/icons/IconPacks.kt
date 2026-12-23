package dev.cleanroom.launcher.icons

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.R

/** An installed icon pack: its package and its own label. */
data class PackInfo(val pkg: String, val label: String)

/**
 * Task 010 A1/B1: packs are found by the two icon-pack actions they answer (never by a list of package names). The
 * manifest's `<queries>` names both actions so the platform lets the launcher see them.
 */
object IconPacks {
    val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")

    fun installed(c: Context): List<PackInfo> {
        val pm = c.packageManager
        val seen = LinkedHashMap<String, PackInfo>()
        for (a in ACTIONS) {
            val list = try { pm.queryIntentActivities(Intent(a), PackageManager.GET_META_DATA) } catch (e: Exception) { emptyList() }
            for (ri in list) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == c.packageName || pkg in seen) continue
                val app = ri.activityInfo.applicationInfo
                if (app != null && !app.enabled) continue
                val label = try { app?.loadLabel(pm)?.toString() } catch (e: Exception) { null } ?: pkg
                seen[pkg] = PackInfo(pkg, label)
            }
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }

    /** Installed, enabled and still answering one of the actions. */
    fun isAvailable(c: Context, pkg: String): Boolean = installed(c).any { it.pkg == pkg }

    fun isEnabled(c: Context, pkg: String): Boolean = try { c.packageManager.getApplicationInfo(pkg, 0).enabled } catch (e: Exception) { false }

    fun label(c: Context, pkg: String): String = try {
        val pm = c.packageManager
        pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
    } catch (e: Exception) { pkg }
}

/** How a pack's single-color icons look against the theme (B4). */
enum class Tone { LIGHT, DARK, FOLLOWS_NIGHT, MULTI }

/**
 * Task 010 A2/B4/D1: the known variants of one family. [key] is the release asset key of D2; [tone] how its icons are drawn.
 * The four Arcticons variants form the only family in release builds; debug builds add the test packs (F1), which the
 * release-listing stand-in serves under the same keys.
 */
data class Variant(val key: String, val pkg: String, val nameRes: Int, val descRes: Int, val minSdk: Int, val tone: Tone) {
    val singleColor get() = tone != Tone.MULTI
}

object Families {
    const val KEY_NORMAL = "normal"
    const val KEY_BLACK = "black"
    const val KEY_YOU = "you"
    const val KEY_DAYNIGHT = "dayNight"

    val ARCTICONS = listOf(
        Variant(KEY_NORMAL, "com.donnnno.arcticons", R.string.icons_var_normal, R.string.icons_var_normal_desc, 21, Tone.LIGHT),
        Variant(KEY_BLACK, "com.donnnno.arcticons.light", R.string.icons_var_black, R.string.icons_var_black_desc, 21, Tone.DARK),
        Variant(KEY_YOU, "com.donnnno.arcticons.you", R.string.icons_var_you, R.string.icons_var_you_desc, 26, Tone.MULTI),
        Variant(KEY_DAYNIGHT, "com.donnnno.arcticons.daynight", R.string.icons_var_daynight, R.string.icons_var_daynight_desc, 29, Tone.FOLLOWS_NIGHT),
    )

    /** Debug builds only: the test packs of F1 (testpacks module), one family, same keys as Arcticons. */
    val TEST = listOf(
        Variant(KEY_NORMAL, "dev.cleanroom.testpack.light", R.string.icons_test_light, R.string.icons_var_normal_desc, 26, Tone.LIGHT),
        Variant(KEY_BLACK, "dev.cleanroom.testpack.dark", R.string.icons_test_dark, R.string.icons_var_black_desc, 26, Tone.DARK),
        Variant(KEY_YOU, "dev.cleanroom.testpack.you", R.string.icons_test_you, R.string.icons_var_you_desc, 26, Tone.MULTI),
        Variant(KEY_DAYNIGHT, "dev.cleanroom.testpack.daynight", R.string.icons_test_daynight, R.string.icons_var_daynight_desc, 29, Tone.FOLLOWS_NIGHT),
    )

    fun families(debug: Boolean = BuildConfig.DEBUG): List<List<Variant>> = if (debug) listOf(ARCTICONS, TEST) else listOf(ARCTICONS)

    fun variant(pkg: String?, debug: Boolean = BuildConfig.DEBUG): Variant? =
        if (pkg == null) null else families(debug).firstNotNullOfOrNull { f -> f.firstOrNull { it.pkg == pkg } }

    fun familyOf(pkg: String?, debug: Boolean = BuildConfig.DEBUG): List<Variant>? =
        if (pkg == null) null else families(debug).firstOrNull { f -> f.any { it.pkg == pkg } }

    /** D1: a variant whose minimum Android version is above the device's is not offered. */
    fun offered(family: List<Variant>, sdk: Int = Build.VERSION.SDK_INT): List<Variant> = family.filter { it.minSdk <= sdk }

    /** B4: single-color icons that are hard to see on a theme of this dark value (light lines on a light theme, dark on dark). */
    fun hardToSee(tone: Tone, themeDark: Boolean): Boolean = when (tone) {
        Tone.LIGHT -> !themeDark
        Tone.DARK -> themeDark
        Tone.FOLLOWS_NIGHT, Tone.MULTI -> false
    }

    /** Whether a variant suits a theme of this dark value (B4's rule): single-color and drawn to be seen on it. */
    fun suits(v: Variant, themeDark: Boolean) = v.singleColor && !hardToSee(v.tone, themeDark)

    /**
     * D1: the one variant marked as suiting the theme. Where more than one suits, the one drawn for exactly this theme
     * (Arcticons on a dark theme, Arcticons Black on a light one) wins over Day & Night, which suits both (DECISIONS).
     */
    fun marked(family: List<Variant>, themeDark: Boolean, sdk: Int = Build.VERSION.SDK_INT): Variant? {
        val offered = offered(family, sdk).filter { suits(it, themeDark) }
        return offered.firstOrNull { it.tone == (if (themeDark) Tone.LIGHT else Tone.DARK) } ?: offered.firstOrNull()
    }

    /** B4: the ways out for [current] on this theme: installed variants of the same family that suit it, best first. */
    fun switchTargets(current: String, themeDark: Boolean, installed: Set<String>, sdk: Int = Build.VERSION.SDK_INT): List<Variant> {
        val fam = familyOf(current) ?: return emptyList()
        val suit = offered(fam, sdk).filter { it.pkg != current && suits(it, themeDark) }
        val best = marked(fam, themeDark, sdk)
        return suit.filter { it.pkg in installed }.sortedBy { if (it == best) 0 else 1 }
    }
}
