package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.R

/**
 * Search state (spec 04): result list above, text field at the bottom just over the keyboard so the whole
 * panel sits in thumb reach. The list is laid out from the bottom so the top result (the one Go launches)
 * is always right next to the field and never under the keyboard.
 */
class SearchPanel(context: Context, adapter: RecyclerView.Adapter<*>) : LinearLayout(context) {

    var onQueryChanged: (String) -> Unit = {}
    var onGo: () -> Unit = {}
    /** Overflow button: quick way to the Search group of the launcher settings (spec 07 §7). */
    var onMore: (View) -> Unit = {}

    val results = RecyclerView(context).apply { defaultFocusHighlightEnabled = false }
    val field = EditText(context)
    private val clear = TextView(context)
    private var sidePad = 0
    private var bars = 0
    private var ime = 0

    init {
        orientation = VERTICAL
        setBackgroundColor(context.getColor(R.color.scrim_panel))
        isClickable = true

        results.layoutManager = LinearLayoutManager(context, RecyclerView.VERTICAL, true) // reversed: position 0 next to the field (see SearchStack)
        results.adapter = adapter
        results.clipToPadding = true
        results.itemAnimator = null
        results.layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        results.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, state: Int) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) hideKeyboard() // design choice (spec 04 §2)
            }
        })
        addView(results)

        val bar = FrameLayout(context).apply {
            setPadding(dpi(16f), dpi(4f), dpi(16f), dpi(8f))
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        field.apply {
            hint = context.getString(R.string.search_hint)
            setHintTextColor(context.getColor(R.color.on_surface_dim))
            setTextColor(Color.WHITE)
            textSize = 18f
            maxLines = 1
            isSingleLine = true
            // No auto-correction, no auto-capitalisation, no personalised learning (spec 04 §2).
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            background = GradientDrawable().apply { setColor(0xFF2C3238.toInt()); cornerRadius = context.dp(28f) }
            setPadding(dpi(20f), 0, dpi(52f), 0)
            minHeight = dpi(52f)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(52f)).apply { marginEnd = dpi(48f) }
            setOnEditorActionListener { _, actionId, ev ->
                val enter = ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN
                if (actionId == EditorInfo.IME_ACTION_GO || enter) { onGo(); true } else ev?.keyCode == KeyEvent.KEYCODE_ENTER
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    clear.visibility = if (s.isNullOrEmpty()) GONE else VISIBLE
                    onQueryChanged(s?.toString().orEmpty())
                }
            })
        }
        clear.apply {
            text = "✕"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            contentDescription = context.getString(R.string.search_clear)
            visibility = GONE
            layoutParams = FrameLayout.LayoutParams(dpi(52f), dpi(52f), Gravity.END).apply { marginEnd = dpi(48f) }
            setOnClickListener { field.setText("") } // clearing keeps search open and the keyboard up
        }
        bar.addView(field)
        bar.addView(clear)
        val more = android.widget.ImageView(context).apply {
            setImageResource(R.drawable.ic_more)
            contentDescription = context.getString(R.string.search_more_options)
            setPadding(dpi(12f), dpi(14f), dpi(12f), dpi(14f))
            layoutParams = FrameLayout.LayoutParams(dpi(48f), dpi(52f), Gravity.END)
            setOnClickListener { onMore(it) }
        }
        bar.addView(more)
        addView(bar)
    }

    fun applyInsets(left: Int, right: Int, top: Int, bottomBars: Int, imeBottom: Int) {
        bars = bottomBars; ime = imeBottom
        results.setPadding(left, top, right, dpi(8f))
        (getChildAt(1) as View).setPadding(left + dpi(16f), dpi(4f), right + dpi(16f), dpi(8f) + maxOf(bottomBars, imeBottom))
    }

    fun open(initial: String, window: android.view.Window) {
        field.setText(initial)
        field.setSelection(field.text.length)
        field.requestFocus()
        // Ask for the keyboard in the same frame as focus so it slides up without extra delay.
        WindowInsetsControllerCompat(window, field).show(WindowInsetsCompat.Type.ime())
        context.getSystemService(InputMethodManager::class.java).showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
    }

    fun hideKeyboard() {
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
    }

    fun reset() {
        hideKeyboard()
        field.setText("")
        field.clearFocus()
    }
}
