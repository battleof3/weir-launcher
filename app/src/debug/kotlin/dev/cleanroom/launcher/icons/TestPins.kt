package dev.cleanroom.launcher.icons

import dev.cleanroom.launcher.BuildConfig

/**
 * Task 010 D3/F1, debug builds only: the certificate of the test packs built on the same machine (task 011 C4: the build makes their
 * key there), accepted in addition to the pinned Arcticons certificate. The second test key is never accepted.
 */
object TestPins {
    val ACCEPTED: Set<String> = setOf(BuildConfig.TEST_PACK_CERT)
}
