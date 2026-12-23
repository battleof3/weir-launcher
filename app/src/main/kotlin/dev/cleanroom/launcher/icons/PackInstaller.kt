package dev.cleanroom.launcher.icons

import kotlinx.coroutines.flow.StateFlow

/** One release asset of D2 that the installer may use (named for a known variant, with a digest). */
data class ReleaseAsset(val key: String, val name: String, val size: Long, val url: String, val sha256: String)

/** The latest release as listed (D2). */
data class Listing(val version: String, val assets: Map<String, ReleaseAsset>)

sealed class ListingState {
    object Idle : ListingState()
    object Loading : ListingState()
    class Ready(val listing: Listing) : ListingState()
    /** Rate limit, an error answer or no network (D2): "not available right now", with a way to try again. */
    object Failed : ListingState()
}

/** The one download or install that may run (D4). */
sealed class InstallJob(val key: String) {
    class Downloading(key: String, val done: Long, val total: Long) : InstallJob(key)
    /** Interrupted (network lost, process ended): continues from [done] on the Icons screen or on retry. */
    class Paused(key: String, val done: Long, val total: Long) : InstallJob(key)
    class Verifying(key: String) : InstallJob(key)
    /** Handed to the system; [waiting] once its confirmation screen waits for the user. */
    class Installing(key: String, val waiting: Boolean) : InstallJob(key)
}

sealed class InstallEvent {
    class SafetyFailed(val key: String) : InstallEvent()
    class Failed(val key: String) : InstallEvent()
    object Declined : InstallEvent()
    object Canceled : InstallEvent()
    /** A first install switched the Icons setting to [pkg]; [previous] is what to go back to on undo ("" = System icons). */
    class Installed(val pkg: String, val first: Boolean, val previous: String) : InstallEvent()
}

/**
 * Task 010 D: the installer for the four variants of A2. Only builds with the installer have one (see
 * `src/installer/kotlin`); the build without it (D7, -PnoInstaller) has none and no download code at all.
 */
interface PackInstaller {
    val listing: StateFlow<ListingState>
    val job: StateFlow<InstallJob?>
    /** The last thing that happened, kept until the Icons screen has shown it ([takeEvent]): it may end while Home is shown. */
    val event: StateFlow<InstallEvent?>
    fun takeEvent(): InstallEvent?
    /** The variants this build installs (Arcticons; the test packs while a debug build is pointed at the stand-in). */
    fun variants(): List<Variant>
    /** D5/T19: reads the release listing (the Icons screen was opened, or "try again"). */
    fun readListing()
    fun canInstall(): Boolean
    fun isMetered(): Boolean
    /** Bytes of free storage needed for [asset]: the download and the install, plus the margin of DECISIONS. */
    fun spaceNeeded(asset: ReleaseAsset): Long
    fun hasSpace(asset: ReleaseAsset): Boolean
    /** Starts (or continues) downloading and then installing [v]. */
    fun start(v: Variant)
    /** Continues an interrupted download, if there is one. */
    fun resume()
    /** Stops a download, a stopped download or an install that waits for the user; its file is deleted. */
    fun cancel()
    /** Opens the system's confirmation (again) while an install waits for it. */
    fun confirmInstall()
    /** D5: installed with the pinned certificate (any installer): the launcher can update it. */
    fun updatable(pkg: String): Boolean
    /** Installed, but signed by someone else (for example a store build): updated by its store. */
    fun storeSigned(pkg: String): Boolean
    /** D5: the listing names a newer version than the installed one. */
    fun updateFor(v: Variant): ReleaseAsset?
    /** [pkg] was put on the device by the installer in this process (it switches the setting itself). */
    fun ownInstall(pkg: String): Boolean
    /** D5: Home came to the front (the weekly check). */
    fun onHomeResumed()
    /** A known update for any installed updatable variant (for the Appearance row, without a network request). */
    fun anyUpdateKnown(): Boolean
}
