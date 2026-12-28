package dev.cleanroom.launcher.ui

import android.content.Context
import android.os.Build
import android.text.TextPaint
import android.view.View
import android.view.WindowManager
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import kotlin.math.max
import kotlin.math.min

/**
 * Task 020 A: the measures of Home's favorites, which the app list and search share, in dp at the default size step. [scale] brings
 * them to the step in use; what doesn't scale says so.
 */
object HomeRows {
    const val PITCH = 60f
    /** The pitch of a screen too short for nine rows of [PITCH] goes down to this. */
    const val PITCH_LEAST = 50f
    /** A favorite's icon without a plate, and the square all distances are measured from, whatever is drawn in it. */
    const val ICON = 40f
    const val GAP = 24f
    /** The least space between two icons, on a short screen. */
    private const val AIR = 16f
    /** The icons' start from the screen's edge, and from the free column where the strip or the dot button is on that side. These don't scale. */
    const val START = 48f
    const val START_BESIDE_COLUMN = 40f
    /** The least height of any row a finger can take; doesn't scale. */
    const val TOUCH = 48f

    const val LIST_PITCH = 48f
    const val SEARCH_PITCH = 52f
    const val SEARCH_PITCH_TWO_LINES = 60f
    const val LINE = 20f
    /** A preview's title and line of text together. */
    const val PREVIEW = 24f

    /** The size step in use against the default one. */
    val scale: Float get() = UiScale.factor / UiScale.forStep(UiScale.DEFAULT_STEP)

    /** The pitch for this screen at the default step; set by [measure] before Home makes its rows. */
    @Volatile var pitch = PITCH
        private set

    /** Nine favorites between the room for a heads-up card and the lowest place of the last row, on a screen of this size (all dp). */
    fun pitchFor(screen: Float, statusBar: Float, navigationBar: Float): Float {
        val top = statusBar + HeadsUp.FALLBACK_GAP_DP + HeadsUp.FALLBACK_MIN_HEIGHT_DP + HeadsUp.MARGIN_DP
        val bottom = min(screen * LOW_BOTTOM, screen - navigationBar - DOT_BAND)
        return ((bottom - top) / 9f).coerceIn(PITCH_LEAST, PITCH)
    }

    /** Reads the screen (never the number of favorites, never what the settings hold). */
    fun measure(c: Context) {
        val d = c.resources.displayMetrics.density
        val wm = c.getSystemService(WindowManager::class.java)
        val h: Int; val top: Int; val bottom: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val m = wm.maximumWindowMetrics
            val bars = m.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            h = m.bounds.height(); top = bars.top; bottom = bars.bottom
        } else {
            val p = android.graphics.Point()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(p)
            fun bar(name: String): Int = c.resources.getIdentifier(name, "dimen", "android").let { if (it == 0) 0 else c.resources.getDimensionPixelSize(it) }
            h = p.y; top = bar("status_bar_height"); bottom = bar("navigation_bar_height")
        }
        pitch = pitchFor(h / d, top / d, bottom / d)
    }

    /** The favorites' icon for this screen's pitch, dp at the default step. */
    val icon: Float get() = min(ICON, pitch - AIR)

    /** The share of the screen's height at which the last favorite ends in the low placement (answer 007). */
    const val LOW_BOTTOM = 0.9f
    /** The dot button with its margin and the gap above it (05 §1). */
    private const val DOT_BAND = 80f

    fun px(c: Context, dp: Float): Int = Math.round(c.dp(dp) * scale)
    /** As [px], but never lower than a touch target. */
    fun rowPx(c: Context, dp: Float): Int = max(px(c, dp), c.dpi(TOUCH))

    /** From the smaller icons of the app list and of search to their labels: about 28 dp, so that the labels start where Home's do. */
    fun listGap(c: Context): Int = px(c, GAP) + (px(c, ICON) - c.sdpi(CompactRows.ICON)) / 2

    /** From a row's start edge to the 40 dp square: [column] when the strip or the dot button keeps a column free on that side. */
    fun startInset(c: Context, column: Boolean): Int = c.dpi(if (column) START_BESIDE_COLUMN else START)

    // ---- rows with a notification preview: as high as their lines need at the system's font size
    private var key: Any? = null
    private val need = IntArray(2)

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
    fun previewPx(c: Context, plainPx: Int, compact: Boolean): Int {
        val t = ThemeManager.current
        val k = Triple(t, UiScale.factor, c.resources.displayMetrics.scaledDensity to c.resources.displayMetrics.density)
        synchronized(need) {
            if (key != k) {
                for (i in 0..1) lines(c, t, if (i == 1) CompactRows.LABEL else FAVORITE_LABEL).let { need[i] = it.label + it.title + it.text + 2 * px(c, 5f) }
                key = k
            }
            return max(plainPx + px(c, PREVIEW), need[if (compact) 1 else 0])
        }
    }

    const val FAVORITE_LABEL = 16f
    const val SMALL_SP = 13f
}
