package dev.cleanroom.launcher.ui.clock

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.text.style.RelativeSizeSpan
import android.text.TextPaint
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.ClockAlign
import dev.cleanroom.launcher.theme.clockFonts
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.markAccent
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Task 008 B: texts of the clock layouts, by the system's language, region and 12/24-hour setting. */
object ClockFormat {
    /** The time; the day period ("AM") a smaller span; with [colon] the separator between hours and minutes in that color. */
    fun time(now: Date, loc: Locale, is24: Boolean, colon: Int?, dayPeriodScale: Float = 0.4f, dayPeriodFace: Typeface? = null): CharSequence {
        val pattern = DateFormat.getBestDateTimePattern(loc, if (is24) "Hm" else "hm")
        val full = SimpleDateFormat(pattern, loc).format(now)
        val sb = SpannableStringBuilder(full)
        if (!is24) {
            val ap = SimpleDateFormat("a", loc).format(now)
            val i = if (ap.isEmpty()) -1 else full.indexOf(ap)
            if (i >= 0) sb.setSpan(RelativeSizeSpan(dayPeriodScale), i, i + ap.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (i >= 0 && dayPeriodFace != null) sb.setSpan(FaceSpan(dayPeriodFace), i, i + ap.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (colon != null) separator(full)?.let { (a, b) -> sb.setSpan(ForegroundColorSpan(colon), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        return sb
    }

    /** Start and end of the separator between the first two runs of digits ("12:30" -> the colon), or null. */
    fun separator(s: String): Pair<Int, Int>? {
        var i = 0
        while (i < s.length && !Character.isDigit(s[i])) i++
        while (i < s.length && Character.isDigit(s[i])) i++
        val a = i
        while (i < s.length && !Character.isDigit(s[i]) && !Character.isLetter(s[i]) && !Character.isWhitespace(s[i])) i++
        return if (i > a && i < s.length && Character.isDigit(s[i])) a to i else null
    }

    /** A date by the locale's best pattern for [skeleton]; [upper] in capitals; the weekday name in [weekdayFace] when given. */
    fun date(now: Date, loc: Locale, skeleton: String, upper: Boolean = false, weekdayFace: Typeface? = null): CharSequence {
        val text0 = SimpleDateFormat(DateFormat.getBestDateTimePattern(loc, skeleton), loc).format(now)
        val text = if (upper) text0.uppercase(loc) else text0
        if (weekdayFace == null) return text
        val sb = SpannableStringBuilder(text)
        for (k in listOf("EEEE", "EEE")) {
            val w0 = SimpleDateFormat(k, loc).format(now)
            val w = if (upper) w0.uppercase(loc) else w0
            val i = text.indexOf(w)
            if (i >= 0) { sb.setSpan(FaceSpan(weekdayFace), i, i + w.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); break }
        }
        return sb
    }

    /**
     * Where a date that starts with its weekday may wrap: only after the weekday, so that day and month stay on one line (QA r23 p2).
     * The positions of the other spaces, which become non-breaking ones; none when the date starts with something else.
     */
    fun gluedSpaces(text: String, weekday: String): List<Int> {
        if (weekday.isEmpty() || !text.startsWith(weekday, ignoreCase = true)) return emptyList()
        return text.indices.filter { it >= weekday.length && text[it] == ' ' }.drop(1)
    }

    /** B2: the next alarm's day and time ("Tue 6:30"). */
    fun alarm(at: Long, loc: Locale, is24: Boolean): String =
        SimpleDateFormat(DateFormat.getBestDateTimePattern(loc, if (is24) "EEEHmm" else "EEEhmm"), loc).format(Date(at))

    /** B3: "1h 12m" (the strings follow the language). */
    fun duration(c: Context, ms: Long): String {
        val m = ms / 60_000L
        return if (m < 60) c.getString(R.string.clock_minutes, m) else c.getString(R.string.clock_hours_minutes, m / 60, m % 60)
    }

    fun count(n: Long, loc: Locale): String = java.text.NumberFormat.getIntegerInstance(loc).format(n)
}

/** A span that draws its text in another typeface (the weekday in Paper's bold). */
class FaceSpan(private val face: Typeface) : MetricAffectingSpan() {
    override fun updateDrawState(tp: TextPaint) { tp.typeface = face }
    override fun updateMeasureState(tp: TextPaint) { tp.typeface = face }
}

/**
 * B: the analog face. Hour marks, hour and minute hands, the minute hand's tip and the center dot in the accent. It is
 * never mirrored. [set] is called once a minute; the face redraws only when the minute changed (no second hand, no work
 * in between, 12 §5).
 */
class AnalogFace(context: Context) : View(context) {
    private var hour = -1
    private var minute = -1
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val face = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val hand = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val tip = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
        // Painted once a minute into a bitmap: the shadowed strokes would each need GPU programs of their own, compiled in
        // Home's first full frame (0.6 s longer on the emulator).
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun applyTheme(t: Theme) {
        val c = t.colors
        val sh = dp(3f)
        ring.color = c.homeText; ring.strokeWidth = dp(2f); ring.setShadowLayer(sh, 0f, dp(1f), c.homeShadowClock)
        face.color = Contrast.withAlpha(c.homeVeil, 0x38)
        mark.color = c.homeText; mark.setShadowLayer(sh, 0f, dp(1f), c.homeShadowClock)
        hand.color = c.homeText; hand.setShadowLayer(sh, 0f, dp(1f), c.homeShadowClock)
        tip.color = t.markAccent; dot.color = t.markAccent
        invalidate()
    }

    /** Returns whether the hands moved. */
    fun set(h: Int, m: Int): Boolean {
        if (h == hour && m == minute) return false
        hour = h; minute = m
        invalidate()
        return true
    }

    companion object {
        /** From the view's edge to the ring as drawn. */
        fun inset(v: View): Float = v.dp(2f)
    }

    override fun onDraw(c: Canvas) {
        val r = min(width, height) / 2f - dp(3f)
        if (r <= 0f || hour < 0) return
        val cx = width / 2f; val cy = height / 2f
        c.drawCircle(cx, cy, r, face)
        c.drawCircle(cx, cy, r, ring)
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0)
            val major = i % 3 == 0
            mark.strokeWidth = dp(if (major) 3f else 1.6f)
            val r0 = r * (if (major) 0.78f else 0.84f); val r1 = r * 0.92f
            c.drawLine(cx + (r0 * sin(a)).toFloat(), cy - (r0 * cos(a)).toFloat(), cx + (r1 * sin(a)).toFloat(), cy - (r1 * cos(a)).toFloat(), mark)
        }
        val ha = Math.toRadians(((hour % 12) + minute / 60.0) * 30.0)
        val ma = Math.toRadians(minute * 6.0)
        hand.strokeWidth = dp(4f)
        c.drawLine(cx, cy, cx + (r * 0.5f * sin(ha)).toFloat(), cy - (r * 0.5f * cos(ha)).toFloat(), hand)
        hand.strokeWidth = dp(2.6f)
        val mx = cx + (r * 0.74f * sin(ma)).toFloat(); val my = cy - (r * 0.74f * cos(ma)).toFloat()
        c.drawLine(cx, cy, mx, my, hand)
        tip.strokeWidth = dp(2.6f)
        c.drawLine(cx + (r * 0.56f * sin(ma)).toFloat(), cy - (r * 0.56f * cos(ma)).toFloat(), mx, my, tip)
        c.drawCircle(cx, cy, dp(4.5f), dot)
    }
}

/** B2: the battery symbol: an outline with the charge filled in, a bolt while charging. Square corners (no radius). */
class BatteryGlyph(private val density: Float) : Drawable() {
    var charge = 0; var charging = false
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bolt = Paint(Paint.ANTI_ALIAS_FLAG)
    var color = 0; var boltColor = 0
    override fun draw(c: Canvas) {
        val b = bounds
        val w = b.width().toFloat(); val h = b.height().toFloat()
        val sw = 1.6f * density
        val layer = if (charging && boltColor == color) c.saveLayer(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), null) else -1
        line.strokeWidth = sw; line.color = color; fill.color = color; bolt.color = boltColor
        val bodyL = b.left + w * 0.14f; val bodyR = b.right - w * 0.14f
        val bodyT = b.top + h * 0.2f; val bodyB = b.bottom - h * 0.08f
        c.drawRect(bodyL, bodyT, bodyR, bodyB, line)
        c.drawRect(b.left + w * 0.38f, b.top + h * 0.06f, b.right - w * 0.38f, bodyT, fill)
        val inner = (bodyB - bodyT - 2.5f * sw) * charge.coerceIn(0, 100) / 100f
        val level = bodyB - 1.25f * sw - inner
        c.drawRect(bodyL + 1.25f * sw, level, bodyR - 1.25f * sw, bodyB - 1.25f * sw, fill)
        if (charging) {
            val p = android.graphics.Path()
            val mx = (bodyL + bodyR) / 2f; val my = (bodyT + bodyB) / 2f; val k = (bodyB - bodyT) / 2.4f
            p.moveTo(mx + k * 0.25f, my - k); p.lineTo(mx - k * 0.45f, my + k * 0.15f); p.lineTo(mx, my + k * 0.15f)
            p.lineTo(mx - k * 0.25f, my + k); p.lineTo(mx + k * 0.45f, my - k * 0.15f); p.lineTo(mx, my - k * 0.15f); p.close()
            if (boltColor != color) c.drawPath(p, bolt)
            else { // one ink for both (Paper): the bolt shows light where the charge is filled in and dark where it is not
                c.save(); c.clipPath(p); c.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); c.restore()
                c.save(); c.clipRect(bodyL, bodyT, bodyR, level); c.drawPath(p, bolt); c.restore()
            }
        }
        if (layer != -1) c.restoreToCount(layer)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * B2: a small symbol and text over the wallpaper (next alarm, battery) on the clock's small line; [stacked]: the symbol above the
 * text, which shrinks to the width it gets (Glance's tiles).
 */
class Chip(context: Context, iconRes: Int = 0, sizeSp: Float = 14f, stacked: Boolean = false) : LinearLayout(context) {
    val icon = ImageView(context)
    /** Always one line, smaller where it has to be (QA r28 p4b: an alarm's "Sun 7:01 am" stood on two in Glance's tile). */
    val text = dev.cleanroom.launcher.ui.FitTextView(context).apply { maxSp = sizeSp * UiScale.factor; minSp = 9f }
    val battery: BatteryGlyph? = if (iconRes == 0) BatteryGlyph(context.resources.displayMetrics.density) else null

    init {
        orientation = if (stacked) VERTICAL else HORIZONTAL; gravity = Gravity.CENTER
        if (iconRes != 0) icon.setImageResource(iconRes) else icon.setImageDrawable(battery)
        val s = (dp(if (stacked) 20f else sizeSp + 3f) * UiScale.factor).toInt()
        val gap = (dp(4f) * UiScale.factor).toInt()
        addView(icon, LayoutParams(s, s).apply { if (stacked) bottomMargin = gap else marginEnd = gap })
        text.maxLines = 1; text.includeFontPadding = false
        text.textDirection = TEXT_DIRECTION_LOCALE
        addView(text, LayoutParams(-2, -2))
    }

    /** The text's size (px) when nothing makes it smaller. */
    val fullPx = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sizeSp * UiScale.factor, resources.displayMetrics)
    private val fullSp = sizeSp * UiScale.factor

    /** Draws the text at no more than [px] (a neighbor on the same line had to shrink that far). */
    fun capPx(px: Float) {
        val sp = if (px >= fullPx) fullSp else fullSp * px / fullPx
        (text as? dev.cleanroom.launcher.ui.FitTextView)?.let { if (it.maxSp != sp) { it.maxSp = sp; it.forceLayout(); forceLayout() } }
    }

    fun applyTheme(t: Theme, onCard: Boolean = false) {
        val col = if (onCard) t.colors.textPrimary else t.colors.homeText
        text.setTextColor(col); text.typeface = ThemeKit.typeface(context, t.type.medium)
        if (!onCard) text.clockShade(dp(5f), dp(1f), t.colors.homeShadowClock, t.clockFonts.textShades) else text.clockShade(0f, 0f, 0)
        if (battery != null) { battery.color = col; battery.boltColor = if (onCard) t.colors.accent else t.markAccent; icon.invalidate() }
        else ThemeKit.tintIcon(icon, col)
    }
}

/** B3/B: a Glance tile: a symbol above a short value (or the weather badge), on the theme's card surface. Tiles share the row's width. */
class Tile(context: Context, iconRes: Int, content: View? = null) : LinearLayout(context) {
    val chip: Chip? = if (content == null) Chip(context, iconRes, 14f, stacked = true) else null

    init {
        orientation = VERTICAL; gravity = Gravity.CENTER
        val v = (dp(9f) * UiScale.factor).toInt()
        val h = dp(4f).toInt() // narrow at the sides at every size step: five tiles must fit the row
        setPadding(h, v, h, v)
        addView(content ?: chip!!, LayoutParams(-2, -2))
        minimumHeight = (dp(58f) * UiScale.factor).toInt()
    }

    fun applyTheme(t: Theme) {
        background = HomeKit.surface(context, t, t.colors.card, dp(t.shapes.cardDp) * 0.7f)
        chip?.applyTheme(t, onCard = true)
    }
}

/** A line of small items that goes on to a second line when they do not fit; mirrors in right-to-left. [centered]: lines are centered. */
class FlowLine(context: Context, private val gapPx: Int, private val rowGapPx: Int) : ViewGroup(context) {
    var centered = false
        set(v) { if (field != v) { field = v; requestLayout() } }
    /** Task 024 C3: where the lines stand; the items keep their order. */
    var align = ClockAlign.OWN
        set(v) { if (field != v) { field = v; requestLayout() } }
    /** Before going on to a second line, the texts shrink together down to this part of their size (1: they do not). */
    var shrinkTo = 1f
    private class Row(val views: ArrayList<View> = ArrayList(), var w: Int = 0, var h: Int = 0)
    private val rows = ArrayList<Row>()

    init { clipChildren = false }

    /** The largest text size (px) of the items' texts from now on. */
    private fun setCap(px: Float) {
        for (i in 0 until childCount) when (val v = getChildAt(i)) { is Chip -> v.capPx(px); is dev.cleanroom.launcher.weather.WeatherBadge -> v.capPx(px) }
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val limit = if (MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE / 2 else MeasureSpec.getSize(wSpec)
        rows.clear()
        fun measureAll() {
            for (i in 0 until childCount) getChildAt(i).let { if (it.visibility != GONE) it.measure(MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)) }
        }
        // An item too long for the width shrinks; its neighbors then take the same text size (QA r21 p2: a small alarm beside a large battery).
        setCap(Float.MAX_VALUE); measureAll()
        val shown = (0 until childCount).map { getChildAt(it) }.filter { it.visibility != GONE }
        val common = shown.filterIsInstance<Chip>().filter { it.text.textSize < it.fullPx - 0.5f }.minOfOrNull { it.text.textSize }
        if (common != null) { setCap(common); measureAll() }
        else if (shrinkTo < 1f) shown.filterIsInstance<Chip>().firstOrNull()?.fullPx?.let { full ->
            var k = 1f
            fun fits() = shown.sumOf { it.measuredWidth } + gapPx * (shown.size - 1) <= limit
            while (!fits() && k > shrinkTo) { k = maxOf(shrinkTo, k - 0.03f); setCap(full * k); measureAll() }
            if (!fits()) { setCap(Float.MAX_VALUE); measureAll() } // two lines anyway: at full size
        }
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            var r = rows.lastOrNull()
            if (r == null || r.w + gapPx + c.measuredWidth > limit) { r = Row(); rows += r }
            r.w += c.measuredWidth + (if (r.views.isEmpty()) 0 else gapPx); r.h = maxOf(r.h, c.measuredHeight); r.views += c
        }
        val w = if (MeasureSpec.getMode(wSpec) == MeasureSpec.EXACTLY) limit else rows.maxOfOrNull { it.w } ?: 0
        setMeasuredDimension(w, rows.sumOf { it.h } + rowGapPx * (rows.size - 1).coerceAtLeast(0))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        var y = 0
        for (row in rows) {
            var x = align.lead(w.toFloat(), row.w.toFloat(), rtl, if (centered) (w - row.w) / 2f else 0f).toInt() // from the start edge
            for (v in row.views) {
                val left = if (rtl) w - x - v.measuredWidth else x
                val top = y + (row.h - v.measuredHeight) / 2
                v.layout(left, top, left + v.measuredWidth, top + v.measuredHeight)
                x += v.measuredWidth + gapPx
            }
            y += row.h + rowGapPx
        }
    }
}

/**
 * B "One line": lays its children out in one row, in order, with a small dot between them. When they do not all fit, the larger
 * texts give way first: every item is drawn at no more than a common text size, lowered until the line fits, but not below
 * [MIN_SP]; past that, items are left out from the end. Mirrors in right-to-left layouts.
 */
class OneLineRow(context: Context) : ViewGroup(context) {
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shown = ArrayList<View>()
    private val size = HashMap<View, Float>()
    /** Task 024 C2: the whole line's size, 1 = as it was. */
    var scale = 1f
        set(v) { if (field != v) { field = v; requestLayout() } }
    var align = ClockAlign.OWN
        set(v) { if (field != v) { field = v; requestLayout() } }
    /** Whether the line had to be made smaller than [scale] asks for. */
    var limited = false; private set
    private var cap = 0f // the common largest text size now, sp

    fun applyTheme(t: Theme) { dotPaint.color = t.colors.homeTextSecondary; dotPaint.setShadowLayer(dp(3f), 0f, dp(1f), t.colors.homeShadowClock); invalidate() }

    init { setWillNotDraw(false); clipChildren = false }

    /** Adds [v], whose text is [sp] large at the standard size step. */
    fun add(v: View, sp: Float) { size[v] = sp * UiScale.factor; addView(v) }

    /** The first item (the time) keeps a quarter more than the rest, so it still leads the line. */
    private fun k(v: View) = ((if (v === getChildAt(0)) cap * 1.25f else cap) / size.getValue(v)).coerceAtMost(scale)
    private val gap get() = dp((cap * 0.7f).coerceAtMost(14f * UiScale.factor))

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec).coerceAtLeast(1)
        shown.clear()
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            c.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            shown += c
        }
        fun need() = shown.sumOf { (it.measuredWidth * k(it)).toDouble() } + gap * (shown.size - 1)
        cap = (size.values.maxOrNull() ?: 1f) * scale
        val asked = cap; val all = shown.size
        while (shown.isNotEmpty() && need() > w) {
            if (cap > MIN_SP) cap = maxOf(MIN_SP, cap - 0.25f)
            else if (shown.size > 1) shown.removeAt(shown.size - 1)
            else break
        }
        limited = cap < asked || shown.size < all
        setMeasuredDimension(w, Math.ceil(shown.maxOfOrNull { (it.measuredHeight * k(it)).toDouble() } ?: 0.0).toInt())
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val line = (shown.sumOf { (it.measuredWidth * k(it)).toDouble() } + gap * (shown.size - 1)).toFloat()
        var x = align.lead((r - l).toFloat(), line, rtl) // drawn distance from the start edge
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c !in shown) { c.layout(0, 0, 0, 0); continue }
            val k = k(c)
            val vw = c.measuredWidth * k
            val left = Math.round(if (rtl) (r - l) - x - vw else x)
            val top = Math.round((b - t - c.measuredHeight * k) / 2f)
            c.pivotX = 0f; c.pivotY = 0f; c.scaleX = k; c.scaleY = k
            c.layout(left, top, left + c.measuredWidth, top + c.measuredHeight)
            x += vw + gap
        }
    }

    override fun onDraw(c: Canvas) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        for (i in 1 until shown.size) {
            val b = shown[i]
            val x = if (rtl) b.left + b.measuredWidth * k(b) + gap / 2f else b.left - gap / 2f
            c.drawCircle(x, height / 2f, (gap / 7f).coerceAtLeast(dp(1.2f)), dotPaint)
        }
    }

    private companion object { const val MIN_SP = 10f }
}

/** Hours (0-23) and minutes now, in the device's time zone (read at every call, never cached). */
internal fun nowHm(now: Date): Pair<Int, Int> = Calendar.getInstance().run { time = now; get(Calendar.HOUR_OF_DAY) to get(Calendar.MINUTE) }

/** The weekday face for a theme that bolds it (Paper), else null. */
internal fun weekdayFace(c: Context, t: Theme): Typeface? = if (t.look.dateWeekdayBold) ThemeKit.typeface(c, t.type.bold) else null

/** Task 016 B5: where the clock's digits have a font of their own (Cat café), the day period beside them keeps the text's. */
internal fun periodFace(c: Context, t: Theme): Typeface? = t.clockFonts.period?.let { ThemeKit.typeface(c, it) }
