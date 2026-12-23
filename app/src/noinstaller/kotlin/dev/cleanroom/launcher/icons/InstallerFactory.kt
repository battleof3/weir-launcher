package dev.cleanroom.launcher.icons

import dev.cleanroom.launcher.LauncherApp

/** Task 010 D7: the build without the installer has none (no download or install code, no requests to GitHub). */
object InstallerFactory {
    @Suppress("UNUSED_PARAMETER")
    fun create(app: LauncherApp): PackInstaller? = null
}
