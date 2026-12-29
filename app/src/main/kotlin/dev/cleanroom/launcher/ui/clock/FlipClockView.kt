package dev.cleanroom.launcher.ui.clock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import dev.cleanroom.launcher.theme.ClockAlign
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.clockFonts
import dev.cleanroom.launcher.theme.TextShade
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.WarmPainters.Flip
import kotlin.math.min

/**
 * Task 016 B3: the time of the Big layout on flip cards: one card per digit, two round dots for the colon, the day period (12-hour
 * clocks) small at its side of the time. The cards fill the width together. The digits keep their order in a mirrored layout.
 * A screen reader gets the time as one text.
 */
class FlipClockView(context: Context) : View(context) {
    private var theme: Theme? = null
    private var painter: Flip? = null
    private var scale = 0f
    private var hours = ""
    private var minutes = ""
    private var period = ""
    private var periodFirst = false
    private val periodPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init { isFocusable = true }

    fun applyTheme(t: Theme) {
        theme = t; painter = null; scale = 0f
        periodPaint.color = t.colors.homeText
        periodPaint.typeface = ThemeKit.typeface(context, t.clockFonts.period ?: t.type.medium)
        HomeKit.shade(periodPaint, context, TextShade(t.colors.homeShadowClock, 1f, 3f))
        requestLayout(); invalidate()
    }

    /** [time] as the locale writes it ("9:41 AM", "09:41"), [dayPeriod] its day period ("" on a 24-hour clock). Returns whether it changed. */
    fun set(time: String, dayPeriod: String): Boolean {
        val at = if (dayPeriod.isEmpty()) -1 else time.indexOf(dayPeriod)
        val rest = if (at < 0) time else time.removeRange(at, at + dayPeriod.length)
        val parts = rest.split(Regex("[^\\p{Nd}]+")).filter { it.isNotEmpty() }
        val h = parts.getOrElse(0) { "" }; val m = parts.getOrElse(1) { "" }
        contentDescription = time
        val first = at == 0
        if (h == hours && m == minutes && (if (at < 0) "" else dayPeriod) == period && first == periodFirst) return false
        val count = hours.length + minutes.length; val had = period
        hours = h; minutes = m; period = if (at < 0) "" else dayPeriod; periodFirst = first
        if (count != h.length + m.length || had != period) requestLayout() // another card, another size
        invalidate()
        return true
    }

    /** Task 024 C2, C3. */
    var size = 1f
        set(v) { if (field != v) { field = v; requestLayout() } }
    var align = ClockAlign.OWN
        set(v) { if (field != v) { field = v; invalidate() } }

    /** Width in card units of the cards and dots. */
    private fun cardsUnits(): Float {
        val cards = hours.length + minutes.length
        return cards * Flip.WIDTH + Flip.DOT + cards * Flip.APART
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val d = resources.displayMetrics.density
        val width = if (MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED) resources.displayMetrics.widthPixels else MeasureSpec.getSize(wSpec)
        val avail = width - paddingLeft - paddingRight
        var units = if (hours.isEmpty()) 4 * Flip.WIDTH + Flip.DOT + 4 * Flip.APART else cardsUnits()
        if (period.isNotEmpty()) { periodPaint.textSize = PERIOD; units += PERIOD_GAP + periodPaint.measureText(period) }
        val s = min(avail / units, min(avail / units, MOST * d) * size).coerceAtLeast(0f)
        if (s != scale) { scale = s; painter = null }
        setMeasuredDimension(width, Math.ceil(((Flip.HEIGHT + Flip.BELOW) * s).toDouble()).toInt() + paddingTop + paddingBottom)
    }

    override fun onDraw(c: Canvas) {
        val t = theme ?: return
        val look = t.look.materials?.flip ?: return
        if (scale <= 0f || hours.isEmpty()) return
        val p = painter ?: Flip(look, scale, ThemeKit.typeface(context, t.clockFonts.flip ?: look.font)).also { painter = it }
        val s = scale
        periodPaint.textSize = PERIOD * s
        val periodWidth = if (period.isEmpty()) 0f else periodPaint.measureText(period) + PERIOD_GAP * s
        val whole = cardsUnits() * s + periodWidth
        // At its edge, like the date below; narrower than the line only where the cards' size is capped.
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val lead = align.lead((width - paddingLeft - paddingRight).toFloat(), whole, rtl)
        var x = if (rtl) width - paddingRight - whole - lead else paddingLeft + lead
        val top = paddingTop.toFloat()
        val base = top + Flip.HEIGHT * s
        if (period.isNotEmpty() && periodFirst) { c.drawText(period, x, base, periodPaint); x += periodWidth }
        fun cards(digits: String) {
            var i = 0
            while (i < digits.length) {
                val n = Character.charCount(digits.codePointAt(i))
                p.card(c, x, top, digits.substring(i, i + n)); x += (Flip.WIDTH + Flip.APART) * s
                i += n
            }
        }
        cards(hours)
        p.dots(c, x, top); x += (Flip.DOT + Flip.APART) * s
        cards(minutes)
        x -= Flip.APART * s
        if (period.isNotEmpty() && !periodFirst) c.drawText(period, x + PERIOD_GAP * s, base, periodPaint)
    }

    private companion object {
        /** In card units. */
        const val PERIOD = 18f
        const val PERIOD_GAP = 8f
        /** The most dp a card unit takes (a wide screen). */
        const val MOST = 2.2f
    }
}
