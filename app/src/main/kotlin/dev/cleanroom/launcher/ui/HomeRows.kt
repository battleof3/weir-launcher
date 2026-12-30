package dev.cleanroom.launcher.ui

import android.content.Context
import android.text.TextPaint
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import kotlin.math.max

/**
 * Tasks 020 A and 026 A: the measures of the rows. Home's favorites have the app list's, at every size step and on every screen. In dp at the
 * default size step; [scale] brings them to the step in use. What doesn't scale says so.
 */
object HomeRows {
    /** The square the rows' places are measured from: icons stand on its center line and labels start [GAP] after it, on Home and in the app list. */
    const val SQUARE = 40f
    const val GAP = 24f
    /** The square against the icon in it. */
    const val SQUARE_TO_ICON = SQUARE / 31.05f
    /** The square's start from the screen's edge, and from the free column where the strip or the dot button is on that side. These don't scale. */
    const val START = 48f
    const val START_BESIDE_COLUMN = 40f
    /** The least height of any row a finger can take, except the app list's and Home's, which follow Size; doesn't scale. */
    const val TOUCH = 48f

    const val LIST_PITCH = 48f
    const val SEARCH_PITCH = 52f
    const val SEARCH_PITCH_TWO_LINES = 60f
    const val LINE = 20f
    /** A preview's title and line of text together. */
    const val PREVIEW = 24f

    /** The size step in use against the default one. */
    val scale: Float get() = UiScale.factor / UiScale.forStep(UiScale.DEFAULT_STEP)

    /** The share of the screen's height at which the last favorite ends in the low placement (answer 007). */
    const val LOW_BOTTOM = 0.9f

    /** The height of a row of the app list and of Home without a preview: also its touch target, less than [TOUCH] at the two smaller steps (026 A2). */
    fun listPx(c: Context): Int = px(c, LIST_PITCH)
    fun px(c: Context, dp: Float): Int = Math.round(c.dp(dp) * scale)
    /** As [px], but never lower than a touch target. */
    fun rowPx(c: Context, dp: Float): Int = max(px(c, dp), c.dpi(TOUCH))

    /** From [SQUARE]'s start to the icon's. */
    fun iconShift(c: Context): Int = (px(c, SQUARE) - c.sdpi(CompactRows.ICON)) / 2

    /** From an icon to its label, about 28 dp. */
    fun listGap(c: Context): Int = px(c, GAP) + iconShift(c)

    /** From a row's start edge to [SQUARE]: [column] when the strip or the dot button keeps a column free on that side. */
    fun startInset(c: Context, column: Boolean): Int = c.dpi(if (column) START_BESIDE_COLUMN else START)

    // ---- rows with a notification preview: as high as their lines need at the system's font size
    private var key: Any? = null
    private var need = 0

    /** The label's line, a preview's title line and its text line, with this theme's fonts (px). */
    class Lines(val label: Int, val title: Int, val text: Int)

    fun lines(c: Context, t: Theme, labelSp: Float): Lines {
        fun line(sp: Float, face: android.graphics.Typeface): Int =
            TextPaint().apply { textSize = c.ssp(sp); typeface = face }.fontMetricsInt.let { it.descent - it.ascent }
        val body = ThemeKit.typeface(c, t.type.body)
        val small = SMALL_SP + t.look.previewExtraSp
        return Lines(line(labelSp, t.look.label?.let { ThemeKit.typeface(c, it) } ?: body), line(small, ThemeKit.typeface(c, t.type.bold)), line(small, body))
    }

    /** The height of a row [plainPx] high that shows a preview: 24 dp more, and more than that where its three lines need it. */
    fun previewPx(c: Context, plainPx: Int): Int {
        val t = ThemeManager.current
        val k = Triple(t, UiScale.factor, c.resources.displayMetrics.scaledDensity to c.resources.displayMetrics.density)
        synchronized(this) {
            if (key != k) { need = lines(c, t, CompactRows.LABEL).let { it.label + it.title + it.text + 2 * px(c, 5f) }; key = k }
            return max(plainPx + px(c, PREVIEW), need)
        }
    }

    const val SMALL_SP = 13f
}
