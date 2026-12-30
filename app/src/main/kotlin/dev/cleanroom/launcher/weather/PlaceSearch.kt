package dev.cleanroom.launcher.weather

import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.WeatherPlace
import dev.cleanroom.launcher.net.DebugKnobs
import dev.cleanroom.launcher.net.NetGate
import dev.cleanroom.launcher.settings.PanelScope
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.dpi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Task 005 B2: the place search. A text field; while the user types (after ~400 ms of quiet, from 2 characters) the typed text
 * goes to Open-Meteo's geocoding and the matches are listed as "name, detail". The network is open to this purpose only while
 * weather is on, or the section is the question the weather switch asked ([NetGate.turningOn]). A failed search is a quiet line, never an error dialog.
 */
object PlaceSearch {
    const val DEBOUNCE_MS = 400L
    const val MIN_CHARS = 2

    /** The search as the content of an expanded settings section (task 012 C); [onChosen] gets the picked place. [turningOn]: the weather switch asked for it; [typing]: the keyboard comes at once, as there is no place yet. */
    fun panel(p: PanelScope, turningOn: Boolean, typing: Boolean, onChosen: (WeatherPlace) -> Unit): View {
        val activity = p.activity
        val h = Handler(Looper.getMainLooper())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val api = OpenMeteo { DebugKnobs.endpoints() }
        val t = p.theme
        val field = EditText(activity).apply {
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR; textAlignment = View.TEXT_ALIGNMENT_VIEW_START // typed text reads in its own order (QA r23 usability 1)
            hint = activity.getString(R.string.weather_place_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            setSingleLine(true)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            ThemeKit.styleField(this, t)
            minimumHeight = activity.dpi(48f)
        }
        val status = p.views.panelText(activity.getString(R.string.weather_search_short)).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(p.views.panelBox().apply { addView(field, LinearLayout.LayoutParams(-1, -2)); addView(status, LinearLayout.LayoutParams(-1, -2)) })
            addView(list, LinearLayout.LayoutParams(-1, -2))
        }

        var job: Job? = null
        var pending: Runnable? = null
        fun render(items: List<PlaceMatch>) {
            list.removeAllViews()
            for (m in items) list.addView(p.views.plainRow(m.name, m.detail) { p.close(); onChosen(WeatherPlace(m.name, m.lat, m.lon)) }, LinearLayout.LayoutParams(-1, -2))
        }
        fun search(text: String) {
            if (!p.isOpen()) return // the section is closing: nothing more is sent (answer 020 §2)
            job?.cancel()
            status.text = activity.getString(R.string.weather_search_busy)
            job = scope.launch {
                val r = withContext(Dispatchers.IO) { try { api.search(text, Locale.getDefault()) } catch (e: Exception) { null } }
                render(r ?: emptyList())
                status.text = when {
                    r == null -> activity.getString(R.string.weather_search_fail)
                    r.isEmpty() -> activity.getString(R.string.weather_search_none)
                    else -> ""
                }
                status.visibility = if (status.text.isEmpty()) View.GONE else View.VISIBLE
            }
        }
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) {
                pending?.let { h.removeCallbacks(it) }
                job?.cancel()
                val t = e?.toString()?.trim().orEmpty()
                if (t.length < MIN_CHARS) { render(emptyList()); status.visibility = View.VISIBLE; status.text = activity.getString(R.string.weather_search_short); return }
                pending = Runnable { search(t) }.also { h.postDelayed(it, DEBOUNCE_MS) }
            }
        })
        // Leaving the screen (Home, another app) keeps the section but drops what was still to be sent or answered. At the pause: the
        // stop can come a second later, after the typing delay has run out.
        val leaving = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                pending?.let { h.removeCallbacks(it) }
                job?.cancel()
                if (status.text == activity.getString(R.string.weather_search_busy)) status.visibility = View.GONE
                NetGate.turningOn = false
            } else if (event == Lifecycle.Event.ON_RESUME && body.isAttachedToWindow) NetGate.turningOn = turningOn
        }
        val lifecycle = (activity as? LifecycleOwner)?.lifecycle
        body.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                NetGate.turningOn = turningOn
                lifecycle?.addObserver(leaving)
                if (typing) body.post { if (field.isAttachedToWindow && field.requestFocus()) activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.showSoftInput(field, 0) }
            }
            override fun onViewDetachedFromWindow(v: View) {
                NetGate.turningOn = false
                lifecycle?.removeObserver(leaving)
                pending?.let { h.removeCallbacks(it) }
                scope.cancel()
            }
        })
        return body
    }
}
