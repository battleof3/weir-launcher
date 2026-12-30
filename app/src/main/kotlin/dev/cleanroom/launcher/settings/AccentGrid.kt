package dev.cleanroom.launcher.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.PickerPaint
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi

/** Task 012 B: one accent color as a round swatch; the chosen one has a ring around it and a check mark on it. */
class Swatch(c: Context, private val color: Int, private val page: Int, chosen: Boolean, private val fromWallpaper: Boolean = false) : View(c) {
    /** Changed in place while the section stays open (task 028: the custom color's circle takes the choice over). */
    var chosen = chosen
        set(v) { if (field != v) { field = v; invalidate() } }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = this@Swatch.color }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = c.dp(1f) }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = c.dp(2.5f) }
    private val check = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = c.dp(3f); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val ringInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = c.dp(1.5f) }
    private val checkEdge = Paint(check).apply { strokeWidth = c.dp(6f) }
    private var twoTone = false

    init {
        val (r, k) = marks(color, page)
        ring.color = r; check.color = k
        // Of middle lightness on a light or dark page: each mark in two tones, one that stands out from the swatch and one from the page.
        ringInner.color = Contrast.ensure(color, color, 3.0); checkEdge.color = Contrast.ensure(page, page, 3.0); twoTone = r != k
        // A swatch close to the page's own color gets a thin edge so it can be seen at all.
        edge.color = if (Contrast.ratio(color, page) < 1.6) Contrast.withAlpha(Contrast.ensure(page, page, 3.0), 0xFF) else 0
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dpi(48f), dpi(48f))

    /** Keyboard focus: a square outline, at least 4.5:1 on the page, unlike the chosen swatch's round ring (QA r24 p1 usability 4). */
    private val focus = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = c.dp(2f); this.color = Contrast.ensure(page, page, 4.5) }
    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }

    override fun onDraw(c: Canvas) {
        val x = width / 2f; val y = height / 2f
        val r = dp(if (chosen) 18f else 20f)
        c.drawCircle(x, y, r, fill)
        if (edge.color != 0) c.drawCircle(x, y, r - edge.strokeWidth / 2, edge)
        if (fromWallpaper) picture(c)
        if (isFocused) c.drawRoundRect(focus.strokeWidth, focus.strokeWidth, width - focus.strokeWidth, height - focus.strokeWidth, dp(10f), dp(10f), focus) // theme-ok: the keyboard's focus mark
        if (!chosen) return
        c.drawCircle(x, y, dp(22f), ring)
        if (twoTone) c.drawCircle(x, y, dp(18f) - ringInner.strokeWidth / 2, ringInner)
        path.rewind(); path.moveTo(x - dp(6.5f), y + dp(0.5f)); path.lineTo(x - dp(1.8f), y + dp(5f)); path.lineTo(x + dp(7f), y - dp(5f))
        if (twoTone) c.drawPath(path, checkEdge)
        c.drawPath(path, check)
    }

    /** Task 014 D1: the mark of a color that comes from the wallpaper: a small landscape in the lower corner. */
    private fun picture(c: Canvas) {
        val ink = Contrast.ensure(page, page, 4.5)
        val s = dp(17f); val l = width - s - dp(1f); val t = height - s - dp(1f)
        badge.color = page; c.drawRoundRect(l, t, l + s, t + s, dp(5f), dp(5f), badge) // theme-ok: part of the small picture
        badge.color = ink; c.drawRoundRect(l + dp(2f), t + dp(2.5f), l + s - dp(2f), t + s - dp(2.5f), dp(2.5f), dp(2.5f), badge) // theme-ok: part of the small picture
        badge.color = page
        c.drawCircle(l + s * 0.67f, t + s * 0.36f, dp(1.5f), badge)
        path.rewind(); path.moveTo(l + s * 0.2f, t + s * 0.76f); path.lineTo(l + s * 0.42f, t + s * 0.42f); path.lineTo(l + s * 0.57f, t + s * 0.62f)
        path.lineTo(l + s * 0.66f, t + s * 0.53f); path.lineTo(l + s * 0.8f, t + s * 0.76f); path.close()
        c.drawPath(path, badge)
    }
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG)

    companion object {
        /**
         * Colors of the ring and the check mark: one gray that has 3:1 against both the swatch and the page where there is one.
         * For the few swatches of middle lightness on a light page there is none: the ring then goes by the page (it does not touch
         * the swatch) and the check mark by the swatch it lies on.
         */
        fun marks(swatch: Int, page: Int): Pair<Int, Int> {
            var best = Contrast.OPAQUE_BLACK; var score = 0.0
            for (g in 0..255 step 5) {
                val c = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
                val s = minOf(Contrast.ratio(c, swatch), Contrast.ratio(c, page))
                if (s > score) { score = s; best = c }
            }
            return if (score >= 3.0) best to best else Contrast.ensure(page, page, 3.0) to Contrast.ensure(swatch, swatch, 3.0)
        }
    }
}

