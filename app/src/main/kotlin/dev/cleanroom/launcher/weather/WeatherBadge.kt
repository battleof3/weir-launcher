package dev.cleanroom.launcher.weather

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.cleanroom.launcher.ui.sdp
import dev.cleanroom.launcher.ui.sdpi

/**
 * Task 005 B1: temperature and condition symbol next to the clock. [bind] with null hides it.
 * Groundwork version (lead); the weather worker owns this file.
 */
class WeatherBadge(context: Context) : LinearLayout(context) {
    private val icon = ImageView(context)
    private val temp = TextView(context).apply {
        setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 22f * dev.cleanroom.launcher.ui.UiScale.factor
        includeFontPadding = false; maxLines = 1
        setShadowLayer(sdp(6f), 0f, sdp(1f), 0xE6000000.toInt())
        textDirection = View.TEXT_DIRECTION_LOCALE
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val s = sdpi(28f)
        addView(icon, LayoutParams(s, s).apply { marginEnd = sdpi(6f) })
        addView(temp, LayoutParams(-2, -2))
        visibility = GONE
        isClickable = true; isFocusable = true
    }

    fun bind(d: WeatherDisplay?) {
        if (d == null) { visibility = GONE; return }
        visibility = VISIBLE
        temp.text = d.text
        icon.setImageResource(WeatherSymbols.drawable(d.condition, d.isDay))
        alpha = if (d.faded) FADED_ALPHA else 1f
        contentDescription = d.description
    }

    companion object { const val FADED_ALPHA = 0.45f }
}
