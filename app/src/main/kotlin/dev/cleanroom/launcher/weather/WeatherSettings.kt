package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.TempUnit
import dev.cleanroom.launcher.data.WeatherWhere
import dev.cleanroom.launcher.settings.RowPart
import dev.cleanroom.launcher.settings.SectionBuilder
import dev.cleanroom.launcher.settings.SettingsContext

/** Task 005 B settings rows: show weather, weather location (place search / device location), units, credit. Task 007: described as items of the Clock, weather and agenda category. */
object WeatherSettings {
    fun build(b: SectionBuilder, ctx: SettingsContext) {
        val s = ctx.settings
        val note = ctx.str(R.string.weather_show_note)
        b.toggle("weather_show", ctx.str(R.string.weather_show), if (s.topContent.hasClock) note else "$note ${ctx.str(R.string.weather_no_clock)}", s.weatherOn,
            keywords = listOf("forecast", "temperature")) { on -> turn(ctx, on) }
        val off = if (s.weatherOn) null else ctx.str(R.string.needs_on, ctx.str(R.string.weather_show))
        where(b, ctx, off)
        WeatherTapSettings.build(b, ctx, off)
        b.rows(off, changed = if (s.tempUnit == TempUnit.AUTO) 0 else 1) {
            choice("weather_unit", ctx.str(R.string.weather_unit), if (s.tempUnit == TempUnit.AUTO) ctx.str(R.string.weather_unit_note) else null,
                listOf(ctx.str(R.string.weather_unit_auto), ctx.str(R.string.weather_unit_c), ctx.str(R.string.weather_unit_f)), s.tempUnit.ordinal,
                keywords = listOf("celsius", "fahrenheit")) { i -> ctx.store.update { it.copy(tempUnit = TempUnit.entries[i]) } }
        }
    }

    /**
     * Task 025 A4: where the weather is for: a place, searched for in the section, or this phone's location. The search uses the internet, so with
     * weather off only the switch opens it, to ask for the first place; choosing one turns weather on (answer 020 §2).
     */
    private fun where(b: SectionBuilder, ctx: SettingsContext, off: String?) {
        val s = ctx.settings
        val name = s.weatherPlace?.name
        val asking = off != null && ctx.expanded("weather_where")
        val place = s.weatherWhere == WeatherWhere.PLACE
        val lost = off == null && !place && !WeatherLocation.granted(ctx.activity)
        val value = if (place) name ?: ctx.str(R.string.weather_place_none) else ctx.str(R.string.weather_where_device)
        b.rows(if (asking) null else off, attention = lost, parts = listOf(RowPart("weather_place", ctx.str(R.string.weather_place), name ?: ctx.str(R.string.weather_place_none),
            listOf("city", "town"), needs = off ?: if (place) null else ctx.str(R.string.needs_value, ctx.str(R.string.weather_where_place))))) {
            choice("weather_where", ctx.str(R.string.weather_where), if (asking) ctx.str(R.string.weather_place_ask) else whereNote(s.weatherWhere, WeatherLocation.granted(ctx.activity))?.let { ctx.str(it) },
                listOf(ctx.str(R.string.weather_where_place), ctx.str(R.string.weather_where_device)), s.weatherWhere.ordinal, keywords = listOf("location", "city", "town"),
                summary = value, stays = { it == WeatherWhere.PLACE.ordinal },
                below = { scope -> if (ctx.store.current().weatherWhere != WeatherWhere.PLACE) null else PlaceSearch.panel(scope, turningOn = !ctx.store.current().weatherOn, typing = ctx.store.current().weatherPlace == null) { p ->
                    ctx.store.update { it.copy(weatherPlace = p, weatherOn = true) }; ctx.render() } },
                belowKey = place) { i ->
                if (i == WeatherWhere.PLACE.ordinal) ctx.store.update { it.copy(weatherWhere = WeatherWhere.PLACE) }
                else if (WeatherLocation.granted(ctx.activity)) device(ctx)
                else ctx.requestPermission(WeatherLocation.PERMISSION) { ok -> if (ok) device(ctx) } // refused: stay on the place
            }
        }
    }

    /** Also the answer to the question for a first place: weather is on then. */
    private fun device(ctx: SettingsContext) = ctx.store.update { it.copy(weatherWhere = WeatherWhere.DEVICE, weatherOn = true) }

    /** Task 025 A5: the credits of the weather's data, in About. */
    fun credits(b: SectionBuilder, ctx: SettingsContext) {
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
        if (!on) { if (ctx.expanded("weather_where")) ctx.expand(null); ctx.store.update { it.copy(weatherOn = false) }; return true }
        if (s.weatherWhere == WeatherWhere.DEVICE) {
            if (WeatherLocation.granted(ctx.activity)) { ctx.store.update { it.copy(weatherOn = true) }; return true }
            ctx.requestPermission(WeatherLocation.PERMISSION) { ok ->
                if (ok) ctx.store.update { it.copy(weatherOn = true) }
            }
            return false
        }
        if (s.weatherPlace != null) { ctx.store.update { it.copy(weatherOn = true) }; return true }
        // No place yet: ask for one first; weather turns on only after it is chosen.
        ctx.expand("weather_where")
        return false
    }
}
