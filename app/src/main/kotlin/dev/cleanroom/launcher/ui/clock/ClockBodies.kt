package dev.cleanroom.launcher.ui.clock

import android.content.Context
import android.text.TextUtils
import android.text.SpannableStringBuilder
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.ClockLayout
import dev.cleanroom.launcher.theme.ClockAlign
import dev.cleanroom.launcher.theme.ClockLook
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.clockFonts
import dev.cleanroom.launcher.theme.colonColor
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.FitTextView
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.weather.WeatherBadge
import dev.cleanroom.launcher.weather.WeatherDisplay
import java.util.Date
import java.util.Locale

/** The platform keeps a text's lines when only its alignment changes, and shows the new one with the next other change: the lines are made anew here. */
internal fun TextView.alignTo(a: Int) { if (textAlignment != a) { textAlignment = a; text = text } }

/** What a clock layout can ask of the top area: open the clock app, the calendar, the weather card; the long press. */
class ClockActions(
    val openClock: (View) -> Unit,
    val openCalendar: (View) -> Unit,
    val weatherTap: (View) -> Unit,
    val weatherHold: (View) -> Unit,
    val longPress: () -> Unit,
)

/** Which extras and tiles are on (settings), for building and refreshing a layout. */
data class ClockWants(val alarm: Boolean, val battery: Boolean, val steps: Boolean, val screenTime: Boolean)

/**
 * Task 008 B: the clock layouts other than Standard (which stays in TopArea as it was). A body builds its views into [col]:
 * [head] is the part that always shows, [dateLine] (may be null) the part the top area leaves out first at a small set
 * height (TopArea.fit). The agenda list is added below by the top area.
 */
abstract class ClockBody(protected val c: Context, protected val act: ClockActions, protected val wants: ClockWants, protected val look: ClockLook = ClockLook()) {
    val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    abstract val head: View
    open val dateLine: View? = null
    /** Whether [dateLine] has something to show now (the top area hides it only for want of height). */
    open val dateLineWanted: Boolean get() = dateLine != null
    /** The height of this layout alone, without the agenda below it. */
    fun clockHeight(): Int {
        fun part(v: View?): Int = if (v == null) 0 else v.measuredHeight + (v.layoutParams as LinearLayout.LayoutParams).topMargin
        return col.paddingTop + part(head) + (if (dateLineWanted) part(dateLine) else 0) + col.paddingBottom
    }
    var weatherBadge: WeatherBadge? = null; protected set
    protected var th: Theme? = null
    protected var wx: WeatherDisplay? = null

    protected fun s(v: Float) = (c.dp(v) * UiScale.factor).toInt()
    /**
     * Space at the sides: as [s] up to the standard step, then it stays. Growing on, it took the width from the text, so the small line
     * was smaller at the largest step than at the standard one, or left the battery alone on a second line (QA r22 p2).
     */
    protected fun side(v: Float) = (c.dp(v) * minOf(UiScale.factor, UiScale.forStep(UiScale.DEFAULT_STEP))).toInt()

    /** Sets times and dates from [now]; returns whether a text changed (the size may have). */
    abstract fun refresh(now: Date, loc: Locale, is24: Boolean): Boolean
    /** [t] as the clock is drawn in it ([dev.cleanroom.launcher.theme.forClock]). */
    abstract fun applyTheme(t: Theme)
    /**
     * Task 024 C3: puts the content on the side [look] names. The column has the layout direction of that side already; lines of several items keep
     * the screen's own ([dir]) and with it their order.
     */
    open fun arrange(dir: Int) {}
    /** Whether the time could not become as large as its size setting asks for. */
    open val limited: Boolean get() = false

