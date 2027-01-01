package dev.cleanroom.launcher.ui

import dev.cleanroom.launcher.ui.clock.alignTo
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.graphics.Paint
import android.widget.TextView
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import android.provider.Settings as SysSettings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import java.text.SimpleDateFormat
import java.util.Date
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.agenda.AgendaEvent
import dev.cleanroom.launcher.agenda.AgendaTopList
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.colonColor
import dev.cleanroom.launcher.theme.ClockAlign
import dev.cleanroom.launcher.theme.ClockLook
import dev.cleanroom.launcher.theme.clockFonts
import dev.cleanroom.launcher.theme.forClock
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.weather.WeatherBadge
import dev.cleanroom.launcher.weather.WeatherDisplay
import java.util.Locale

/** A shadow or halo as the platform's paints take it, px. [reach]: how far its blur can be seen. */
class Shade(val radius: Float, val down: Float, val color: Int) { val reach get() = 3f * (0.57735f * radius + 0.5f) + down }

/**
 * Text over the wallpaper. The platform cuts a text's shadow at its radius, but the blur reaches almost twice as far, which showed as
 * a straight edge beside the digits over a light picture (QA r30 p1d). Here the shadow is drawn whole; the views around it must not
 * clip their children.
 */
open class HomeTextView(context: Context) : TextView(context) {
    private var shades: List<Shade> = emptyList()
    /** Several shadows, one over the other, as under the favorites' labels. */
    fun shade(list: List<Shade>) { shades = list; list.last().let { setShadowLayer(it.radius, 0f, it.down, it.color) }; invalidate() }
    val shadeCount get() = shades.size
    /** A clock text's shadow; drawn [times] times, for letters thinner than the theme's own (task 024 T14). */
    fun clockShade(radius: Float, down: Float, color: Int, times: Int = 1) = shade(List(times) { Shade(radius, down, color) })

    /** How far around the letters [outlineColor] covers what is behind them, px; 0: not. */
    var outline = 0f
    var outlineColor = 0

    /** Faded, each letter and its shadow are drawn fainter: a picture of the view's own size would cut the shadow. */
    override fun hasOverlappingRendering() = false

    override fun onDraw(canvas: android.graphics.Canvas) {
        if (width <= 0 || height <= 0) return // measured but not placed yet: nothing cuts it off, so it would show in the corner
        val l = layout
        if (l == null || shadowRadius <= 0f) { super.onDraw(canvas); return }
        val room = height - extendedPaddingTop - extendedPaddingBottom - l.height
        val down = when (gravity and android.view.Gravity.VERTICAL_GRAVITY_MASK) {
            android.view.Gravity.CENTER_VERTICAL -> room / 2
            android.view.Gravity.BOTTOM -> room
            else -> 0
        }.coerceAtLeast(0)
        paint.color = currentTextColor
        canvas.save()
        canvas.translate(compoundPaddingLeft.toFloat(), (extendedPaddingTop + down).toFloat())
        if (outline > 0f) {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * outline; paint.strokeJoin = Paint.Join.ROUND; paint.color = outlineColor; paint.clearShadowLayer()
            l.draw(canvas)
            paint.style = Paint.Style.FILL; paint.strokeWidth = 0f; paint.color = currentTextColor
        }
        for (i in 0 until shades.size - 1) { val s = shades[i]; paint.setShadowLayer(s.radius, 0f, s.down, s.color); l.draw(canvas) }
        if (shades.isNotEmpty()) shades.last().let { paint.setShadowLayer(it.radius, 0f, it.down, it.color) }
        l.draw(canvas)
        canvas.restore()
    }
}

/** Steps in which a line shrinks to its width; it ends as soon as it fits. */
private const val FIT_STEPS = 12

/** One-line text at [maxSp] that shrinks (down to [minSp]) until it fits the width it is given; its height follows the final size. */
class FitTextView(context: Context) : HomeTextView(context) {
    var maxSp = 56f
    var minSp = 24f
    /** Measure the text with its spans (a small day period), so that it really fills the width; Standard keeps its size of before. */
    var withSpans = false
    /** Task 024 C2: the size asked for, 1 = as large as [maxSp] and the width allow. A larger one ends at the width. */
    var scale = 1f
    /** Whether the width kept the text smaller than [scale] asks for. */
    var limited = false; private set
    private fun textWidth() = if (withSpans) android.text.Layout.getDesiredWidth(text, paint) else paint.measureText(text, 0, text.length)
    /** Width of the text at [maxSp], measured the way [onMeasure] measures it (so the two can never disagree). */
    fun fullSizeWidth(): Float {
        val keep = textSize
        setTextSize(TypedValue.COMPLEX_UNIT_SP, maxSp)
        val w = textWidth() + paddingLeft + paddingRight
        setTextSize(TypedValue.COMPLEX_UNIT_PX, keep)
        return w
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val avail = MeasureSpec.getSize(wSpec) - paddingLeft - paddingRight
        var sp = maxSp
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        val bound = avail > 0 && MeasureSpec.getMode(wSpec) != MeasureSpec.UNSPECIFIED
        if (bound) {
            repeat(FIT_STEPS) { // a large system font grows less for large letters (Android 14), so each step falls a little short
                val w = textWidth()
                if (w > avail && sp > minSp) { sp = maxOf(minSp, sp * avail / w * 0.99f); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp) }
            }
        }
        limited = false
        if (scale != 1f) { sp *= scale; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp) }
        // As drawn, with its spans (a small day period, a heavier weekday): a line that is a little too wide would break and lose its end. In px, because
        // with a large system font a smaller sp can be nearly as large (Android 14),
        // and below [minSp] if it must: a smaller line is better than one without its end.
        if (bound) {
            val was = textSize
            val px = DateTextView.shrunk(was, avail.toFloat()) { setTextSize(TypedValue.COMPLEX_UNIT_PX, it); Math.ceil(android.text.Layout.getDesiredWidth(text, paint).toDouble()).toFloat() }
            if (px < was) { limited = scale > 1f; setTextSize(TypedValue.COMPLEX_UNIT_PX, px) }
        }
        super.onMeasure(wSpec, hSpec)
    }
}

/**
 * Standard's date on one line, never cut off (task 024 C3): where the [full] form doesn't fit, the short one, and where that doesn't either (a large
 * system font on a narrow screen) in smaller letters.
 */
class DateTextView(context: Context) : HomeTextView(context) {
    /** The size asked for. */
    var sp = 19f
        set(v) { field = v; setTextSize(TypedValue.COMPLEX_UNIT_SP, v) }
    private var full: CharSequence = ""
    private var short: CharSequence = ""

