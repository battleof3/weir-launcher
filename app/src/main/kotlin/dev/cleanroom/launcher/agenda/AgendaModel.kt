package dev.cleanroom.launcher.agenda

/**
 * Task 005 C: one occurrence of a calendar event in the agenda range (an instance of CalendarContract.Instances).
 * [begin]/[end] are UTC millis; for an all-day event they are the UTC midnights the provider stores, and [allDay] is set.
 */
data class AgendaEvent(
    val eventId: Long,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val title: String,
    val calendarId: Long,
    /** The calendar's display colour (ARGB), for a small mark. */
    val color: Int,
    val location: String = "",
)

/**
 * The agenda data the launcher keeps ready (task 005 C1: the sheet never opens without its events).
 * [events] is sorted by start (all-day events of a day first) and already filtered by range and calendars shown.
 */
data class AgendaState(
    val status: Status,
    val events: List<AgendaEvent> = emptyList(),
    /** End of the range these events were read for (exclusive, UTC millis). */
    val rangeEnd: Long = 0L,
) {
    enum class Status {
        /** Nothing read yet (process start, or the permission was just granted): the one case a brief loading state may show. */
        LOADING,
        /** The calendar read permission is not granted. */
        NO_PERMISSION,
        READY,
    }

    companion object { val INITIAL = AgendaState(Status.LOADING) }
}

/** A device calendar for the "calendars shown" setting (task 005 C3). */
data class CalendarInfo(val id: Long, val name: String, val account: String, val color: Int, val systemVisible: Boolean)