    protected fun edge(v: TextView) {
        if (look.align != ClockAlign.OWN) v.alignTo(if (look.align == ClockAlign.CENTER) View.TEXT_ALIGNMENT_CENTER else View.TEXT_ALIGNMENT_VIEW_START)
    }
    protected fun line(v: FlowLine, dir: Int) { if (look.align != ClockAlign.OWN) v.layoutDirection = dir; v.align = look.align }
    open fun setWeather(w: WeatherDisplay?) { wx = w; weatherBadge?.bind(w) }
    /** The extras and tiles from [d]; returns whether something appeared, went or changed. */
    abstract fun setData(d: ClockData, loc: Locale, is24: Boolean): Boolean

    protected fun text(sp: Float, lines: Int = 1): TextView = dev.cleanroom.launcher.ui.HomeTextView(c).apply {
        textSize = sp * UiScale.factor; maxLines = lines; ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false; textDirection = View.TEXT_DIRECTION_LOCALE
    }

    /**
     * The time reads in the direction of its day period ("7:00 PM", also in a mirrored layout; Hebrew's goes right to left); digits
     * alone follow the layout. It keeps the start edge either way.
     */
    protected fun <T : TextView> timeDirection(v: T): T = v.apply { textDirection = View.TEXT_DIRECTION_FIRST_STRONG; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }

    /** One line that shrinks to the width it gets instead of being cut. */
    protected fun fit(sp: Float) = FitTextView(c).apply {
        maxSp = sp * UiScale.factor; minSp = 9f; maxLines = 1; includeFontPadding = false; textDirection = View.TEXT_DIRECTION_LOCALE
    }

    protected fun clickable(v: View, tap: (View) -> Unit) { v.setOnClickListener { tap(it) }; v.setOnLongClickListener { act.longPress(); true } }

    protected fun homeText(v: TextView, t: Theme, font: dev.cleanroom.launcher.theme.FontSpec, shadowDp: Float = 6f, shades: Int = t.clockFonts.textShades) {
        v.setTextColor(t.colors.homeText)
        v.typeface = ThemeKit.typeface(c, font)
        (v as dev.cleanroom.launcher.ui.HomeTextView).clockShade(c.dp(shadowDp), c.dp(1f), t.colors.homeShadowClock, shades)
    }

    /** The weather as it is drawn. Home lays its touch target over it (task 025 M1). */
    open val weatherView: View? get() = weatherBadge
    /** What else can be touched or read here: the weather's target never reaches into it. */
    abstract val neighbors: List<View?>

    protected fun badge() = WeatherBadge(c, small = true).also { b -> b.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; weatherBadge = b }

    /** Next alarm and battery chips, shown or gone from [d]; returns whether visibility or text changed. */
    protected fun bindChips(alarm: Chip?, battery: Chip?, d: ClockData, loc: Locale, is24: Boolean): Boolean {
        var changed = false
        alarm?.let { ch ->
            val at = d.alarmAt
            val vis = if (wants.alarm && at != null) View.VISIBLE else View.GONE
            if (ch.visibility != vis) { ch.visibility = vis; changed = true }
            if (at != null) {
                val tx = ClockFormat.alarm(at, loc, is24)
                if (ch.text.text.toString() != tx) { ch.text.text = tx; changed = true }
                ch.contentDescription = c.getString(R.string.clock_alarm_desc, tx)
            }
        }
        battery?.let { ch ->
            val vis = if (wants.battery && d.batteryLevel >= 0) View.VISIBLE else View.GONE
            if (ch.visibility != vis) { ch.visibility = vis; changed = true }
            if (d.batteryLevel >= 0) {
                val tx = java.text.NumberFormat.getPercentInstance(loc).format(d.batteryLevel / 100.0)
                if (ch.text.text.toString() != tx || ch.battery?.charging != d.charging || ch.battery.charge != d.batteryLevel) {
                    ch.text.text = tx; ch.battery?.charge = d.batteryLevel; ch.battery?.charging = d.charging; ch.icon.invalidate(); changed = true
                }
                ch.contentDescription = c.getString(if (d.charging) R.string.clock_battery_charging_desc else R.string.clock_battery_desc, tx)
            }
        }
        return changed
    }

