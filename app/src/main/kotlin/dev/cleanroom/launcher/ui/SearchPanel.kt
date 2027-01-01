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
import dev.cleanroom.launcher.search.takesFocus
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager

/**
 * Search (spec 04). The field is at the top of the screen and the list runs down from it (task 031 A), or it stands just over the keyboard and the same
 * rows run upward from it (task 021, [fromBottom]). The keyboard never covers any of it.
 */
class SearchPanel(context: Context, adapter: RecyclerView.Adapter<*>) : LinearLayout(context) {

    var onQueryChanged: (String) -> Unit = {}
    var onGo: () -> Unit = {}
    /** Overflow button: quick way to the Search group of the launcher settings (spec 07 §7). */
    var onMore: (View) -> Unit = {}

    val results = SearchList(context).apply { defaultFocusHighlightEnabled = false }
    val field = EditText(context)
    private val clear = TextView(context)
    private var sidePad = 0
    /** Task 021: the results run upward from the field. */
    var fromBottom: Boolean
        get() = results.fromBottom
        set(v) { if (v != results.fromBottom) { results.fromBottom = v; spaces(); follow(edge); requestLayout() } }
    private lateinit var more: android.widget.ImageView
    /** The field and its buttons. */
    private lateinit var bar: LinearLayout

