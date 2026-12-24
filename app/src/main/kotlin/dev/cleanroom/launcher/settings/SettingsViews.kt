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
 * Task 007 A2/B2: builds the views of the settings screens from a [Theme]. Every colour, font and radius comes from the theme;
 * the screen builds a new [SettingsViews] when the theme changes and renders again.
 */
class SettingsViews(private val a: Activity, private val t: Theme) {
    private fun dp(v: Float) = (v * a.resources.displayMetrics.density).toInt()
    private val lp = { w: Int, h: Int -> LinearLayout.LayoutParams(w, h) }

    private fun text(sp: Float, color: Int) = TextView(a).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color)
        typeface = ThemeKit.typeface(a, t.type.body)
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }

    private fun View.pressable() {
        background = ThemeKit.ripple(t.colors.ripple)
        defaultFocusHighlightEnabled = false
        isClickable = true
    }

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
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp)
        background = dev.cleanroom.launcher.theme.HomeKit.surface(a, t, t.colors.field, ThemeKit.dp(a, t.shapes.fieldDp))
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
    fun sectionHeader(title: CharSequence): TextView = text(t.type.captionSp, t.colors.accent).apply {
        text = title; isAllCaps = true
        setPaddingRelative(dp(24f), dp(24f), dp(24f), dp(4f))
        ViewCompat.setAccessibilityHeading(this, true)
    }

    fun message(msg: CharSequence): TextView = text(t.type.rowSp, t.colors.textPrimary).apply {
        text = msg
        setPaddingRelative(dp(24f), dp(24f), dp(24f), dp(24f))
    }

    /** A first-screen row: icon, name and the one-line summary of the category's main values (A1). */
    fun categoryRow(cat: SettingsCategory, summary: CharSequence, onClick: () -> Unit): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(24f), dp(12f), dp(24f), dp(12f))
            minimumHeight = dp(64f)
            pressable()
            setOnClickListener { onClick() }
        }
        r.addView(ImageView(a).apply {
            setImageResource(cat.iconRes); ThemeKit.tintIcon(this, t.colors.accent)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, lp(dp(24f), dp(24f)).apply { marginEnd = dp(20f) })
        val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(t.type.rowSp, t.colors.textPrimary).apply { setText(cat.titleRes) }, lp(-1, -2))
        texts.addView(text(t.type.secondarySp, t.colors.textSecondary).apply { text = summary; maxLines = 2 }, lp(-1, -2))
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return r
    }

    /** A search result: the setting (name and current value) with the category and section it lives in. */
    fun hitRow(hit: SettingsHit, onClick: () -> Unit): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(24f), dp(12f), dp(24f), dp(12f))
            minimumHeight = dp(64f)
            pressable()
            setOnClickListener { onClick() }
        }
        r.addView(text(t.type.rowSp, t.colors.textPrimary).apply { text = hit.item.title }, lp(-1, -2))
        value(hit.item)?.let { v -> r.addView(text(t.type.secondarySp, t.colors.accent).apply { text = v }, lp(-1, -2)) }
        r.addView(text(t.type.captionSp, t.colors.textSecondary).apply {
            text = a.getString(R.string.settings_search_hit_in, a.getString(hit.category.titleRes), hit.sectionTitle)
        }, lp(-1, -2))
        return r
    }

    private fun value(i: SettingItem): CharSequence? = when (i) {
        is SettingItem.Choice -> i.value
        is SettingItem.Action -> i.value
        is SettingItem.Toggle -> a.getString(if (i.checked) R.string.setting_on else R.string.setting_off)
        is SettingItem.Info -> null
    }

    /** One setting's row (A2): name, current value or summary, a short note; a switch for on/off. */
    fun itemRow(item: SettingItem, onChoice: (SettingItem.Choice) -> Unit): View = when (item) {
        is SettingItem.Toggle -> toggleRow(item)
        is SettingItem.Choice -> textRow(item, item.value, false) { if (item.enabled) onChoice(item) }
        is SettingItem.Action -> textRow(item, item.value, item.link) { item.onClick() }
        is SettingItem.Info -> infoRow(item)
    }

    private fun textRow(item: SettingItem, value: CharSequence?, link: Boolean, onClick: () -> Unit): View {
        val on = item.enabled
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(24f), dp(14f), dp(24f), dp(14f))
            minimumHeight = dp(64f)
            pressable()
            if (on) setOnClickListener { onClick() } else { isEnabled = false; isClickable = false }
        }
        r.addView(text(t.type.rowSp, if (on) t.colors.textPrimary else t.colors.textDisabled).apply { text = item.title }, lp(-1, -2))
        if (value != null) r.addView(text(t.type.secondarySp, if (!on) t.colors.textDisabled else if (link) t.colors.link else t.colors.accent).apply {
            text = value
            if (link) paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
        }, lp(-1, -2))
        item.note?.let { n -> r.addView(text(t.type.captionSp, if (on) t.colors.textSecondary else t.colors.textDisabled).apply { text = n }, lp(-1, -2)) }
        if (link && value == null) (r.getChildAt(0) as TextView).apply { setTextColor(if (on) t.colors.link else t.colors.textDisabled) }
        return r
    }

    private fun infoRow(item: SettingItem.Info): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(24f), dp(14f), dp(24f), dp(14f))
            minimumHeight = dp(64f)
            isFocusable = true
        }
        r.addView(text(t.type.rowSp, t.colors.textPrimary).apply { text = item.title }, lp(-1, -2))
        item.text?.let { r.addView(text(t.type.secondarySp, t.colors.textSecondary).apply { text = it }, lp(-1, -2)) }
        return r
    }

    private fun toggleRow(item: SettingItem.Toggle): View {
        val on = item.enabled
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(24f), dp(14f), dp(24f), dp(14f))
            minimumHeight = dp(64f)
            pressable()
        }
        val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(t.type.rowSp, if (on) t.colors.textPrimary else t.colors.textDisabled).apply { text = item.title }, lp(-1, -2))
        item.note?.let { n -> texts.addView(text(t.type.captionSp, if (on) t.colors.textSecondary else t.colors.textDisabled).apply { text = n }, lp(-1, -2)) }
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw = Switch(a).apply {
            isChecked = item.checked
            isClickable = false // the whole row is the target
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isEnabled = on
            ThemeKit.tintSwitch(this, t)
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
            val now = !sw.isChecked
            sw.isChecked = now
            if (!item.onChange(now)) sw.isChecked = !now
            r.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED)
        } else { r.isEnabled = false; r.isClickable = false }
        return r
    }

    /** The themed message bar at the bottom of the screen (replaces system toasts). */
    fun messageBar(): TextView = text(t.type.secondarySp, t.colors.textPrimary).apply {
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
        const val HIGHLIGHT_MS = 1500L
        const val FADE_MS = 900L
    }
}
