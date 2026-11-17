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

    fun openEvent(host: AgendaHost, e: AgendaEvent, from: View?) {
        if (!host.startFromHome(eventIntent(e), from)) host.message(R.string.agenda_no_app)
    }

    fun openCalendar(host: AgendaHost, from: View?) {
        if (!host.startFromHome(calendarIntent(), from)) host.message(R.string.agenda_no_app)
    }
}