    fun texts(full: CharSequence, short: CharSequence) { this.full = full; this.short = short; text = full; requestLayout() }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val room = MeasureSpec.getSize(wSpec) - paddingLeft - paddingRight
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (MeasureSpec.getMode(wSpec) != MeasureSpec.UNSPECIFIED && room > 0) {
            fun wide(t: CharSequence) = Math.ceil(android.text.Layout.getDesiredWidth(t, paint).toDouble()).toFloat()
            val want = if (wide(full) <= room) full else short
            if (text.toString() != want.toString()) text = want
            val size = shrunk(sp, room.toFloat()) { setTextSize(TypedValue.COMPLEX_UNIT_SP, it); wide(want) }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        }
        super.onMeasure(wSpec, hSpec)
    }

    companion object {
        /** The size at which a line fits in [room]: [sp], or as much smaller as it takes, to [LEAST] of it. */
        fun shrunk(sp: Float, room: Float, wide: (Float) -> Float): Float {
            var size = sp
            repeat(FIT_STEPS) { val w = wide(size); if (w > room && size > sp * LEAST) size = maxOf(sp * LEAST, size * room / w * 0.99f) }
            return size
        }
        const val LEAST = 0.4f
    }
}

/**
 * Task 024 C3: the date with the weather behind it, the line of a centered Standard clock. The weather is at least [TOUCH_DP] each way, apart from the
 * date, which has the rest of the line ([DateTextView]).
 */
class DateWeatherLine(context: Context, private val date: DateTextView, private val badge: WeatherBadge) : android.view.ViewGroup(context) {
    private val gap get() = sdpi(12f)

    init { clipChildren = false; addView(date); addView(badge) }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val shown = badge.visibility != GONE
        if (shown) badge.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), any)
        val room = (w - if (shown) badge.measuredWidth + gap else 0).coerceAtLeast(0)
        date.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), any)
        setMeasuredDimension(w, maxOf(date.measuredHeight, if (shown) badge.measuredHeight else 0))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val shown = badge.visibility != GONE
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val all = date.measuredWidth + if (shown) gap + badge.measuredWidth else 0
        fun put(v: View, from: Int) { // from the start edge
            val x = if (rtl) r - l - from - v.measuredWidth else from
            val y = (b - t - v.measuredHeight) / 2
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        }
        val start = (r - l - all) / 2
        put(date, start)
        if (shown) put(badge, start + date.measuredWidth + gap)
    }

    companion object { const val TOUCH_DP = 48f }
}

/** The app widget host shared by Home (shows the widget) and settings (allocates, binds and configures it). */
object TopWidgets {
    const val HOST_ID = 0x4C4E4348 // theme-ok: an app widget host id ("LNCH"), not a color

    fun host(c: Context) = AppWidgetHost(c.applicationContext, HOST_ID)

    fun parse(provider: String): ComponentName? = ComponentName.unflattenFromString(provider)

    /** The provider info of a bound widget id, or null when the widget is gone (its app was removed) or never bound. */
    fun info(c: Context, id: Int): AppWidgetProviderInfo? =
        if (id < 0) null else try { AppWidgetManager.getInstance(c).getAppWidgetInfo(id) } catch (e: Exception) { null }
}

/**
 * Task 004 B4: the area above Home's favorites. Holds nothing, the clock and date, or one app widget.
 * Task 005: the clock has padding on all sides scaled by the size step (A), the weather next to it (B, [setWeather]), and
 * with content "clock, date and agenda" the next events below it (C2, [setAgenda]).
 *
 * Layout of the clock content (one vertical column with the padding):
 *   head row: [time / date column, takes the width] [weather badge]
 *   agenda list (content CLOCK_AGENDA with events only)
 * At a set height below the content's, [fit] first drops agenda rows from the end, then shrinks the clock (never cropped).
 * The height is decided by the host (Home): [autoHeight] says what the content needs.
 *
 * Clock and date are plain TextViews refreshed by [refreshClock]: on every minute, on Home's resume and at once when the
 * 12/24-hour setting, the locale, the time zone or the time change; the patterns come from the locale (language and region).
 * Widget: bound through [TopWidgets]; shown only while the platform still knows the widget id and its provider's app.
 * If it cannot be shown the area behaves as "nothing" (the setting keeps "widget").
 */
class TopArea(context: Context) : FrameLayout(context) {

    /** Start an intent for a tap (Home launches it with its animation and notes that the launcher is left). Returns whether it started. */
    var launch: (Intent, View) -> Boolean = { _, _ -> false }
    /** A long press on the area (not on a widget's own controls): Home opens the settings. */
    var onLongPress: () -> Unit = {}
    /** The content's own size changed (clock text, widget came or went): Home lays out again. */
    var onContentChanged: () -> Unit = {}
    /** Task 005: a tap on the weather, on an agenda event, and on the agenda area outside an event. */
    var onWeatherTap: (View) -> Unit = {}
    /** Task 024 D1: a long press on the weather (the rest of the area keeps [onLongPress]). */
    var onWeatherHold: (View) -> Unit = {}
    var onAgendaEventTap: (AgendaEvent, View) -> Unit = { _, _ -> }
    var onAgendaAreaTap: (View) -> Unit = {}

