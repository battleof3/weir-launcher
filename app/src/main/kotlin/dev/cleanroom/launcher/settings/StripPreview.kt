package dev.cleanroom.launcher.settings

import android.content.Context
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.list.StripItem
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.ScrubberView
import dev.cleanroom.launcher.ui.StripTuning
import dev.cleanroom.launcher.ui.dp
import kotlin.math.ceil
import kotlin.math.min

/**
 * Tasks 020 C7 and 023 E: a piece of the letter strip with its bulge at the cap, from the selected letter up to where the bulge ends. It is the strip
 * itself, laid out as on this screen and drawn smaller, so that shape, colors and angles are the real ones.
 */
class StripPreview(context: Context, s: Settings, private val t: Theme) : FrameLayout(context) {
    private val strip = ScrubberView(context).apply {
        warmTwin = true; restVisible = true
        leftSide = s.stripLeft; larger = s.stripLarger
        items = ('A'..'Z').map { StripItem.Letter(it.toString()) }
        applyTheme(t)
    }
    /** The bulge's three settings as in [s]; the preview keeps its height. */
    fun show(s: Settings) { strip.travel = s.letterTravel; strip.apart = s.letterSpread; strip.tilt = s.letterTilt; if (strip.height > 0) strip.showAtCap(SELECTED) }
    private val screenW = resources.displayMetrics.widthPixels
    private val screenH = resources.displayMetrics.heightPixels

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        // The letters are made for Home: what lies behind them there, over a middle gray.
        val below = HomeKit.homeGrounds(t).let { it[it.size / 2] }
        background = HomeKit.surface(context, t, Contrast.withAlpha(below, 0xFF), ThemeKit.dp(context, t.shapes.cardDp), trim = false)
        clipToOutline = true
        addView(strip, LayoutParams(screenW, screenH))
    }

    override fun onMeasure(w: Int, h: Int) {
        strip.measure(MeasureSpec.makeMeasureSpec(screenW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(screenH, MeasureSpec.EXACTLY))
        strip.layout(0, 0, screenW, screenH)
        setMeasuredDimension(MeasureSpec.getSize(w), ceil((strip.flank(SELECTED, StripTuning.SPREAD_TO) + dp(BELOW)) * SCALE).toInt())
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        strip.layout(0, 0, screenW, screenH)
        strip.showAtCap(SELECTED)
    }

    override fun dispatchDraw(c: Canvas) {
        // The strip's own edge at the preview's side toward it, the selected letter below the middle.
        val k = min(SCALE, width.toFloat() / screenW)
        c.save()
        c.clipRect(0, 0, width, height)
        c.translate(if (strip.leftSide) 0f else width - k * screenW, height - k * (strip.centerY(SELECTED, strip.leftSide) + dp(BELOW)))
        c.scale(k, k)
        super.dispatchDraw(c)
        c.restore()
    }

    private companion object {
        const val SCALE = 0.6f
        /** L: with room above it for the whole flank and below it for the full distances, at any spread. */
        const val SELECTED = 11
        /** How much is shown below the selected letter's center: room for the next one, at any spread. */
        const val BELOW = 124f
    }
}