    init {
        orientation = VERTICAL
        isClickable = true; defaultFocusHighlightEnabled = false
        TouchShield.on(this)

        results.adapter = adapter
        results.clipToPadding = true
        results.itemAnimator = null
        results.layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        results.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, state: Int) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING && !fromBottom) hideKeyboard() // design choice (spec 04 §2); not from the bottom (021 D1)
            }
        })
        addView(results)

        // Horizontal bar follows the layout direction: [field with clear control at its end] [menu button].
        bar = LinearLayout(context).apply {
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
        bar.addView(more); results.before = more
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

    /** [edge]: what the navigation bar and the keyboard take of the lower end ([KeyboardEdge]); [up]: a keyboard is part of it. */
    fun applyInsets(left: Int, right: Int, top: Int, bar: Int, edge: Int) {
        lowest = bar + buttonGap()
        sides = left; sidesEnd = right; under = top; this.edge = edge
        spaces()
        follow(edge)
    }

    /** The field's place without a keyboard, px from the lower edge. A keyboard on its way in or out passes it without a jump. */
    private var lowest = 0
    /** A screen so low that two results need every dp beside a tall keyboard (021 C1). It goes by the screen alone, so nothing shifts while the keyboard moves. */
    private var low = false
    private var sides = 0; private var sidesEnd = 0; private var under = 0; private var edge = 0

    private fun spaces() {
        low = height in 1 until dpi(LOW_SCREEN)
        val small = dpi(if (low) 2f else 4f); val large = dpi(if (low) 2f else 8f)
        if (fromBottom) {
            results.setPadding(sides, under, sidesEnd, large)
            bar.setPadding(sides + dpi(16f), small, sidesEnd + dpi(16f), bar.paddingBottom)
        } else {
            bar.setPadding(sides + dpi(16f), under + dpi(if (low) 4f else 8f), sidesEnd + dpi(16f), small)
            results.setPadding(sides, large, sidesEnd, large)
        }
    }

    /** The field stays the second child wherever it stands, so that it keeps the focus and its text when the setting changes; a keyboard and a screen reader go by the places. */
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        if (fromBottom) { super.onLayout(changed, l, t, r, b); return }
        bar.layout(0, 0, bar.measuredWidth, bar.measuredHeight)
        results.layout(0, bar.height, results.measuredWidth, bar.height + results.measuredHeight)
    }

    /** Task 031 D: field and results [px] from their place, while search comes in; the background stays. */
    fun enter(px: Float) { bar.translationY = px; results.translationY = px }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (h != oh && low != (h < dpi(LOW_SCREEN))) post { spaces(); follow(edge) }
    }

    /**
     * C2: the field stands on [edge], and the list has the room above it; with the field at the top the list's room ends at [edge] (031 A2). This runs
     * in every frame of the keyboard's movement; the list is then laid out at its new height, which moves the rows it has and binds only those that come into view.
     */
    fun follow(edge: Int) {
        this.edge = edge
        val end = maxOf(edge, lowest)
        val pad = dpi(if (low) 4f else 8f) + end
        if (fromBottom && bar.paddingBottom != pad) bar.setPadding(bar.paddingLeft, bar.paddingTop, bar.paddingRight, pad)
        val room = if (fromBottom) 0 else end
        if (paddingBottom != room) setPadding(0, 0, 0, room)
    }

    /** It is drawn once, unseen, so that the first opening doesn't pay for that: no touch, no focus and no screen reader finds it. */
    var warming = false
        set(v) {
            field = v
            descendantFocusability = if (v) FOCUS_BLOCK_DESCENDANTS else FOCUS_BEFORE_DESCENDANTS
            importantForAccessibility = if (v) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
    override fun dispatchTouchEvent(ev: android.view.MotionEvent) = !warming && super.dispatchTouchEvent(ev)

    private var openedAt = 0L
    private val straight = HashSet<Int>()

    /**
     * 031 D: letters of a hardware keyboard that come right with the lift go into the field in their order (QA r41 part A, F1). The keyboard app is only
     * being started then: a letter that went by it came back after the next one, which had not. For this moment none goes by it.
     */
    override fun dispatchKeyEventPreIme(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_UP) return straight.remove(e.keyCode) || super.dispatchKeyEventPreIme(e)
        if (e.eventTime - openedAt > STRAIGHT_MS || !field.isFocused || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed || !e.isPrintingKey) return super.dispatchKeyEventPreIme(e)
        val c = e.unicodeChar
        if (c <= 32) return super.dispatchKeyEventPreIme(e) // a dead key too: its bit makes the number negative
        straight += e.keyCode
        val t = field.text; val a = field.selectionStart.coerceAtLeast(0); val b = field.selectionEnd.coerceAtLeast(0)
        t.replace(minOf(a, b), maxOf(a, b), String(Character.toChars(c)))
        return true
    }

    /** 021 D3, 031 A3: the arrows follow the screen from the field to the best match and on, and Tab goes the same way after the field's own buttons. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN && step(e)) return true
        return super.dispatchKeyEvent(e)
    }

    private fun step(e: KeyEvent): Boolean {
        val tab = e.keyCode == KeyEvent.KEYCODE_TAB
        val on = when {
            e.keyCode == (if (fromBottom) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN) || tab && !e.isShiftPressed -> true
            e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN || e.keyCode == KeyEvent.KEYCODE_DPAD_UP || tab -> false
            e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ->
                return results.focusedRow() >= 0 && results.sideways((e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) != (layoutDirection == LAYOUT_DIRECTION_RTL))
            else -> return false
        }
        val items = (results.adapter as? SearchAdapter)?.items ?: return false
        val own = listOf(field, clear, more).filter { it.visibility == VISIBLE }
        val row = results.focusedRow()
        if (row < 0) {
            val at = own.indexOfFirst { it.isFocused }
            if (tab) {
                own.getOrNull(if (on) at + 1 else at - 1)?.let { it.requestFocus(); return true }
                if (!on) return false
            } else if (!on) return false
            val first = items.indexOfFirst { it.takesFocus }
            if (first < 0) return on && !tab
            if (first == 0) results.focusRow(0) else { results.scrollToPosition(0); results.focusRow(first) }
            return true
        }
        val next = if (on) (row + 1 until items.size).firstOrNull { items[it].takesFocus } else (row - 1 downTo 0).firstOrNull { items[it].takesFocus }
        when {
            next != null -> results.focusRow(next)
            !on -> { results.leaveRows(); if (tab) own.last().requestFocus() else field.requestFocus() }
        }
        return true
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
        if (field.text.toString() != initial) field.setText(initial)
        field.setSelection(field.text.length)
        field.requestFocus()
        openedAt = android.os.SystemClock.uptimeMillis(); straight.clear()
        // Ask for the keyboard in the same frame as focus so it slides up without extra delay.
        WindowInsetsControllerCompat(window, field).show(WindowInsetsCompat.Type.ime())
        context.getSystemService(InputMethodManager::class.java).showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
    }

    /** Task 025 F3: [text] in the field without the focus, the keyboard or a search. */
    fun showText(text: String) {
        if (field.text.toString() == text) return
        val told = onQueryChanged
        onQueryChanged = {}
        field.setText(text)
        onQueryChanged = told
    }

    fun hideKeyboard() {
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
    }

    fun reset() {
        hideKeyboard()
        field.setText("")
        field.clearFocus()
    }

    private companion object { const val LOW_SCREEN = 600f
        /** Longer than it takes to start the keyboard app, and too soon for a person's first key. */
        const val STRAIGHT_MS = 300L }
}
