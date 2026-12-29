package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.R

/** The launcher's own condition symbols (original vector drawables, res/drawable/ic_wx_*). */
object WeatherSymbols {
    /** The symbols' own artwork colors that the refresh animation draws with (same as in ic_wx_rain / ic_wx_snow). */
    const val RAIN_DROP = 0xFF64B5F6.toInt() // theme-ok: artwork color of the rain symbol
    const val SNOW_FLAKE = 0xFFFFFFFF.toInt() // theme-ok: artwork color of the snow symbol

    fun drawable(c: WeatherCondition, isDay: Boolean): Int = when (c) {
        WeatherCondition.CLEAR -> if (isDay) R.drawable.ic_wx_clear_day else R.drawable.ic_wx_clear_night
        WeatherCondition.PARTLY_CLOUDY -> if (isDay) R.drawable.ic_wx_partly_day else R.drawable.ic_wx_partly_night
        WeatherCondition.CLOUDY, WeatherCondition.UNKNOWN -> R.drawable.ic_wx_cloudy
        WeatherCondition.FOG -> R.drawable.ic_wx_fog
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN -> R.drawable.ic_wx_rain
        WeatherCondition.SNOW -> R.drawable.ic_wx_snow
        WeatherCondition.THUNDER -> R.drawable.ic_wx_thunder
    }

    private val margins = HashMap<Int, FloatArray>()
    /** The empty share of a symbol's width before and after what it draws, read once from a small picture of it. */
    fun margins(c: android.content.Context, res: Int): FloatArray = margins.getOrPut(res) {
        val n = 96; val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
        val d = c.getDrawable(res) ?: return@getOrPut floatArrayOf(0f, 0f)
        d.setBounds(0, 0, n, n); d.draw(android.graphics.Canvas(b))
        val px = IntArray(n * n); b.getPixels(px, 0, n, 0, 0, n, n); b.recycle()
        val used = (0 until n).filter { x -> (0 until n).any { y -> (px[y * n + x] ushr 24) > 100 } }
        if (used.isEmpty()) floatArrayOf(0f, 0f) else floatArrayOf(used.first() / n.toFloat(), (n - 1 - used.last()) / n.toFloat())
    }
}
