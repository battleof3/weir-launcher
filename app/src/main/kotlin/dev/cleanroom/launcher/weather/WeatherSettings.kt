package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.TempUnit
import dev.cleanroom.launcher.data.WeatherWhere
import dev.cleanroom.launcher.ui.SettingsRows

/** Task 005 B settings rows: show weather, weather location (place search / device location), units, credit. */
object WeatherSettings {
    fun render(rows: SettingsRows, s: Settings) {
        rows.switchRowChecked(R.string.weather_show, R.string.weather_show_note, s.weatherOn) { on -> turn(rows, on) }
        rows.row(R.string.weather_where, if (s.weatherWhere == WeatherWhere.DEVICE) R.string.weather_where_device else R.string.weather_where_place,
            if (s.weatherWhere == WeatherWhere.DEVICE) R.string.weather_where_device_note else null) {
            rows.choose(R.string.weather_where, listOf(R.string.weather_where_place, R.string.weather_where_device), s.weatherWhere.ordinal) { i ->
                if (i == WeatherWhere.PLACE.ordinal) rows.store.update { it.copy(weatherWhere = WeatherWhere.PLACE) }
                else if (WeatherLocation.granted(rows.activity)) rows.store.update { it.copy(weatherWhere = WeatherWhere.DEVICE) }
                else rows.requestPermission(WeatherLocation.PERMISSION) { ok -> // refused: stay on the place
                    if (ok) rows.store.update { it.copy(weatherWhere = WeatherWhere.DEVICE) }
                }
            }
        }
        if (s.weatherWhere == WeatherWhere.PLACE) {
            val name = s.weatherPlace?.name
            rows.row(R.string.weather_place, if (name == null) R.string.weather_place_none else null, valueText = name) {
                PlaceSearch.show(rows.activity) { p -> rows.store.update { it.copy(weatherPlace = p) }; rows.render() }
            }
        }
        rows.row(R.string.weather_unit, when (s.tempUnit) {
            TempUnit.AUTO -> R.string.weather_unit_auto; TempUnit.CELSIUS -> R.string.weather_unit_c; TempUnit.FAHRENHEIT -> R.string.weather_unit_f
        }, if (s.tempUnit == TempUnit.AUTO) R.string.weather_unit_note else null) {
            rows.choose(R.string.weather_unit, listOf(R.string.weather_unit_auto, R.string.weather_unit_c, R.string.weather_unit_f), s.tempUnit.ordinal) { i ->
                rows.store.update { it.copy(tempUnit = TempUnit.entries[i]) }
            }
        }
        rows.row(R.string.weather_credit_title, null, R.string.weather_credit_note) { }
        rows.row(R.string.weather_link_om, null, R.string.weather_link_note) { WeatherLinks.open(rows.activity, WeatherLinks.OPEN_METEO) }
        rows.row(R.string.weather_link_met, null, R.string.weather_link_note) { WeatherLinks.open(rows.activity, WeatherLinks.MET_NORWAY) }
        rows.row(R.string.weather_link_licence, null, R.string.weather_link_note) { WeatherLinks.open(rows.activity, WeatherLinks.LICENCE) }
    }

    /** The switch: off at once; on only when there is somewhere to ask about (a place, or the device location with permission). */
    private fun turn(rows: SettingsRows, on: Boolean): Boolean {
        val s = rows.store.current()
        if (!on) { rows.store.update { it.copy(weatherOn = false) }; return true }
        if (s.weatherWhere == WeatherWhere.DEVICE) {
            if (WeatherLocation.granted(rows.activity)) { rows.store.update { it.copy(weatherOn = true) }; return true }
            rows.requestPermission(WeatherLocation.PERMISSION) { ok ->
                if (ok) rows.store.update { it.copy(weatherOn = true) }
            }
            return false
        }
        if (s.weatherPlace != null) { rows.store.update { it.copy(weatherOn = true) }; return true }
        // No place yet: ask for one first; weather turns on only after it is chosen.
        PlaceSearch.show(rows.activity) { p -> rows.store.update { it.copy(weatherPlace = p, weatherOn = true) }; rows.render() }
        return false
    }
}
