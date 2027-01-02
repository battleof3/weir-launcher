package dev.cleanroom.launcher.settings

import android.app.Activity
import android.graphics.Paint
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit

/**
 * Task 007 A2/B2: builds the views of the settings screens from a [Theme]. Every color, font and radius comes from the theme;
 * the screen builds a new [SettingsViews] when the theme changes and renders again.
 */
class SettingsViews(private val a: Activity, private val t: Theme,
    /** From a row's text to the edge of what holds it: the screen, or a card ([card]), which has [CARD_DP] around it. */
    private val pad: Float = 24f) {
    /** Task 025 F: a control changes something: its view, the setting it belongs to where that isn't the row's own, whether it is a slider, and the change. */
    fun interface Used { fun by(v: View, part: String?, slider: Boolean, change: () -> Unit) }
    var used = Used { _, _, _, change -> change() }

    private fun dp(v: Float) = (v * a.resources.displayMetrics.density).toInt()
    /** The room beside a row's text, for contents that are laid out elsewhere. */
    val padPx get() = dp(pad)
    private val lp = { w: Int, h: Int -> LinearLayout.LayoutParams(w, h) }

    private fun text(sp: Float, color: Int) = TextView(a).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color)
        typeface = ThemeKit.typeface(a, t.type.body)
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }

    /** Task 028: marks a text drawn in the accent, which follows a picked color in place ([follow]). */
    private fun TextView.inAccent(): TextView = apply { setTag(R.id.accent_role, true) }

    /** Task 028: [v] and everything in it takes this theme's accent: the marked texts and the switches. */
    fun follow(v: View) {
        if (v is Switch) ThemeKit.tintSwitch(v, t)
        else if (v is TextView && v.getTag(R.id.accent_role) != null) v.setTextColor(t.colors.accent)
        if (v is ViewGroup) for (n in 0 until v.childCount) follow(v.getChildAt(n))
    }

    private fun View.pressable() {
        background = ThemeKit.ripple(t.colors.ripple)
        defaultFocusHighlightEnabled = false
        isClickable = true
    }

    /** A dimmed row: nothing happens on it, but a screen reader stops there once and reads it with its reason, as disabled. */
    private fun View.resting() { isEnabled = false; isClickable = false; ViewCompat.setScreenReaderFocusable(this, true); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES }

    /** Back arrow and a title (a heading for screen readers). [onBack] leaves the screen or returns to the first one. */
    fun titleBar(title: CharSequence, onBack: () -> Unit): View {
        val bar = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(8f), dp(8f), dp(24f), dp(8f))
        }
        bar.addView(ImageButton(a).apply {
            setImageResource(R.drawable.ic_arrow_back)
            ThemeKit.tintIcon(this, t.colors.textPrimary)
            contentDescription = a.getString(R.string.settings_back)
            background = ThemeKit.rippleOval(t.colors.ripple)
            setOnClickListener { onBack() }
        }, lp(dp(48f), dp(48f)))
        bar.addView(text(t.type.titleSp, t.colors.textPrimary).apply {
            this.text = title; setPaddingRelative(dp(8f), 0, 0, 0)
            // A title a little too long for one line in a wide font is made smaller, down to 80 %; past that it goes on a second line (QA r21 p1).
            val room = a.resources.displayMetrics.widthPixels - dp(8f + 48f + 8f + 24f)
            val w = paint.measureText(title, 0, title.length)
            if (w > room && w * 0.8f <= room) setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize * room / w * 0.99f)
            ViewCompat.setAccessibilityHeading(this, true)
        })
        return bar
    }

    /** The first screen's field for searching the launcher's own settings (A3). */
    fun searchField(query: String, onChange: (String) -> Unit): EditText = EditText(a).apply {
        hint = a.getString(R.string.settings_search_hint)
        setText(query)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        setSingleLine(true)
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR; textAlignment = View.TEXT_ALIGNMENT_VIEW_START // typed text reads in its own order (QA r23 usability 1)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp)
        background = dev.cleanroom.launcher.theme.HomeKit.surface(a, t, t.colors.field, ThemeKit.dp(a, t.shapes.fieldDp), trim = false)
        ThemeKit.styleField(this, t) // after the fill: a filled field takes no control tint
        setPaddingRelative(dp(14f), dp(10f), dp(14f), dp(10f))
        compoundDrawablePadding = dp(10f)
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_cat_search, 0, 0, 0)
        compoundDrawableTintList = android.content.res.ColorStateList.valueOf(t.colors.textSecondary)
        addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: android.text.Editable?) { onChange(e?.toString().orEmpty()) }
        })
    }

    fun searchFieldParams() = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        setMargins(dp(16f), dp(4f), dp(16f), dp(8f))
    }

    /** A section header: accent, small caps, a heading for screen readers. */
    fun sectionHeader(title: CharSequence): TextView = text(t.type.captionSp, t.colors.accent).inAccent().apply {
        text = title; isAllCaps = true
        setPaddingRelative(dp(24f), dp(24f), dp(24f), dp(6f))
        ViewCompat.setAccessibilityHeading(this, true)
    }

    /**
     * Task 025 A3: a card: its rows on one surface, a thin line between them. It is filled, rounded and edged like the theme's own sheets; where a
     * theme's surface has the page's color, an edge of the theme's line color makes the card.
     */
    fun card(): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        val radius = ThemeKit.dp(a, t.shapes.cardDp)
        background = dev.cleanroom.launcher.theme.HomeKit.settingsCard(a, t, radius)
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, radius); o.alpha = 0f } // theme-ok: the theme's own radius
        }
        clipToOutline = true
        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        dividerDrawable = android.graphics.drawable.InsetDrawable(object : android.graphics.drawable.ColorDrawable(t.colors.divider) { override fun getIntrinsicHeight() = maxOf(1, dp(0.75f)) }, dp(pad), 0, dp(pad), 0)
    }

    fun cardParams() = lp(-1, -2).apply { setMargins(dp(CARD_DP), 0, dp(CARD_DP), 0) }

    /** Task 025 A1: Simple and Advanced side by side, the current one marked, with a line below that says what it does. */
    fun modeSwitch(advanced: Boolean, onPick: (Boolean) -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(CARD_DP), 0, dp(CARD_DP), 0)
        val names = listOf(R.string.mode_simple, R.string.mode_advanced).map { a.getString(it) }
        val beside = onOneLine(names.map { n -> names.maxBy { it.length }.takeIf { it.length > n.length } ?: n }, null) // both as wide as the longer one; else one above the other
        val row = LinearLayout(a).apply { orientation = if (beside) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; isBaselineAligned = false }
        for (adv in listOf(false, true)) row.addView(pill(a.getString(if (adv) R.string.mode_advanced else R.string.mode_simple), a.getString(R.string.mode_group), null) { if (adv != advanced) onPick(adv) }
            .also { markPill(it, adv == advanced); it.tag = "keep:mode_$adv" }, if (beside) LinearLayout.LayoutParams(0, -1, 1f).apply { if (adv) marginStart = dp(8f) } else lp(-1, -2).apply { if (adv) topMargin = dp(8f) })
        addView(row, lp(-1, -2))
        addView(text(t.type.captionSp, t.colors.textSecondary).apply { text = a.getString(if (advanced) R.string.mode_advanced_note else R.string.mode_simple_note); setPaddingRelative(dp(8f), dp(4f), dp(8f), 0) }, lp(-1, -2))
    }

    fun message(msg: CharSequence): TextView = text(t.type.rowSp, t.colors.textPrimary).apply {
        text = msg
        setPaddingRelative(dp(24f), dp(24f), dp(24f), dp(24f))
    }

    /** A first-screen row: icon, name and the one-line summary of the category's main values (A1). */
    fun categoryRow(cat: SettingsCategory, summary: CharSequence, onClick: () -> Unit): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(pad), dp(12f), dp(pad), dp(12f))
            minimumHeight = dp(64f)
            pressable()
            setOnClickListener { onClick() }
        }
        r.addView(ImageView(a).apply {
            setImageResource(cat.iconRes); ThemeKit.tintIcon(this, t.colors.onAccent)
            background = android.graphics.drawable.ShapeDrawable(android.graphics.drawable.shapes.OvalShape()).apply { paint.color = t.colors.accent }
            setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, lp(dp(40f), dp(40f)).apply { marginEnd = dp(16f) })
        val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(t.type.rowSp, t.colors.textPrimary).apply { setText(cat.titleRes) }, lp(-1, -2))
        texts.addView(text(t.type.secondarySp, t.colors.textSecondary).apply { text = summary }, lp(-1, -2))
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return r
    }

    /** A search result: the setting with its value, its page and card, the mark "Advanced" where Simple hides it, and why it has no effect now. */
    fun hitRow(hit: SettingsHit, advanced: Boolean, onClick: () -> Unit): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(pad), dp(12f), dp(pad), dp(12f))
            minimumHeight = dp(64f)
            pressable()
            setOnClickListener { onClick() }
        }
        if (hit.advanced && !advanced) r.addView(advancedMark())
        r.addView(text(t.type.rowSp, t.colors.textPrimary).apply { text = hit.title }, lp(-1, -2))
        (if (hit.part != null) hit.part.value else value(hit.item))?.let { v -> r.addView(text(t.type.secondarySp, t.colors.accent).apply { text = v }, lp(-1, -2)) }
        hit.needs?.let { n -> r.addView(text(t.type.captionSp, t.colors.textSecondary).apply { text = n }, lp(-1, -2)) }
        r.addView(text(t.type.captionSp, t.colors.textSecondary).apply {
            val page = a.getString(hit.category.titleRes)
            text = if (page.contentEquals(hit.sectionTitle)) page else a.getString(R.string.settings_search_hit_in, page, hit.sectionTitle)
        }, lp(-1, -2))
        return r
    }

    /** The mark of a row that Simple shows although it belongs to Advanced (task 025 C). */
    private fun advancedMark() = text(t.type.captionSp, t.colors.accent).inAccent().apply { text = a.getString(R.string.mode_advanced); typeface = ThemeKit.typeface(a, t.type.medium); layoutParams = lp(-1, -2) }

    /** What a row shows as its value. */
    fun valueOf(i: SettingItem): CharSequence? = value(i)
    private fun value(i: SettingItem): CharSequence? = when (i) {
        is SettingItem.Choice -> i.value
        is SettingItem.Action -> i.value
        is SettingItem.Panel -> i.value
        is SettingItem.Toggle -> a.getString(if (i.checked) R.string.setting_on else R.string.setting_off)
        is SettingItem.Info -> null
    }

    /**
     * One setting's row (A2): name, current value or summary, a short note; a switch for on/off, an arrow for a row that expands.
     * [open]: whether its section is open now. The clicks go to [item] (the row may outlive one description of its setting).
     */
    fun itemRow(shown: SettingItem, item: () -> SettingItem, open: () -> Boolean, marked: Boolean = false, onExpand: () -> Unit): View = when (shown) {
        is SettingItem.Toggle -> toggleRow(shown, { item() as SettingItem.Toggle }, open, marked, onExpand)
        is SettingItem.Choice -> textRow(shown, shown.value, false, open, marked, onExpand)
        is SettingItem.Panel -> textRow(shown, shown.value, false, open, marked, onExpand)
        is SettingItem.Action -> if (shown.remove != null) quietRow(shown.title, { (item() as SettingItem.Action).onClick() }, { (item() as SettingItem.Action).remove?.invoke() }) else textRow(shown, shown.value, shown.link, null, marked) { (item() as SettingItem.Action).onClick() }
        is SettingItem.Info -> infoRow(shown)
    }

    /** Task 035 A: a line in small letters that leads somewhere, and the button that removes it. */
    private fun quietRow(title: CharSequence, onClick: () -> Unit, onRemove: () -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(text(t.type.secondarySp, t.colors.textSecondary).apply {
            text = title; gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48f)
            setPaddingRelative(dp(pad), dp(8f), dp(8f), dp(8f))
            pressable(); isFocusable = true
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(ImageButton(a).apply {
            setImageResource(R.drawable.ic_close); ThemeKit.tintIcon(this, t.colors.textSecondary)
            contentDescription = a.getString(R.string.report_crash_remove)
            background = ThemeKit.rippleOval(t.colors.ripple)
            setOnClickListener { onRemove() }
        }, lp(dp(48f), dp(48f)).apply { marginEnd = dp(4f) })
    }

    private fun textRow(item: SettingItem, value: CharSequence?, link: Boolean, open: (() -> Boolean)?, marked: Boolean, onClick: () -> Unit): View {
        val on = item.usable
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(pad), dp(14f), dp(pad), dp(14f))
            minimumHeight = dp(64f)
            pressable()
            if (on) setOnClickListener { onClick() } else resting()
        }
        val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        if (marked) texts.addView(advancedMark())
        texts.addView(text(t.type.rowSp, if (on) t.colors.textPrimary else t.colors.textDisabled).apply { text = item.title }, lp(-1, -2))
        if (value != null) texts.addView(text(t.type.secondarySp, if (!on) t.colors.textDisabled else if (link) t.colors.link else t.colors.accent).apply {
            text = value; tag = VALUE
            if (on && !link) inAccent()
            if (link) paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
        }, lp(-1, -2))
        item.line?.let { n -> texts.addView(text(t.type.captionSp, if (on || item.meta.needs != null) t.colors.textSecondary else t.colors.textDisabled).apply { text = n }, lp(-1, -2)) }
        if (link && value == null) (texts.getChildAt(if (marked) 1 else 0) as TextView).apply { setTextColor(if (on) t.colors.link else t.colors.textDisabled) }
        r.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (open != null && on) { r.addView(arrow(open())); expandable(r, open, onClick) }
        return r
    }

    /** The mark of a row that expands: points down, up while the section is open ([turnArrow]). */
    private fun arrow(open: Boolean) = ImageView(a).apply {
        setImageResource(R.drawable.ic_expand_more); ThemeKit.tintIcon(this, t.colors.textSecondary)
        tag = ARROW; rotation = if (open) 180f else 0f
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = lp(dp(24f), dp(24f)).apply { marginStart = dp(12f) }
    }

    fun turnArrow(row: View, open: Boolean) {
        val v = row.findViewWithTag<View>(ARROW) ?: return
        v.animate().cancel()
        if (dev.cleanroom.launcher.ui.Motion.enabled(a)) v.animate().rotation(if (open) 180f else 0f).setDuration(dev.cleanroom.launcher.ui.Motion.ROW).start() else v.rotation = if (open) 180f else 0f
    }

    /** Task 012 C: [row] says whether its section is open and offers to expand or collapse it. */
    fun expandable(row: View, open: () -> Boolean, toggle: () -> Unit) {
        ViewCompat.setAccessibilityDelegate(row, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Button"
                val now = open()
                info.stateDescription = a.getString(if (now) R.string.section_expanded else R.string.section_collapsed)
                info.addAction(if (now) AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_COLLAPSE else AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_EXPAND)
            }
            override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean {
                if (action == AccessibilityNodeInfoCompat.ACTION_EXPAND && !open() || action == AccessibilityNodeInfoCompat.ACTION_COLLAPSE && open()) { toggle(); return true }
                return super.performAccessibilityAction(host, action, args)
            }
        })
    }

    // ------------------------------------------------------------------ contents of expanded sections (task 012 C)

    /** A section's content: a column set in from the row above it, with room below. */
    fun panelBox(): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(pad), 0, dp(pad), dp(12f))
    }

    fun panelText(s: CharSequence, secondary: Boolean = true): TextView =
        text(t.type.secondarySp, if (secondary) t.colors.textSecondary else t.colors.textPrimary).apply { text = s; setPadding(0, dp(4f), 0, dp(4f)) }

    /** A text button in the accent (the confirmations and explanations that were dialogs). */
    fun panelButton(label: CharSequence, onClick: () -> Unit): View = android.widget.Button(a, null, android.R.attr.borderlessButtonStyle).apply {
        text = label; isAllCaps = false; setTextColor(t.colors.accent); typeface = ThemeKit.typeface(a, t.type.medium)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.secondarySp + 1f)
        background = ThemeKit.ripple(t.colors.ripple, ThemeKit.dp(a, t.shapes.buttonDp))
        minWidth = dp(48f); minimumWidth = dp(48f); minHeight = dp(48f); minimumHeight = dp(48f)
        setPaddingRelative(dp(12f), 0, dp(12f), 0)
        setOnClickListener { onClick() }
    }

    /** Buttons beside each other, the main one first; they wrap when the texts are long. */
    fun panelButtons(vararg buttons: View): View = WrapRow(a, dp(4f)).apply { for (b in buttons) addView(b) }

    /**
     * Task 024 C1: a value picked from a few short [options], side by side on as many lines as they need; [faces]: the font each is written in.
     * Each is a radio button named with [group]. [onPick] gets its place.
     */
    fun pills(group: CharSequence, options: List<CharSequence>, current: Int, faces: List<android.graphics.Typeface>? = null, part: String? = null, onPick: (Int) -> Unit): View {
        val row = WrapRow(a, dp(8f))
        fun mark(at: Int) { for (i in 0 until row.childCount) markPill(row.getChildAt(i) as TextView, i == at) }
        for ((i, o) in options.withIndex()) row.addView(pill(o, group, faces?.get(i)) { mark(i); if (part == null) onPick(i) else used.by(row, part, false) { onPick(i) } }, ViewGroup.LayoutParams(-2, -2))
        mark(current)
        return row
    }

    private fun markPill(v: TextView, on: Boolean) {
        v.isSelected = on
        v.setTextColor(if (on) t.colors.onAccent else t.colors.textPrimary)
        val shape = ThemeKit.rounded(if (on) t.colors.accent else t.colors.field, dp(20f).toFloat())
        if (!on) shape.setStroke(maxOf(1, dp(1f)), t.colors.divider) // a field of the card's own color still shows as a button
        v.background = android.graphics.drawable.InsetDrawable(shape, 0, dp(4f), 0, dp(4f))
        if (v.tag == null || v.tag == CURRENT) v.tag = if (on) CURRENT else null
    }

    private fun pill(name: CharSequence, group: CharSequence, face: android.graphics.Typeface?, onClick: () -> Unit): TextView = text(t.type.secondarySp, t.colors.textPrimary).apply {
        text = name; if (face != null) typeface = face
        gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER
        minWidth = dp(48f); minHeight = dp(48f); setPaddingRelative(dp(PILL_DP), dp(8f), dp(PILL_DP), dp(8f))
        isClickable = true; isFocusable = true; defaultFocusHighlightEnabled = false
        foreground = android.graphics.drawable.InsetDrawable(ThemeKit.ripple(t.colors.ripple, dp(20f).toFloat()), 0, dp(4f), 0, dp(4f))
        contentDescription = "$group, $name"
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.RadioButton"; info.isCheckable = true; info.isChecked = host.isSelected
            }
        })
        setOnClickListener { onClick() }
    }

    /** A question or explanation: title, text, then the buttons. */
    fun question(title: CharSequence?, message: CharSequence, vararg buttons: View): View = panelBox().apply {
        if (title != null) addView(text(t.type.rowSp, t.colors.textPrimary).apply { text = title; setPadding(0, dp(4f), 0, dp(4f)); ViewCompat.setAccessibilityHeading(this, true) }, lp(-1, -2))
        addView(panelText(message).apply { isFocusable = false }, lp(-1, -2))
        addView(panelButtons(*buttons), lp(-1, -2))
    }

    /** One value of a setting: the mark, its name, a note and a picture. [multi]: a check box (several may be on), else a radio button. */
    fun optionRow(name: CharSequence, note: CharSequence?, art: View?, checked: Boolean, multi: Boolean = false, on: Boolean = true, face: android.graphics.Typeface? = null, part: String? = null, onClick: (android.widget.CompoundButton) -> Unit): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(pad), dp(4f), dp(pad), dp(4f)); minimumHeight = dp(48f)
            pressable()
        }
        val mark = (if (multi) android.widget.CheckBox(a) else android.widget.RadioButton(a)).apply {
            isChecked = checked; isClickable = false; isFocusable = false
            if (!on) alpha = 0.4f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            ThemeKit.tintCompound(this, t)
            if (t.colors.switchThumbOn == null) buttonTintList = android.content.res.ColorStateList( // the platform's mark, readable on this screen
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(t.colors.accent, t.colors.textSecondary))
        }
        r.addView(mark, lp(-2, -2).apply { marginEnd = dp(10f) })
        val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(t.type.rowSp, if (on) t.colors.textPrimary else t.colors.textDisabled).apply { text = name; if (face != null) typeface = face }, lp(-1, -2))
        if (!note.isNullOrEmpty()) texts.addView(text(t.type.captionSp, t.colors.textSecondary).apply { text = note }, lp(-1, -2))
        r.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (art != null) {
            art.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            // With a large font on a narrow screen a wide picture goes below the text, which would be broken inside its words beside it.
            if (art.measuredWidth > dp(64f) && smallRoom()) texts.addView(art, lp(-2, -2).apply { topMargin = dp(8f); bottomMargin = dp(8f) })
            else r.addView(art, lp(-2, -2).apply { marginStart = dp(12f) })
        }
        ViewCompat.setAccessibilityDelegate(r, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = if (multi) "android.widget.CheckBox" else "android.widget.RadioButton"
                info.isCheckable = true; info.isChecked = mark.isChecked
            }
        })
        if (on) r.setOnClickListener { if (part == null) onClick(mark) else used.by(r, part, false) { onClick(mark) } } else { r.isEnabled = false; mark.isEnabled = false } // still read, with its reason
        if (checked && !multi) r.tag = CURRENT
        return r
    }

    /** A row of a list to pick from, without a mark (the widgets, the places found). */
    fun plainRow(name: CharSequence, note: CharSequence?, onClick: () -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(pad), dp(6f), dp(pad), dp(6f)); minimumHeight = dp(48f)
        pressable()
        addView(text(t.type.rowSp, t.colors.textPrimary).apply { text = name }, lp(-1, -2))
        if (!note.isNullOrEmpty()) addView(text(t.type.captionSp, t.colors.textSecondary).apply { text = note }, lp(-1, -2))
        setOnClickListener { onClick() }
    }

    /** An app whose own list opens below it: icon, name and a note, in the accent where [marked] (what is in use is there). */
    fun appRow(name: CharSequence, note: CharSequence, marked: Boolean, icon: View, open: () -> Boolean, onClick: () -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(pad), dp(6f), dp(pad), dp(6f)); minimumHeight = dp(56f)
        pressable()
        addView(icon, lp(-2, -2).apply { marginEnd = dp(16f) })
        addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(t.type.rowSp, t.colors.textPrimary).apply { text = name }, lp(-1, -2))
            addView(text(t.type.captionSp, if (marked) t.colors.accent else t.colors.textSecondary).apply { text = note }, lp(-1, -2))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(arrow(false))
        if (marked) tag = CURRENT
        setOnClickListener { onClick() }
        expandable(this, open, onClick)
    }

    /** A widget to choose: its preview, name, size and the app's words about it; one stop for a screen reader, read as [spoken]. */
    fun widgetRow(preview: View, name: CharSequence, size: CharSequence, marked: Boolean, about: CharSequence?, spoken: CharSequence, onClick: () -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(pad), dp(12f), dp(pad), dp(12f))
        pressable()
        addView(preview, lp(-1, -2).apply { bottomMargin = dp(8f) })
        addView(text(t.type.rowSp, t.colors.textPrimary).apply { text = name }, lp(-1, -2))
        addView(text(t.type.captionSp, if (marked) t.colors.accent else t.colors.textSecondary).apply { text = size }, lp(-1, -2))
        if (!about.isNullOrEmpty()) addView(text(t.type.captionSp, t.colors.textSecondary).apply { text = about; maxLines = 4; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(-1, -2))
        contentDescription = spoken
        setOnClickListener { onClick() }
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) { super.onInitializeAccessibilityNodeInfo(host, info); info.className = "android.widget.Button" }
        })
    }

    /** Every value of [item], the current one marked: buttons beside each other where two to four short ones fit on one line, else a list (task 025 A3). */
    fun optionList(item: SettingItem.Choice, pick: (Int) -> Unit): View {
        val plain = item.options.size in 2..4 && item.optionNotes.all { it.isEmpty() } && item.optionArt == null && item.optionOff.isEmpty()
        if (plain && onOneLine(item.options, item.faces)) return panelBox().apply { addView(pills(item.title, item.options, item.current, item.faces, onPick = pick), lp(-1, -2)) }
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(8f))
            for ((i, name) in item.options.withIndex())
                addView(optionRow(name, item.optionNotes.getOrNull(i), item.optionArt?.invoke(i), i == item.current, on = i !in item.optionOff, face = item.faces?.getOrNull(i)) { pick(i) }, lp(-1, -2))
        }
    }

    /** The screen is too narrow for the size of the letters to put things beside each other. */
    fun smallRoom(): Boolean = a.resources.configuration.let { it.screenWidthDp / it.fontScale } < 240

    /** Whether [options] fit beside each other as [pills] in a card of this screen's width. */
    private fun onOneLine(options: List<CharSequence>, faces: List<android.graphics.Typeface>?): Boolean {
        val probe = text(t.type.secondarySp, t.colors.textPrimary)
        val bars = ViewCompat.getRootWindowInsets(a.window.decorView)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
        val room = a.resources.displayMetrics.widthPixels - (bars?.let { it.left + it.right } ?: 0) - 2 * dp(pad + CARD_DP)
        val need = options.withIndex().sumOf { (i, o) ->
            if (faces != null) probe.typeface = faces[i]
            maxOf(dp(48f), kotlin.math.ceil(probe.paint.measureText(o, 0, o.length)).toInt() + 2 * dp(PILL_DP) + 1)
        } + (options.size - 1) * dp(8f)
        return need <= room
    }

    private fun infoRow(item: SettingItem.Info): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(pad), dp(14f), dp(pad), dp(14f))
            minimumHeight = dp(64f)
            isFocusable = true
        }
        r.addView(text(if (item.help) t.type.captionSp else t.type.rowSp, if (item.help) t.colors.textSecondary else t.colors.textPrimary).apply { text = item.title }, lp(-1, -2))
        item.text?.let { r.addView(text(t.type.secondarySp, t.colors.textSecondary).apply { text = it }, lp(-1, -2)) }
        return r
    }

    /**
     * A row with a switch: all of it is the switch. A row with settings [SettingItem.Toggle.inside] is that while it is off; on, its text opens and
     * closes them, and the switch at the end is a stop of its own.
     */
    private fun toggleRow(item: SettingItem.Toggle, latest: () -> SettingItem.Toggle, open: () -> Boolean, marked: Boolean, onExpand: () -> Unit): View {
        val on = item.usable
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(pad), dp(14f), dp(pad), dp(14f))
            minimumHeight = dp(64f)
            pressable()
        }
        val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        if (marked) texts.addView(advancedMark())
        texts.addView(text(t.type.rowSp, if (on) t.colors.textPrimary else t.colors.textDisabled).apply { text = item.title }, lp(-1, -2))
        item.line?.let { n -> texts.addView(text(t.type.captionSp, if (on || item.meta.needs != null) t.colors.textSecondary else t.colors.textDisabled).apply { text = n }, lp(-1, -2)) }
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val split = item.inside != null && item.checked && on
        if (split) r.addView(arrow(open()))
        val sw = Switch(a).apply {
            isChecked = item.checked
            isClickable = false; isFocusable = false // the whole row is the target, for the keyboard too
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isEnabled = on
            tag = SWITCH
            ThemeKit.tintSwitch(this, t)
        }
        fun flip() {
            val now = !sw.isChecked
            used.by(r, item.id, false) {
                sw.isChecked = now
                if (!latest().onChange(now)) sw.isChecked = !now
            }
        }
        if (split) {
            r.addView(sw, lp(-2, dp(48f)).apply { marginStart = dp(8f) })
            sw.isClickable = true; sw.isFocusable = true; sw.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            sw.contentDescription = item.title
            sw.setOnClickListener { sw.isChecked = !sw.isChecked; flip() } // the platform turned it already: once more, through the setting
            r.setOnClickListener { onExpand() }
            expandable(r, open, onExpand)
            return r
        }
        r.addView(sw)
        // The row is the switch for screen readers: announces its name, "switch" and the state.
        ViewCompat.setAccessibilityDelegate(r, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Switch"
                info.isCheckable = true
                info.isChecked = sw.isChecked
                info.stateDescription = a.getString(if (sw.isChecked) R.string.setting_on else R.string.setting_off)
            }
        })
        if (on) r.setOnClickListener {
            flip()
            r.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED)
        } else r.resting()
        return r
    }

    /** Puts the switch of a [toggleRow] where the setting is. */
    fun setToggle(row: View, on: Boolean) { row.findViewWithTag<Switch>(SWITCH)?.let { if (it.isChecked != on) it.isChecked = on } }

    /** The themed message bar at the bottom of the screen (replaces system toasts). */
    fun messageBar(): dev.cleanroom.launcher.ui.MessageText = dev.cleanroom.launcher.ui.MessageText(a).apply {
        textSize = t.type.secondarySp; setTextColor(t.colors.textPrimary); typeface = ThemeKit.typeface(a, t.type.body)
        background = dev.cleanroom.launcher.theme.HomeKit.surface(a, t, t.colors.surface, ThemeKit.dp(a, t.shapes.cardDp))
        elevation = ThemeKit.dp(a, t.effects.elevationDp)
        setPaddingRelative(dp(16f), dp(12f), dp(16f), dp(12f))
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        visibility = View.GONE
    }

    fun messageParams() = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(16f), 0, dp(16f), dp(16f)) }

    /** Marks a row for a moment (a search hit or an entry point): the accent over it, fading; held still with animations off. */
    fun highlight(row: View) {
        val d = android.graphics.drawable.ColorDrawable(t.colors.accent).apply { alpha = 0x55 }
        row.foreground = d
        val animated = android.animation.ValueAnimator.areAnimatorsEnabled()
        if (!animated) { row.postDelayed({ row.foreground = null }, HIGHLIGHT_MS); return }
        android.animation.ValueAnimator.ofInt(0x55, 0).apply {
            startDelay = HIGHLIGHT_MS - FADE_MS; duration = FADE_MS
            addUpdateListener { d.alpha = it.animatedValue as Int }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(an: android.animation.Animator) { row.foreground = null }
            })
            start()
        }
    }

    companion object {
        private const val ARROW = "expand-arrow"
        private const val SWITCH = "row-switch"
        /** The current value's row in an expanded section: keyboard and screen-reader focus go there first. */
        const val CURRENT = "current-value"
        /** The value in a row. */
        const val VALUE = "row-value"
        /** The room beside a card, and beside the words on a button. */
        const val CARD_DP = 12f
        private const val PILL_DP = 14f
        const val HIGHLIGHT_MS = 1500L
        const val FADE_MS = 900L
    }
}

/** Lays its children out in lines from the start edge, a new line when the width is used up (mirrored with the layout direction). */
class WrapRow(c: android.content.Context, private val gap: Int = 0) : ViewGroup(c) {
    private fun place(width: Int, put: ((View, Int, Int) -> Unit)?): Int {
        var x = 0; var y = 0; var lineH = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i); if (v.visibility == GONE) continue
            if (x > 0 && x + v.measuredWidth > width) { x = 0; y += lineH; lineH = 0 }
            put?.invoke(v, x, y)
            x += v.measuredWidth + gap; lineH = maxOf(lineH, v.measuredHeight)
        }
        return y + lineH
    }
    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        for (i in 0 until childCount) measureChild(getChildAt(i), MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        setMeasuredDimension(width, place(width, null))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val width = r - l
        place(width) { v, x, y -> val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - x - v.measuredWidth else x; v.layout(left, y, left + v.measuredWidth, y + v.measuredHeight) }
    }
}
