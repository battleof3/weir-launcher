package dev.cleanroom.launcher.ui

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
import android.widget.TextView
import android.content.res.Resources
import android.database.ContentObserver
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
import dev.cleanroom.launcher.weather.WeatherBadge
import dev.cleanroom.launcher.weather.WeatherDisplay
import java.util.Locale

/** One-line text at [maxSp] that shrinks (down to [minSp]) until it fits the width it is given; its height follows the final size. */
class FitTextView(context: Context) : TextView(context) {
    var maxSp = 56f
    var minSp = 24f
    /** Width of the text at [maxSp], measured the way [onMeasure] measures it (so the two can never disagree). */
    fun fullSizeWidth(): Float {
        val keep = textSize
        setTextSize(TypedValue.COMPLEX_UNIT_SP, maxSp)
        val w = paint.measureText(text, 0, text.length) + paddingLeft + paddingRight
        setTextSize(TypedValue.COMPLEX_UNIT_PX, keep)
        return w
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val avail = MeasureSpec.getSize(wSpec) - paddingLeft - paddingRight
        var sp = maxSp
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (avail > 0 && MeasureSpec.getMode(wSpec) != MeasureSpec.UNSPECIFIED) {
            repeat(3) {
                val w = paint.measureText(text, 0, text.length)
                if (w > avail && sp > minSp) { sp = maxOf(minSp, sp * avail / w * 0.99f); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp) }
            }
        }
        super.onMeasure(wSpec, hSpec)
    }
}

/** The app widget host shared by Home (shows the widget) and settings (allocates, binds and configures it). */
object TopWidgets {
    const val HOST_ID = 0x4C4E4348 // "LNCH": this launcher's own host id

    fun host(c: Context) = AppWidgetHost(c.applicationContext, HOST_ID)

    fun parse(provider: String): ComponentName? = ComponentName.unflattenFromString(provider)

    /** The provider info of a bound widget id, or null when the widget is gone (its app was removed) or never bound. */
    fun info(c: Context, id: Int): AppWidgetProviderInfo? =
        if (id < 0) null else try { AppWidgetManager.getInstance(c).getAppWidgetInfo(id) } catch (e: Exception) { null }
}

