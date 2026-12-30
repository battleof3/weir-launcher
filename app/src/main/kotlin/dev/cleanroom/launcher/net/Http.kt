package dev.cleanroom.launcher.net

import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.DebugAids
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * The launcher's only way onto the network (task 005 B3). Plain HTTPS through the platform's own HttpURLConnection: no
 * third-party SDK, no cookies, no identifiers. Every request passes [NetGate] first, so with weather off nothing can leave.
 *
 * Release builds accept https only. Debug builds may also use http to the local stand-in (see DebugKnobs and
 * src/debug/res/xml/net_debug.xml, which permits cleartext to the emulator's host address only).
 */
object Http {
    class Response(val code: Int, val body: String, val headers: Map<String, String>)

    /** What a request is for; [NetGate] decides per purpose. */
    enum class Purpose { FORECAST, PLACE_SEARCH }

    const val TIMEOUT_MS = 10_000
    /** QA r18: a manual request gives up sooner: connecting and reading together take at most this long. */
    const val MANUAL_TIMEOUT_MS = 6_000

    /** The answers asked for are a few kilobytes; a huge one (also once unpacked) is refused. */
    const val MAX_BODY_BYTES = 1 shl 20

    fun readLimited(s: java.io.InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = s.read(buf); if (n < 0) break
            if (out.size() + n > max) throw IOException("answer too large")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    @Throws(IOException::class)
    fun get(purpose: Purpose, url: String, headers: Map<String, String> = emptyMap(), connectMs: Int = TIMEOUT_MS, readMs: Int = TIMEOUT_MS): Response {
        if (!NetGate.allows(purpose)) throw IOException("network not allowed for $purpose")
        val u = URL(url)
        if (u.protocol != "https" && !DebugAids.cleartext(u.protocol)) throw IOException("https only")
        DebugAids.request(purpose, url)
        val c = u.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = connectMs; c.readTimeout = readMs
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.setRequestProperty("User-Agent", Identity.USER_AGENT)
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("Accept-Encoding", "gzip")
            // A kept connection that has closed meanwhile makes the platform send the request twice without saying so (029); forecasts are far apart anyway.
            if (purpose == Purpose.FORECAST) c.setRequestProperty("Connection", "close")
            for ((k, v) in headers) c.setRequestProperty(k, v)
            val code = c.responseCode
            val stream = (if (code >= 400) c.errorStream else c.inputStream)
            val raw = stream?.let { if (c.contentEncoding.equals("gzip", true)) GZIPInputStream(it) else it }
            val body = raw?.use { readLimited(it, MAX_BODY_BYTES).toString(Charsets.UTF_8) } ?: ""
            val h = HashMap<String, String>()
            for ((k, v) in c.headerFields) if (k != null && !v.isNullOrEmpty()) h[k.lowercase()] = v[0]
            return Response(code, body, h)
        } finally { c.disconnect() }
    }
}

/**
 * The identification the services ask for (MET Norway's terms require a User-Agent naming the application and a way to
 * contact its makers; Open-Meteo gets the same). It names the app and the project, never the user or the device.
 */
object Identity {
    const val PLACEHOLDER_URL = "https://example.org/weir"
    val USER_AGENT = "Weir/${BuildConfig.VERSION_NAME} (open-source launcher; ${BuildConfig.PROJECT_URL})"

    /**
     * Answer 008 §1: MET Norway forbids made-up identification, so while the project address is still the placeholder the real
     * MET Norway service is never contacted (the fallback counts as failed). Only a stand-in in a debug build may be used then.
     */
    fun fallbackAllowed(projectUrl: String, debugBuild: Boolean, usingStandIn: Boolean): Boolean =
        projectUrl != PLACEHOLDER_URL || (debugBuild && usingStandIn)
}

/**
 * Task 005 B3 "When weather is off, the launcher makes no network requests". The weather code sets [weatherOn] from the
 * setting. The one search before that is part of turning weather on: the switch asks for a place first, and [turningOn] is set
 * while that question is on screen (QA r28 p2 F1: the place's own row searched with weather off).
 */
object NetGate {
    @Volatile var weatherOn = false
    @Volatile var turningOn = false
    fun allows(p: Http.Purpose) = !DebugAids.netOff && when (p) {
        Http.Purpose.FORECAST -> weatherOn
        Http.Purpose.PLACE_SEARCH -> weatherOn || turningOn
    }
}
