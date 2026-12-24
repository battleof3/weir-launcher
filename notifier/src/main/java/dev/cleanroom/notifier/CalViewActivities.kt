package dev.cleanroom.notifier

import android.app.Activity
import android.content.ContentUris
import android.os.Bundle
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.view.Gravity
import android.widget.TextView
import java.util.Date

/** Stands in for a calendar app (task 005 C5): shows what the launcher asked for. Handles VIEW of an event. */
class ViewEventActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.data?.let { runCatching { ContentUris.parseId(it) }.getOrNull() } ?: -1L
        val begin = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1L)
        val end = intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1L)
        var title = "?"
        try {
            contentResolver.query(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), arrayOf(CalendarContract.Events.TITLE), null, null, null)
                ?.use { if (it.moveToFirst()) title = it.getString(0).orEmpty() }
        } catch (e: Exception) { }
        val tf = DateFormat.getTimeFormat(this)
        val times = if (begin >= 0 && end >= 0) " ${tf.format(Date(begin))}–${tf.format(Date(end))}" else ""
        val text = "Test helper: event $id '$title'$times"
        android.util.Log.i("NotifierCal", text)
        setContentView(TextView(this).apply { this.text = text; textSize = 22f; gravity = Gravity.CENTER; setPadding(48, 48, 48, 48) })
    }
}

/** Stands in for a calendar app (task 005 C5): MAIN + APP_CALENDAR. */
class CalendarAppActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        android.util.Log.i("NotifierCal", "Test helper: calendar app")
        setContentView(TextView(this).apply { text = "Test helper: calendar app"; textSize = 22f; gravity = Gravity.CENTER })
    }
}

/** Stands in for a calendar app (task 012 F): VIEW of content://com.android.calendar/time/<millis>; shows the date asked for. */
class ViewTimeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val millis = intent.data?.let { runCatching { ContentUris.parseId(it) }.getOrNull() } ?: -1L
        val date = DateFormat.format("EEEE, yyyy-MM-dd HH:mm", millis)
        val text = "Test helper: calendar at $date"
        android.util.Log.i("NotifierCal", "$text ($millis) uri=${intent.data}")
        setContentView(TextView(this).apply { this.text = text; textSize = 22f; gravity = Gravity.CENTER; setPadding(48, 48, 48, 48) })
    }
}
