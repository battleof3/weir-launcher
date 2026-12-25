package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.data.validPlace
import dev.cleanroom.launcher.net.Http
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.clipped
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale

/** Base URLs of the three services. Release builds always use [REAL]; debug builds may use the stand-in (DebugKnobs). */
data class WeatherEndpoints(val openMeteo: String, val openMeteoGeo: String, val metNo: String) {
    companion object {
        val REAL = WeatherEndpoints(
            openMeteo = "https://api.open-meteo.com",
            openMeteoGeo = "https://geocoding-api.open-meteo.com",
            metNo = "https://api.met.no",
        )
        /** The local stand-in (tools/weather-standin.py): one server, one path prefix per service. */
        fun standIn(base: String) = WeatherEndpoints("$base/openmeteo", "$base/openmeteo-geo", "$base/metno")
    }
}

/** Coordinates as sent: plain decimal, at most [decimals] places, dot separator whatever the locale. */
internal fun coord(v: Double, decimals: Int): String =
    java.math.BigDecimal(v).setScale(decimals, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** A temperature the earth could have, in °C: anything else in an answer or a stored reading is nonsense (011 B4). */
fun validTemp(t: Double) = t in -100.0..70.0

/** Task 005 B2: device coordinates are rounded to one decimal (about 10 km) before any request. */
fun roundForPrivacy(v: Double): Double = Math.round(v * 10.0) / 10.0

/** Open-Meteo: forecast (primary source) and geocoding (place search). Only the parameters each request needs. */
class OpenMeteo(private val ep: () -> WeatherEndpoints) {

    /** [daily]: also today's high and low (task 008 B, only while the Glance clock layout is chosen). */
    fun forecastUrl(lat: Double, lon: Double, daily: Boolean = false) =
        "${ep().openMeteo}/v1/forecast?latitude=${coord(lat, 4)}&longitude=${coord(lon, 4)}&current=temperature_2m,weather_code,is_day" +
            (if (daily) "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto" else "")

    @Throws(IOException::class)
    fun forecast(lat: Double, lon: Double, now: Long, manual: Boolean = false, daily: Boolean = false): WeatherObs? {
        val r = if (manual) Http.get(Http.Purpose.FORECAST, forecastUrl(lat, lon, daily), connectMs = Http.MANUAL_TIMEOUT_MS / 3, readMs = Http.MANUAL_TIMEOUT_MS * 2 / 3)
            else Http.get(Http.Purpose.FORECAST, forecastUrl(lat, lon, daily))
        if (r.code != 200) throw IOException("open-meteo ${r.code}")
        return parseForecast(r.body, now)
    }

    fun searchUrl(text: String, lang: String) =
        "${ep().openMeteoGeo}/v1/search?name=${URLEncoder.encode(text, "UTF-8")}&count=$SEARCH_COUNT&language=$lang&format=json"

    @Throws(IOException::class)
    fun search(text: String, locale: Locale): List<PlaceMatch> {
        val r = Http.get(Http.Purpose.PLACE_SEARCH, searchUrl(text, locale.language.ifEmpty { "en" }))
        if (r.code != 200) throw IOException("geocoding ${r.code}")
        return parseSearch(r.body)
    }

    companion object {
        const val SEARCH_COUNT = 8

        /** `{"current":{"temperature_2m":12.3,"weather_code":61,"is_day":1,...}}`; null when the data are missing. */
        fun parseForecast(body: String, now: Long): WeatherObs? = try {
            val c = JSONObject(body).optJSONObject("current")
            if (c == null || !c.has("temperature_2m") || c.isNull("temperature_2m")) null
            else {
                // Task 008 B: {"daily":{"temperature_2m_max":[14.1],"temperature_2m_min":[5.2]}} when asked for.
                val d = JSONObject(body).optJSONObject("daily")
                fun first(k: String) = d?.optJSONArray(k)?.takeIf { it.length() > 0 && !it.isNull(0) }?.optDouble(0)?.takeIf(::validTemp)
                val temp = c.getDouble("temperature_2m")
                if (!validTemp(temp)) null else WeatherObs(
                    tempC = temp,
                    condition = WeatherCondition.fromWmo(c.optInt("weather_code", -1)),
                    isDay = c.optInt("is_day", 1) == 1,
                    fetchedAt = now,
                    source = WeatherSource.OPEN_METEO,
                    hiC = first("temperature_2m_max"), loC = first("temperature_2m_min"),
                )
            }
        } catch (e: Exception) { null } catch (e: StackOverflowError) { null } // the JSON reader recurses: nonsense nested deep

        /** `{"results":[{"name":..,"latitude":..,"longitude":..,"admin1":..,"country":..}]}`; no "results" = no match. */
        fun parseSearch(body: String): List<PlaceMatch> = try {
            val a = JSONObject(body).optJSONArray("results")
            if (a == null) emptyList() else (0 until minOf(a.length(), SEARCH_COUNT)).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val lat = o.optDouble("latitude"); val lon = o.optDouble("longitude")
                if (!validPlace(lat, lon)) return@mapNotNull null
                val detail = listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.joinToString(", ")
                PlaceMatch(o.optString("name").clipped(Clip.LABEL), detail.clipped(Clip.LABEL), lat, lon)
            }
        } catch (e: Exception) { emptyList() } catch (e: StackOverflowError) { emptyList() }
    }
}

