package dev.cleanroom.launcher.weather

/** Task 005 B1: the simple condition symbols the launcher draws (its own vector drawables, see WeatherSymbols). */
enum class WeatherCondition { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, THUNDER, UNKNOWN;

    companion object {
        /** WMO weather interpretation codes, as Open-Meteo's `weather_code` reports them. */
        fun fromWmo(code: Int): WeatherCondition = when (code) {
            0 -> CLEAR
            1, 2 -> PARTLY_CLOUDY
            3 -> CLOUDY
            45, 48 -> FOG
            51, 53, 55, 56, 57 -> DRIZZLE
            61, 63, 65, 66, 67, 80, 81, 82 -> RAIN
            71, 73, 75, 77, 85, 86 -> SNOW
            95, 96, 99 -> THUNDER
            else -> UNKNOWN
        }

        /** MET Norway symbol codes ("partlycloudy_day", "lightrainshowers_night", "heavysnowandthunder", ...). */
        fun fromMetSymbol(symbol: String): WeatherCondition {
            val s = symbol.substringBefore('_')
            return when {
                s.contains("thunder") -> THUNDER
                s.contains("snow") || s.contains("sleet") -> SNOW
                s.contains("drizzle") -> DRIZZLE
                s.contains("rain") -> RAIN
                s == "fog" -> FOG
                s == "cloudy" -> CLOUDY
                s == "partlycloudy" || s == "fair" -> PARTLY_CLOUDY
                s == "clearsky" -> CLEAR
                else -> UNKNOWN
            }
        }
    }
}

enum class WeatherSource { OPEN_METEO, MET_NORWAY }

/** One stored observation. Temperatures are always kept in Celsius; the unit is applied when shown (no request on a unit change). */
data class WeatherObs(
    val tempC: Double,
    val condition: WeatherCondition,
    val isDay: Boolean,
    /** When the launcher received it (wall clock millis). Drives the faded and hidden states. */
    val fetchedAt: Long,
    val source: WeatherSource,
    /** Task 008 B: today's high and low in °C (Open-Meteo's daily values, asked only for the Glance layout); null = not given. */
    val hiC: Double? = null,
    val loC: Double? = null,
)

/** What the top area shows: already formatted for the current unit and locale. */
data class WeatherDisplay(
    val text: String,
    val condition: WeatherCondition,
    val isDay: Boolean,
    /** Data older than the fresh period: shown in a faded style (task 005 B1). */
    val faded: Boolean,
    /** Spoken description for screen readers ("12 degrees, rain"). */
    val description: String,
    /** Task 008 B: today's high and low ("High 12° · Low 4°") where the source gives them (Glance asks for them); else null. */
    val hiLo: String? = null,
    /** Task 029 D3: a dash is drawn in the place of [text], and the neutral symbol: there is no value, or a very old one. */
    val dash: Boolean = false,
)

/** A geocoding match for the place search (task 005 B2). */
data class PlaceMatch(val name: String, val detail: String, val lat: Double, val lon: Double)

/** Task 006 A: how a manual refresh ended. */
enum class ManualOutcome {
    /** New data arrived (they are already in [WeatherRepository.display]). */
    NEW,
    /** Within the 5-minute limit (or nothing to fetch): no request; the stored value stays as it is. */
    LIMITED,
    /** No connection or a failed fetch: the stored value stays; Home shows a brief non-blocking sign. */
    FAILED,
}

/** Task 006 A: events of a manual refresh, for the weather on Home (automatic refreshes emit none). */
sealed class ManualEvent {
    /** A request went out: a quiet "working" sign is allowed. */
    object Started : ManualEvent()
    /** Done: play the condition's animation (the outcome says whether to show the "did not succeed" sign as well). */
    data class Finished(val outcome: ManualOutcome) : ManualEvent()
}
