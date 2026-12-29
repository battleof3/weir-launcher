package dev.cleanroom.launcher.ui

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Rect
import android.os.Build
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Task 024 E2: how large the top area's widget is. The frame is what the widget's view covers; the platform keeps a padding inside it. A widget that can be
 * made wider gets the whole width, another one its default width; the height is the default height, or the one the user set.
 */
object WidgetFrame {
    /** A widget's cells across and down. */
    data class Cells(val across: Int, val down: Int)

    /** What a widget asks for, in px without the platform's padding ([padW], [padH]). [screen]: the screen's width. [target]: the cells it names itself (Android 12 and later). */
    class Wish(val minW: Int, val minH: Int, val wider: Boolean, val target: Cells?, val padW: Int, val padH: Int, val density: Float, val screen: Int) {
        val cells: Cells get() = target ?: Cells(cells(minW / density), cells(minH / density))
    }

    /** The platform's guide: a widget of n cells asks for 70 n - 30 dp. */
    fun cells(minDp: Float): Int = ceil((minDp + 30f) / 70f - 0.001f).toInt().coerceAtLeast(1)

    /** A cell is a square: a fifth of the screen's width, at most [CELL_MAX_DP]. The same in the block, whose area is narrower. */
    fun cell(screen: Int, density: Float): Float = min(screen / 5f, CELL_MAX_DP * density)

    private fun defaultWidth(w: Wish, area: Int): Int = min(area, max(Math.round(w.cells.across * cell(w.screen, w.density)), w.minW + w.padW))

    /** The width in its preview: its default one, also of a widget that can be made wider. */
    fun preferredWidth(w: Wish, area: Int): Int = defaultWidth(w, area)

    fun width(w: Wish, area: Int): Int = if (w.wider) area else defaultWidth(w, area)

    /** The height on automatic. As many cells down as across: never lower than wide by default, so that a square isn't squeezed. */
    fun height(w: Wish, area: Int): Int {
        val h = max(Math.round(w.cells.down * cell(w.screen, w.density)), w.minH + w.padH)
        return if (w.cells.down == w.cells.across) max(h, defaultWidth(w, area)) else h
    }

    fun wish(c: Context, i: AppWidgetProviderInfo): Wish {
        val pad = AppWidgetHostView.getDefaultPaddingForWidget(c, i.provider, null) ?: Rect()
        val target = if (Build.VERSION.SDK_INT >= 31 && i.targetCellWidth > 0 && i.targetCellHeight > 0) Cells(i.targetCellWidth, i.targetCellHeight) else null
        return Wish(i.minWidth, i.minHeight, i.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0, target, pad.left + pad.right, pad.top + pad.bottom, c.resources.displayMetrics.density, c.resources.displayMetrics.widthPixels)
    }

    private const val CELL_MAX_DP = 90f
}
