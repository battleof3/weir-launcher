package dev.cleanroom.launcher.net

import android.content.Context
import dev.cleanroom.launcher.weather.WeatherEndpoints

/** Task 011 C4: release builds have no testing knobs: the real services, the real durations, no receiver. */
@Suppress("UNUSED_PARAMETER")
object DebugKnobs {
    fun hook(changed: () -> Unit, manual: () -> Unit) {}
    fun endpoints(): WeatherEndpoints = WeatherEndpoints.REAL
    fun refreshOverride() = 0L
    fun freshOverride() = 0L
    fun hideOverride() = 0L
    fun mediaGraceOverride() = 0L
    fun manualOverride() = 0L
    fun sourceDelay(section: Int) = 0L
    fun oldKeyboardPath() = false
    fun init(c: Context) {}
}