    protected fun alarmChip(sp: Float = 14f) = Chip(c, R.drawable.ic_clk_alarm, sp).apply { visibility = View.GONE; clickable(this) { act.openClock(it) } }
    protected fun batteryChip(sp: Float = 14f) = Chip(c, 0, sp).apply { visibility = View.GONE; setOnLongClickListener { act.longPress(); true } }

    /** The small line (weather when on, then the extras), wrapping its items from the start edge. */
    protected fun smallLine(vararg items: View): FlowLine = FlowLine(c, side(16f), s(6f)).apply { for (v in items) addView(v) }

    protected fun hideEmpty(line: View, vararg items: View): Boolean {
        val vis = if (items.any { it.visibility == View.VISIBLE }) View.VISIBLE else View.GONE
        if (line.visibility == vis) return false
        line.visibility = vis; return true
    }

    companion object {
        fun create(layout: ClockLayout, c: Context, act: ClockActions, wants: ClockWants, look: ClockLook): ClockBody? = when (layout) {
            ClockLayout.STANDARD -> null
            ClockLayout.BIG -> BigClock(c, act, wants, look)
            ClockLayout.ONE_LINE -> OneLineClock(c, act, wants, look)
            ClockLayout.ANALOG -> AnalogClock(c, act, wants, look)
            ClockLayout.GLANCE -> GlanceClock(c, act, wants, look)
        }
    }
}

/** B "Big": a very large time as wide as the area allows (colon in the accent), the full date, a small line (weather, extras). */
class BigClock(c: Context, act: ClockActions, wants: ClockWants, look: ClockLook) : ClockBody(c, act, wants, look) {
    private val time = FitTextView(c).apply {
        withSpans = true
        scale = look.scale
        maxSp = 200f * UiScale.factor; minSp = 36f; // the width is the limit, also for a short time ("6:36 PM", QA r21 p2)
        includeFontPadding = false; maxLines = 1; setHorizontallyScrolling(false)
        setLayerType(View.LAYER_TYPE_SOFTWARE, null) // as in [AnalogFace]: digits this large with a shadow need GPU programs of their own
    }.let { timeDirection(it) }
    private val date = fit(21f) // shrinks instead of being cut at the large size steps
    private val bar = View(c)
    private val alarm = alarmChip(); private val battery = batteryChip()
    // At the largest step the three just miss one line: a little smaller they fit, still larger than at the standard step (QA r22 p2).
    private val small = smallLine(badge(), alarm, battery).apply { shrinkTo = (UiScale.forStep(UiScale.DEFAULT_STEP) / UiScale.factor).coerceAtMost(1f) }
    override val head = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    override val dateLine: View = small
    override val dateLineWanted get() = weatherBadge!!.visibility == View.VISIBLE || alarm.visibility == View.VISIBLE || battery.visibility == View.VISIBLE

    init {
        col.setPaddingRelative(side(28f), s(52f), side(28f), s(24f))
        clickable(time) { act.openClock(it) }
        clickable(date) { act.openCalendar(it) }
        // Its own picture ends at the view's edge: room around the digits for their shadow, which takes no place in the layout.
        val room = c.dp(16f).toInt()
        time.setPadding(room, room, room, room)
        head.addView(time, LinearLayout.LayoutParams(-1, -2).apply { setMargins(-room, -room, -room, -room) })
        head.addView(date, LinearLayout.LayoutParams(-1, -2).apply { topMargin = s(2f) })
        head.addView(bar, LinearLayout.LayoutParams(s(36f), s(3f)).apply { topMargin = s(10f) })
        col.addView(head, LinearLayout.LayoutParams(-1, -2))
        col.addView(small, LinearLayout.LayoutParams(-1, -2).apply { topMargin = s(12f) })
        small.visibility = View.GONE
    }