/** Lays its children out in rows of equal cells that fill the width; the reading order mirrors with the layout direction. */
class GridRows(c: Context, private val cell: Int) : ViewGroup(c) {
    /** Task 028: the last child, set apart from those before it by a small gap. */
    var apart: View? = null
    private val gap = c.dpi(APART_DP)
    private fun columns(width: Int) = (width / cell).coerceAtLeast(1)

    /** Whether [apart] has room in the last row, gap included; else it starts a row of its own. */
    private fun apartFits(width: Int): Boolean {
        val n = minOf(columns(width), 8); val before = childCount - 1
        val col = before % n
        val step = if (childCount >= columns(width) || columns(width) <= 8) width / n else cell
        return col == 0 || col * step + gap + cell <= width
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        for (i in 0 until childCount) measureChild(getChildAt(i), MeasureSpec.makeMeasureSpec(cell, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        val n = minOf(columns(width), 8)
        var rows = (childCount + n - 1) / n
        if (apart != null && childCount > 1 && !apartFits(width)) rows = (childCount - 1 + n - 1) / n + 1
        setMeasuredDimension(width, rows * cell)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val n = columns(r - l)
        // Eight colors to a group: the cells spread over the width only as far as eight fit, so the groups line up.
        val step = if (childCount >= n || n <= 8) (r - l) / minOf(n, 8).coerceAtLeast(1) else cell
        for (i in 0 until childCount) {
            val v = getChildAt(i); var col = i % minOf(n, 8); var row = i / minOf(n, 8)
            var start = col * step
            if (v === apart && i > 0) {
                if (!apartFits(r - l)) { row = (i - 1) / minOf(n, 8) + 1; col = 0; start = 0 } else if (col > 0) start += gap
            }
            val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) r - l - start - v.measuredWidth else start
            v.layout(x, row * cell, x + v.measuredWidth, row * cell + v.measuredHeight)
        }
    }

    private companion object { const val APART_DP = 12f }
}

/**
 * Task 028 A: the circle of the custom color: a wheel of all hues. With a custom color its middle shows it as it looks on the
 * theme and the wheel stays as a ring around it; the chosen one has 012 B's ring and check mark.
 */
class CustomCircle(c: Context, private val page: Int) : View(c) {
    private val wheel = PickerPaint.Wheel()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val focus = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = c.dp(2f); color = Contrast.ensure(page, page, 4.5) }
    /** The color in its middle; null: none yet. */
    var middle: Int? = null
        set(v) { if (field != v) { field = v; invalidate() } }
    var chosen = false
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dpi(48f), dpi(48f))
    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }

    override fun onDraw(c: Canvas) {
        val x = width / 2f; val y = height / 2f
        val r = dp(if (chosen) 18f else 20f)
        // The wheel at full strength to its edge: the gray of its middle only reaches so far that all hues show around it.
        wheel.draw(c, x, y, r)
        val m = middle
        if (m != null) {
            val inner = r - dp(5f)
            fill.color = page; c.drawCircle(x, y, inner + dp(1.5f), fill) // theme-ok: parts the color from the ring around it
            fill.color = m; c.drawCircle(x, y, inner, fill)
        }
        if (isFocused) c.drawRoundRect(focus.strokeWidth, focus.strokeWidth, width - focus.strokeWidth, height - focus.strokeWidth, dp(10f), dp(10f), focus) // theme-ok: the keyboard's focus mark
        if (!chosen || m == null) return
        val (ring, check) = Swatch.marks(m, page)
        line.strokeWidth = dp(2.5f); line.color = Swatch.marks(page, page).first; c.drawCircle(x, y, dp(22f), line)
        path.rewind(); path.moveTo(x - dp(6f), y + dp(0.5f)); path.lineTo(x - dp(1.7f), y + dp(4.5f)); path.lineTo(x + dp(6.5f), y - dp(4.5f))
        if (ring != check) { line.strokeWidth = dp(6f); line.color = Contrast.ensure(page, page, 3.0); c.drawPath(path, line) }
        line.strokeWidth = dp(3f); line.color = check; c.drawPath(path, line)
    }
}

