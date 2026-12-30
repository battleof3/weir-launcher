package dev.cleanroom.launcher.dot

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Task 027: OwnArt holds measured numbers, so a changed drawing needs new ones (DEBUG_DOT `own_art`), and its line here the new sum. */
class OwnArtTest {
    private val sums = mapOf(
        "ic_appcat_general" to "3dca2957", "ic_dot_agenda" to "f0dd041d", "ic_dot_apps" to "18cfde42", "ic_dot_camera" to "4c92cc16",
        "ic_dot_flashlight" to "7fe09c49", "ic_dot_flip" to "d25be9fd", "ic_dot_lock" to "1962390c", "ic_dot_quick" to "bd25a493",
        "ic_dot_search" to "9594249b", "ic_dot_shade" to "74efcc45", "ic_dot_unset" to "6743f17f", "ic_dot_work" to "b4f17c02",
        "ic_role_browser" to "09e559e6", "ic_role_mail" to "a6bf97ab", "ic_role_map" to "045be30b", "ic_role_message" to "108ad42b",
        "ic_role_music" to "0c33a13f", "ic_role_phone" to "a8b30832", "ic_role_photo" to "c9b67ef2", "ic_settings" to "afab5e2b",
        "ic_sym_bolt" to "e2b57c59", "ic_sym_diamond" to "b8392351", "ic_sym_dot" to "c9b2daec", "ic_sym_drop" to "6357ea46",
        "ic_sym_heart" to "0067e1a9", "ic_sym_moon" to "43d4b0d3", "ic_sym_plus" to "af8c290a", "ic_sym_ring" to "fe86d7b0",
        "ic_sym_star" to "a4bbe8ce", "ic_sym_sun" to "861a45e7",
    )
    private val dir = File("src/main/res/drawable").takeIf { it.isDirectory } ?: File("app/src/main/res/drawable")

    @Test fun drawingsAreThoseThatWereMeasured() {
        assertEquals(sums, sums.mapValues { (n, _) ->
            val text = File(dir, "$n.xml").readText().replace(Regex("(?s)<!--.*?-->"), "").replace(Regex("\\s+"), " ").trim()
            MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(8)
        })
        assertEquals(sums.size, OwnArt.TABLE.size)
    }
}