    override fun arrange(dir: Int) {
        edge(time); edge(date); line(small, dir)
        (bar.layoutParams as LinearLayout.LayoutParams).let { it.gravity = if (look.align == ClockAlign.CENTER) Gravity.CENTER_HORIZONTAL else Gravity.START; bar.layoutParams = it }
        flip?.let { if (look.align != ClockAlign.OWN) it.layoutDirection = dir; it.align = look.align }
    }
    override val neighbors get() = listOf(flip ?: time, date, alarm, battery)
    /** The time fills the width at 100% already. */
    override val limited get() = look.size > 100

    /** Task 016 B3: the flip cards, in the themes that have them, instead of [time]. */
    private var flip: FlipClockView? = null

    private fun applyFlip(t: Theme) {
        if (t.look.materials?.flip == null) {
            flip?.let { head.removeView(it); flip = null; time.visibility = View.VISIBLE }
            return
        }
        val f = flip ?: FlipClockView(c).also {
            flip = it
            it.size = look.scale; it.align = look.align
            clickable(it) { v -> act.openClock(v) }
            head.addView(it, 0, LinearLayout.LayoutParams(-1, -2))
            head.clipChildren = false; col.clipChildren = false; col.clipToPadding = false // the cards' shadows reach beside them
            time.visibility = View.GONE
        }
        f.applyTheme(t)
    }

    private var lastTime = ""; private var lastDate = ""
    override fun refresh(now: Date, loc: Locale, is24: Boolean): Boolean {
        val t = th ?: return false
        val tx = ClockFormat.time(now, loc, is24, t.colonColor, dayPeriodFace = periodFace(c, t))
        val dx = SpannableStringBuilder(ClockFormat.date(now, loc, "EEEEMMMMd", t.look.dateUpper, weekdayFace(c, t)))
        for (i in ClockFormat.gluedSpaces(dx.toString(), java.text.SimpleDateFormat("EEEE", loc).format(now))) dx.replace(i, i + 1, "\u00A0")
        var changed = false
        if (tx.toString() != lastTime) { time.text = tx; lastTime = tx.toString(); changed = true }
        flip?.let { if (it.set(tx.toString(), if (is24) "" else java.text.SimpleDateFormat("a", loc).format(now))) changed = true }
        if (dx.toString() != lastDate) { date.text = dx; lastDate = dx.toString(); changed = true }
        return changed
    }

    override fun applyTheme(t: Theme) {
        th = t
        applyFlip(t)
        homeText(time, t, t.clockFonts.time, shadowDp = 8f, shades = t.clockFonts.timeShades); time.letterSpacing = t.look.clockTracking
        homeText(date, t, t.type.medium); date.letterSpacing = t.look.dateTracking
        bar.visibility = if (t.look.dateBar) View.VISIBLE else View.GONE
        bar.setBackgroundColor(t.colors.homeText)
        alarm.applyTheme(t); battery.applyTheme(t); weatherBadge?.applyTheme(t)
        lastTime = ""; lastDate = ""
    }

    override fun setWeather(w: WeatherDisplay?) { super.setWeather(w); hideEmpty(small, weatherBadge!!, alarm, battery) }

    override fun setData(d: ClockData, loc: Locale, is24: Boolean): Boolean =
        bindChips(alarm, battery, d, loc, is24) or hideEmpty(small, weatherBadge!!, alarm, battery)
}

/** B "One line": time · short date · weather · next alarm · battery, each when on; items that do not fit are left out from the end. */
class OneLineClock(c: Context, act: ClockActions, wants: ClockWants, look: ClockLook) : ClockBody(c, act, wants, look) {
    private val time = timeDirection(text(26f))
    private val date = text(17f)
    private val alarm = alarmChip(15f); private val battery = batteryChip(15f)
    private val row = OneLineRow(c).apply { scale = look.scale }
    override val head: View = row