/** The accent setting's section: the theme's own accent and beside it the [wallpaper]'s colors (014 D1; [none]: why there are none), then the groups. */
internal fun accentGridView(p: PanelScope, note: CharSequence?, own: Int, ownName: String, ownChosen: Boolean,
                            wallpaper: List<AccentSwatch>, none: CharSequence?, groups: List<Pair<String, List<AccentSwatch>>>, choose: (Int) -> Unit): AccentViews {
    val a = p.activity; val t = p.theme
    val box = p.views.panelBox()
    val marks = HashMap<Int, (Boolean) -> Unit>()
    var last: GridRows? = null
    if (note != null) box.addView(p.views.panelText(note))
    fun swatch(color: Int, name: String, chosen: Boolean, index: Int, fromWallpaper: Boolean = false) = Swatch(a, color, t.colors.background, chosen, fromWallpaper).apply {
        background = ThemeKit.rippleOval(t.colors.ripple); defaultFocusHighlightEnabled = false
        contentDescription = if (chosen) a.getString(R.string.accent_selected, name) else name
        setOnClickListener { choose(index) }
        if (chosen) tag = SettingsViews.CURRENT
        marks[index] = { on -> this.chosen = on; tag = if (on) SettingsViews.CURRENT else null; contentDescription = if (on) a.getString(R.string.accent_selected, name) else name }
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Button"
            }
        })
    }
    // The theme's own: its name beside it, so it reads as the default.
    val first = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
        isClickable = true; isFocusable = true; defaultFocusHighlightEnabled = false
        background = ThemeKit.ripple(t.colors.ripple, ThemeKit.dp(a, t.shapes.buttonDp))
        contentDescription = if (ownChosen) a.getString(R.string.accent_selected, ownName) else ownName
        setOnClickListener { choose(0) }
        if (ownChosen) tag = SettingsViews.CURRENT
        val circle = Swatch(a, own, t.colors.background, ownChosen).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val row = this
        marks[0] = { on -> circle.chosen = on; row.tag = if (on) SettingsViews.CURRENT else null; row.contentDescription = if (on) a.getString(R.string.accent_selected, ownName) else ownName }
        addView(circle)
        addView(p.views.panelText(ownName, secondary = false).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp); setPaddingRelative(a.dpi(12f), 0, a.dpi(16f), 0); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
    }
    if (wallpaper.isEmpty()) box.addView(first, LinearLayout.LayoutParams(-2, -2)) else if (p.views.smallRoom()) {
        box.addView(first, LinearLayout.LayoutParams(-2, -2))
        box.addView(LinearLayout(a).apply { for (s in wallpaper) addView(swatch(s.color, s.name, s.chosen, s.index, fromWallpaper = true)) }, LinearLayout.LayoutParams(-1, -2))
    } else box.addView(LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
        addView(first, LinearLayout.LayoutParams(0, -2, 1f)) // a long name wraps rather than push the swatches out
        for (s in wallpaper) addView(swatch(s.color, s.name, s.chosen, s.index, fromWallpaper = true))
    }, LinearLayout.LayoutParams(-1, -2))
    if (none != null) box.addView(p.views.panelText(none))
    for ((title, list) in groups) {
        box.addView(p.views.panelText(title).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.captionSp); setPadding(0, a.dpi(8f), 0, 0); ViewCompat.setAccessibilityHeading(this, true)
        }, LinearLayout.LayoutParams(-1, -2))
        val rows = GridRows(a, a.dpi(48f)).apply { for (s in list) addView(swatch(s.color, s.name, s.chosen, s.index)) }
        last = rows
        box.addView(rows, LinearLayout.LayoutParams(-1, -2))
    }
    return AccentViews(box, last!!) { index -> for ((i, mark) in marks) mark(i == index) }
}

/** The section's parts that the custom color adds to: [last] is the grid its circle ends; [mark] sets which of the others is chosen (-1: none). */
internal class AccentViews(val box: LinearLayout, val last: GridRows, val mark: (Int) -> Unit)

internal class AccentSwatch(val index: Int, val name: String, val color: Int, val chosen: Boolean, val fromWallpaper: Boolean = false)
