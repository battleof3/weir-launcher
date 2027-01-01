package dev.cleanroom.launcher.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.text.BidiFormatter
import android.text.InputType
import android.text.TextDirectionHeuristics
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.CustomAccent
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.PickerPaint
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Task 028: what the picker keeps as long as the settings page is open: its color as hue, saturation and lightness, and
 * whether it was opened or closed by a tap ([open] null: open where the custom color is chosen).
 */
class PickerState {
    val hsl = CustomAccent.Hsl()
    var open: Boolean? = null
    fun clear() { hsl.restore(floatArrayOf(0f, 0f, 0f)); open = null }
    fun save() = Bundle().apply { putFloatArray("hsl", hsl.save()); open?.let { putBoolean("open", it) } }
    fun restore(b: Bundle?) {
        if (b == null) return
        hsl.restore(b.getFloatArray("hsl"))
        open = if (b.containsKey("open")) b.getBoolean("open") else null
    }
}

/** Latin text such as a hex value keeps its order in right-to-left sentences. */
fun hexText(color: Int): String = BidiFormatter.getInstance().unicodeWrap(CustomAccent.format(color), TextDirectionHeuristics.LTR)

/**
 * Task 028 B: the picker below the accent circles: the wheel, the slider for lightness, the chosen color and the color on
 * this theme, and the hex field. [change]: the color changed; [dragging] while a finger is still on the wheel or the slider,
 * and nothing is to be stored then. [commit]: store it.
 */
