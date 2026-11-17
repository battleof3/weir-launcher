package dev.cleanroom.launcher.weather

import android.content.Context
import dev.cleanroom.launcher.data.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Task 005 B: weather state, refresh schedule and storage. The display is always served from the stored response.
 * Refresh attempts happen only while Home is in front with the screen on, at most one per refresh interval (30 min floor),
 * plus one when weather is turned on and one when the place changes. Groundwork stub (lead); the weather worker implements it.
 */
class WeatherRepository(private val context: Context, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    private val _display = MutableStateFlow<WeatherDisplay?>(null)
    /** What the top area shows (null: nothing). */
    val display: StateFlow<WeatherDisplay?> = _display

    fun onSettings(s: Settings) { dev.cleanroom.launcher.net.NetGate.weatherOn = s.weatherOn }

    /** Home came to the front (screen on) / left it. */
    fun onHomeStarted() {}
    fun onHomeStopped() {}
}
