package dev.cleanroom.launcher.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import dev.cleanroom.launcher.data.validPlace

/**
 * Task 005 B2: the device's coarse location for the weather. Read only while Home (or the settings screen) is in the foreground,
 * through the platform's LocationManager with the coarse permission only. The result is handed over on the main thread; the caller
 * rounds it before storing or sending it.
 */
object WeatherLocation {
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION
    private const val TIMEOUT_MS = 8_000L
    /** Providers a coarse-only app may use, best first ("fused" exists from API 31 where Play services provide it). */
    private val PROVIDERS = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)

    /** An impossible reading is none (it would be rounded into a real place). */
    private fun place(l: Location) = (l.latitude to l.longitude).takeIf { validPlace(it.first, it.second) }

    fun granted(c: Context) = c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** [onResult] gets (lat, lon) unrounded, or null when no reading is available. Always called once, on the main thread. */
    @android.annotation.SuppressLint("MissingPermission") // checked with granted() above; every call is also inside try/catch
    fun read(c: Context, onResult: (Pair<Double, Double>?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        if (!granted(c)) { main.post { onResult(null) }; return }
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val names = PROVIDERS.filter { n -> try { lm.allProviders.contains(n) } catch (e: Exception) { false } }
        fun last(): Pair<Double, Double>? {
            var best: Location? = null
            for (n in names) try {
                val l = lm.getLastKnownLocation(n) ?: continue
                if (best == null || l.time > best.time) best = l
            } catch (e: SecurityException) { } catch (e: Exception) { }
            return best?.let { place(it) }
        }
        if (Build.VERSION.SDK_INT < 30) { main.post { onResult(last()) }; return }
        val live = names.filter { it != LocationManager.PASSIVE_PROVIDER && try { lm.isProviderEnabled(it) } catch (e: Exception) { false } }
        if (live.isEmpty()) { main.post { onResult(last()) }; return }
        var done = false
        val signal = CancellationSignal()
        fun finish(l: Location?) {
            if (done) return
            done = true
            onResult(l?.let { place(it) } ?: last())
        }
        // Providers are tried in turn: one that has no fix right now answers null and the next one is asked.
        fun ask(i: Int) {
            if (done) return
            if (i >= live.size) { finish(null); return }
            try {
                lm.getCurrentLocation(live[i], signal, { r -> main.post(r) }) { l -> if (l != null) finish(l) else ask(i + 1) }
            } catch (e: Exception) { ask(i + 1) }
        }
        ask(0)
        main.postDelayed({ if (!done) { signal.cancel(); finish(null) } }, TIMEOUT_MS)
    }
}