    private var content = TopContent.NOTHING
    // Task 008 B: the clock's layout, the extras that are on, and the non-Standard layout's body (null for Standard).
    private var layout = dev.cleanroom.launcher.data.ClockLayout.STANDARD
    private var look = ClockLook()
    private var wants = dev.cleanroom.launcher.ui.clock.ClockWants(false, false, false, false)
    private var body: dev.cleanroom.launcher.ui.clock.ClockBody? = null
    private var extras: dev.cleanroom.launcher.ui.clock.StandardExtras? = null
    private var dateBar: View? = null
    /** Made when an extra or a tile is first wanted: Standard without extras (the default) loads nothing of it. */
    private var clockData: dev.cleanroom.launcher.ui.clock.ClockData? = null
    private val actions get() = dev.cleanroom.launcher.ui.clock.ClockActions(
        openClock = { v -> open(Intent(AlarmClock.ACTION_SHOW_ALARMS), v) },
        openCalendar = { v -> open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), v) },
        weatherTap = { v -> onWeatherTap(v) },
        weatherHold = { v -> onWeatherHold(v) },
        longPress = { onLongPress() },
    )
    private var widgetId = -1
    private var widgetProvider = ""
    private var clock: LinearLayout? = null
    private var head: View? = null
    private var weatherBadge: WeatherBadge? = null
    private var dateLine: View? = null

    /**
     * Answer 009 §1: with weather the time (date below it) sits at the start side and the weather level with the time at the
     * far side; without weather, time, date and agenda are centered across the width. Right-to-left mirrors this.
     */
    private fun applyArrangement() {
        // Task 024 C3: "left" and "right" are the layout with the direction of that side; what stands in a line keeps the screen's own.
        clock?.layoutDirection = when (look.align) { ClockAlign.LEFT -> LAYOUT_DIRECTION_LTR; ClockAlign.RIGHT -> LAYOUT_DIRECTION_RTL; else -> LAYOUT_DIRECTION_INHERIT }
        val dir = layoutDirection
        agendaList?.let { a -> if (look.align != ClockAlign.OWN) a.layoutDirection = dir }
        body?.let { b -> // task 008: the other layouts have their own arrangement
            b.arrange(dir)
            agendaList?.side(look.align, own = Gravity.START)
            pad(); return
        }
        val centered = if (look.align == ClockAlign.OWN) weather == null && !block else look.align == ClockAlign.CENTER // 020 B2: in one block with the favorites nothing is centered by itself
        extras?.let { it.arrange(dir); it.center(centered) }
        dateBar?.let { b -> (b.layoutParams as LinearLayout.LayoutParams).let { p -> p.gravity = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START; b.layoutParams = p } }
        if (look.align != ClockAlign.OWN) weatherBadge?.let { w ->
            w.layoutDirection = dir
            // Its margin goes by its own direction: the gap belongs on the side of the time.
            if (look.align != ClockAlign.CENTER) (w.layoutParams as LinearLayout.LayoutParams).let { p ->
                val same = (dir == LAYOUT_DIRECTION_RTL) == (look.align == ClockAlign.RIGHT); val gap = sdpi(WEATHER_GAP_DP)
                p.marginStart = if (same) gap else 0; p.marginEnd = if (same) 0 else gap; w.layoutParams = p
            }
        }
        dateRow?.layoutDirection = dir
        dateLine?.let { l -> (l.layoutParams as LinearLayout.LayoutParams).let { p -> // the weather's room to touch reaches up into the time's empty lower part
            val up = sdpi(DATE_GAP_DP) - if (dateRow != null && weather != null) dpi(10f) else 0
            if (p.topMargin != up) { p.topMargin = up; l.layoutParams = p }
        } }
        val ta = if (centered) View.TEXT_ALIGNMENT_CENTER else View.TEXT_ALIGNMENT_VIEW_START
        timeView?.alignTo(ta)
        dateView?.alignTo(ta)
        weatherBadge?.visibility = if (weather == null) View.GONE else View.VISIBLE
        agendaList?.side(look.align, own = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START)
        // QA r16: the paddings differ (44 and 16 dp), which put centered content about 40 px right of the screen's center.
        pads[2] = sdpi(if (centered) PAD_START_DP else PAD_END_DP)
        pad()
    }

    /** The clock's own room on its four sides (start, top, end, bottom), which it doesn't have in the block. */
    private val pads = IntArray(4)
    private fun keepPads(c: LinearLayout) { pads[0] = c.paddingStart; pads[1] = c.paddingTop; pads[2] = c.paddingEnd; pads[3] = c.paddingBottom }
    private fun pad() {
        val c = clock ?: return
        val p = if (block) NO_PADS else if (body != null && look.align == ClockAlign.CENTER) minOf(pads[0], pads[2]).let { intArrayOf(it, pads[1], it, pads[3]) } else pads
        if (c.paddingStart != p[0] || c.paddingTop != p[1] || c.paddingEnd != p[2] || c.paddingBottom != p[3]) c.setPaddingRelative(p[0], p[1], p[2], p[3])
    }

    /**
     * Task 020 B2: the content forms one block with the favorites: it has no room of its own around it and starts at the area's start edge,
     * which Home puts where the favorites' icons start.
     */
    var block = false
        set(v) { if (field != v) { field = v; applyArrangement(); clock?.let { Ink.flush(it, v && look.align != ClockAlign.CENTER); it.requestLayout() } } }

    /** The room above the content where it isn't in the block. */
    val padTop: Int get() = if (clock == null) 0 else pads[1]

    /** What the content draws, from the area's top: its first and its last line. Right after [autoHeight], which measured it. */
    fun ink(out: IntArray) {
        val c = clock
        if (c == null) { out[0] = 0; out[1] = autoHeight(width); return }
        c.layout(0, 0, c.measuredWidth, c.measuredHeight)
        Ink.vertical(c, out)
    }

    /** What the content draws ([Ink.boxes]) with the area's left at [dx]; null: all of the area. Right after [autoHeight], which measured it. */
    fun boxes(dx: Int): IntArray? {
        val c = clock ?: return null
        c.layout(0, 0, c.measuredWidth, c.measuredHeight)
        return Ink.boxes(c, dx)
    }
    private var agendaList: AgendaTopList? = null
    private var dateRow: DateWeatherLine? = null
    /**
     * Task 011 C3: the keyguard is up. The agenda's rows keep their room (nothing moves) and show nothing, to the eye and to
     * screen readers, as notification previews do.
     */
    var agendaMasked = false
        set(v) { if (field != v) { field = v; maskAgenda() } }
    private fun maskAgenda() {
        val al = agendaList ?: return
        al.alpha = if (agendaMasked) 0f else 1f
        al.importantForAccessibility = if (agendaMasked) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    }
    private var weather: WeatherDisplay? = null
    private var agenda: List<AgendaEvent> = emptyList()
    private var timeView: TextView? = null
    private var dateView: DateTextView? = null
    private var widgetView: AppWidgetHostView? = null
    private var listening = false
    private val host = object : AppWidgetHost(context.applicationContext, TopWidgets.HOST_ID) {
        override fun onProviderChanged(appWidgetId: Int, appWidget: AppWidgetProviderInfo?) {
            super.onProviderChanged(appWidgetId, appWidget)
            if (appWidgetId == widgetId) post { rebuildWidget(); onContentChanged() }
        }
    }
    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (content == TopContent.WIDGET) { rebuildWidget(); onContentChanged() } }
    }
    private var receiverOn = false

    init {
        setOnLongClickListener { onLongPress(); true }
        isLongClickable = true
        clipChildren = true
    }

    /** Whether a widget is showing (content "widget" and the widget can be shown). */
    val widgetShown get() = widgetView != null
    /** Task 031 F: what scrolls up or down in the widget at this point of the screen keeps such a swipe for itself. */
    fun widgetScrolls(x: Float, y: Float): Boolean {
        val at = IntArray(2)
        fun under(v: View): Boolean {
            if (v.visibility != View.VISIBLE) return false
            v.getLocationOnScreen(at)
            if (x < at[0] || y < at[1] || x >= at[0] + v.width || y >= at[1] + v.height) return false
            return v.canScrollVertically(1) || v.canScrollVertically(-1) || v is android.view.ViewGroup && (0 until v.childCount).any { under(v.getChildAt(it)) }
        }
        return widgetView?.let { under(it) } == true
    }

    /** Whether [setContent] with [s] would change what the area shows. */
    fun changes(s: Settings) = s.topContent != content ||
        (s.topContent == TopContent.WIDGET && (s.topWidgetId != widgetId || s.topWidgetProvider != widgetProvider)) ||
        (s.topContent.hasClock && (s.clockLayout != layout || lookOf(s) != look || wantsOf(s) != wants))

    /** Glance uses the full width: it has no other arrangement. */
    private fun lookOf(s: Settings) = if (s.clockLayout == dev.cleanroom.launcher.data.ClockLayout.GLANCE) s.clockLook.copy(align = ClockAlign.OWN) else s.clockLook

    /** Whether the time is smaller than the size setting asks for, because the width ends. After a layout or [autoHeight]. */
    val timeLimited: Boolean get() = body?.limited ?: (timeView as? FitTextView)?.limited ?: false

    /** Task 008 B2/B3: the extras the settings turn on; steps and screen time count in the Glance layout only. */
    private fun wantsOf(s: Settings) = dev.cleanroom.launcher.ui.clock.ClockWants(s.showAlarm, s.showBattery,
        s.showSteps && s.clockLayout == dev.cleanroom.launcher.data.ClockLayout.GLANCE,
        s.showScreenTime && s.clockLayout == dev.cleanroom.launcher.data.ClockLayout.GLANCE)

    /** Applies the settings; returns whether what the area shows changed. */
    fun setContent(s: Settings): Boolean {
        val newContent = s.topContent
        val changed = changes(s)
        content = newContent; widgetId = s.topWidgetId; widgetProvider = s.topWidgetProvider
        layout = s.clockLayout; look = lookOf(s); wants = wantsOf(s)
        if (!changed) return false
        removeAllViews(); clock = null; head = null; weatherBadge = null; dateLine = null; agendaList = null; timeView = null; dateView = null; widgetView = null
        body = null; extras = null; dateBar = null; dateRow = null
        clipChildren = !content.hasClock
        when (content) {
            TopContent.NOTHING -> Unit
            TopContent.CLOCK, TopContent.CLOCK_AGENDA -> buildClock()
            TopContent.WIDGET -> rebuildWidget()
        }
        updateListening(); updateClockLive(); updateData()
        return true
    }

    // ------------------------------------------------------------------ clock and date

    private fun buildClock() {
        if (layout != dev.cleanroom.launcher.data.ClockLayout.STANDARD) dev.cleanroom.launcher.ui.clock.ClockBody.create(layout, context, actions, wants, look)?.let { buildBody(it); return }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // Task 005 A, answer 009 §1: room on all sides (much more above), scaled with the size step.
            setPaddingRelative(sdpi(PAD_START_DP), sdpi(PAD_TOP_DP), sdpi(PAD_END_DP), sdpi(PAD_BOTTOM_DP))
            gravity = Gravity.START
        }
        // Answer 009 §1: head row = [time, takes the width] [weather, level with the time at the far side]; the date below.
        val headRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val timeCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        // Time on ONE line in every language and format: the text shrinks to the width (autosize) and the day period
        // ("AM", "לפנה״צ", any length) is a smaller span. Plain TextViews, updated by this class (see [refreshClock]).
        val t = FitTextView(context).apply {
            maxSp = TIME_SP; minSp = CLOCK_MIN_SP.toFloat(); scale = look.scale
            includeFontPadding = false
            maxLines = 1; setHorizontallyScrolling(false)
            // Digits alone follow the layout, a day period its own letters ("7:00 PM" also in a mirrored layout, QA r21 p2); the layout
            // direction (not the text) decides which edge the time keeps (textAlignment, QA r15 part 1).
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            setOnClickListener { open(Intent(AlarmClock.ACTION_SHOW_ALARMS), this) }
            setOnLongClickListener { onLongPress(); true }
        }
        val d = DateTextView(context).apply {
            sp = DATE_SP
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            textDirection = View.TEXT_DIRECTION_LOCALE
            setOnClickListener { open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), this) }
            setOnLongClickListener { onLongPress(); true }
        }
        timeCol.addView(t, LinearLayout.LayoutParams(-1, -2))
        headRow.addView(timeCol, LinearLayout.LayoutParams(0, -2, 1f))
        val centered = look.align == ClockAlign.CENTER
        val wb = WeatherBadge(context, large = !centered, onDateLine = centered).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        if (!centered) headRow.addView(wb, LinearLayout.LayoutParams(-2, -2).apply { marginStart = sdpi(WEATHER_GAP_DP) })
        col.addView(headRow, LinearLayout.LayoutParams(-1, -2))
        val dateRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (centered) DateWeatherLine(context, d, wb).let { this.dateRow = it; dateRow.addView(it, LinearLayout.LayoutParams(-1, -2)) }
        else dateRow.addView(d, LinearLayout.LayoutParams(0, -2, 1f))
        // Task 008: the date part holds the date row, Paper's short ink bar (A6) and the extras' small line (B2) below it; with
        // neither shown it is exactly the date row's height, as before.
        val datePart = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        datePart.addView(dateRow, LinearLayout.LayoutParams(-1, -2))
        val bar = View(context).apply { visibility = View.GONE }
        datePart.addView(bar, LinearLayout.LayoutParams(sdpi(36f), sdpi(3f)).apply { topMargin = sdpi(10f) })
        dateBar = bar
        if (wants.alarm || wants.battery) {
            val ex = dev.cleanroom.launcher.ui.clock.StandardExtras(context, actions, wants, look)
            datePart.addView(ex.head, LinearLayout.LayoutParams(-1, -2).apply { topMargin = sdpi(8f) })
            extras = ex
        }
        col.addView(datePart, LinearLayout.LayoutParams(-1, -2).apply { topMargin = sdpi(DATE_GAP_DP) })
        dateLine = datePart
        addAgenda(col)
        keepPads(col)
        clock = col; head = headRow; timeView = t; dateView = d; weatherBadge = wb
        styleClock(ThemeManager.current)
        wb.bind(weather)
        agendaList?.let { it.visibility = if (it.bind(agenda)) View.VISIBLE else View.GONE }
        applyArrangement()
        applyFormats()
        openClips(col)
        addView(col, LayoutParams(-1, -2, Gravity.TOP))
    }

    /** The texts' shadows reach past their views ([HomeTextView]); a widget stays inside its place. */
    private fun openClips(v: android.view.ViewGroup) {
        v.clipChildren = false; v.clipToPadding = false
        for (i in 0 until v.childCount) (v.getChildAt(i) as? android.view.ViewGroup)?.let { openClips(it) }
    }

    /** Task 008 B: a layout other than Standard; the agenda (content "clock, date and agenda") goes below it as in Standard. */
    private fun buildBody(b: dev.cleanroom.launcher.ui.clock.ClockBody) {
        body = b
        val col = b.col
        col.gravity = Gravity.START
        addAgenda(col)
        keepPads(col)
        clock = col; head = b.head; dateLine = b.dateLine; weatherBadge = b.weatherBadge
        styleClock(ThemeManager.current)
        b.setWeather(weather)
        applyArrangement()
        agendaList?.let { it.visibility = if (it.bind(agenda)) View.VISIBLE else View.GONE }
        applyFormats()
        onData()
        openClips(col)
        addView(col, LayoutParams(-1, -2, Gravity.TOP))
    }

    /** The agenda's column takes touches over its whole height, but a tap does something only from the agenda down. */
    fun tapsFrom(v: View): Float = agendaList?.let { if (v === it.parent) if (it.visibility == View.VISIBLE) (it.top - agendaGap(it)).toFloat() else Float.MAX_VALUE else null } ?: 0f

    /** Task 025 M1: the weather as it is drawn now, what a screen reader says for it, and what else can be touched around it; null: not shown. */
    val weatherView: View? get() = (if (body != null) body?.weatherView else weatherBadge)?.takeIf { weather != null && it.isShown && it.width > 0 && it.height > 0 }
    val weatherSpoken: CharSequence? get() = weather?.description
    fun weatherNeighbors(): List<View> = neighborViews().filter { it.isShown && it.width > 0 && it.height > 0 }
    private fun neighborViews(): List<View> {
        val b = body
        val clock = if (b != null) b.neighbors else listOf(timeView, dateView) + extras?.neighbors.orEmpty()
        val rows = agendaList?.let { al -> List(al.childCount) { al.getChildAt(it) } }.orEmpty()
        return (clock + rows).filterNotNull()
    }

    fun inAgenda(v: View) = v.parent === agendaList

    /**
     * Task 029 A2: what [weather.ArrowPlace] has to know, in the coordinates of [root], an ancestor or this area itself. [outside]: what else stands there,
     * [room]: where anything can be touched. Null while no weather shows. Views that aren't on the screen count too: Home asks this of an area of its own
     * with everything in it.
     */
    fun arrowScene(root: View, outside: List<Box>, room: Box): dev.cleanroom.launcher.weather.ArrowPlace.Scene? {
        val badge = weatherBadge ?: return null
        val item = (if (body != null) body?.weatherView else badge) ?: return null
        if (weather == null || !showing(badge) || !showing(item)) return null
        fun box(v: View, letters: Boolean): Box? = if (letters && v is TextView && v.background == null) TouchRoom.of(v, root, TouchRoom.letters(v)) else TouchRoom.of(v, root)
        val near = neighborViews().filter { showing(it) }
        val whole = ArrayList<Box>(outside); val tight = ArrayList<Box>(outside)
        for (n in near) { box(n, false)?.let { whole += it }; box(n, n is HomeTextView && n.isClickable && !inAgenda(n))?.let { tight += it } }
        val drawn = ArrayList<Box>(outside)
        fun walk(v: View) {
            if (v === badge || v.visibility != View.VISIBLE || v.width == 0 || v.height == 0) return
            if (v is dev.cleanroom.launcher.ui.clock.Tile && v !== item) { box(v, false)?.let { drawn += it }; return }
            if (v is android.view.ViewGroup) { for (i in 0 until v.childCount) walk(v.getChildAt(i)) } else box(v, true)?.let { drawn += it }
        }
        clock?.let { walk(it) }
        val seen = TouchRoom.of(badge, root, badge.seen) ?: return null
        val own = (if (item === badge) TouchRoom.of(badge, root, badge.drawn) else TouchRoom.of(item, root)) ?: return null
        val tile = if (item is dev.cleanroom.launcher.ui.clock.Tile) dpi(2f).let { m -> own.copy(l = own.l + m, t = own.t + m, r = own.r - m, b = own.b - m) } else null
        return dev.cleanroom.launcher.weather.ArrowPlace.Scene(seen, own, whole, tight, drawn, room, tile, layoutDirection == LAYOUT_DIRECTION_RTL)
    }

    /** The height of the weather's symbol as it is drawn now, with the scale the clock has. */
    fun symbolPx(root: View): Int = weatherBadge?.let { b -> TouchRoom.of(b, root, Box(0, 0, 0, b.symbolPx))?.h } ?: 0
    /** The arrow stands on the weather's tile. */
    val weatherOnTile get() = layout == dev.cleanroom.launcher.data.ClockLayout.GLANCE
    /** The theme as the clock is drawn in it. */
    val clockTheme get() = styled

    /** Debug builds' check of [arrowScene]: this area on the screen with other contents, until the next change. */
    fun pretendNow(w: WeatherDisplay, alarm: Boolean, events: List<AgendaEvent>) { clockData?.pretend(alarm); if (clockData != null) onData(); setWeather(w); setAgenda(events) }

    /** This area is let go: it listens to nothing any more. */
    fun stopData() { clockData?.stop() }

    private fun showing(v: View): Boolean {
        if (v.width <= 0 || v.height <= 0) return false
        var x: View? = v
        while (x != null && x !== this) { if (x.visibility != View.VISIBLE) return false; x = x.parent as? View }
        return x === this
    }

    /**
     * For [arrowScene]: this area, which is on no screen, with a [w] in it and with or without the next alarm and the agenda's lines, laid out in a
     * width of [wide] as Home would; [height]: the area's height for a content that is so high.
     */
    fun pretend(w: WeatherDisplay, alarm: Boolean, events: List<AgendaEvent>, wide: Int, height: (Int) -> Int) {
        clockData?.pretend(alarm); if (clockData != null) onData()
        setWeather(w); setAgenda(events)
        val top = height(autoHeight(wide))
        repeat(2) { // the lines that find no place are known after the first time
            measure(MeasureSpec.makeMeasureSpec(wide, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(top, MeasureSpec.EXACTLY))
            layout(0, 0, wide, top)
            fit(top)
        }
    }

    /** The gap above the agenda's first line. It opens the agenda too, but for the part that the weather's target takes. */
    private fun agendaGap(al: View) = (al.layoutParams as LinearLayout.LayoutParams).topMargin

    private fun addAgenda(col: LinearLayout) {
        if (content == TopContent.CLOCK_AGENDA) {
            val al = AgendaTopList(context).apply {
                onEvent = { e, v -> onAgendaEventTap(e, v) }
                setOnClickListener { onAgendaAreaTap(it) }
                setOnLongClickListener { onLongPress(); true }
                contentDescription = context.getString(dev.cleanroom.launcher.R.string.agenda_title) // opens all of it; each event is a stop of its own
            }
            col.addView(al, LinearLayout.LayoutParams(-1, -2).apply { topMargin = sdpi(12f) })
            agendaList = al
            maskAgenda()
            // QA r14 part 3: the agenda's tap area spans the top area's whole width at its height (also the column's side
            // padding, which is wide at large size steps), not only the list's own width.
            var downY = -1f
            col.setOnTouchListener { _, ev -> if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) downY = ev.y; false }
            col.setOnClickListener { if (al.visibility == View.VISIBLE && downY >= al.top - agendaGap(al)) onAgendaAreaTap(al) }
            col.setOnLongClickListener { onLongPress(); true }
            TouchShield.on(col) // the list's tap area made wider: no second stop for a screen reader (QA r28 p4a)
        }
    }

    /** Task 007 B: clock, date, weather and agenda lines take their colors, shadows and fonts from [t] (live). */
    fun applyTheme(t: Theme) { styleClock(t); requestLayout() }

    private fun styleClock(base: Theme) {
        val t = base.forClock(look)
        styled = t
        timeView?.apply {
            setTextColor(t.colors.homeText); typeface = ThemeKit.typeface(context, t.clockFonts.time)
            (this as HomeTextView).clockShade(dp(8f), dp(1f), t.colors.homeShadowClock, t.clockFonts.timeShades)
            // Task 008: the theme's clock size (Default 76 sp, as before), letter spacing and the colon in the accent.
            (this as? FitTextView)?.maxSp = t.type.clockSp
            letterSpacing = t.look.clockTracking
        }
        dateView?.apply {
            setTextColor(t.colors.homeText); typeface = ThemeKit.typeface(context, t.type.medium)
            (this as HomeTextView).clockShade(dp(6f), dp(1f), t.colors.homeShadowClock, t.clockFonts.textShades)
            sp = t.type.dateSp
            letterSpacing = t.look.dateTracking
        }
        dateBar?.apply { visibility = if (t.look.dateBar) View.VISIBLE else View.GONE; setBackgroundColor(t.colors.homeText) }
        extras?.applyTheme(t)
        body?.applyTheme(t)
        weatherBadge?.applyTheme(t)
        agendaList?.applyTheme(base)
        timeView?.text = ""; dateView?.text = ""; lastDate = "" // texts are rebuilt with the theme's spans
        refreshClock()
    }
    private var styled: Theme = ThemeManager.current
    private var lastDate = ""

    /** Text of the time: pattern by locale and the system's 12/24-hour choice; the day period is a smaller span. */
    private fun timeText(now: Date, loc: Locale, is24: Boolean): CharSequence =
        dev.cleanroom.launcher.ui.clock.ClockFormat.time(now, loc, is24, if (styled.look.colonAccent) styled.colonColor else null, DAY_PERIOD_SCALE, dev.cleanroom.launcher.ui.clock.periodFace(context, styled))

    /** Sets time and date from the system clock now (12/24-hour setting, locale, time zone are read here, never cached). */
    fun refreshClock() {
        body?.let { b ->
            val loc = context.resources.configuration.locales[0] ?: Locale.getDefault()
            val now = Date()
            agendaList?.refreshLabels()
            if (b.refresh(now, loc, DateFormat.is24HourFormat(context))) { clock?.requestLayout(); post { onContentChanged() } }
            if (wants.alarm) onData() // the alarm's 12/24-hour form
            tickHandler.removeCallbacks(tick)
            if (listening && content.hasClock) tickHandler.postDelayed(tick, 60_000L - now.time % 60_000L + 50)
            return
        }
        val t = timeView ?: return
        val d = dateView ?: return
        val loc = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val now = Date()
        val tx = timeText(now, loc, DateFormat.is24HourFormat(context))
        val dx = dev.cleanroom.launcher.ui.clock.ClockFormat.date(now, loc, "EEEMMMMd", styled.look.dateUpper,
            dev.cleanroom.launcher.ui.clock.weekdayFace(context, styled))
        agendaList?.refreshLabels() // day labels move on at midnight; times follow the 12/24-hour setting
        var changed = false
        if (t.text.toString() != tx.toString()) { t.text = tx; changed = true }
        if (lastDate != dx.toString()) {
            lastDate = dx.toString(); changed = true
            d.texts(dx, dev.cleanroom.launcher.ui.clock.ClockFormat.date(now, loc, "EEEdMMM", styled.look.dateUpper, dev.cleanroom.launcher.ui.clock.weekdayFace(context, styled)))
        }
        if (changed) { clock?.requestLayout(); post { onContentChanged() } }
        if (wants.alarm) onData() // the alarm's 12/24-hour form
        tickHandler.removeCallbacks(tick)
        if (listening && content.hasClock) tickHandler.postDelayed(tick, 60_000L - now.time % 60_000L + 50)
    }

    /** The arrangement names sides of the screen: it follows the screen's own direction. */
    override fun onRtlPropertiesChanged(layoutDirection: Int) { super.onRtlPropertiesChanged(layoutDirection); if (clock != null && look.align != ClockAlign.OWN) applyArrangement() }

    private val tickHandler = Handler(Looper.getMainLooper())
    private val tick = Runnable { refreshClock() }

    /** Patterns by the system language and region: the clock text is rebuilt. */
    fun applyFormats() { refreshClock() }

    /** Task 006 A: the working sign / the refresh animation on whichever badge is visible. */
    fun setWeatherWorking(on: Boolean) { weatherBadge?.setWorking(on) }
    fun playWeatherRefresh() { weatherBadge?.playRefresh() }
    fun cancelWeatherAnim() { weatherBadge?.cancelAnim() }

    /** Task 005 B1: the weather next to the clock (null: none). Returns whether the content's size may have changed. */
    fun setWeather(w: WeatherDisplay?) {
        if (w == weather) return
        val sizeChange = (w == null) != (weather == null) || w?.text != weather?.text || w?.hiLo != weather?.hiLo
        weather = w
        if (body != null) body?.setWeather(w) else weatherBadge?.bind(w)
        applyArrangement()
        if (sizeChange && clock != null) { clock?.requestLayout(); post { onContentChanged() } }
    }

    /** For a clock that isn't Home's: what it shows is read once. */
    fun showOnce(w: WeatherDisplay?) { clockData?.readOnce(); if (clockData != null) onData(); setWeather(w) }

    /** Task 005 C2: the next events (content CLOCK_AGENDA only; ignored otherwise). An empty list shows clock and date only. */
    fun setAgenda(events: List<AgendaEvent>) {
        if (events == agenda) return
        agenda = events
        val al = agendaList ?: return
        al.visibility = if (al.bind(events)) View.VISIBLE else View.GONE
        clock?.requestLayout(); post { onContentChanged() }
    }

    /** Whether the agenda part currently shows events. */
    val agendaShown get() = agendaList?.visibility == View.VISIBLE

    /**
     * Fits the content to the height the area has. With agenda rows: rows are dropped from the end until the rest fits
     * (clock first, never drawn outside the area). Without (or when even the clock alone does not fit): the clock is scaled
     * down (never cropped) (padding first, see the body), hidden below [MIN_CONTENT_SCALE].
     */
    fun fit(h: Int) {
        val col = clock ?: return
        val al = agendaList
        var nat = naturalClockHeight
        if (al != null && al.visibility == View.VISIBLE && al.childCount > 0) {
            // The clock part alone: padding + head row; the agenda gets what is left, in whole rows.
            val clockPart = body?.clockHeight() ?: (col.paddingTop + (head?.measuredHeight ?: 0) + (dateLine?.let { it.measuredHeight + (it.layoutParams as LinearLayout.LayoutParams).topMargin.coerceAtMost(0) } ?: 0) + col.paddingBottom)
            var room = h - clockPart - agendaGap(al)
            var changedRows = false
            for (i in 0 until al.childCount) {
                val r = al.getChildAt(i)
                val rh = r.measuredHeight
                val fits = room >= rh
                val v = if (fits) View.VISIBLE else View.GONE
                if (r.visibility != v) { r.visibility = v; changedRows = true }
                if (fits) room -= rh else room = -1 // once a row is left out, the later ones are too (order kept)
            }
            nat = clockPart
            if (changedRows) col.post { col.requestLayout() }
            if (h >= clockPart) { col.visibility = View.VISIBLE; col.scaleX = 1f; col.scaleY = 1f; return }
            for (i in 0 until al.childCount) al.getChildAt(i).visibility = View.GONE
        }
        // Round 13: the set height is always honored (task 004 B4: "a height the user set is kept"). The clock shrinks with it,
        // never cropped. QA r19 p4 (small set heights drew no clock): below [PAD_KEEP_SCALE] the padding gives way first, so
        // the time and date keep that scale until only a small margin is left, then shrink with the height; only where even
        // [MIN_CONTENT_SCALE] of the time and date does not fit is nothing drawn. The scale is continuous in the height.
        val padT = col.paddingTop; val padB = col.paddingBottom
        val margin = sdpi(SMALL_MARGIN_DP)
        fun scaleFor(natural: Int): Float {
            val r = if (natural <= 0) 1f else h.toFloat() / natural
            val kContent = (h - 2f * margin) / (natural - padT - padB).coerceAtLeast(1)
            return when {
                r >= FULL_SCALE -> 1f // a snap point's dp rounding is not a smaller clock
                r >= PAD_KEEP_SCALE -> r
                else -> maxOf(r, minOf(PAD_KEEP_SCALE, kContent))
            }
        }
        var k = scaleFor(nat)
        // Where the date would be smaller than [DATE_MIN_SCALE] of its size, the time is shown alone (larger).
        val dl = dateLine?.takeIf { body?.dateLineWanted != false } // a layout's line with nothing to show stays gone
        val dateH = if (dl != null && dl.measuredHeight > 0) dl.measuredHeight.also { dateHeight = it } else dateHeight
        val timeOnly = k < DATE_MIN_SCALE && dl != null && dateH > 0
        if (timeOnly) { nat -= dateH; k = scaleFor(nat) }
        dl?.let { val v = if (timeOnly) View.GONE else View.VISIBLE; if (it.visibility != v) it.visibility = v }
        val contentH = (nat - padT - padB).coerceAtLeast(1)
        col.visibility = if (k < MIN_CONTENT_SCALE) View.INVISIBLE else View.VISIBLE
        // The room left beside the scaled time and date is shared between above and below in the padding's own proportion
        // (0 shift while the whole column fits, so nothing jumps at the threshold).
        val slack = h - k * contentH
        col.translationY = if (k == 1f || k * nat <= h + 0.5f) 0f else -k * padT + slack * padT / (padT + padB).coerceAtLeast(1)
        col.pivotY = 0f
        col.pivotX = when {
            look.align == ClockAlign.CENTER || look.align == ClockAlign.OWN && body == null && weather == null && !block -> width / 2f // centered content stays centered
            col.layoutDirection == LAYOUT_DIRECTION_RTL -> (width - col.paddingStart).toFloat()
            else -> col.paddingStart.toFloat() // the text keeps its start edge
        }
        col.scaleX = k; col.scaleY = k
    }
    private var naturalClockHeight = 0

    /** What the content needs without the agenda's lines, as [autoHeight] measured it last. */
    fun clockHeight(): Int {
        val col = clock ?: return naturalClockHeight
        val al = agendaList
        if (al == null || al.visibility != View.VISIBLE) return naturalClockHeight
        return body?.clockHeight() ?: (col.paddingTop + (head?.measuredHeight ?: 0) + (dateLine?.let { it.measuredHeight + (it.layoutParams as LinearLayout.LayoutParams).topMargin.coerceAtMost(0) } ?: 0) + col.paddingBottom)
    }
    private var dateHeight = 0


    // ---- live updates of the clock: the 12/24-hour setting, locale, zone and time changes arrive at once
    private val clockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { refreshClock() }
    }
    private val formatWatch = SettingWatch(SysSettings.System.getUriFor(SysSettings.System.TIME_12_24)) { refreshClock() }
    private var clockLive = false
    private fun updateClockLive() {
        val want = listening && content.hasClock
        if (want && !clockLive) {
            clockLive = true
            context.registerReceiver(clockReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_LOCALE_CHANGED)
            }, Context.RECEIVER_NOT_EXPORTED)
            formatWatch.start(context.contentResolver)
            refreshClock()
        } else if (!want && clockLive) {
            clockLive = false
            try { context.unregisterReceiver(clockReceiver) } catch (e: Exception) { }
            formatWatch.stop(context.contentResolver)
            tickHandler.removeCallbacks(tick)
        }
    }

    private fun open(i: Intent, from: View) {
        // A missing app (no calendar) is not an error: the tap simply does nothing.
        launch(i, from)
    }

    // ------------------------------------------------------------------ widget

    /** Builds the widget's view when the id is bound and its provider is there; otherwise leaves the area empty. */
    private fun rebuildWidget() {
        widgetView?.let { removeView(it) }
        widgetView = null
        if (content != TopContent.WIDGET) return
        val info = TopWidgets.info(context, widgetId) ?: return
        val pm = context.packageManager
        // A provider whose package is gone (or disabled) cannot be shown.
        try { if (!pm.getApplicationInfo(info.provider.packageName, 0).enabled) return } catch (e: Exception) { return }
        val hv = try { host.createView(context, widgetId, info) } catch (e: Exception) { return }
        hv.setOnLongClickListener { onLongPress(); true }
        widgetView = hv
        pushedW = -1; pushedH = -1
        addView(hv, LayoutParams(-1, -1, android.view.Gravity.CENTER_HORIZONTAL))
        pushWidgetSize() // an area that already has its size gets no onSizeChanged: the provider would never learn it (QA r9 T14)
    }

    private var pushedW = -1
    private var pushedH = -1

    /**
     * Tells the widget's provider how big its view is drawn (the platform takes its padding off): in the options' smallest and largest size, and from Android 12
     * in the list of sizes. Done when the view is created and whenever its size changes; a provider that sizes its content from these options stays empty otherwise.
     */
    private fun pushWidgetSize() {
        val hv = widgetView ?: return
        val w = hv.width; val h = hv.height
        if (w <= 0 || h <= 0 || (w == pushedW && h == pushedH)) return
        pushedW = w; pushedH = h
        val density = resources.displayMetrics.density
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31) hv.updateAppWidgetSize(android.os.Bundle(), listOf(android.util.SizeF(w / density, h / density)))
            else { val wd = pxToDp(w, density); val hd = pxToDp(h, density); @Suppress("DEPRECATION") hv.updateAppWidgetSize(null, wd, hd, wd, hd) }
        } catch (e: Exception) { /* sizes are only a hint */ }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (block && look.align != ClockAlign.CENTER) clock?.let { Ink.flush(it, true) }
        pushWidgetSize()
    }

    /** The height the content needs when it is [widthPx] wide; 0 for nothing and for a widget that cannot be shown. */
    fun autoHeight(widthPx: Int): Int = when (content) {
        TopContent.NOTHING -> 0
        TopContent.CLOCK, TopContent.CLOCK_AGENDA -> clock?.let {
            // All agenda rows count (fit() may have hidden some at a smaller set height).
            agendaList?.let { al -> for (i in 0 until al.childCount) al.getChildAt(i).visibility = View.VISIBLE }
            if (body?.dateLineWanted != false) dateLine?.visibility = View.VISIBLE // fit() may have left the time alone at a small set height
            it.measure(MeasureSpec.makeMeasureSpec(widthPx.coerceAtLeast(1), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            naturalClockHeight = it.measuredHeight
            it.measuredHeight
        } ?: 0
        TopContent.WIDGET -> TopWidgets.info(context, widgetId)?.takeIf { widgetView != null }?.let { WidgetFrame.height(WidgetFrame.wish(context, it), widthPx) } ?: 0
    }

    /** The clock keeps its natural height whatever height the area has (it is scaled, see [fit]); the widget fills the area's height, centered at its own width ([WidgetFrame]). */
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c === clock) c.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            else {
                val own = if (c === widgetView) widgetView?.appWidgetInfo?.let { WidgetFrame.width(WidgetFrame.wish(context, it), w) } else null
                c.measure(MeasureSpec.makeMeasureSpec(own ?: w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (clock != null && h > 0) fit(h)
        pushWidgetSize()
    }

    // ------------------------------------------------------------------ lifecycle

    /** Home's onStart / onStop: the host receives widget updates only while the launcher is visible. */
    fun start() {
        listening = true; updateListening(); updateClockLive(); updateData()
        if (content == TopContent.WIDGET && (widgetView == null || TopWidgets.info(context, widgetId) == null)) {
            val before = widgetView != null
            rebuildWidget()
            if (before != (widgetView != null)) onContentChanged()
        }
    }
    fun stop() { listening = false; updateListening(); updateClockLive(); updateData() }

    // ---- task 008 B2/B3: next alarm, battery, steps and screen time (read only while Home shows and the setting is on)
    private fun updateData() {
        val on = content.hasClock
        val any = on && (wants.alarm || wants.battery || wants.steps || wants.screenTime)
        val data = clockData ?: if (any) dev.cleanroom.launcher.ui.clock.ClockData(context) { onData() }.also { clockData = it } else return
        data.update(on && wants.alarm, on && wants.battery, on && wants.steps, on && wants.screenTime, listening)
        if (body != null || extras != null) onData() // what registering read at once (the next alarm, the sticky battery state)
    }

    private fun onData() {
        val loc = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val is24 = DateFormat.is24HourFormat(context)
        val data = clockData ?: return
        val changed = (body?.setData(data, loc, is24) ?: false) or (extras?.setData(data, loc, is24) ?: false)
        if (changed && clock != null) { clock?.requestLayout(); post { onContentChanged() } }
    }

    private fun updateListening() {
        val want = listening && content == TopContent.WIDGET && (context as? Still)?.still != true // the platform tells one listener per app: Home itself
        if (want) {
            try { host.startListening() } catch (e: Exception) { /* the widget service may be busy; the next start retries */ }
            if (!receiverOn) {
                receiverOn = true
                context.registerReceiver(packageReceiver, IntentFilter().apply {
                    addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED)
                    addAction(Intent.ACTION_PACKAGE_CHANGED); addAction(Intent.ACTION_PACKAGE_REPLACED)
                    addDataScheme("package")
                }, Context.RECEIVER_NOT_EXPORTED)
            }
        } else if ((context as? Still)?.still != true) {
            try { host.stopListening() } catch (e: Exception) { }
            if (receiverOn) { receiverOn = false; try { context.unregisterReceiver(packageReceiver) } catch (e: Exception) { } }
        }
    }

    companion object {
        private val NO_PADS = IntArray(4)
        /** Pixels to the dp the widget options use (rounded, never below 1 for a visible size). */
        /**
         * Answer 007 §2: the height in dp (rounded up, so the clock is shown at full size) that the content needs when it is
         * [s].topContent; null for nothing. Measured the same way as Home does ([autoHeight]), on a detached area.
         */
        fun snapPointDp(c: Context, s: Settings, weather: WeatherDisplay? = null, agenda: List<AgendaEvent> = emptyList(), widthPx: Int = 0): Int? {
            val density = c.resources.displayMetrics.density
            val px = when (s.topContent) {
                TopContent.NOTHING -> 0
                TopContent.CLOCK, TopContent.CLOCK_AGENDA -> TopArea(c).also { it.setContent(s); it.clockData?.readOnce(); it.setWeather(weather); it.setAgenda(agenda) }
                    .autoHeight(if (widthPx > 0) widthPx else c.resources.displayMetrics.widthPixels)
                TopContent.WIDGET -> TopWidgets.info(c, s.topWidgetId)?.let { WidgetFrame.height(WidgetFrame.wish(c, it), if (widthPx > 0) widthPx else c.resources.displayMetrics.widthPixels) } ?: 0
            }
            return if (px <= 0) null else Math.ceil((px / density).toDouble()).toInt()
        }
        fun pxToDp(px: Int, density: Float): Int = if (px <= 0) 0 else Math.round(px / density).coerceAtLeast(1)
        /** Task 005 A, answer 009 §1: clock padding in dp at size factor 1 (multiplied by the size step's factor). */
        const val PAD_START_DP = 44f
        const val PAD_TOP_DP = 56f
        const val PAD_END_DP = 16f
        const val PAD_BOTTOM_DP = 32f
        /** Answer 009 §1: the time's size (465a291: 56 sp); like the date it is not scaled by the size step, the padding is. */
        const val TIME_SP = 76f
        const val CLOCK_MIN_SP = 24
        /** The date line under the time, and the gaps between time and date and between time and weather. */
        const val DATE_SP = 19f
        const val DATE_GAP_DP = 2f
        const val WEATHER_GAP_DP = 16f
        /** The day period ("AM", "לפנה״צ") next to the digits. */
        const val DAY_PERIOD_SCALE = 0.4f
        /** Down to this share of its natural height the whole clock (padding included) scales; below it the padding gives way. */
        const val PAD_KEEP_SCALE = 0.6f
        /** The time never shrinks below this (about 11 sp); a smaller area shows no clock. */
        const val MIN_CONTENT_SCALE = 0.15f
        /** Below this scale the date line is left out and the time alone uses the room. */
        const val DATE_MIN_SCALE = 0.45f
        /** Room kept above and below the time and date once the padding has given way. */
        const val SMALL_MARGIN_DP = 2f
        /** From this share of its natural height up the clock is drawn at full size (dp rounding of the snap point). */
        const val FULL_SCALE = 0.97f
    }

    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }
}
