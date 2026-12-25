package dev.cleanroom.launcher.icons

import dev.cleanroom.launcher.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Task 010 D2/D5: hosts, the listing and the weekly check. */
class ReleaseRulesTest {
    /** Task 011 B4: a listing that is empty, cut off, of the wrong kind or nested endlessly is no listing, or one without files. */
    @Test fun brokenListings() {
        for (b in listOf("", "{", "[]", "<html>", "{\"tag_name\":5,", "[".repeat(200_000), "{\"a\":" + "[".repeat(200_000)))
            assertNull(ReleaseRules.parse(b, listOf("normal"), null))
        assertTrue(ReleaseRules.parse("{\"tag_name\":\"1.0\",\"assets\":[1,null,{\"name\":7,\"size\":\"x\"}]}", listOf("normal"), null)!!.assets.isEmpty())
    }

    @Test fun onlyGithubHostsOverHttps() {
        assertTrue(ReleaseRules.allowed("https://api.github.com/repos/Arcticons-Team/Arcticons/releases/latest", null))
        assertTrue(ReleaseRules.allowed("https://github.com/Arcticons-Team/Arcticons/releases/download/1/a.apk", null))
        assertTrue(ReleaseRules.allowed("https://release-assets.githubusercontent.com/x", null))
        assertTrue(ReleaseRules.allowed("https://objects.githubusercontent.com/x", null))
        assertFalse(ReleaseRules.allowed("http://github.com/x", null))
        assertFalse(ReleaseRules.allowed("https://githubusercontent.com.evil.org/x", null))
        assertFalse(ReleaseRules.allowed("https://evilgithub.com/x", null))
        assertFalse(ReleaseRules.allowed("https://githubusercontent.com/x", null))
        assertFalse(ReleaseRules.allowed("https://github.com:8443/x", null))
        assertFalse(ReleaseRules.allowed("https://user@github.com/x", null))
        assertFalse(ReleaseRules.allowed("ftp://github.com/x", null))
    }

    /** F2, debug builds only: release builds have no stand-in (task 011 C4). */
    @Test fun theStandInHasItsOwnHostAndPortOnly() {
        assumeTrue(BuildConfig.DEBUG)
        val s = "http://127.0.0.1:8766"
        assertTrue(ReleaseRules.allowed("http://127.0.0.1:8766/files/a.apk", s))
        assertFalse(ReleaseRules.allowed("http://127.0.0.1:8765/files/a.apk", s))
        assertFalse(ReleaseRules.allowed("https://github.com/x", s))
        assertEquals("http://127.0.0.1:8766/repos/Arcticons-Team/Arcticons/releases/latest", ReleaseRules.listingUrl(s))
        assertEquals("https://api.github.com/repos/Arcticons-Team/Arcticons/releases/latest", ReleaseRules.listingUrl(null))
    }

    private val hex = "a".repeat(64)
    private fun asset(name: String, digest: String? = "sha256:$hex", size: Long = 100, url: String = "https://github.com/d/$name") =
        """{"name":"$name","size":$size,"browser_download_url":"$url"${if (digest != null) ",\"digest\":\"$digest\"" else ""}}"""

    @Test fun listingKeepsOnlyKnownAssetsWithADigest() {
        val json = """{"tag_name":"15.4.7","assets":[${asset("Arcticons-15.4.7-normal-release.apk")},
            ${asset("Arcticons-15.4.7-black-release.apk", digest = null)},
            ${asset("Arcticons-15.4.7-you-release.apk", digest = "md5:abc")},
            ${asset("Arcticons-15.4.7-dayNight-release.apk", url = "https://example.org/x.apk")},
            ${asset("Arcticons-15.4.7-source.zip")}, ${asset("Arcticons-15.4.6-normal-release.apk")}]}"""
        val l = ReleaseRules.parse(json, listOf("normal", "black", "you", "dayNight"), null)!!
        assertEquals("15.4.7", l.version)
        assertEquals(setOf("normal"), l.assets.keys)
        assertEquals(hex, l.assets["normal"]!!.sha256)
        assertNull(ReleaseRules.parse("not json", listOf("normal"), null))
        assertNull(ReleaseRules.parse("""{"message":"API rate limit exceeded"}""", listOf("normal"), null))
    }