    init {
        // Part of the room above and below belongs to the items, so the thin line is easier to hit.
        // The sides do not grow with the size step: with everything on, the line filled the width and got smaller at the larger steps (QA r21 p2).
        col.setPaddingRelative(c.dp(32f).toInt(), s(28f), c.dp(28f).toInt(), s(2f))
        clickable(time) { act.openClock(it) }
        clickable(date) { act.openCalendar(it) }
        row.add(time, 26f); row.add(date, 17f); row.add(badge(), WeatherBadge.SMALL_TEMP_SP); row.add(alarm, 15f); row.add(battery, 15f)
        val room = (s(12f) / look.scale.coerceAtMost(1f)).toInt() // a smaller line is as easy to hit
        for (i in 0 until row.childCount) row.getChildAt(i).setPadding(0, room, 0, room)
        col.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    override fun arrange(dir: Int) { if (look.align != ClockAlign.OWN) row.layoutDirection = dir; row.align = look.align }
    override val limited get() = row.limited
    override val neighbors get() = listOf(time, date, alarm, battery)

    private var lastTime = ""; private var lastDate = ""
    override fun refresh(now: Date, loc: Locale, is24: Boolean): Boolean {
        val t = th ?: return false
        val tx = ClockFormat.time(now, loc, is24, if (t.look.colonAccent) t.colonColor else null, 0.6f, periodFace(c, t))
        val dx = ClockFormat.date(now, loc, "EEEdMMM", t.look.dateUpper, weekdayFace(c, t))
        var changed = false
        if (tx.toString() != lastTime) { time.text = tx; lastTime = tx.toString(); changed = true }
        if (dx.toString() != lastDate) { date.text = dx; lastDate = dx.toString(); changed = true }
        if (changed) row.requestLayout()
        return changed
    }

    override fun applyTheme(t: Theme) {
        th = t
        homeText(time, t, t.clockFonts.line, shades = t.clockFonts.timeShades); time.letterSpacing = t.look.clockTracking
        homeText(date, t, t.type.medium); date.letterSpacing = t.look.dateTracking
        alarm.applyTheme(t); battery.applyTheme(t); weatherBadge?.applyTheme(t); row.applyTheme(t)
        lastTime = ""; lastDate = ""
    }

    override fun setWeather(w: WeatherDisplay?) { super.setWeather(w); row.requestLayout() }
    override fun setData(d: ClockData, loc: Locale, is24: Boolean): Boolean = bindChips(alarm, battery, d, loc, is24).also { if (it) row.requestLayout() }
}

/** B "Analog": the face (taps open the clock app) beside the weekday, the day in large numerals, the month and a small line. */
class AnalogClock(c: Context, act: ClockActions, wants: ClockWants, look: ClockLook) : ClockBody(c, act, wants, look) {
    private val face = AnalogFace(c)
    private val weekday = fit(13f)
    private val day = text(50f)
    private val month = fit(17f)
    private val alarm = alarmChip(); private val battery = batteryChip()
    private val small = smallLine(badge(), alarm, battery)
    override val head = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val dateCol = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    override var limited = false; private set

    init {
        col.setPaddingRelative(side(28f), s(52f), side(28f), s(24f))
        clickable(face) { act.openClock(it) }
        clickable(dateCol) { act.openCalendar(it) }
        val fs = minOf(s(118f), (c.resources.displayMetrics.widthPixels * 0.36f).toInt()) // the date beside it keeps its room at large steps
        val size = minOf((fs * look.scale).toInt(), (c.resources.displayMetrics.widthPixels * FACE_MOST).toInt())
        limited = size < (fs * look.scale).toInt()
        head.addView(face, LinearLayout.LayoutParams(size, size))
        dateCol.addView(weekday, LinearLayout.LayoutParams(-2, -2))
        dateCol.addView(day, LinearLayout.LayoutParams(-2, -2).apply { topMargin = s(2f) })
        dateCol.addView(month, LinearLayout.LayoutParams(-2, -2).apply { topMargin = s(2f) })
        val right = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        right.addView(dateCol, LinearLayout.LayoutParams(-2, -2))
        right.addView(small, LinearLayout.LayoutParams(-2, -2).apply { topMargin = s(8f) })
        small.visibility = View.GONE
        // Centered, face and text stand together; else the text has the rest of the width.
        head.addView(right, (if (look.align == ClockAlign.CENTER) LinearLayout.LayoutParams(-2, -2) else LinearLayout.LayoutParams(0, -2, 1f)).apply { marginStart = side(22f) })
        if (look.align == ClockAlign.CENTER) head.gravity = Gravity.CENTER
        col.addView(head, LinearLayout.LayoutParams(-1, -2))
    }
    override fun arrange(dir: Int) { if (look.align != ClockAlign.CENTER) line(small, dir) else small.layoutDirection = dir }

