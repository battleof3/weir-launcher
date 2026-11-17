package dev.cleanroom.notifier

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.provider.CalendarContract
import android.util.Log
import java.util.Calendar
import java.util.TimeZone

/**
 * Calendar fixture for the launcher's agenda (task 005 C5). Needs READ_CALENDAR and WRITE_CALENDAR (`adb shell pm grant`).
 *
 * `adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd <cmd> [extras]`
 *   cal_setup   (re)creates the local calendar "Test calendar" (account "Weir test") with events relative to now:
 *               a running one ("Standup"), an ended one ("Ended earlier", must not show), all-day today ("Holiday"), later today
 *               ("Later today", "Evening call"), tomorrow ("Dentist" with a location, a Hebrew-titled one), in 3 days ("Team lunch"),
 *               in 6 days ("Six days out") and in 10 days ("Ten days out", outside a 7-day range);
 *               second=true also creates "Second test calendar" (account "Weir test 2") with "Second: Yoga" (today) and "Second: Concert" (in 4 days)
 *   cal_change  retitles "Dentist" to "Dentist (moved)" and moves it one hour later (again: back); title=<old> new=<new> to choose
 *   cal_add     adds "Added event" in 2 days at 11:00 (title=<t> to name it)
 *   cal_delete  deletes the event titled "Team lunch" (title=<t> to choose)
 *   cal_clear   removes the helper's calendars and their events
 *   cal_list    logs every event of the helper's calendars
 * Results go to logcat, tag NotifierCal (`adb logcat -s NotifierCal`).
 */
object CalFixture {
    private const val TAG = "NotifierCal"
    private const val ACCOUNT1 = "Weir test"
    private const val ACCOUNT2 = "Weir test 2"
    private val ACCOUNTS = listOf(ACCOUNT1, ACCOUNT2)

    fun handle(c: Context, e: Bundle) {
        try {
            when (e.getString("cmd")) {
                "cal_setup" -> setup(c, e.getBoolean("second", false) || e.getString("second") == "true")
                "cal_change" -> change(c, e.getString("title") ?: "Dentist", e.getString("new"))
                "cal_add" -> add(c, e.getString("title") ?: "Added event")
                "cal_delete" -> delete(c, e.getString("title") ?: "Team lunch")
                "cal_clear" -> clear(c)
                "cal_list" -> list(c)
            }
        } catch (ex: Exception) { Log.e(TAG, "failed: $ex", ex) }
    }