/**
 * Task 004 B4: the area above Home's favourites. Holds nothing, the clock and date, or one app widget.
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
    var onAgendaEventTap: (AgendaEvent, View) -> Unit = { _, _ -> }
    var onAgendaAreaTap: (View) -> Unit = {}

    private var content = TopContent.NOTHING
    private var widgetId = -1
    private var widgetProvider = ""
    private var clock: LinearLayout? = null
    private var head: LinearLayout? = null
    private var weatherBadge: WeatherBadge? = null
    private var weatherBadge2: WeatherBadge? = null
    private var dateLine: LinearLayout? = null
    /** Whether the weather is in the date line (the time needs the head row's whole width at full size). */
    private var weatherInDateRow = false

    /** Chooses the weather's place for a head row [avail] px wide (content width). */
    private fun placeWeather(avail: Int) {
        val t = timeView ?: return
        val wb = weatherBadge ?: return
        val wb2 = weatherBadge2 ?: return
        if (weather == null) { wb.visibility = View.GONE; wb2.visibility = View.GONE; return }
        val timeW = (t as FitTextView).fullSizeWidth()
        wb.visibility = View.VISIBLE
        wb.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        val lp = wb.layoutParams as LinearLayout.LayoutParams
        weatherInDateRow = timeW + lp.marginStart + wb.measuredWidth > avail
        wb.visibility = if (weatherInDateRow) View.GONE else View.VISIBLE
        wb2.visibility = if (weatherInDateRow) View.VISIBLE else View.GONE
        // In the date line only if date and weather fit side by side; otherwise on a line of its own under the date.
        val dl = dateLine ?: return
        val d = dateView ?: return
        val dateW = android.text.Layout.getDesiredWidth(d.text, d.paint)
        val lp2 = wb2.layoutParams as LinearLayout.LayoutParams
        val ownLine = weatherInDateRow && dateW + sdpi(16f) + wb.measuredWidth > avail
        val o = if (ownLine) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (dl.orientation != o) {
            dl.orientation = o
            lp2.marginStart = if (ownLine) 0 else sdpi(16f)
            lp2.topMargin = if (ownLine) sdpi(4f) else 0
            wb2.layoutParams = lp2
        }
    }
    private var agendaList: AgendaTopList? = null
    private var weather: WeatherDisplay? = null
    private var agenda: List<AgendaEvent> = emptyList()
    private var timeView: TextView? = null
    private var dateView: TextView? = null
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

    /** Whether [setContent] with [s] would change what the area shows. */
    fun changes(s: Settings) = s.topContent != content ||
        (s.topContent == TopContent.WIDGET && (s.topWidgetId != widgetId || s.topWidgetProvider != widgetProvider))

    /** Applies the settings; returns whether what the area shows changed. */
    fun setContent(s: Settings): Boolean {
        val newContent = s.topContent
        val changed = changes(s)
        content = newContent; widgetId = s.topWidgetId; widgetProvider = s.topWidgetProvider
        if (!changed) return false
        removeAllViews(); clock = null; head = null; weatherBadge = null; weatherBadge2 = null; dateLine = null; agendaList = null; timeView = null; dateView = null; widgetView = null
        when (content) {
            TopContent.NOTHING -> Unit
            TopContent.CLOCK, TopContent.CLOCK_AGENDA -> buildClock()
            TopContent.WIDGET -> rebuildWidget()
        }
        updateListening(); updateClockLive()
        return true
    }

    // ------------------------------------------------------------------ clock and date

    private fun buildClock() {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // Task 005 A: more room on all sides than build 845b127 (50/8/16/8 dp, unscaled), scaled with the size step.
            setPaddingRelative(sdpi(PAD_START_DP), sdpi(PAD_TOP_DP), sdpi(PAD_END_DP), sdpi(PAD_BOTTOM_DP))
            gravity = Gravity.START
        }
        // Round 15: the weather sits beside the time while the time keeps its full size there; when it would not (large size
        // steps, long 12-hour formats), it moves to the end of the date line instead (decided at measure time, [placeWeather]).
        val headRow = object : LinearLayout(context) {
            override fun onMeasure(wSpec: Int, hSpec: Int) {
                placeWeather(MeasureSpec.getSize(wSpec) - paddingLeft - paddingRight)
                super.onMeasure(wSpec, hSpec)
            }
        }.apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val timeCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        // Time on ONE line in every language and format: the text shrinks to the width (autosize) and the day period
        // ("AM", "לפנה״צ", any length) is a smaller span. Plain TextViews, updated by this class (see [refreshClock]).
        val t = FitTextView(context).apply {
            setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 1; setHorizontallyScrolling(false)
            setShadowLayer(dp(8f), 0f, dp(1f), 0xE6000000.toInt())
            setOnClickListener { open(Intent(AlarmClock.ACTION_SHOW_ALARMS), this) }
            setOnLongClickListener { onLongPress(); true }
        }
        val d = TextView(context).apply {
            textSize = DATE_SP; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setShadowLayer(dp(6f), 0f, dp(1f), 0xE6000000.toInt())
            setOnClickListener { open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), this) }
            setOnLongClickListener { onLongPress(); true }
        }
        timeCol.addView(t, LinearLayout.LayoutParams(-1, -2))
        headRow.addView(timeCol, LinearLayout.LayoutParams(0, -2, 1f))
        val wb = WeatherBadge(context).apply {
            setOnClickListener { onWeatherTap(it) }
            setOnLongClickListener { onLongPress(); true }
        }
        headRow.addView(wb, LinearLayout.LayoutParams(-2, -2).apply { marginStart = sdpi(12f) })
        col.addView(headRow, LinearLayout.LayoutParams(-1, -2))
        // The date sits below the head row; the second badge at its end is used when the time needs the whole head row.
        val dateRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        dateRow.addView(d, LinearLayout.LayoutParams(-2, -2))
        val wb2 = WeatherBadge(context).apply {
            setOnClickListener { onWeatherTap(it) }
            setOnLongClickListener { onLongPress(); true }
        }
        dateRow.addView(wb2, LinearLayout.LayoutParams(-2, -2).apply { marginStart = sdpi(16f) })
        col.addView(dateRow, LinearLayout.LayoutParams(-1, -2))
        weatherBadge2 = wb2; dateLine = dateRow
        if (content == TopContent.CLOCK_AGENDA) {
            val al = AgendaTopList(context).apply {
                onEvent = { e, v -> onAgendaEventTap(e, v) }
                setOnClickListener { onAgendaAreaTap(it) }
                setOnLongClickListener { onLongPress(); true }
                setPaddingRelative(0, sdpi(8f), 0, 0)
            }
            col.addView(al, LinearLayout.LayoutParams(-1, -2))
            agendaList = al
            // QA r14 part 3: the agenda's tap area spans the top area's whole width at its height (also the column's side
            // padding, which is wide at large size steps), not only the list's own width.
            var downY = -1f
            col.setOnTouchListener { _, ev -> if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) downY = ev.y; false }
            col.setOnClickListener { if (al.visibility == View.VISIBLE && downY >= al.top) onAgendaAreaTap(al) }
            col.setOnLongClickListener { onLongPress(); true }
        }
        clock = col; head = headRow; timeView = t; dateView = d; weatherBadge = wb
        wb.bind(weather); wb2.bind(weather)
        agendaList?.let { it.visibility = if (it.bind(agenda)) View.VISIBLE else View.GONE }
        applyFormats()
        addView(col, LayoutParams(-1, -2, Gravity.TOP))
    }

    /** Text of the time: pattern by locale and the system's 12/24-hour choice; the day period is a smaller span. */
    private fun timeText(now: Date, loc: Locale, is24: Boolean): CharSequence {
        val pattern = DateFormat.getBestDateTimePattern(loc, if (is24) "Hm" else "hm")
        val full = SimpleDateFormat(pattern, loc).format(now)
        val sb = SpannableStringBuilder(full)
        if (!is24) {
            val ap = SimpleDateFormat("a", loc).format(now)
            val i = if (ap.isEmpty()) -1 else full.indexOf(ap)
            if (i >= 0) sb.setSpan(RelativeSizeSpan(DAY_PERIOD_SCALE), i, i + ap.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    /** Sets time and date from the system clock now (12/24-hour setting, locale, time zone are read here, never cached). */
    fun refreshClock() {
        val t = timeView ?: return
        val d = dateView ?: return
        val loc = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val now = Date()
        val tx = timeText(now, loc, DateFormat.is24HourFormat(context))
        val dx = SimpleDateFormat(DateFormat.getBestDateTimePattern(loc, "EEEMMMMd"), loc).format(now)
        agendaList?.refreshLabels() // day labels move on at midnight; times follow the 12/24-hour setting
        var changed = false
        if (t.text.toString() != tx.toString()) { t.text = tx; changed = true }
        if (d.text.toString() != dx) { d.text = dx; changed = true }
        if (changed) { clock?.requestLayout(); post { onContentChanged() } }
        tickHandler.removeCallbacks(tick)
        if (listening && content.hasClock) tickHandler.postDelayed(tick, 60_000L - now.time % 60_000L + 50)
    }

    private val tickHandler = Handler(Looper.getMainLooper())
    private val tick = Runnable { refreshClock() }

    /** Patterns by the system language and region: the clock text is rebuilt. */
    fun applyFormats() { refreshClock() }

    /** Task 006 A: the working sign / the refresh animation on whichever badge is visible. */
    fun setWeatherWorking(on: Boolean) { weatherBadge?.setWorking(on); weatherBadge2?.setWorking(on) }
    fun playWeatherRefresh() { weatherBadge?.playRefresh(); weatherBadge2?.playRefresh() }
    fun cancelWeatherAnim() { weatherBadge?.cancelAnim(); weatherBadge2?.cancelAnim() }

    /** Task 005 B1: the weather next to the clock (null: none). Returns whether the content's size may have changed. */
    fun setWeather(w: WeatherDisplay?) {
        if (w == weather) return
        val sizeChange = (w == null) != (weather == null) || w?.text != weather?.text
        weather = w
        weatherBadge?.bind(w); weatherBadge2?.bind(w)
        if (sizeChange && clock != null) { clock?.requestLayout(); post { onContentChanged() } }
    }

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
     * down (never cropped) between [MIN_SCALE] and 1, hidden below that.
     */
    fun fit(h: Int) {
        val col = clock ?: return
        val al = agendaList
        var nat = naturalClockHeight
        if (al != null && al.visibility == View.VISIBLE && al.childCount > 0) {
            // The clock part alone: padding + head row; the agenda gets what is left, in whole rows.
            val clockPart = col.paddingTop + (head?.measuredHeight ?: 0) + (dateLine?.measuredHeight ?: 0) + col.paddingBottom
            var room = h - clockPart - al.paddingTop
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
        val raw = if (nat <= 0) 1f else h.toFloat() / nat
        // Round 13: the set height is always honoured (task 004 B4: "a height the user set is kept"). The clock shrinks with it,
        // never cropped; where even the smallest size does not fit it is not drawn at all (the area stays empty at that height).
        col.visibility = if (raw < MIN_SCALE) View.INVISIBLE else View.VISIBLE
        val k = if (raw >= FULL_SCALE) 1f else raw.coerceIn(MIN_SCALE, 1f) // a snap point's dp rounding is not a smaller clock
        col.pivotY = 0f
        col.pivotX = if (layoutDirection == LAYOUT_DIRECTION_RTL) (width - col.paddingStart).toFloat() else col.paddingStart.toFloat() // the text keeps its start edge
        col.scaleX = k; col.scaleY = k
    }
    private var naturalClockHeight = 0


    // ---- live updates of the clock: the 12/24-hour setting, locale, zone and time changes arrive at once
    private val clockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { refreshClock() }
    }
    private val formatObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refreshClock() }
    }
    private var clockLive = false
    private fun updateClockLive() {
        val want = listening && content.hasClock
        if (want && !clockLive) {
            clockLive = true
            context.registerReceiver(clockReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_LOCALE_CHANGED)
            })
            context.contentResolver.registerContentObserver(SysSettings.System.getUriFor(SysSettings.System.TIME_12_24), false, formatObserver)
            refreshClock()
        } else if (!want && clockLive) {
            clockLive = false
            try { context.unregisterReceiver(clockReceiver) } catch (e: Exception) { }
            context.contentResolver.unregisterContentObserver(formatObserver)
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
        addView(hv, LayoutParams(-1, -1))
        pushWidgetSize() // an area that already has its size gets no onSizeChanged: the provider would never learn it (QA r9 T14)
    }

    private var pushedW = -1
    private var pushedH = -1

    /**
     * Tells the widget's provider how big it is drawn (options min/max width/height). Done when the view is created and
     * whenever the area's size changes; a provider that sizes its content from these options (the clock's digital widget
     * logs "widgetSizePx=0x0" without them) stays empty otherwise.
     */
    private fun pushWidgetSize() {
        val hv = widgetView ?: return
        val w = width; val h = height
        if (w <= 0 || h <= 0 || (w == pushedW && h == pushedH)) return
        pushedW = w; pushedH = h
        val wd = pxToDp(w, resources.displayMetrics.density); val hd = pxToDp(h, resources.displayMetrics.density)
        try { hv.updateAppWidgetSize(null, wd, hd, wd, hd) } catch (e: Exception) { /* sizes are only a hint */ }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        pushWidgetSize()
    }

    /** The height the content needs when it is [widthPx] wide; 0 for nothing and for a widget that cannot be shown. */
    fun autoHeight(widthPx: Int): Int = when (content) {
        TopContent.NOTHING -> 0
        TopContent.CLOCK, TopContent.CLOCK_AGENDA -> clock?.let {
            // All agenda rows count (fit() may have hidden some at a smaller set height).
            agendaList?.let { al -> for (i in 0 until al.childCount) al.getChildAt(i).visibility = View.VISIBLE }
            it.measure(MeasureSpec.makeMeasureSpec(widthPx.coerceAtLeast(1), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            naturalClockHeight = it.measuredHeight
            it.measuredHeight
        } ?: 0
        TopContent.WIDGET -> TopWidgets.info(context, widgetId)?.takeIf { widgetView != null }?.let { it.minHeight.coerceAtLeast(it.minResizeHeight) } ?: 0
    }

    /** The clock keeps its natural height whatever height the area has (it is scaled, see [fit]); the widget fills the area. */
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c === clock) c.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            else c.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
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
        listening = true; updateListening(); updateClockLive()
        if (content == TopContent.WIDGET && (widgetView == null || TopWidgets.info(context, widgetId) == null)) {
            val before = widgetView != null
            rebuildWidget()
            if (before != (widgetView != null)) onContentChanged()
        }
    }
    fun stop() { listening = false; updateListening(); updateClockLive() }

    private fun updateListening() {
        val want = listening && content == TopContent.WIDGET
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
        } else {
            try { host.stopListening() } catch (e: Exception) { }
            if (receiverOn) { receiverOn = false; try { context.unregisterReceiver(packageReceiver) } catch (e: Exception) { } }
        }
    }

    companion object {
        /** Pixels to the dp the widget options use (rounded, never below 1 for a visible size). */
        /**
         * Answer 007 §2: the height in dp (rounded up, so the clock is shown at full size) that the content needs when it is
         * [s].topContent; null for nothing. Measured the same way as Home does ([autoHeight]), on a detached area.
         */
        fun snapPointDp(c: Context, s: Settings, weather: WeatherDisplay? = null, agenda: List<AgendaEvent> = emptyList(), widthPx: Int = 0): Int? {
            val density = c.resources.displayMetrics.density
            val px = when (s.topContent) {
                TopContent.NOTHING -> 0
                TopContent.CLOCK, TopContent.CLOCK_AGENDA -> TopArea(c).also { it.setContent(s); it.setWeather(weather); it.setAgenda(agenda) }
                    .autoHeight(if (widthPx > 0) widthPx else c.resources.displayMetrics.widthPixels)
                TopContent.WIDGET -> TopWidgets.info(c, s.topWidgetId)?.let { it.minHeight.coerceAtLeast(it.minResizeHeight) } ?: 0
            }
            return if (px <= 0) null else Math.ceil((px / density).toDouble()).toInt()
        }
        fun pxToDp(px: Int, density: Float): Int = if (px <= 0) 0 else Math.round(px / density).coerceAtLeast(1)
        /** Task 005 A: clock padding in dp at size factor 1 (multiplied by the size step's factor). */
        const val PAD_START_DP = 64f
        const val PAD_TOP_DP = 24f
        const val PAD_END_DP = 24f
        const val PAD_BOTTOM_DP = 36f
        const val CLOCK_SP = 56
        const val CLOCK_MIN_SP = 24
        const val DATE_SP = 18f
        /** The day period ("AM", "לפנה״צ") next to the digits. */
        const val DAY_PERIOD_SCALE = 0.4f
        /** The clock never shrinks below 30 % of its size (time about 17 sp); a smaller area shows no clock. */
        const val MIN_SCALE = 0.3f
        /** From this share of its natural height up the clock is drawn at full size (dp rounding of the snap point). */
        const val FULL_SCALE = 0.97f
    }

    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }
}