    override val neighbors get() = listOf(face, dateCol, alarm, battery)

    private var lastKey = ""
    override fun refresh(now: Date, loc: Locale, is24: Boolean): Boolean {
        val t = th ?: return false
        val (h, m) = nowHm(now)
        face.set(h, m)
        face.contentDescription = ClockFormat.time(now, loc, is24, null).toString()
        val wd = ClockFormat.date(now, loc, "EEEE").toString().uppercase(loc)
        val dd = ClockFormat.date(now, loc, "d").toString()
        val mm = java.text.SimpleDateFormat("LLLL", loc).format(now)
        val key = "$wd|$dd|$mm"
        if (key == lastKey) return false
        lastKey = key
        weekday.text = wd; day.text = dd; month.text = mm
        dateCol.contentDescription = ClockFormat.date(now, loc, "EEEEMMMMd")
        return true
    }

    override fun applyTheme(t: Theme) {
        th = t
        face.applyTheme(t)
        homeText(weekday, t, if (t.look.dateWeekdayBold) t.type.bold else t.type.medium); weekday.letterSpacing = 0.12f
        homeText(day, t, t.clockFonts.day, shadowDp = 8f); day.letterSpacing = t.look.clockTracking
        homeText(month, t, t.type.medium); month.letterSpacing = t.look.dateTracking
        alarm.applyTheme(t); battery.applyTheme(t); weatherBadge?.applyTheme(t)
        lastKey = ""
    }

    override fun setWeather(w: WeatherDisplay?) { super.setWeather(w); hideEmpty(small, weatherBadge!!, alarm, battery) }
    override fun setData(d: ClockData, loc: Locale, is24: Boolean): Boolean =
        bindChips(alarm, battery, d, loc, is24) or hideEmpty(small, weatherBadge!!, alarm, battery)

    /** The face's largest part of the screen's width: the date beside it has the rest. */
    private companion object { const val FACE_MOST = 0.46f }
}

/**
 * B "Glance": the full date as the main line with the time small on the far side; a row of tiles (weather, next alarm,
 * battery, steps, screen time, each when on; no row at all with none); a small line with today's high and low.
 */
class GlanceClock(c: Context, act: ClockActions, wants: ClockWants, look: ClockLook) : ClockBody(c, act, wants, look) {
    private val date = FitLinesView(c, 24f * UiScale.factor, 2)
    private val time = timeDirection(text(18f * look.scale))
    private val wxTile: Tile
    private val alarmTile = Tile(c, R.drawable.ic_clk_alarm).apply { visibility = View.GONE }
    private val batteryTile = Tile(c, 0).apply { visibility = View.GONE }
    private val stepsTile = Tile(c, R.drawable.ic_clk_steps).apply { visibility = View.GONE }
    private val screenTile = Tile(c, R.drawable.ic_clk_screen).apply { visibility = View.GONE }
    private val allTiles get() = listOf(wxTile, alarmTile, batteryTile, stepsTile, screenTile)
    private val tiles = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; visibility = View.GONE }
    private val hiLo = text(15f).apply { // words and degree signs keep their order whatever the layout direction; the line starts at the start edge
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }
    override val head = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    /** The tiles and the high and low: left out together at a small set height, where the date and time then get the room. */
    private val below = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    override val dateLine: View = below
    override val dateLineWanted get() = tiles.visibility == View.VISIBLE || wx?.hiLo != null

