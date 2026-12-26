package dev.cleanroom.launcher.ui

import android.content.Context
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
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager

/**
 * Search state (spec 04): result list above, text field at the bottom just over the keyboard so the whole
 * panel sits in thumb reach. The list reads top to bottom (apps, contacts, settings, messages, web); the best app
 * match is its first row, at the top, where the keyboard never covers it.
 */
class SearchPanel(context: Context, adapter: RecyclerView.Adapter<*>) : LinearLayout(context) {

    var onQueryChanged: (String) -> Unit = {}
    var onGo: () -> Unit = {}
    /** Overflow button: quick way to the Search group of the launcher settings (spec 07 §7). */
    var onMore: (View) -> Unit = {}

    val results = SpringyRecyclerView(context).apply { defaultFocusHighlightEnabled = false }
    val field = EditText(context)
    private val clear = TextView(context)
    private var sidePad = 0
    private var bars = 0
    private var ime = 0
    private lateinit var more: android.widget.ImageView

    init {
        orientation = VERTICAL
        isClickable = true; defaultFocusHighlightEnabled = false
        TouchShield.on(this)

        results.layoutManager = LinearLayoutManager(context) // top to bottom: apps first, web last (answer 004 item 1)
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

        // Horizontal bar follows the layout direction: [field with clear control at its end] [menu button].
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dpi(16f), dpi(4f), dpi(16f), dpi(8f))
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        field.apply {
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR; textAlignment = View.TEXT_ALIGNMENT_VIEW_START // typed text reads in its own order (QA r23 usability 1)
            hint = context.getString(R.string.search_hint)
            textSize = 18f * UiScale.factor
            maxLines = 1
            isSingleLine = true
            // No auto-correction, no auto-capitalization, no personalized learning (spec 04 §2).
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            // Text and hint start at the start edge (also for English text in a right-to-left layout); the end padding keeps the clear control clear of the text.
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPaddingRelative(dpi(20f), 0, sdpi(52f), 0)
            minHeight = sdpi(52f)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sdpi(52f))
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
            textSize = 18f * UiScale.factor
            gravity = Gravity.CENTER
            contentDescription = context.getString(R.string.search_clear)
            visibility = GONE
            layoutParams = FrameLayout.LayoutParams(sdpi(52f), sdpi(52f), Gravity.END)
            setOnClickListener { field.setText("") } // clearing keeps search open and the keyboard up
        }
        val fieldBox = FrameLayout(context).apply { layoutParams = LayoutParams(0, sdpi(52f), 1f) }
        fieldBox.addView(field)
        fieldBox.addView(clear)
        bar.addView(fieldBox)
        more = android.widget.ImageView(context).apply {
            setImageResource(R.drawable.ic_more)
            contentDescription = context.getString(R.string.search_more_options)
            setPadding(dpi(12f), dpi(14f), dpi(12f), dpi(14f))
            layoutParams = LayoutParams(dpi(48f), sdpi(52f))
            setOnClickListener { onMore(it) }
        }
        bar.addView(more)
        addView(bar)
        applyTheme(ThemeManager.current)
    }

    /** Task 007 B: scrim, field, clear control and menu icon follow the theme (live); the result rows re-read it when re-bound. */
    fun applyTheme(t: Theme) {
        background = dev.cleanroom.launcher.theme.HomeKit.layer(context, t, t.colors.scrimPanel) // task 008: covered in Pure black and Paper
        field.setHintTextColor(t.colors.textSecondary)
        field.setTextColor(t.colors.textPrimary)
        field.typeface = ThemeKit.typeface(context, t.type.body)
        field.background = dev.cleanroom.launcher.theme.HomeKit.surface(context, t, t.colors.field, context.dp(t.shapes.fieldDp), trim = false)
        clear.setTextColor(t.colors.textPrimary)
        ThemeKit.tintIcon(more, t.colors.homeText)
        (results.adapter as? SearchAdapter)?.applyTheme()
    }

    fun applyInsets(left: Int, right: Int, top: Int, bottomBars: Int, imeBottom: Int) {
        bars = bottomBars; ime = imeBottom
        results.setPadding(left, top, right, dpi(8f))
        (getChildAt(1) as View).setPadding(left + dpi(16f), dpi(4f), right + dpi(16f), dpi(8f) + if (imeBottom > 0) maxOf(bottomBars, imeBottom) else bottomBars + buttonGap())
    }

    /**
     * With three-button navigation the buttons can be drawn above the inset frame the platform reports (seen: 60 px inset,
     * icons from 20 px above it), so keep 12 dp more clear while the keyboard is down; gesture navigation needs none.
     */
    private fun buttonGap(): Int {
        val mode = android.provider.Settings.Secure.getInt(context.contentResolver, "navigation_mode", 0)
        return if (mode == 2) 0 else dpi(12f)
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