    private fun syncUri(base: android.net.Uri, account: String) = base.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, account)
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL).build()

    private fun calendarId(c: Context, account: String): Long? =
        c.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, arrayOf(CalendarContract.Calendars._ID),
            "${CalendarContract.Calendars.ACCOUNT_NAME}=? AND ${CalendarContract.Calendars.ACCOUNT_TYPE}=?",
            arrayOf(account, CalendarContract.ACCOUNT_TYPE_LOCAL), null)?.use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun createCalendar(c: Context, account: String, name: String, color: Int): Long {
        calendarId(c, account)?.let { return it }
        val v = ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, account); put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME, name); put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, name)
            put(CalendarContract.Calendars.CALENDAR_COLOR, color)
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.OWNER_ACCOUNT, account)
            put(CalendarContract.Calendars.VISIBLE, 1); put(CalendarContract.Calendars.SYNC_EVENTS, 1)
            put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, TimeZone.getDefault().id)
        }
        val id = ContentUris.parseId(c.contentResolver.insert(syncUri(CalendarContract.Calendars.CONTENT_URI, account), v)!!)
        Log.i(TAG, "calendar '$name' id=$id")
        return id
    }

    /** Local time [days] from today at [hour]:[min]. */
    private fun at(days: Int, hour: Int, min: Int = 0): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, days); set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, min); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun insert(c: Context, cal: Long, title: String, start: Long, end: Long, allDay: Boolean = false, location: String? = null): Long {
        val v = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, cal); put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, start); put(CalendarContract.Events.DTEND, end)
            put(CalendarContract.Events.EVENT_TIMEZONE, if (allDay) "UTC" else TimeZone.getDefault().id)
            put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
            location?.let { put(CalendarContract.Events.EVENT_LOCATION, it) }
        }
        val id = ContentUris.parseId(c.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v)!!)
        Log.i(TAG, "event id=$id '$title'")
        return id
    }

    /** An all-day event's UTC midnight for the local date [days] from today. */
    private fun utcMidnight(days: Int): Long {
        val l = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }.timeInMillis
    }

    private fun setup(c: Context, second: Boolean) {
        clear(c)
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        val cal = createCalendar(c, ACCOUNT1, "Test calendar", Color.rgb(0x5C, 0xD6, 0xC0))
        insert(c, cal, "Standup", now - 30 * 60_000L, now + 30 * 60_000L)
        insert(c, cal, "Ended earlier", now - 3 * h, now - 2 * h)
        insert(c, cal, "Holiday", utcMidnight(0), utcMidnight(1), allDay = true)
        val later = (now + h) / 300_000 * 300_000
        insert(c, cal, "Later today", later, later + h, location = "Room 4")
        insert(c, cal, "Evening call", later + 2 * h, later + 3 * h)
        insert(c, cal, "Dentist", at(1, 9), at(1, 10), location = "Main St 5")
        insert(c, cal, "בדיקה Review", at(1, 16), at(1, 17))
        insert(c, cal, "Team lunch", at(3, 12, 30), at(3, 13, 30), location = "Cafe Nord")
        insert(c, cal, "Six days out", at(6, 10), at(6, 11))
        insert(c, cal, "Ten days out", at(10, 10), at(10, 11))
        if (second) {
            val c2 = createCalendar(c, ACCOUNT2, "Second test calendar", Color.rgb(0xF0, 0x9A, 0x3E))
            insert(c, c2, "Second: Yoga", later + h, later + 2 * h)
            insert(c, c2, "Second: Concert", at(4, 20), at(4, 22), location = "Hall")
        }
    }

    private fun findEvent(c: Context, title: String): Pair<Long, Long>? =
        c.contentResolver.query(CalendarContract.Events.CONTENT_URI, arrayOf(CalendarContract.Events._ID, CalendarContract.Events.DTSTART),
            "${CalendarContract.Events.TITLE}=? AND ${CalendarContract.Events.DELETED}=0", arrayOf(title), null)?.use {
            if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else null
        }

    private fun change(c: Context, title: String, newTitle: String?) {
        val (id, start) = findEvent(c, title) ?: run { Log.w(TAG, "no event '$title'"); return }
        val nt = newTitle ?: if (title.endsWith("(moved)")) title.removeSuffix(" (moved)") else "$title (moved)"
        val shift = if (title.endsWith("(moved)")) -3_600_000L else 3_600_000L
        val v = ContentValues().apply {
            put(CalendarContract.Events.TITLE, nt); put(CalendarContract.Events.DTSTART, start + shift)
            put(CalendarContract.Events.DTEND, start + shift + 3_600_000L)
        }
        c.contentResolver.update(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), v, null, null)
        Log.i(TAG, "changed id=$id to '$nt'")
    }

    private fun add(c: Context, title: String) {
        val cal = calendarId(c, ACCOUNT1) ?: run { Log.w(TAG, "run cal_setup first"); return }
        insert(c, cal, title, at(2, 11), at(2, 12))
    }

    private fun delete(c: Context, title: String) {
        val (id, _) = findEvent(c, title) ?: run { Log.w(TAG, "no event '$title'"); return }
        c.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null)
        Log.i(TAG, "deleted id=$id '$title'")
    }

    private fun clear(c: Context) {
        for (a in ACCOUNTS) {
            val n = c.contentResolver.delete(syncUri(CalendarContract.Calendars.CONTENT_URI, a), null, null)
            if (n > 0) Log.i(TAG, "removed calendar of '$a'")
        }
    }

    private fun list(c: Context) {
        c.contentResolver.query(CalendarContract.Events.CONTENT_URI, arrayOf(CalendarContract.Events._ID, CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART, CalendarContract.Events.CALENDAR_ID), "${CalendarContract.Events.DELETED}=0", null,
            "${CalendarContract.Events.DTSTART} ASC")?.use {
            while (it.moveToNext()) Log.i(TAG, "id=${it.getLong(0)} '${it.getString(1)}' start=${java.util.Date(it.getLong(2))} cal=${it.getLong(3)}")
        }
    }
}
