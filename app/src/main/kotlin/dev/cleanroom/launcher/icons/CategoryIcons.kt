package dev.cleanroom.launcher.icons

import android.content.pm.ApplicationInfo
import dev.cleanroom.launcher.R

/** Task 013 A5: the launcher's own line icon for each category an app can declare to the platform, and a general one. */
object CategoryIcons {
    /** [ApplicationInfo.CATEGORY_ACCESSIBILITY], known to the platform from Android 12 on. */
    const val ACCESSIBILITY = 8
    /** How much of its box the drawings take (015 A3). */
    const val EXTENT = 0.84f

    fun drawable(category: Int): Int = when (category) {
        ApplicationInfo.CATEGORY_GAME -> R.drawable.ic_appcat_game
        ApplicationInfo.CATEGORY_AUDIO -> R.drawable.ic_appcat_audio
        ApplicationInfo.CATEGORY_VIDEO -> R.drawable.ic_appcat_video
        ApplicationInfo.CATEGORY_IMAGE -> R.drawable.ic_appcat_image
        ApplicationInfo.CATEGORY_SOCIAL -> R.drawable.ic_appcat_social
        ApplicationInfo.CATEGORY_NEWS -> R.drawable.ic_appcat_news
        ApplicationInfo.CATEGORY_MAPS -> R.drawable.ic_appcat_maps
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> R.drawable.ic_appcat_productivity
        ACCESSIBILITY -> R.drawable.ic_appcat_accessibility
        else -> R.drawable.ic_appcat_general
    }
}
