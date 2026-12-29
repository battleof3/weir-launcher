package dev.cleanroom.launcher

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/** Extras used between the settings screen and Home. */
object Intents {
    /** Home → Settings: open this category ([dev.cleanroom.launcher.settings.SettingsCategory.key]); absent: the first screen. */
    const val EXTRA_CATEGORY = "dev.cleanroom.launcher.SETTINGS_CATEGORY"
    /** Home → Settings: scroll to this item or section id of [EXTRA_CATEGORY]'s page (an item is marked briefly). */
    const val EXTRA_TARGET = "dev.cleanroom.launcher.SETTINGS_TARGET"
    /** Home → Settings: start the notifications turn-on flow (explanation, then the access screen) (spec 06 §1.4). */
    const val EXTRA_NOTIF_FLOW = "dev.cleanroom.launcher.NOTIF_FLOW"

    /**
     * Shows Home, asking exactly as the system does when this is the Home app. With the component's name, a Home that was not running
     * became a task of its own, which stayed in the recent apps (QA r24 p1, 012 T12); with the package's name, the platform took it for
     * another Home and made a second one beside the first (task 011 B3). The package is named only where another app is the Home app.
     */
    fun home(c: Context): Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .apply { if (!isHomeApp(c)) setPackage(c.packageName) }

    fun isHomeApp(c: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29) return c.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return c.packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == c.packageName
    }

    /**
     * The intent that opens the settings screen. Settings are a task of their own (task 012 D: own affinity, single task), listed
     * in the recent apps: a second start brings the task to the front at the requested place ([SettingsActivity.onNewIntent]).
     */
    /** With [EXTRA_TARGET]: that row's section opens. */
    const val EXTRA_EXPAND = "expand"

    fun settings(c: Context, category: dev.cleanroom.launcher.settings.SettingsCategory? = null, target: String? = null): Intent = Intent(c, SettingsActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .apply { if (category != null) putExtra(EXTRA_CATEGORY, category.key); if (target != null) putExtra(EXTRA_TARGET, target) }
}
