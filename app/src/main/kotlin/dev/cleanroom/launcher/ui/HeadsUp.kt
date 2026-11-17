package dev.cleanroom.launcher.ui

import android.content.Context
import android.util.TypedValue

/**
 * Answer 007 §1: how much room the system's heads-up notification takes at the top of the screen, so that Home can keep
 * the first favourite out of its way.
 *
 * The card's size is the system UI's own (its resources, read at run time by name): the gap under the status bar
 * (`heads_up_status_bar_padding`, 8 dp on the emulator image) plus the notification's minimum height (`notification_min_height`,
 * 88 dp). A card with one line of title and one of text is about that tall (measured on the emulator: 82 dp high, 8 dp under
 * the bar). When a resource is missing (another system UI) the values of the emulator image are used. A larger system font
 * makes the card taller than its dp minimum, so extra height for two lines of text is added in proportion to the font scale
 * above 1.
 */
object HeadsUp {
    const val SYSTEM_UI = "com.android.systemui"
    /** Fallbacks (dp) = the values the emulator image's system UI has. */
    const val FALLBACK_GAP_DP = 8f
    const val FALLBACK_MIN_HEIGHT_DP = 88f
    /** Extra height (dp) per unit of font scale above 1: two lines of text grow with the font. */
    const val FONT_EXTRA_DP_PER_SCALE = 36f
    /** Margin left below the card (dp) so that the card never touches the first row. */
    const val MARGIN_DP = 8f

    /** The system UI's values in px, read once on a worker thread ([preload]); until then the fallbacks are used (the first frame must not wait for it). */
    @Volatile private var gapPx: Float? = null
    @Volatile private var minPx: Float? = null

    private fun sysDimen(c: Context, name: String): Float? = try {
        val r = c.packageManager.getResourcesForApplication(SYSTEM_UI)
        val id = r.getIdentifier(name, "dimen", SYSTEM_UI)
        if (id == 0) null else r.getDimension(id)
    } catch (e: Exception) { null }

    /** Reads the two dimensions off the main thread; [done] runs on that thread when the values differ from what was used so far. */
    fun preload(c: Context, done: () -> Unit) {
        if (gapPx != null) return
        val app = c.applicationContext
        Thread({
            val g = sysDimen(app, "heads_up_status_bar_padding"); val m = sysDimen(app, "notification_min_height")
            val dm = app.resources.displayMetrics
            val changed = (g != null && Math.round(g) != Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, FALLBACK_GAP_DP, dm))) ||
                (m != null && Math.round(m) != Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, FALLBACK_MIN_HEIGHT_DP, dm)))
            gapPx = g ?: TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, FALLBACK_GAP_DP, dm)
            minPx = m ?: TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, FALLBACK_MIN_HEIGHT_DP, dm)
            if (changed) done()
        }, "headsup-dims").start()
    }

    /** px from the top of the screen to the bottom of the card, margin included, when the status bar is [statusBarPx] high. */
    fun bottomPx(c: Context, statusBarPx: Int): Int {
        val dm = c.resources.displayMetrics
        fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, dm)
        val gap = gapPx ?: dp(FALLBACK_GAP_DP)
        val min = minPx ?: dp(FALLBACK_MIN_HEIGHT_DP)
        val font = (c.resources.configuration.fontScale - 1f).coerceAtLeast(0f) * dp(FONT_EXTRA_DP_PER_SCALE)
        return Math.round(statusBarPx + gap + min + font + dp(MARGIN_DP))
    }
}
