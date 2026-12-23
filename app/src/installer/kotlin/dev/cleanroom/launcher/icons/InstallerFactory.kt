package dev.cleanroom.launcher.icons

import dev.cleanroom.launcher.LauncherApp

/** Task 010 D: builds with the installer (the default build). */
object InstallerFactory {
    fun create(app: LauncherApp): PackInstaller? = ArcticonsInstaller(app)
}

/** Task 010 D3 item 4: the one place that holds the Arcticons signing certificate's SHA-256. */
object Pins {
    const val ARCTICONS_CERT_SHA256 = "299bb9312e39130d0d33ed42bf98567f726ab11a04dc950c5b6c162e28c869c5"

    /** Release builds: only the pinned certificate. Debug builds: also the test packs' certificate (F1). */
    val accepted: Set<String> get() = setOf(ARCTICONS_CERT_SHA256) + TestPins.ACCEPTED
}
