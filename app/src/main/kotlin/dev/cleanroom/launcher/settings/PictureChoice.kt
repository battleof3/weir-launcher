package dev.cleanroom.launcher.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.dpi

/** Task 008 A8: a choice whose options each have a small picture (theme previews, accent swatches): mark, name, note, picture. */
object PictureChoice {
    fun show(a: Activity, item: SettingItem.Choice, onDone: () -> Unit) {
        val t = ThemeManager.current
        val builder = AlertDialog.Builder(a) // its context carries the dialog's own control colors (Default keeps the platform's marks)
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, a.dpi(8f), 0, a.dpi(8f)) }
        val scroll = ScrollView(a).apply { addView(list); defaultFocusHighlightEnabled = false }
        var dialog: AlertDialog? = null
        var currentRow: View? = null
        for ((i, name) in item.options.withIndex()) {
            val art = item.optionArt!!.invoke(i)
            val row = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(a.dpi(20f), a.dpi(8f), a.dpi(20f), a.dpi(8f)); minimumHeight = a.dpi(52f)
                background = ThemeKit.ripple(t.colors.ripple)
                setOnClickListener { dialog?.dismiss(); if (i != item.current) item.onChoose(i); onDone() }
            }
            val on = i == item.current
            val mark = RadioButton(builder.context).apply { isChecked = on; isClickable = false; isFocusable = false; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; ThemeKit.tintCompound(this, t) }
            row.addView(mark, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = a.dpi(10f) })
            val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(a).apply { text = name; setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp); textAlignment = View.TEXT_ALIGNMENT_VIEW_START })
            val note = item.optionNotes.getOrNull(i)
            val noteView = if (note.isNullOrEmpty()) null else TextView(a).apply { text = note; setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.captionSp); textAlignment = View.TEXT_ALIGNMENT_VIEW_START }
            noteView?.let { texts.addView(it) }
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = a.dpi(12f) })
            row.addView(art)
            ViewCompat.setAccessibilityDelegate(row, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = RadioButton::class.java.name; info.isCheckable = true; info.isChecked = on
                }
            })
            if (on) currentRow = row
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
            noteView?.tag = NOTE
        }
        dialog = ThemeKit.show(builder.setTitle(item.title).setView(scroll).setNegativeButton(android.R.string.cancel, null))
        // The dialog's styling gives every text the primary color: notes are secondary.
        for (i in 0 until list.childCount) (list.getChildAt(i) as LinearLayout).findViewWithTag<TextView>(NOTE)?.setTextColor(t.colors.textSecondary)
        currentRow?.let { r -> scroll.post { scroll.scrollTo(0, (r.top - scroll.height / 3).coerceAtLeast(0)) } }
    }

    private const val NOTE = "choice-note"
}

/** An accent color as a round swatch. */
class Swatch(c: Context, color: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; minimumWidth = c.dpi(32f); minimumHeight = c.dpi(32f) }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(minimumWidth, minimumHeight)
    override fun onDraw(c: Canvas) { c.drawCircle(width / 2f, height / 2f, width / 2f, p) }
}
