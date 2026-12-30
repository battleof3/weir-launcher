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
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi

/** Task 012 B: one accent color as a round swatch; the chosen one has a ring around it and a check mark on it. */
class Swatch(c: Context, private val color: Int, private val page: Int, private val chosen: Boolean, private val fromWallpaper: Boolean = false) : View(c) {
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
    private fun columns(width: Int) = (width / cell).coerceAtLeast(1)
    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        for (i in 0 until childCount) measureChild(getChildAt(i), MeasureSpec.makeMeasureSpec(cell, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        val rows = (childCount + columns(width) - 1) / columns(width)
        setMeasuredDimension(width, rows * cell)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val n = columns(r - l)
        // Eight colors to a group: the cells spread over the width only as far as eight fit, so the groups line up.
        val step = if (childCount >= n || n <= 8) (r - l) / minOf(n, 8).coerceAtLeast(1) else cell
        for (i in 0 until childCount) {
            val v = getChildAt(i); val col = i % minOf(n, 8); val row = i / minOf(n, 8)
            val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) r - l - col * step - v.measuredWidth else col * step
            v.layout(x, row * cell, x + v.measuredWidth, row * cell + v.measuredHeight)
        }
    }
}

/** The accent setting's section: the theme's own accent and beside it the [wallpaper]'s colors (014 D1; [none]: why there are none), then the groups. */
internal fun accentGridView(p: PanelScope, note: CharSequence?, own: Int, ownName: String, ownChosen: Boolean,
                            wallpaper: List<AccentSwatch>, none: CharSequence?, groups: List<Pair<String, List<AccentSwatch>>>, choose: (Int) -> Unit): View {
    val a = p.activity; val t = p.theme
    val box = p.views.panelBox()
    if (note != null) box.addView(p.views.panelText(note))
    fun swatch(color: Int, name: String, chosen: Boolean, index: Int, fromWallpaper: Boolean = false) = Swatch(a, color, t.colors.background, chosen, fromWallpaper).apply {
        background = ThemeKit.rippleOval(t.colors.ripple); defaultFocusHighlightEnabled = false
        contentDescription = if (chosen) a.getString(R.string.accent_selected, name) else name
        setOnClickListener { choose(index) }
        if (chosen) tag = SettingsViews.CURRENT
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
        addView(Swatch(a, own, t.colors.background, ownChosen).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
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
        box.addView(GridRows(a, a.dpi(48f)).apply { for (s in list) addView(swatch(s.color, s.name, s.chosen, s.index)) }, LinearLayout.LayoutParams(-1, -2))
    }
    return box
}

internal class AccentSwatch(val index: Int, val name: String, val color: Int, val chosen: Boolean, val fromWallpaper: Boolean = false)
