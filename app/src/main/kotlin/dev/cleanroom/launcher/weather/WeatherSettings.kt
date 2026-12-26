package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.TempUnit
import dev.cleanroom.launcher.data.WeatherWhere
import dev.cleanroom.launcher.settings.SectionBuilder
import dev.cleanroom.launcher.settings.SettingsContext

/** Task 005 B settings rows: show weather, weather location (place search / device location), units, credit. Task 007: described as items of the Clock, weather and agenda category. */
object WeatherSettings {
    /** The place search was opened by the weather switch: choosing a place turns the weather on. */
    private var turnOn = false

    fun build(b: SectionBuilder, ctx: SettingsContext) {
        val s = ctx.settings
        b.toggle("weather_show", ctx.str(R.string.weather_show), ctx.str(R.string.weather_show_note), s.weatherOn,
            keywords = listOf("forecast", "temperature")) { on -> turn(ctx, on) }
        b.choice("weather_where", ctx.str(R.string.weather_where),
            if (s.weatherWhere == WeatherWhere.DEVICE) ctx.str(R.string.weather_where_device_note) else null,
            listOf(ctx.str(R.string.weather_where_place), ctx.str(R.string.weather_where_device)), s.weatherWhere.ordinal,
            keywords = listOf("location")) { i ->
            if (i == WeatherWhere.PLACE.ordinal) ctx.store.update { it.copy(weatherWhere = WeatherWhere.PLACE) }
            else if (WeatherLocation.granted(ctx.activity)) ctx.store.update { it.copy(weatherWhere = WeatherWhere.DEVICE) }
            else ctx.requestPermission(WeatherLocation.PERMISSION) { ok -> // refused: stay on the place
                if (ok) ctx.store.update { it.copy(weatherWhere = WeatherWhere.DEVICE) }
            }
        }
        if (s.weatherWhere == WeatherWhere.PLACE) {
            val name = s.weatherPlace?.name
            b.panel("weather_place", ctx.str(R.string.weather_place), name ?: ctx.str(R.string.weather_place_none), null, keywords = listOf("city", "town"),
                ready = { turnOn = false; true }) { scope ->
                PlaceSearch.panel(scope) { p -> val on = turnOn; turnOn = false; ctx.store.update { it.copy(weatherPlace = p, weatherOn = it.weatherOn || on) }; ctx.render() }
            }
        }
        b.choice("weather_unit", ctx.str(R.string.weather_unit), if (s.tempUnit == TempUnit.AUTO) ctx.str(R.string.weather_unit_note) else null,
            listOf(ctx.str(R.string.weather_unit_auto), ctx.str(R.string.weather_unit_c), ctx.str(R.string.weather_unit_f)), s.tempUnit.ordinal,
            keywords = listOf("celsius", "fahrenheit")) { i -> ctx.store.update { it.copy(tempUnit = TempUnit.entries[i]) } }
        b.info("weather_credit", ctx.str(R.string.weather_credit_title), ctx.str(R.string.weather_credit_note))
        val none = { ctx.message(R.string.weather_link_none) }
        b.action("weather_link_om", ctx.str(R.string.weather_link_om), null, ctx.str(R.string.weather_link_note), link = true) { WeatherLinks.open(ctx.activity, WeatherLinks.OPEN_METEO, none) }
        b.action("weather_link_met", ctx.str(R.string.weather_link_met), null, ctx.str(R.string.weather_link_note), link = true) { WeatherLinks.open(ctx.activity, WeatherLinks.MET_NORWAY, none) }
        b.action("weather_link_license", ctx.str(R.string.weather_link_license), null, ctx.str(R.string.weather_link_note), link = true) { WeatherLinks.open(ctx.activity, WeatherLinks.LICENSE, none) }
    }

    /** The switch: off at once; on only when there is somewhere to ask about (a place, or the device location with permission). */
    private fun turn(ctx: SettingsContext, on: Boolean): Boolean {
        val s = ctx.store.current()
        if (!on) { ctx.store.update { it.copy(weatherOn = false) }; return true }
        if (s.weatherWhere == WeatherWhere.DEVICE) {
            if (WeatherLocation.granted(ctx.activity)) { ctx.store.update { it.copy(weatherOn = true) }; return true }
            ctx.requestPermission(WeatherLocation.PERMISSION) { ok ->
                if (ok) ctx.store.update { it.copy(weatherOn = true) }
            }
            return false
        }
        if (s.weatherPlace != null) { ctx.store.update { it.copy(weatherOn = true) }; return true }
        // No place yet: ask for one first; weather turns on only after it is chosen.
        turnOn = true
        ctx.expand("weather_place")
        return false
    }
}
