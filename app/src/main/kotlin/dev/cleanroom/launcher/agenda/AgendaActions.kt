package dev.cleanroom.launcher.agenda

import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import android.view.View
import dev.cleanroom.launcher.R

/** Task 005 C1: tapping an event opens it in the user's calendar app; a control opens the calendar app itself. */
object AgendaActions {
    fun eventIntent(e: AgendaEvent): Intent =
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.eventId))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, e.allDay)

    fun calendarIntent(): Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)

    /** Task 012 F: the platform's standard request to view a calendar at a given time; the day's noon, so that no zone shifts the date. */
    fun dayIntent(day: Long): Intent = Intent(Intent.ACTION_VIEW,
        ContentUris.appendId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time"), day + 12 * 3_600_000L).build())

    /** A day heading: the calendar at that day, else the calendar app's start screen with a message, else the message alone. */
    fun openDay(host: AgendaHost, day: Long, from: View?) {
        if (host.openInCalendar(dayIntent(day), from)) return
        if (host.startFromHome(calendarIntent(), from)) host.messageOverApps(R.string.agenda_day_failed) else host.message(R.string.agenda_day_failed)
    }

    fun openEvent(host: AgendaHost, e: AgendaEvent, from: View?) {
        if (!host.openInCalendar(eventIntent(e), from)) host.message(R.string.agenda_no_app)
    }

    fun openCalendar(host: AgendaHost, from: View?) {
        if (!host.startFromHome(calendarIntent(), from)) host.message(R.string.agenda_no_app)
    }
}
