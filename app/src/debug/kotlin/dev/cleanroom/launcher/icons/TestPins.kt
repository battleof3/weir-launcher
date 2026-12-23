package dev.cleanroom.launcher.icons

/**
 * Task 010 D3/F1, debug builds only: the test packs' certificate (keystore/testpack.keystore), accepted in addition to the
 * pinned Arcticons certificate. The second test key (keystore/testpack-other.keystore) is never accepted.
 */
object TestPins {
    val ACCEPTED: Set<String> = setOf("fa57f35a578b29011515feff4fb264c288b4c92d6b7049c29b9497dd9ae44c4b")
}
