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

/**
 * Task 005 B2: the device's coarse location for the weather. Read only while Home (or the settings screen) is in the foreground,
 * through the platform's LocationManager with the coarse permission only. The result is handed over on the main thread; the caller
 * rounds it before storing or sending it.
 */
object WeatherLocation {
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION
    private const val TIMEOUT_MS = 8_000L
    /** Providers a coarse-only app may use, best first ("fused" exists from API 31). */
    private val PROVIDERS = listOf(LocationManager.NETWORK_PROVIDER, "fused", LocationManager.PASSIVE_PROVIDER)

    fun granted(c: Context) = c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** [onResult] gets (lat, lon) unrounded, or null when no reading is available. Always called once, on the main thread. */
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
            return best?.let { it.latitude to it.longitude }
        }
        if (Build.VERSION.SDK_INT < 30) { main.post { onResult(last()) }; return }
        val live = names.firstOrNull { it != LocationManager.PASSIVE_PROVIDER && try { lm.isProviderEnabled(it) } catch (e: Exception) { false } }
        if (live == null) { main.post { onResult(last()) }; return }
        var done = false
        val signal = CancellationSignal()
        fun finish(l: Location?) {
            if (done) return
            done = true
            onResult(l?.let { it.latitude to it.longitude } ?: last())
        }
        try {
            lm.getCurrentLocation(live, signal, { r -> main.post(r) }) { l -> finish(l) }
            main.postDelayed({ if (!done) { signal.cancel(); finish(null) } }, TIMEOUT_MS)
        } catch (e: Exception) { finish(null) }
    }
}
