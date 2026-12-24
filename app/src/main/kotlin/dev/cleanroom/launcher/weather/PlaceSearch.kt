package dev.cleanroom.launcher.weather

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.WeatherPlace
import dev.cleanroom.launcher.net.DebugKnobs
import dev.cleanroom.launcher.net.NetGate
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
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
 * the dialog is open ([NetGate.placeSearchOpen]). A failed search is a quiet line, never an error dialog.
 */
object PlaceSearch {
    const val DEBOUNCE_MS = 400L
    const val MIN_CHARS = 2

    fun show(activity: Activity, onChosen: (WeatherPlace) -> Unit) {
        val h = Handler(Looper.getMainLooper())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val api = OpenMeteo { DebugKnobs.endpoints() }
        val pad = activity.dpi(20f)
        val t = ThemeManager.current
        val field = EditText(activity).apply {
            hint = activity.getString(R.string.weather_place_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            setSingleLine(true)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            contentDescription = activity.getString(R.string.weather_place_hint)
        }
        val status = TextView(activity).apply {
            setTextColor(t.colors.textSecondary); textSize = 14f; typeface = ThemeKit.typeface(activity, t.type.body)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, activity.dpi(10f), 0, activity.dpi(6f))
            text = activity.getString(R.string.weather_search_short)
        }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, activity.dpi(8f), pad, 0)
            addView(field, LinearLayout.LayoutParams(-1, -2))
            addView(status, LinearLayout.LayoutParams(-1, -2))
            addView(ScrollView(activity).apply { addView(list); defaultFocusHighlightEnabled = false }, LinearLayout.LayoutParams(-1, activity.dpi(260f)))
        }
        val dialog = AlertDialog.Builder(activity).setTitle(R.string.weather_place_title).setView(body)
            .setNegativeButton(R.string.weather_card_close, null).create()

        var job: Job? = null
        var pending: Runnable? = null
        fun render(items: List<PlaceMatch>) {
            list.removeAllViews()
            for (m in items) list.addView(TextView(activity).apply {
                text = if (m.detail.isEmpty()) m.name else "${m.name}, ${m.detail}"
                textSize = 17f; setTextColor(t.colors.textPrimary); typeface = ThemeKit.typeface(activity, t.type.body)
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(0, activity.dpi(12f), 0, activity.dpi(12f))
                minimumHeight = activity.dpi(48f)
                isClickable = true
                setOnClickListener {
                    onChosen(WeatherPlace(m.name, m.lat, m.lon))
                    dialog.dismiss()
                }
            }, LinearLayout.LayoutParams(-1, -2))
        }
        fun search(text: String) {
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
        dialog.setOnDismissListener {
            NetGate.placeSearchOpen = false
            pending?.let { h.removeCallbacks(it) }
            scope.cancel()
        }
        NetGate.placeSearchOpen = true
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.show()
        ThemeKit.style(dialog, t)
    }
}
