package dev.cleanroom.launcher.icons

import org.json.JSONObject
import java.net.URL

/** Task 010 D2: the pure rules of the release listing, unit tested (src/testInstaller). */
object ReleaseRules {
    const val GITHUB_LISTING = "https://api.github.com/repos/Arcticons-Team/Arcticons/releases/latest"
    const val LISTING_PATH = "/repos/Arcticons-Team/Arcticons/releases/latest"

    /** The listing's address: GitHub, or (debug builds) the stand-in's base address. */
    fun listingUrl(standIn: String?): String = if (standIn == null) GITHUB_LISTING else standIn.trimEnd('/') + LISTING_PATH

    /**
     * D2: requests and redirects go only to github.com, api.github.com and GitHub's file hosts under githubusercontent.com,
     * over HTTPS. A debug build pointed at the stand-in (F2) may use plain HTTP to the stand-in's own host and port only.
     */
    fun allowed(url: String, standIn: String?): Boolean {
        val u = try { URL(url) } catch (e: Exception) { return false }
        if (u.userInfo != null) return false
        if (standIn != null) {
            val s = try { URL(standIn) } catch (e: Exception) { return false }
            if (s.host != "127.0.0.1" && s.host != "localhost" && s.host != "10.0.2.2") return false // F2: the local host only
            return (u.protocol == "http" || u.protocol == "https") && u.host == s.host && port(u) == port(s)
        }
        if (u.protocol != "https" || (u.port != -1 && u.port != 443)) return false
        val h = u.host.lowercase()
        return h == "github.com" || h == "api.github.com" || (h.endsWith(".githubusercontent.com") && h.length > ".githubusercontent.com".length)
    }

    private fun port(u: URL) = if (u.port != -1) u.port else u.defaultPort

    /** `Arcticons-<version>-<key>-release.apk` for the four keys of A2; any other name is ignored. */
    fun assetName(version: String, key: String) = "Arcticons-$version-$key-release.apk"

    private val VERSION = Regex("^[0-9A-Za-z][0-9A-Za-z._+-]{0,39}$")
    private val HEX64 = Regex("^[0-9a-f]{64}$")

    /**
     * Reads `tag_name` and `assets[]`. Keeps only assets named for one of [keys] at this version, with a positive size, an
     * allowed download address and a `sha256:` digest (D3 item 2: an asset without a digest is not offered).
     */
    fun parse(json: String, keys: List<String>, standIn: String?): Listing? {
        val o = try { JSONObject(json) } catch (e: Exception) { return null } catch (e: StackOverflowError) { return null } // nonsense nested deep
        val version = o.optString("tag_name", "").trim()
        if (!VERSION.matches(version)) return null // it becomes part of a file name
        val arr = o.optJSONArray("assets") ?: return Listing(version, emptyMap())
        val out = LinkedHashMap<String, ReleaseAsset>()
        for (i in 0 until arr.length()) {
            val a = arr.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            val key = keys.firstOrNull { assetName(version, it) == name } ?: continue
            val size = a.optLong("size", -1)
            val url = a.optString("browser_download_url", "")
            val digest = a.optString("digest", "").lowercase()
            if (size <= 0 || !allowed(url, standIn) || !digest.startsWith("sha256:")) continue
            val hex = digest.removePrefix("sha256:")
            if (!HEX64.matches(hex)) continue
            if (key !in out) out[key] = ReleaseAsset(key, name, size, url, hex)
        }
        return Listing(version, out)
    }

    /** `bytes 100-199/200` -> first byte and total (-1 when the server does not say); null when malformed. */
    fun contentRange(h: String?): Pair<Long, Long>? {
        val m = Regex("^bytes (\\d+)-(\\d+)/(\\d+|\\*)$").find(h?.trim() ?: return null) ?: return null
        return (m.groupValues[1].toLongOrNull() ?: return null) to (if (m.groupValues[3] == "*") -1L else m.groupValues[3].toLongOrNull() ?: return null)
    }

    private val NUMBERS = Regex("^[0-9]+(\\.[0-9]+)*$")

    /**
     * Answer 011 §7: whether [release] is strictly newer than the [installed] versionName. Both are split on dots and compared as
     * numbers, left to right, a missing part counting as 0. If either is not made only of numbers and dots, there is no update.
     */
    fun isNewer(release: String, installed: String?): Boolean {
        if (installed == null || !NUMBERS.matches(release) || !NUMBERS.matches(installed)) return false
        val a = release.split('.').map { java.math.BigInteger(it) }; val b = installed.split('.').map { java.math.BigInteger(it) }
        for (i in 0 until maxOf(a.size, b.size)) {
            val c = (a.getOrNull(i) ?: java.math.BigInteger.ZERO).compareTo(b.getOrNull(i) ?: java.math.BigInteger.ZERO)
            if (c != 0) return c > 0
        }
        return false
    }

    /** D4: free storage needed for a download of [size] bytes: the file, the installer's copy and the installed app, plus a margin. */
    fun spaceNeeded(size: Long): Long = size * 3 + MARGIN_BYTES
    const val MARGIN_BYTES = 50L * 1024 * 1024

    /** D5: the weekly check runs only when every condition holds. */
    fun weeklyCheckDue(enabled: Boolean, anyUpdatable: Boolean, metered: Boolean, connected: Boolean, now: Long, last: Long, intervalMs: Long): Boolean =
        enabled && anyUpdatable && connected && !metered && (last == 0L || now - last >= intervalMs || now < last)

    const val WEEK_MS = 7L * 24 * 60 * 60 * 1000
}
