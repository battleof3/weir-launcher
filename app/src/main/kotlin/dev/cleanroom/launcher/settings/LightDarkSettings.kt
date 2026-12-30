package dev.cleanroom.launcher.settings

import android.os.Build
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.DayTimes
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.theme.DayNight
import dev.cleanroom.launcher.theme.LightDark
import dev.cleanroom.launcher.theme.Sun
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.Variants
import java.time.ZonedDateTime
import java.util.Calendar

/** One step of an hour of Day and night (task 014 A5): hours and minutes each go round on their own. */
object TimeStep {
    const val MINUTES = 5

    /** [time] (minutes of the day) moved by [hours] and by [fives] steps of [MINUTES]; null when that would be [other]. */
    fun step(time: Int, hours: Int, fives: Int, other: Int): Int? {
        val h = Math.floorMod(time / 60 + hours, 24)
        var m = time % 60
        // A time between two steps first goes to the next step in the direction asked for.
        if (fives > 0) m = Math.floorMod((m / MINUTES + fives) * MINUTES, 60)
        else if (fives < 0) m = Math.floorMod(((m + MINUTES - 1) / MINUTES + fives) * MINUTES, 60)
        return (h * 60 + m).takeIf { it != other }
    }
}

/** Task 014 A4/A5: the row "Light or dark" under the theme row, with the controls of Day and night inside its section. */
object LightDarkSettings {
    private fun label(m: LightDark) = when (m) {
        LightDark.LIGHT -> R.string.light_dark_light
        LightDark.DARK -> R.string.light_dark_dark
        LightDark.SYSTEM -> R.string.light_dark_system
        LightDark.DAY_NIGHT -> R.string.light_dark_day_night
    }

    fun row(b: SectionBuilder, ctx: SettingsContext) {
        val s = ctx.settings
        val themes = (ctx.activity.application as LauncherApp).themes
        val offered = Variants.offered(Build.VERSION.SDK_INT)
        val mode = Variants.mode(s, Themes.byId(s.themeId, BuildConfig.DEBUG))
        val value = ctx.str(label(mode))
        val summary = if (mode == LightDark.LIGHT || mode == LightDark.DARK) value
            else ctx.str(if (themes.shown(s).dark) R.string.light_dark_now_dark else R.string.light_dark_now_light, value)
        val notes = offered.map {
            when (it) {
                LightDark.SYSTEM -> ctx.str(R.string.light_dark_system_note)
                LightDark.DAY_NIGHT -> ctx.str(R.string.light_dark_day_night_note)
                else -> ""
            }
        }
        val only = if (mode == LightDark.DAY_NIGHT) null else ctx.str(R.string.needs_value, ctx.str(R.string.light_dark_day_night))
        val times = DayNight.times(s)
        val hours = only ?: if (times == DayTimes.FIXED) null else ctx.str(R.string.needs_value, ctx.str(R.string.day_times_fixed))
        val kinds = listOf(ctx.str(R.string.day_times_sun), ctx.str(R.string.day_times_fixed))
        b.rows(parts = listOf(
            RowPart("day_times", ctx.str(R.string.day_times_title), kinds[if (times == DayTimes.SUN) 0 else 1], kinds, needs = only),
            RowPart("light_from", ctx.str(R.string.day_times_light_from), format(ctx, s.lightFrom), needs = hours),
            RowPart("dark_from", ctx.str(R.string.day_times_dark_from), format(ctx, s.darkFrom), needs = hours))) {
        choice("light_dark", ctx.str(R.string.light_dark_title), null, offered.map { ctx.str(label(it)) }, offered.indexOf(mode).coerceAtLeast(0),
            keywords = listOf("night mode", "theme", "sunrise", "sunset", "times", "fixed hours", "tile", "flip"),
            optionNotes = notes, summary = summary, stays = { offered[it] == LightDark.DAY_NIGHT },
            below = { p -> below(ctx, p, mode) },
            // Not the hours: their controls follow them in place, so that the keyboard stays on the button pressed.
            belowKey = listOf(mode, DayNight.place(s), DayNight.times(s), DateFormat.is24HourFormat(ctx.activity))) { i ->
            ctx.store.update { Variants.setMode(it, offered[i], BuildConfig.DEBUG) }
        }
        }
    }

    private fun below(ctx: SettingsContext, p: PanelScope, mode: LightDark): View {
        val box = LinearLayout(p.activity).apply { orientation = LinearLayout.VERTICAL }
        if (mode == LightDark.DAY_NIGHT) dayAndNight(ctx, p, box)
        box.addView(p.views.panelBox().apply { addView(p.views.panelText(ctx.str(R.string.light_dark_tile_note))) })
        return box
    }

