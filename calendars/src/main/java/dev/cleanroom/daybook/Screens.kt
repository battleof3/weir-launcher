package dev.cleanroom.daybook

import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.util.Log
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Every screen says when it is made and shown (tag Daybook), so that a script can tell what the user saw and in which order. */
abstract class Screen(private val what: String) : Activity() {
    protected open fun text() = what
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i("Daybook", "made $what")
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(48, 200, 48, 48)
            addView(TextView(context).apply { text = text(); textSize = 24f; gravity = Gravity.CENTER })
            fill(this)
        })
    }
    protected open fun fill(box: LinearLayout) {}
    override fun onResume() { super.onResume(); Log.i("Daybook", "shows $what") }
    protected fun LinearLayout.button(label: String, act: () -> Unit) = addView(Button(context).apply { text = label; setOnClickListener { act() } })
}

class StartScreen : Screen("start") {
    override fun text() = "Daybook: start"
    override fun fill(box: LinearLayout) { box.button("New entry") { startActivity(Intent(this, NoteScreen::class.java)) } }
}

class NoteScreen : Screen("note") {
    override fun text() = "Daybook: new entry"
    override fun fill(box: LinearLayout) { box.addView(EditText(this).apply { id = 1; hint = "What happened?" }, LinearLayout.LayoutParams(-1, -2)) }
}

class DayScreen : Screen("day") {
    override fun text() = "Daybook: " + DateFormat.format("EEEE, yyyy-MM-dd", ContentUris.parseId(intent.data!!))
}

class EventScreen : Screen("event") {
    override fun text() = "Daybook: event ${ContentUris.parseId(intent.data!!)}"
    override fun fill(box: LinearLayout) { box.button("Close") { finish() } }
}

/** One entry for everything. "forward": opens the real screen and goes; the start screen after as many ms as the system property debug.daybook.late says. */
class ForwardScreen : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val day = intent.data?.pathSegments?.firstOrNull() == "time"
        val to = when { intent.action == Intent.ACTION_MAIN -> StartScreen::class.java; day -> DayScreen::class.java; else -> EventScreen::class.java }
        val go = { startActivity(Intent(this, to).setData(intent.data)); finish() }
        val late = if (to == StartScreen::class.java) Runtime.getRuntime().exec("getprop debug.daybook.late").inputStream.bufferedReader().readText().trim().toLongOrNull() ?: 0L else 0L
        Log.i("Daybook", "passes on to ${to.simpleName} after $late ms")
        if (late > 0) Handler(Looper.getMainLooper()).postDelayed(go, late) else go()
    }
}

/** One entry that shows the start, the day and the event itself, and isn't opened a second time while it is on top. */
class AllScreen : Screen("all") {
    private fun say() = when { intent.action == Intent.ACTION_MAIN -> "start"; intent.data?.pathSegments?.firstOrNull() == "time" -> "day"; else -> "event" }
    override fun text() = "Daybook: ${say()}"
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); intent = i; Log.i("Daybook", "all now ${say()}"); recreate() }
}