class CustomPicker(
    private val c: Context, private val t: Theme, private val views: SettingsViews, private val state: PickerState,
    private val change: (color: Int, dragging: Boolean) -> Unit, private val commit: (color: Int) -> Unit,
    /** The wheel or the slider changed the color, before [change] says to which (025 F: the page may turn transparent; never for a typed value). */
    private val used: () -> Unit = {},
) : LinearLayout(c) {
    private val focusMark = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val wheel = Wheel()
    private val slider = Slider()
    private val field = EditText(c)
    private val error: TextView
    private val chosenChip = Chip()
    private val themeChip = Chip()
    private val themeColumn: View
    private val lighter: TextView
    private val darker: TextView
    private var adjusted: Int = state.hsl.color
    /** The text of the field is being set here, not typed. */
    private var writing = false
    private var dragging = false
    /** The adjusted color and its line that were last spoken (or on show when the picker opened). */
    private var said: String? = null
    private val announce = Runnable {
        val shown = adjustedLine()?.text
        said = shown?.let { spoken(it) }
        @Suppress("DEPRECATION") if (shown != null) announceForAccessibility(shown)
    }
    private val color get() = state.hsl.color

    init {
        orientation = VERTICAL
        setPadding(0, c.dpi(8f), 0, 0)
        addView(wheel, LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        addView(slider, LayoutParams(-1, c.dpi(48f)).apply { topMargin = c.dpi(8f) })

        fun column(chip: Chip, caption: Int) = LinearLayout(c).apply {
            orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            addView(chip, LayoutParams(c.dpi(64f), c.dpi(40f)))
            addView(views.panelText(c.getString(caption)).apply { gravity = Gravity.CENTER_HORIZONTAL; textAlignment = View.TEXT_ALIGNMENT_CENTER; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }, LayoutParams(-1, -2))
        }
        themeColumn = column(themeChip, R.string.picker_on_theme)
        addView(LinearLayout(c).apply {
            orientation = HORIZONTAL; isBaselineAligned = false
            addView(column(chosenChip, R.string.picker_chosen), LayoutParams(0, -2, 1f))
            addView(themeColumn, LayoutParams(0, -2, 1f))
        }, LayoutParams(-1, -2).apply { topMargin = c.dpi(8f) })
        // Both lines take their room from the start, so that nothing below moves when one shows.
        lighter = views.panelText(c.getString(R.string.picker_lighter))
        darker = views.panelText(c.getString(R.string.picker_darker))
        addView(FrameLayout(c).apply { addView(lighter); addView(darker) }, LayoutParams(-1, -2))

        val label = views.panelText(c.getString(R.string.picker_hex), secondary = false)
        label.labelFor = R.id.picker_hex
        addView(label, LayoutParams(-1, -2))
        field.apply {
            id = R.id.picker_hex
            tag = "keep:picker_hex"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setSingleLine(true)
            textDirection = TEXT_DIRECTION_LTR; textAlignment = TEXT_ALIGNMENT_GRAVITY; gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL // a hex value reads from left to right
            setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp)
            typeface = ThemeKit.typeface(c, t.type.body); setTextColor(t.colors.textPrimary)
            background = HomeKit.cardField(c, t)
            ThemeKit.styleField(this, t)
            minHeight = c.dpi(48f)
            setPadding(c.dpi(14f), c.dpi(8f), c.dpi(14f), c.dpi(8f))
            setOnEditorActionListener { _, action, e ->
                // The keyboard's Done, or Enter on a hardware one.
                if (action != EditorInfo.IME_ACTION_DONE && e?.keyCode != KeyEvent.KEYCODE_ENTER) return@setOnEditorActionListener false
                if (e == null || e.action == KeyEvent.ACTION_DOWN) leaveField()
                true
            }
            setOnFocusChangeListener { _, on -> if (!on) left() }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, n: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, before: Int, n: Int) {}
                override fun afterTextChanged(e: android.text.Editable?) { if (!writing) typed(e?.toString().orEmpty()) }
            })
        }
        addView(field, LayoutParams(c.dpi(200f), -2))
        error = views.panelText(c.getString(R.string.picker_hex_error)).apply { visibility = INVISIBLE; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE }
        addView(error, LayoutParams(-1, -2))
        write()
        show()
    }

    /** The color stored (or started from) is [rgb]; the same color leaves the handle and the field as they are. */
    fun follow(rgb: Int) {
        if (dragging) return
        if (state.hsl.color != rgb) { state.hsl.set(rgb); write() }
        show()
    }

    /** The color as it looks on the current theme. */
    fun onTheme(rgb: Int) { adjusted = rgb; show() }

    private fun write() {
        writing = true
        field.setText(CustomAccent.format(color))
        writing = false
    }

    private fun show() {
        val rgb = color
        chosenChip.set(rgb, c.getString(R.string.picker_chosen_color, hexText(rgb)))
        val differs = adjusted != rgb
        themeChip.set(adjusted, c.getString(R.string.picker_on_theme_color, hexText(adjusted)))
        themeColumn.visibility = if (differs) VISIBLE else INVISIBLE
        val up = Contrast.luminance(adjusted) > Contrast.luminance(rgb)
        lighter.visibility = if (differs && up) VISIBLE else INVISIBLE
        darker.visibility = if (differs && !up) VISIBLE else INVISIBLE
        wheel.changed(); slider.changed()
        // Said once the value rests, not at every step of a drag.
        removeCallbacks(announce)
        val says = if (!differs) null else c.getString(if (up) R.string.picker_lighter else R.string.picker_darker)
        val now = says?.let { spoken(it) }
        if (now != said) { if (now != null && isAttachedToWindow) postDelayed(announce, REST_MS) else said = now }
    }

    private fun spoken(line: CharSequence) = "$color $line"

    private fun adjustedLine() = if (lighter.visibility == VISIBLE) lighter else if (darker.visibility == VISIBLE) darker else null

    // ------------------------------------------------------------------ changes

    /** A change by the wheel, the slider or a key. */
    private fun moved(drag: Boolean) {
        dragging = drag
        error.visibility = INVISIBLE
        write(); show()
        used()
        change(color, drag)
        if (!drag) commit(color)
    }

    /** The finger lifted (or was taken away) from the wheel or the slider. */
    private fun lifted() {
        if (!dragging) return
        dragging = false
        commit(color)
    }

    private fun typed(text: String) {
        if (CustomAccent.entry(text) == CustomAccent.Entry.WRONG) say() else error.visibility = INVISIBLE
        val rgb = CustomAccent.parse(text) ?: return
        state.hsl.set(rgb)
        show()
        change(rgb, false)
        commit(rgb)
    }

    /** The user leaves the field: a wrong or unfinished entry gives way to the present color, and the line says why. */
    private fun left() {
        if (CustomAccent.parse(field.text.toString()) != null) return
        write()
        say()
    }

    /** The line below the field, brought above the keyboard if that covers it. */
    private fun say() {
        error.visibility = VISIBLE
        error.post { error.requestRectangleOnScreen(Rect(0, 0, error.width, error.height), false) }
    }

    private fun leaveField() {
        if (!field.hasFocus()) return
        c.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        field.clearFocus()
    }

    override fun onDetachedFromWindow() { lifted(); removeCallbacks(announce); super.onDetachedFromWindow() }
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (!has) lifted() }

    // ------------------------------------------------------------------ controls

    /** A square outline or ring around the keyboard's control, in the page's text color with its background inside: one of them shows. */
    private fun focusRing(canvas: Canvas, x: Float, y: Float, r: Float) {
        focusMark.strokeWidth = c.dp(5f); focusMark.color = t.colors.textPrimary; canvas.drawCircle(x, y, r, focusMark)
        focusMark.strokeWidth = c.dp(2f); focusMark.color = t.colors.background; canvas.drawCircle(x, y, r, focusMark)
    }

    /** One of the three values as screen readers and the keyboard know it. */
    private fun control(v: View, name: Int, max: Int, now: () -> Int, spoken: () -> String, step: (Int) -> Unit, set: (Int) -> Unit) {
        v.isFocusable = true
        v.defaultFocusHighlightEnabled = false
        v.tag = "keep:picker_$name"
        v.contentDescription = c.getString(name)
        v.setOnKeyListener { view, key, e ->
            // Right is more, except on the slider in right-to-left, which is mirrored; up and down move the focus on.
            val mirrored = view === slider && view.layoutDirection == LAYOUT_DIRECTION_RTL
            val by = when (key) {
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (mirrored) -1 else 1
                KeyEvent.KEYCODE_DPAD_LEFT -> if (mirrored) 1 else -1
                KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_EQUALS, KeyEvent.KEYCODE_NUMPAD_ADD -> 1
                KeyEvent.KEYCODE_MINUS, KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> -1
                else -> 0
            }
            if (by == 0) return@setOnKeyListener false
            if (e.action == KeyEvent.ACTION_DOWN) step(by)
            true
        }
        ViewCompat.setAccessibilityDelegate(v, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.SeekBar"
                info.rangeInfo = AccessibilityNodeInfoCompat.RangeInfoCompat.obtain(AccessibilityNodeInfoCompat.RangeInfoCompat.RANGE_TYPE_INT, 0f, max.toFloat(), now().toFloat())
                if (Build.VERSION.SDK_INT >= 30) info.stateDescription = spoken()
                else info.contentDescription = c.getString(R.string.picker_named_value, c.getString(name), spoken())
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_FORWARD)
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_BACKWARD)
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_PROGRESS)
                info.isScrollable = true
            }
            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                when (action) {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> step(1)
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> step(-1)
                    android.R.id.accessibilityActionSetProgress -> set(args?.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)?.roundToInt() ?: return false)
                    else -> return super.performAccessibilityAction(host, action, args)
                }
                return true
            }
        })
    }

    private fun spokenHue(): String {
        val h = state.hsl.hue.roundToInt() % 360
        return c.getString(R.string.picker_hue_value, h, c.resources.getStringArray(R.array.picker_hue_words)[CustomAccent.hueWord(h.toFloat())])
    }
    private fun percent(v: Float) = (v * 100).roundToInt()
    private fun spokenPercent(v: Float) = c.getString(R.string.picker_percent_value, percent(v))

    /** Tells a screen reader that a control's value changed, if it is on it. */
    private fun said(v: View) {
        v.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SELECTED)
        if (Build.VERSION.SDK_INT >= 30) v.stateDescription = if (v === slider) spokenPercent(state.hsl.lightness) else if (v.id == R.id.picker_hue) spokenHue() else spokenPercent(state.hsl.saturation)
    }

    /** The wheel with its two controls, hue (all of it) and saturation (its middle). Never mirrored. */
    private inner class Wheel : ViewGroup(c) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val picture = PickerPaint.Wheel()
        private val hue = View(c).apply { id = R.id.picker_hue }
        private val saturation = View(c).apply { id = R.id.picker_saturation }
        private val margin = c.dp(14f)
        private var claimed = false

        init {
            setWillNotDraw(false)
            layoutDirection = LAYOUT_DIRECTION_LTR
            addView(hue); addView(saturation)
            control(hue, R.string.picker_hue, 359, { state.hsl.hue.roundToInt() % 360 }, ::spokenHue,
                { by -> state.hsl.wheel(state.hsl.hue + by * CustomAccent.STEP_HUE, state.hsl.saturation); moved(false); said(hue) },
                { v -> state.hsl.wheel(v.toFloat(), state.hsl.saturation); moved(false); said(hue) })
            control(saturation, R.string.picker_saturation, 100, { percent(state.hsl.saturation) }, { spokenPercent(state.hsl.saturation) },
                { by -> state.hsl.wheel(state.hsl.hue, state.hsl.saturation + by * CustomAccent.STEP); moved(false); said(saturation) },
                { v -> state.hsl.wheel(state.hsl.hue, v / 100f); moved(false); said(saturation) })
            for (v in listOf(hue, saturation)) v.setOnFocusChangeListener { _, _ -> invalidate() }
            hue.nextFocusDownId = R.id.picker_saturation; hue.nextFocusForwardId = R.id.picker_saturation
            saturation.nextFocusUpId = R.id.picker_hue; saturation.nextFocusDownId = R.id.picker_lightness; saturation.nextFocusForwardId = R.id.picker_lightness
            saturation.accessibilityTraversalAfter = R.id.picker_hue
        }

        private val radius get() = width / 2f - margin

        fun changed() {
            if (Build.VERSION.SDK_INT >= 30) { hue.stateDescription = spokenHue(); saturation.stateDescription = spokenPercent(state.hsl.saturation) }
            invalidate()
        }

        override fun onMeasure(w: Int, h: Int) {
            val size = minOf(MeasureSpec.getSize(w), c.dpi(WHEEL_DP))
            val half = MeasureSpec.makeMeasureSpec(size / 2, MeasureSpec.EXACTLY)
            hue.measure(MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY))
            saturation.measure(half, half)
            setMeasuredDimension(size, size)
        }

        override fun onLayout(changed: Boolean, l: Int, top: Int, r: Int, b: Int) {
            hue.layout(0, 0, r - l, b - top)
            val q = (r - l) / 4
            saturation.layout(q, q, q + saturation.measuredWidth, q + saturation.measuredHeight)
        }

        override fun onDraw(canvas: Canvas) {
            val m = width / 2f; val r = radius
            picture.draw(canvas, m, m, r)
            if (hue.isFocused) focusRing(canvas, m, m, r + c.dp(7f))
            if (saturation.isFocused) focusRing(canvas, m, m, width / 4f)
            val a = Math.toRadians(state.hsl.hue.toDouble())
            val x = m + (cos(a) * r * state.hsl.saturation).toFloat(); val y = m + (sin(a) * r * state.hsl.saturation).toFloat()
            PickerPaint.handle(canvas, paint, x, y, c.dp(12f), Contrast.hsl(state.hsl.hue, state.hsl.saturation, 0.5f), c.dp(1f))
        }

        /** A drag that starts in the wheel is the wheel's until the finger lifts; beside it the page scrolls. */
        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked != MotionEvent.ACTION_DOWN) return claimed
            claimed = hypot(ev.x - width / 2f, ev.y - height / 2f) <= radius + margin
            return claimed
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!claimed) return false
                    parent.requestDisallowInterceptTouchEvent(true)
                    leaveField()
                    touch(ev)
                }
                MotionEvent.ACTION_MOVE -> if (claimed) touch(ev)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (claimed) lifted(); claimed = false }
            }
            return true
        }

        private fun touch(ev: MotionEvent) {
            val dx = ev.x - width / 2f; val dy = ev.y - height / 2f
            val s = (hypot(dx, dy) / radius).coerceAtMost(1f)
            // In the very middle there is no direction: the hue stays.
            val h = if (dx == 0f && dy == 0f) state.hsl.hue else Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
            state.hsl.wheel(h, s)
            moved(true)
        }
    }

    /** Lightness from black to white, mirrored in right-to-left. A finger that moves up or down scrolls the page instead. */
    private inner class Slider : View(c) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val track = PickerPaint.Lightness()
        private val box = RectF()
        private val slop = ViewConfiguration.get(c).scaledTouchSlop
        private var downX = 0f
        private var claimed = false
        private val knob = c.dp(12f)
        private val rtl get() = layoutDirection == LAYOUT_DIRECTION_RTL

        init {
            id = R.id.picker_lightness
            control(this, R.string.picker_lightness, 100, { percent(state.hsl.lightness) }, { spokenPercent(state.hsl.lightness) },
                { by -> state.hsl.light(state.hsl.lightness + by * CustomAccent.STEP); moved(false); said(this) },
                { v -> state.hsl.light(v / 100f); moved(false); said(this) })
            setOnFocusChangeListener { _, _ -> invalidate() }
            nextFocusUpId = R.id.picker_saturation; nextFocusDownId = R.id.picker_hex; nextFocusForwardId = R.id.picker_hex
        }

        fun changed() {
            if (Build.VERSION.SDK_INT >= 30) stateDescription = spokenPercent(state.hsl.lightness)
            invalidate()
        }

        private val from get() = knob + c.dp(4f)

        override fun onDraw(canvas: Canvas) {
            val y = height / 2f
            box.set(from - c.dp(8f), y - c.dp(8f), width - from + c.dp(8f), y + c.dp(8f))
            track.draw(canvas, box, state.hsl.hue, state.hsl.saturation, rtl)
            val l = state.hsl.lightness
            val x = from + (width - 2 * from) * (if (rtl) 1f - l else l)
            if (isFocused) focusRing(canvas, x, y, knob + c.dp(5f))
            PickerPaint.handle(canvas, paint, x, y, knob, color, c.dp(1f))
        }

        private fun apply(x: Float) {
            val at = ((x - from) / (width - 2 * from).coerceAtLeast(1f)).coerceIn(0f, 1f)
            state.hsl.light(if (rtl) 1f - at else at)
            moved(true)
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = ev.x; claimed = false; leaveField() }
                MotionEvent.ACTION_MOVE -> {
                    if (!claimed && abs(ev.x - downX) > slop) { claimed = true; parent.requestDisallowInterceptTouchEvent(true) }
                    if (claimed) apply(ev.x)
                }
                MotionEvent.ACTION_UP -> { apply(ev.x); lifted() } // a tap sets the place too
                MotionEvent.ACTION_CANCEL -> lifted()
            }
            return true
        }
    }

    /** One of the two colors shown side by side, with a thin edge so that it is seen on a page of its own color. */
    private inner class Chip : View(c) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = c.dp(1f) }
        fun set(rgb: Int, name: String) {
            fill.color = rgb; edge.color = Contrast.ensure(t.colors.background, t.colors.background, 3.0); contentDescription = name
            isFocusable = false; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
            invalidate()
        }
        override fun onDraw(canvas: Canvas) {
            val h = edge.strokeWidth / 2f; val r = c.dp(8f)
            canvas.drawRoundRect(h, h, width - h, height - h, r, r, fill) // theme-ok: a sample of the color itself
            canvas.drawRoundRect(h, h, width - h, height - h, r, r, edge) // theme-ok: a sample of the color itself
        }
    }

    /** The whole picker is brought on the screen, as far as it fits. */
    fun reveal() = post { requestRectangleOnScreen(Rect(0, 0, width, height), false) }

    companion object {
        const val WHEEL_DP = 244f
        private const val REST_MS = 700L
    }
}