    private fun dayAndNight(ctx: SettingsContext, p: PanelScope, box: LinearLayout) {
        val s = ctx.settings
        val place = DayNight.place(s)
        val times = DayNight.times(s)
        box.addView(p.views.panelBox().apply {
            setPaddingRelative(paddingStart, 0, paddingEnd, 0)
            addView(p.views.panelText(ctx.str(R.string.day_times_title), secondary = false).apply { androidx.core.view.ViewCompat.setAccessibilityHeading(this, true) })
        })
        for (t in listOf(DayTimes.SUN, DayTimes.FIXED)) {
            val on = t == DayTimes.FIXED || place != null
            val row = p.views.optionRow(ctx.str(if (t == DayTimes.SUN) R.string.day_times_sun else R.string.day_times_fixed),
                if (t == DayTimes.FIXED) null else ctx.str(if (on) R.string.day_times_sun_note else R.string.day_times_sun_off),
                null, t == times, on = on) { ctx.store.update { it.copy(dayTimes = t) }; ctx.render() }
            row.tag = "keep:times_" + t.id
            box.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        if (place == null) box.addView(p.views.panelBox().apply {
            addView(p.views.panelButtons(p.views.panelButton(ctx.str(R.string.day_times_open_weather)) {
                ctx.open(SettingsCategory.CLOCK, "weather_show")
            }))
        })
        if (times == DayTimes.FIXED) hours(ctx, p, box) else box.addView(p.views.panelBox().apply { addView(p.views.panelText(today(ctx, place!!))) })
    }

    private fun today(ctx: SettingsContext, place: Pair<Double, Double>): String {
        val d = Sun.day((ctx.activity.application as LauncherApp).themes.now(), place.first, place.second)
        fun at(t: ZonedDateTime) = format(ctx, t.hour * 60 + t.minute)
        val rise = d.rise; val set = d.set
        return if (rise != null && set != null) ctx.str(R.string.day_times_today, at(rise), at(set))
            else ctx.str(if (d.up) R.string.day_times_today_light else R.string.day_times_today_dark)
    }

    /** A time of day in the user's 12- or 24-hour format. */
    private fun format(ctx: SettingsContext, minutes: Int): String {
        val c = Calendar.getInstance().apply { set(2001, Calendar.JANUARY, 1, minutes / 60, minutes % 60, 0) }
        return DateFormat.getTimeFormat(ctx.activity).format(c.time)
    }

    /** The two hours, set in place with buttons (they work by touch, keyboard and screen reader, and mirror). */
    private fun hours(ctx: SettingsContext, p: PanelScope, box: LinearLayout) {
        val refusal = p.views.panelText("", secondary = false).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; visibility = View.GONE
        }
        fun time(light: Boolean) {
            val name = ctx.str(if (light) R.string.day_times_light_from else R.string.day_times_dark_from)
            fun of(s: Settings) = if (light) s.lightFrom else s.darkFrom
            val col = p.views.panelBox()
            val value = p.views.panelText("", secondary = false).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
            fun show() { value.text = ctx.str(R.string.day_times_value, name, format(ctx, of(ctx.store.current()))) }
            show()
            fun button(sign: String, description: Int, tag: String, hours: Int, fives: Int) =
                p.views.panelButton(sign) {
                    val s = ctx.store.current()
                    val next = TimeStep.step(of(s), hours, fives, if (light) s.darkFrom else s.lightFrom)
                    refusal.visibility = if (next == null) View.VISIBLE else View.GONE
                    if (next == null) { refusal.text = ""; refusal.text = ctx.str(R.string.day_times_same); return@panelButton }
                    ctx.store.update { if (light) it.copy(lightFrom = next) else it.copy(darkFrom = next) }
                    show()
                }.apply { contentDescription = ctx.str(description, name); this.tag = "keep:" + (if (light) "light_" else "dark_") + tag }
            fun group(unit: Int, minus: View, plus: View) = LinearLayout(p.activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(minus); addView(p.views.panelText(ctx.str(unit))); addView(plus)
            }
            col.addView(value)
            col.addView(p.views.panelButtons(
                group(R.string.day_times_hour, button("\u2212", R.string.day_times_hour_earlier, "h-", -1, 0), button("+", R.string.day_times_hour_later, "h+", 1, 0)),
                group(R.string.day_times_minute, button("\u2212", R.string.day_times_minute_earlier, "m-", 0, -1), button("+", R.string.day_times_minute_later, "m+", 0, 1)),
            ))
            box.addView(col, LinearLayout.LayoutParams(-1, -2))
        }
        time(light = true)
        time(light = false)
        box.addView(p.views.panelBox().apply { addView(refusal) })
    }
}
