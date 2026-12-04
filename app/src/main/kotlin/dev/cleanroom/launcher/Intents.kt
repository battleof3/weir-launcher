package dev.cleanroom.launcher

import android.content.Context
import android.content.Intent

/** Extras used between the settings screen and Home. */
object Intents {
    /** Settings → Home: show Home, then open the dot button's options menu (spec 05 §9). */
    const val EXTRA_OPEN_DOT_MENU = "dev.cleanroom.launcher.OPEN_DOT_MENU"
    /** Home → Settings: open this category ([dev.cleanroom.launcher.settings.SettingsCategory.key]); absent: the first screen. */
    const val EXTRA_CATEGORY = "dev.cleanroom.launcher.SETTINGS_CATEGORY"
    /** Home → Settings: scroll to this item or section id of [EXTRA_CATEGORY]'s page (an item is marked briefly). */
    const val EXTRA_TARGET = "dev.cleanroom.launcher.SETTINGS_TARGET"
    /** Home → Settings: start the notifications turn-on flow (explanation, then the access screen) (spec 06 §1.4). */
    const val EXTRA_NOTIF_FLOW = "dev.cleanroom.launcher.NOTIF_FLOW"

    /**
     * The intent that opens the settings screen. It carries the HOME category, so the system gives the settings task the same
     * activity type as Home's own. A package whose tasks have different types (Home's "home" and a plain "standard" settings
     * task) makes the platform refuse a per-app language change ("Can't change activity type once set") while the settings
     * task is alive in the background. Same type: the change goes through. The activity itself is not exported and has no
     * HOME filter, so only this app can start it this way.
     */
    fun settings(c: Context, category: dev.cleanroom.launcher.settings.SettingsCategory? = null, target: String? = null): Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        .setClass(c, SettingsActivity::class.java)
        // Opened from Home it always starts fresh at its top (QA r14 part 2: it reopened where it was left). Returning from a
        // system screen it opened goes back to the same instance through the back stack, not through this intent.
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        .apply { if (category != null) putExtra(EXTRA_CATEGORY, category.key); if (target != null) putExtra(EXTRA_TARGET, target) }
}
