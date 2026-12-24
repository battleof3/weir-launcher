package dev.cleanroom.launcher.agenda

import android.content.Context
import android.text.format.DateFormat
import dev.cleanroom.launcher.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Task 005 C1: day and time helpers and texts shared by the sheet and the top area. All times follow the system zone, locale and 12/24-hour setting. */
object AgendaFormat {
    /** Local midnight at the start of the day of [t] (UTC millis). */
    fun dayStart(t: Long, plusDays: Int = 0): Long {
        val c = Calendar.getInstance().apply { timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        if (plusDays != 0) c.add(Calendar.DAY_OF_YEAR, plusDays)
        return c.timeInMillis
    }

    /** Start of the minute of [t]. */
    fun minuteStart(t: Long) = t - t % 60_000L

    /** An all-day event's first day as a local midnight (the provider stores it as a UTC midnight). */
    fun allDayLocalStart(utcMidnight: Long): Long = localMidnightOfUtcDate(utcMidnight)

    private fun localMidnightOfUtcDate(utc: Long): Long {
        val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
        return Calendar.getInstance().apply {
            clear(); set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }.timeInMillis
    }

    /** First moment the event counts as shown from (local millis; all-day: its first day's midnight). */
    fun startLocal(e: AgendaEvent) = if (e.allDay) allDayLocalStart(e.begin) else e.begin

    /** The moment the event is over (all-day: the local midnight after its last day). */
    fun endLocal(e: AgendaEvent) = if (e.allDay) allDayLocalStart(e.end) else e.end

    /** The day (local midnight) the agenda lists the event under: its start day, or today when it began earlier and is still going. */
    fun listDay(e: AgendaEvent, now: Long): Long = maxOf(dayStart(startLocal(e)), dayStart(now))

    /** Still going or still to come at [now] (an event that has ended is not shown). */
    fun isCurrent(e: AgendaEvent, now: Long): Boolean {
        val end = endLocal(e)
        return end > now || (end == startLocal(e) && end >= minuteStart(now))
    }

    private fun locale(c: Context): Locale = c.resources.configuration.locales[0] ?: Locale.getDefault()

    fun timeText(c: Context, t: Long): String = DateFormat.getTimeFormat(c).format(Date(t))

    /** "Today", "Tomorrow", else weekday and date by the locale's pattern. [short]: weekday only for days within a week. */
    fun dayLabel(c: Context, day: Long, now: Long, short: Boolean = false): String {
        val today = dayStart(now)
        return when {
            day == today -> c.getString(R.string.agenda_today)
            day == dayStart(today, 1) -> c.getString(R.string.agenda_tomorrow)
            else -> {
                val loc = locale(c)
                SimpleDateFormat(DateFormat.getBestDateTimePattern(loc, if (short) "EEE" else "EEEMMMd"), loc).format(Date(day))
            }
        }
    }

    /** Sheet: "14:00 – 15:00", "All day", or "Until 15:00" for an event that began on an earlier day. */
    fun sheetTime(c: Context, e: AgendaEvent, now: Long): String {
        if (e.allDay) return c.getString(R.string.agenda_all_day)
        if (dayStart(e.begin) < dayStart(now)) return c.getString(R.string.agenda_until, timeText(c, e.end))
        return if (e.end > e.begin) c.getString(R.string.agenda_time_range, timeText(c, e.begin), timeText(c, e.end)) else timeText(c, e.begin)
    }

    /** A row of the sheet (task 012 F): the start time alone, "All day", or "Until 15:00" for one that began on an earlier day. */
    fun rowTime(c: Context, e: AgendaEvent, now: Long): String = when {
        e.allDay -> c.getString(R.string.agenda_all_day)
        dayStart(e.begin) < dayStart(now) -> c.getString(R.string.agenda_until, timeText(c, e.end))
        else -> timeText(c, e.begin)
    }

    /** Top area: the start time, with the day in front when it is not today; all-day: "All day" or the day. */
    fun topTime(c: Context, e: AgendaEvent, now: Long): String {
        val day = listDay(e, now)
        val today = day == dayStart(now)
        if (e.allDay) return if (today) c.getString(R.string.agenda_all_day) else dayLabel(c, day, now, short = true)
        return if (today) timeText(c, e.begin) else c.getString(R.string.agenda_day_time, dayLabel(c, day, now, short = true), timeText(c, e.begin))
    }

    fun rangeText(c: Context, days: Int): String =
        if (days == 1) c.getString(R.string.agenda_range_today) else c.resources.getQuantityString(R.plurals.agenda_range_next, days, days)
}