    @Test fun versions() {
        assertTrue(ReleaseRules.isNewer("15.4.10", "15.4.7"))
        assertTrue(ReleaseRules.isNewer("15.0.1", "15.0.0"))
        assertTrue(ReleaseRules.isNewer("16", "15.9.9"))
        assertTrue(ReleaseRules.isNewer("15.0.0.1", "15"))
        // The same version, also when it is written with fewer parts or leading zeros, and an older one: no offer.
        assertFalse(ReleaseRules.isNewer("16.0.0", "16.0.0"))
        assertFalse(ReleaseRules.isNewer("15.0", "15.0.0"))
        assertFalse(ReleaseRules.isNewer("15.0.0", "15"))
        assertFalse(ReleaseRules.isNewer("15.04", "15.4"))
        assertFalse(ReleaseRules.isNewer("15.0.0", "15.0.1"))
        // Anything but numbers and dots, on either side: no offer (answer 011 §7).
        for ((r, i) in listOf("v16.0.0" to "15.0.0", "16.0.0" to "15.0.0-beta", "16.0.0" to "", "16.0.0-rc1" to "15", "16..0" to "15", "16." to "15"))
            assertFalse("$r over $i", ReleaseRules.isNewer(r, i))
        assertFalse(ReleaseRules.isNewer("16.0.0", null))
    }

    @Test fun weeklyCheck() {
        val w = ReleaseRules.WEEK_MS
        assertTrue(ReleaseRules.weeklyCheckDue(true, true, metered = false, connected = true, now = 10 * w, last = 9 * w, intervalMs = w))
        assertFalse(ReleaseRules.weeklyCheckDue(true, true, metered = false, connected = true, now = 10 * w - 1, last = 9 * w, intervalMs = w))
        assertFalse(ReleaseRules.weeklyCheckDue(true, true, metered = true, connected = true, now = 10 * w, last = 0, intervalMs = w))
        assertFalse(ReleaseRules.weeklyCheckDue(true, anyUpdatable = false, metered = false, connected = true, now = 10 * w, last = 0, intervalMs = w))
        assertFalse(ReleaseRules.weeklyCheckDue(enabled = false, anyUpdatable = true, metered = false, connected = true, now = 10 * w, last = 0, intervalMs = w))
        assertFalse(ReleaseRules.weeklyCheckDue(true, true, metered = false, connected = false, now = 10 * w, last = 0, intervalMs = w))
    }

    @Test fun contentRanges() {
        assertEquals(100L to 200L, ReleaseRules.contentRange("bytes 100-199/200"))
        assertEquals(0L to -1L, ReleaseRules.contentRange("bytes 0-9/*"))
        assertNull(ReleaseRules.contentRange(null)); assertNull(ReleaseRules.contentRange("bytes */200")); assertNull(ReleaseRules.contentRange("items 1-2/3"))
    }

    @Test fun theStandInIsOnTheLocalHostOnly() {
        assumeTrue(BuildConfig.DEBUG)
        assertFalse(ReleaseRules.allowed("http://example.org:8766/x", "http://example.org:8766"))
        assertTrue(ReleaseRules.allowed("http://localhost:8766/x", "http://localhost:8766"))
    }

    @Test fun versionsThatAreNotPlainNamesAreRefused() {
        for (v in listOf("../x", "a/b", "", " ", "1 2", ".hidden", "x".repeat(41)))
            assertNull(v, ReleaseRules.parse("""{"tag_name":"$v","assets":[]}""", listOf("normal"), null))
    }

    @Test fun storageMargin() { assertEquals(3 * 20L * 1024 * 1024 + ReleaseRules.MARGIN_BYTES, ReleaseRules.spaceNeeded(20L * 1024 * 1024)) }
}