    init {
        col.setPaddingRelative(side(28f), s(52f), side(28f), s(20f))
        // One stop per tile for screen readers and touch: the tile speaks and takes the tap, not the view in it.
        val b = badge().apply { stack() }
        wxTile = Tile(c, 0, b).apply { visibility = View.GONE; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        clickable(date) { act.openCalendar(it) }
        clickable(time) { act.openClock(it) }
        clickable(alarmTile) { act.openClock(it) }
        for (t in listOf(batteryTile, stepsTile, screenTile)) t.setOnLongClickListener { act.longPress(); true }
        // The day's high and low are the weather too, a stop of their own.
        hiLo.setOnClickListener { act.weatherTap(b) }
        dev.cleanroom.launcher.weather.WeatherUi.holdOpensCard(hiLo) { act.weatherHold(b) }
        val main = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        main.addView(date, LinearLayout.LayoutParams(0, -2, 1f))
        main.addView(time, LinearLayout.LayoutParams(-2, -2).apply { marginStart = s(12f) })
        head.addView(main, LinearLayout.LayoutParams(-1, -2))
        for (t in allTiles) t.getChildAt(0).importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        // As tall as the tallest one: the weather's symbol and number are a little taller than the others' (QA r21 p2).
        for (t in allTiles) tiles.addView(t, LinearLayout.LayoutParams(0, -1, if (t === alarmTile) ALARM_WEIGHT else 1f))
        below.addView(tiles, LinearLayout.LayoutParams(-1, -2).apply { topMargin = s(14f) })
        col.addView(head, LinearLayout.LayoutParams(-1, -2))
        below.addView(hiLo, LinearLayout.LayoutParams(-1, -2).apply { topMargin = s(10f) })
        col.addView(below, LinearLayout.LayoutParams(-1, -2))
        hiLo.visibility = View.GONE
    }

    override val weatherView: View get() = wxTile
    override val neighbors get() = listOf(date, time, alarmTile, batteryTile, stepsTile, screenTile)

    private var lastTime = ""; private var lastDate = ""
    override fun refresh(now: Date, loc: Locale, is24: Boolean): Boolean {
        val t = th ?: return false
        val tx = ClockFormat.time(now, loc, is24, if (t.look.colonAccent) t.colonColor else null, 0.6f, periodFace(c, t))
        val dx = ClockFormat.date(now, loc, "EEEEMMMMd", t.look.dateUpper, weekdayFace(c, t))
        var changed = false
        if (tx.toString() != lastTime) { time.text = tx; lastTime = tx.toString(); changed = true }
        if (dx.toString() != lastDate) { date.text = dx; lastDate = dx.toString(); changed = true }
        return changed
    }

    override fun applyTheme(t: Theme) {
        th = t
        homeText(date, t, t.type.medium); date.letterSpacing = t.look.dateTracking
        homeText(time, t, t.clockFonts.time, shades = t.clockFonts.timeShades); time.letterSpacing = t.look.clockTracking
        homeText(hiLo, t, t.type.body) // over the wallpaper: as readable as the date line (T3)
        for (x in allTiles) x.applyTheme(t)
        weatherBadge?.applyTheme(t)
        lastTime = ""; lastDate = ""
    }

    override fun setWeather(w: WeatherDisplay?) {
        super.setWeather(w)
        wxTile.visibility = if (w != null) View.VISIBLE else View.GONE
        wxTile.contentDescription = w?.description
        val hl = w?.hiLo
        hiLo.visibility = if (hl != null) View.VISIBLE else View.GONE
        if (hl != null) hiLo.text = hl
        syncRow()
    }

    private fun syncRow(): Boolean {
        val on = allTiles.filter { it.visibility == View.VISIBLE }
        // The tiles share the row; one or two keep the width of a third and start at the start edge.
        tiles.weightSum = maxOf(3f, on.sumOf { (it.layoutParams as LinearLayout.LayoutParams).weight.toDouble() }.toFloat())
        for ((i, t) in on.withIndex()) (t.layoutParams as LinearLayout.LayoutParams).let { p ->
            val m = if (i > 0) c.dp(6f).toInt() else 0
            if (p.marginStart != m) { p.marginStart = m; t.layoutParams = p }
        }
        val v = if (on.isNotEmpty()) View.VISIBLE else View.GONE
        if (tiles.visibility == v) return false
        tiles.visibility = v; return true
    }

    override fun setData(d: ClockData, loc: Locale, is24: Boolean): Boolean {
        var changed = bindChips(alarmTile.chip, batteryTile.chip, d, loc, is24)
        alarmTile.visibility = alarmTile.chip!!.visibility; batteryTile.visibility = batteryTile.chip!!.visibility
        alarmTile.contentDescription = alarmTile.chip.contentDescription; batteryTile.contentDescription = batteryTile.chip.contentDescription
        fun tile(t: Tile, v: String?, desc: String?) {
            val vis = if (v != null) View.VISIBLE else View.GONE
            if (t.visibility != vis) { t.visibility = vis; changed = true }
            if (v != null && t.chip!!.text.text.toString() != v) { t.chip.text.text = v; changed = true }
            t.contentDescription = desc
        }
        val st = d.steps?.let { ClockFormat.count(it, loc) }
        tile(stepsTile, if (wants.steps) st else null, st?.let { c.getString(R.string.clock_steps_desc, it) })
        val sc = d.screenMs?.let { ClockFormat.duration(c, it) }
        tile(screenTile, if (wants.screenTime) sc else null, sc?.let { c.getString(R.string.clock_screen_desc, it) })
        return syncRow() or changed
    }

    /** The alarm tile holds a day and a time: it gets half as much again as the others. */
    private companion object { const val ALARM_WEIGHT = 1.5f }
}

/** For TopArea's Standard layout: the extras' small line under the date (B2), built only when an extra is on. */
class StandardExtras(c: Context, act: ClockActions, wants: ClockWants, look: ClockLook) : ClockBody(c, act, wants, look) {
    private val alarm = alarmChip(); private val battery = batteryChip()
    private val line = smallLine(alarm, battery).apply { visibility = View.GONE }
    override val head: View = line
    override val neighbors get() = listOf(alarm, battery)
    override fun refresh(now: Date, loc: Locale, is24: Boolean) = false
    override fun applyTheme(t: Theme) { th = t; alarm.applyTheme(t); battery.applyTheme(t) }
    override fun setData(d: ClockData, loc: Locale, is24: Boolean) = bindChips(alarm, battery, d, loc, is24) or hideEmpty(head, alarm, battery)
    /** Centered with the date while the weather is off (answer 009 §1). */
    fun center(on: Boolean) { line.centered = on }
    override fun arrange(dir: Int) = line(line, dir)
}

/** Text on at most [lines] lines that shrinks from [maxSp] until every word and the whole text fit (Glance's full date). */
class FitLinesView(c: Context, private val maxSp: Float, private val lines: Int, private val minSp: Float = 12f) : dev.cleanroom.launcher.ui.HomeTextView(c) {
    init { maxLines = lines; includeFontPadding = false; textDirection = TEXT_DIRECTION_LOCALE; breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val avail = MeasureSpec.getSize(wSpec) - paddingLeft - paddingRight
        var sp = maxSp
        while (true) {
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            super.onMeasure(wSpec, hSpec)
            val word = text.split(' ').maxOfOrNull { paint.measureText(it) } ?: 0f
            if (avail <= 0 || sp <= minSp || ((layout?.lineCount ?: 1) <= lines && word <= avail)) return
            sp *= 0.94f
        }
    }
}
