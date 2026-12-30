package dev.cleanroom.launcher.dot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.sheetBackground
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi

/** The symbols the user can give the button (003 A05.4), all drawn for this project (res/drawable/ic_sym_*). */
object DotSymbols {
    class Symbol(val id: String, val drawable: Int, val label: Int)

    val ALL = listOf(
        Symbol("dot", R.drawable.ic_sym_dot, R.string.sym_dot),
        Symbol("ring", R.drawable.ic_sym_ring, R.string.sym_ring),
        Symbol("plus", R.drawable.ic_sym_plus, R.string.sym_plus),
        Symbol("star", R.drawable.ic_sym_star, R.string.sym_star),
        Symbol("heart", R.drawable.ic_sym_heart, R.string.sym_heart),
        Symbol("bolt", R.drawable.ic_sym_bolt, R.string.sym_bolt),
        Symbol("diamond", R.drawable.ic_sym_diamond, R.string.sym_diamond),
        Symbol("moon", R.drawable.ic_sym_moon, R.string.sym_moon),
        Symbol("sun", R.drawable.ic_sym_sun, R.string.sym_sun),
        Symbol("drop", R.drawable.ic_sym_drop, R.string.sym_drop),
    )

    fun find(id: String?) = ALL.firstOrNull { it.id == id }
}

/**
 * Chooser for the button's normal icon: "follow the tap action" (default) or one of [DotSymbols.ALL]. A bottom sheet in
 * Home's window like the options menu. Choosing closes it and reports the choice; Back or a tap outside closes without one.
 */
@SuppressLint("ViewConstructor")
class DotIconChooser(context: Context, private val pictures: DotPictures) : FrameLayout(context) {
    /** Called with the symbol id, or null for "follow the tap action". The host closes the chooser. */
    var onChoose: (String?) -> Unit = {}
    var onBack: () -> Unit = {}
    private val sheet = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var bottomInset = 0
    private var spotHeight = 0
    val isOpen get() = visibility == View.VISIBLE

    init {
        visibility = View.GONE
        setBackgroundColor(ThemeManager.current.colors.scrimSheet)
        isClickable = true; defaultFocusHighlightEnabled = false
        dev.cleanroom.launcher.ui.TouchShield.on(this, sheet)
        setOnClickListener { onBack() }
        sheet.isClickable = true; sheet.defaultFocusHighlightEnabled = false
        addView(sheet, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    /** [spot]: height above the inset that the button occupies; no tile lies there (QA r6). */
    fun setInsets(bottom: Int, spot: Int) { bottomInset = bottom; spotHeight = spot }

    private var shownCurrent: String? = null

    /** Task 007 B: an open chooser takes the new theme at once. */
    fun applyTheme(t: Theme) {
        setBackgroundColor(t.colors.scrimSheet)
        if (isOpen) build(shownCurrent)
    }

    fun open(current: String?) {
        build(current)
        visibility = View.VISIBLE
        alpha = 0f
        animate().cancel(); animate().alpha(1f).setDuration(120).start()
    }

    private fun build(current: String?) {
        shownCurrent = current
        val th = ThemeManager.current
        sheet.removeAllViews()
        sheet.background = th.sheetBackground(context, unblurred = true)
        sheet.setPadding(0, dpi(8f), 0, bottomInset + spotHeight)
        sheet.addView(TextView(context).apply {
            setText(R.string.dot_icon_title); textSize = 20f; setTextColor(th.colors.textPrimary); typeface = ThemeKit.typeface(context, th.type.body); textDirection = View.TEXT_DIRECTION_LOCALE
            setPadding(dpi(24f), dpi(12f), dpi(24f), dpi(8f))
            androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
        })
        sheet.addView(followRow(current == null))
        val grid = GridLayout(context).apply { columnCount = COLUMNS; setPadding(dpi(16f), dpi(8f), dpi(16f), 0) }
        for (s in DotSymbols.ALL) grid.addView(tile(s, s.id == current))
        sheet.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun close() {
        if (!isOpen) return
        animate().cancel()
        visibility = View.GONE
    }

    private fun followRow(selected: Boolean) = LinearLayout(context).apply {
        val th = ThemeManager.current
        orientation = LinearLayout.VERTICAL
        setPadding(dpi(24f), dpi(8f), dpi(24f), dpi(8f))
        minimumHeight = dpi(56f)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        background = ThemeKit.ripple(th.colors.ripple)
        addView(TextView(context).apply {
            setText(R.string.dot_icon_follow); textSize = 16f; setTextColor(th.colors.textPrimary); typeface = ThemeKit.typeface(context, th.type.body); textDirection = View.TEXT_DIRECTION_LOCALE
        })
        addView(TextView(context).apply {
            setText(R.string.dot_icon_follow_note); textDirection = View.TEXT_DIRECTION_LOCALE; textSize = 13f; setTextColor(th.colors.textSecondary); typeface = ThemeKit.typeface(context, th.type.body)
        })
        // Same wording as the symbol tiles: the name, and ", Current" only on the chosen option.
        contentDescription = context.getString(R.string.dot_icon_follow) + if (selected) ", " + context.getString(R.string.dot_picker_current) else ""
        if (selected) addView(TextView(context).apply { setText(R.string.dot_picker_current); textSize = 12f; setTextColor(th.colors.accent); typeface = ThemeKit.typeface(context, th.type.body); textDirection = View.TEXT_DIRECTION_LOCALE },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.START })
        setOnClickListener { onChoose(null) }
    }

    private fun tile(s: DotSymbols.Symbol, selected: Boolean): View {
        val th = ThemeManager.current
        val size = dpi(56f)
        return FrameLayout(context).apply {
            layoutParams = GridLayout.LayoutParams().apply {
                width = (resources.displayMetrics.widthPixels - dpi(32f)) / COLUMNS; height = size + dpi(8f)
            }
            addView(ImageView(context).apply {
                setImageBitmap(pictures.own(s.drawable, IconSize.CHOOSER, size).bitmap); setColorFilter(th.colors.textPrimary)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (selected) th.colors.tileSelected else th.colors.tile)
                    if (selected) setStroke(dpi(2f), th.colors.accent)
                }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LayoutParams(size, size, Gravity.CENTER))
            val name = context.getString(s.label)
            contentDescription = if (selected) name + ", " + context.getString(R.string.dot_picker_current) else name
            isClickable = true; isFocusable = true
            setOnClickListener { onChoose(s.id) }
        }
    }

    private companion object { const val COLUMNS = 5 }
}
