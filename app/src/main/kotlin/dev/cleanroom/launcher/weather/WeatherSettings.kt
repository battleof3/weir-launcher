package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.TempUnit
import dev.cleanroom.launcher.data.WeatherWhere
import dev.cleanroom.launcher.settings.SectionBuilder
import dev.cleanroom.launcher.settings.SettingsContext

/** Task 005 B settings rows: show weather, weather location (place search / device location), units, credit. Task 007: described as items of the Clock, weather and agenda category. */
object WeatherSettings {
    fun build(b: SectionBuilder, ctx: SettingsContext) {
        val s = ctx.settings
        b.toggle("weather_show", ctx.str(R.string.weather_show), ctx.str(R.string.weather_show_note), s.weatherOn,
            keywords = listOf("forecast", "temperature")) { on -> turn(ctx, on) }
        b.choice("weather_where", ctx.str(R.string.weather_where),
            whereNote(s.weatherWhere, WeatherLocation.granted(ctx.activity))?.let { ctx.str(it) },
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
            // The search uses the internet, so with weather off the row can't be opened; only the switch above does that then, and choosing
            // a place turns weather on. While that question is open, the row says what to do now instead of why it is off (answer 020 §2).
            val asking = !s.weatherOn && name == null && ctx.expanded("weather_place")
            b.panel("weather_place", ctx.str(R.string.weather_place), if (asking) null else name ?: ctx.str(R.string.weather_place_none),
                if (s.weatherOn) null else ctx.str(if (asking) R.string.weather_place_ask else R.string.weather_place_off),
                enabled = s.weatherOn || ctx.expanded("weather_place"), keywords = listOf("city", "town"), ready = { ctx.store.current().weatherOn }) { scope ->
                PlaceSearch.panel(scope, turningOn = !ctx.store.current().weatherOn) { p -> ctx.store.update { it.copy(weatherPlace = p, weatherOn = true) }; ctx.render() }
            }
        }
        b.choice("weather_unit", ctx.str(R.string.weather_unit), if (s.tempUnit == TempUnit.AUTO) ctx.str(R.string.weather_unit_note) else null,
            listOf(ctx.str(R.string.weather_unit_auto), ctx.str(R.string.weather_unit_c), ctx.str(R.string.weather_unit_f)), s.tempUnit.ordinal,
            keywords = listOf("celsius", "fahrenheit")) { i -> ctx.store.update { it.copy(tempUnit = TempUnit.entries[i]) } }
        WeatherTapSettings.build(b, ctx)
        b.info("weather_credit", ctx.str(R.string.weather_credit_title), ctx.str(R.string.weather_credit_note))
        val none = { ctx.message(R.string.weather_link_none) }
        b.action("weather_link_om", ctx.str(R.string.weather_link_om), null, ctx.str(R.string.weather_link_note), link = true) { WeatherLinks.open(ctx.activity, WeatherLinks.OPEN_METEO, none) }
        b.action("weather_link_met", ctx.str(R.string.weather_link_met), null, ctx.str(R.string.weather_link_note), link = true) { WeatherLinks.open(ctx.activity, WeatherLinks.MET_NORWAY, none) }
        b.action("weather_link_license", ctx.str(R.string.weather_link_license), null, ctx.str(R.string.weather_link_note), link = true) { WeatherLinks.open(ctx.activity, WeatherLinks.LICENSE, none) }
    }

    /** The note under "Weather location": what the device location means, or that the permission for it is missing (QA r28 p2 O2). */
    internal fun whereNote(where: WeatherWhere, granted: Boolean): Int? = when {
        where != WeatherWhere.DEVICE -> null
        granted -> R.string.weather_where_device_note
        else -> R.string.weather_where_device_no_access
    }

    /** The switch: off at once; on only when there is somewhere to ask about (a place, or the device location with permission). */
    private fun turn(ctx: SettingsContext, on: Boolean): Boolean {
        val s = ctx.store.current()
        if (!on) { if (ctx.expanded("weather_place")) ctx.expand(null); ctx.store.update { it.copy(weatherOn = false) }; return true }
        if (s.weatherWhere == WeatherWhere.DEVICE) {
            if (WeatherLocation.granted(ctx.activity)) { ctx.store.update { it.copy(weatherOn = true) }; return true }
            ctx.requestPermission(WeatherLocation.PERMISSION) { ok ->
                if (ok) ctx.store.update { it.copy(weatherOn = true) }
            }
            return false
        }
        if (s.weatherPlace != null) { ctx.store.update { it.copy(weatherOn = true) }; return true }
        // No place yet: ask for one first; weather turns on only after it is chosen.
        ctx.expand("weather_place")
        return false
    }
}
