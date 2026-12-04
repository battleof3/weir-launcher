package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.R

/** The launcher's own condition symbols (original vector drawables, res/drawable/ic_wx_*). */
object WeatherSymbols {
    /** The symbols' own artwork colours that the refresh animation draws with (same as in ic_wx_rain / ic_wx_snow). */
    const val RAIN_DROP = 0xFF64B5F6.toInt() // theme-ok: artwork colour of the rain symbol
    const val SNOW_FLAKE = 0xFFFFFFFF.toInt() // theme-ok: artwork colour of the snow symbol

    fun drawable(c: WeatherCondition, isDay: Boolean): Int = when (c) {
        WeatherCondition.CLEAR -> if (isDay) R.drawable.ic_wx_clear_day else R.drawable.ic_wx_clear_night
        WeatherCondition.PARTLY_CLOUDY -> if (isDay) R.drawable.ic_wx_partly_day else R.drawable.ic_wx_partly_night
        WeatherCondition.CLOUDY, WeatherCondition.UNKNOWN -> R.drawable.ic_wx_cloudy
        WeatherCondition.FOG -> R.drawable.ic_wx_fog
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN -> R.drawable.ic_wx_rain
        WeatherCondition.SNOW -> R.drawable.ic_wx_snow
        WeatherCondition.THUNDER -> R.drawable.ic_wx_thunder
    }
}