/**
 * MET Norway Locationforecast 2.0 "compact" (fallback source). Its terms: identify with a User-Agent (Identity), at most
 * four decimals in coordinates, honour Expires (no request before it) and send If-Modified-Since with the stored
 * Last-Modified. [Cache] is kept by the caller and persisted with the weather data.
 */
class MetNo(private val ep: () -> WeatherEndpoints) {
    data class Cache(val lat: String, val lon: String, val expires: Long, val lastModified: String, val obs: WeatherObs?)
    class Result(val obs: WeatherObs?, val cache: Cache)

    fun url(lat: Double, lon: Double) = "${ep().metNo}/weatherapi/locationforecast/2.0/compact?lat=${coord(lat, 4)}&lon=${coord(lon, 4)}"

    /**
     * Returns the cached observation (re-stamped with [now]) without a request while the cache for these coordinates has
     * not expired; otherwise asks with If-Modified-Since. Throws on failure.
     */
    @Throws(IOException::class)
    fun forecast(lat: Double, lon: Double, now: Long, cache: Cache?): Result {
        val la = coord(lat, 4); val lo = coord(lon, 4)
        val same = cache != null && cache.lat == la && cache.lon == lo
        // An expiry far ahead (a damaged record, a clock set back) is not honoured: it would stop all requests.
        if (same && cache!!.obs != null && now < cache.expires && cache.expires - now <= MAX_EXPIRES_MS) return Result(cache.obs!!.copy(fetchedAt = now), cache)
        val h = if (same && cache!!.lastModified.isNotEmpty()) mapOf("If-Modified-Since" to cache.lastModified) else emptyMap()
        val r = Http.get(Http.Purpose.FORECAST, url(lat, lon), h)
        val expires = parseHttpDate(r.headers["expires"]) ?: (now + 30 * 60_000L)
        return when (r.code) {
            304 -> if (same && cache!!.obs != null) Result(cache.obs!!.copy(fetchedAt = now), cache.copy(expires = expires))
                else throw IOException("met.no 304 without cache")
            200 -> {
                val obs = parse(r.body, now) ?: throw IOException("met.no no data")
                Result(obs, Cache(la, lo, expires, r.headers["last-modified"] ?: "", obs))
            }
            else -> throw IOException("met.no ${r.code}")
        }
    }

    companion object {
        const val MAX_EXPIRES_MS = 24 * 60 * 60_000L

        /** properties.timeseries[0]: data.instant.details.air_temperature and next_1_hours (or next_6_hours) summary.symbol_code. */
        fun parse(body: String, now: Long): WeatherObs? = try {
            val ts = JSONObject(body).getJSONObject("properties").getJSONArray("timeseries")
            if (ts.length() == 0) null else {
                val d = ts.getJSONObject(0).getJSONObject("data")
                val t = d.getJSONObject("instant").getJSONObject("details").getDouble("air_temperature")
                val sym = (d.optJSONObject("next_1_hours") ?: d.optJSONObject("next_6_hours"))
                    ?.optJSONObject("summary")?.optString("symbol_code").orEmpty()
                if (!validTemp(t)) null else WeatherObs(t, WeatherCondition.fromMetSymbol(sym), !sym.endsWith("_night"), now, WeatherSource.MET_NORWAY)
            }
        } catch (e: Exception) { null } catch (e: StackOverflowError) { null }

        fun parseHttpDate(s: String?): Long? = try {
            if (s == null) null else java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).parse(s)?.time
        } catch (e: Exception) { null }
    }
}
