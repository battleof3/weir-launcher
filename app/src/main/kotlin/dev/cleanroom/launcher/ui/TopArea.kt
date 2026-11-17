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
import android.widget.TextClock
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.TopContent
import java.util.Locale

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
 * The height is decided by the host (Home): [autoHeight] says what the content needs.
 *
 * Clock and date use [TextClock], which follows the system's 12/24-hour setting, time zone and clock changes by itself;
 * the patterns come from the locale (language and region) and are set again when the configuration changes.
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

    private var content = TopContent.NOTHING
    private var widgetId = -1
    private var widgetProvider = ""
    private var clock: LinearLayout? = null
    private var timeView: TextClock? = null
    private var dateView: TextClock? = null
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

    /** Applies the settings; returns whether what the area shows changed. */
    fun setContent(s: Settings): Boolean {
        val newContent = s.topContent
        val changed = newContent != content || (newContent == TopContent.WIDGET && (s.topWidgetId != widgetId || s.topWidgetProvider != widgetProvider))
        content = newContent; widgetId = s.topWidgetId; widgetProvider = s.topWidgetProvider
        if (!changed) return false
        removeAllViews(); clock = null; timeView = null; dateView = null; widgetView = null
        when (content) {
            TopContent.NOTHING -> Unit
            TopContent.CLOCK -> buildClock()
            TopContent.WIDGET -> rebuildWidget()
        }
        updateListening()
        return true
    }

    // ------------------------------------------------------------------ clock and date

    private fun buildClock() {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dpi(50f), dpi(8f), dpi(16f), dpi(8f)) // the favourites' icon column
            gravity = Gravity.START
        }
        val t = TextClock(context).apply {
            textSize = 56f; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            includeFontPadding = false
            setShadowLayer(dp(6f), 0f, dp(1f), 0xCC000000.toInt())
            setOnClickListener { open(Intent(AlarmClock.ACTION_SHOW_ALARMS), this) }
            setOnLongClickListener { onLongPress(); true }
        }
        val d = TextClock(context).apply {
            textSize = 18f; setTextColor(0xF2FFFFFF.toInt())
            setShadowLayer(dp(4f), 0f, dp(1f), 0xCC000000.toInt())
            setOnClickListener { open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), this) }
            setOnLongClickListener { onLongPress(); true }
        }
        col.addView(t, LinearLayout.LayoutParams(-2, -2))
        col.addView(d, LinearLayout.LayoutParams(-2, -2))
        clock = col; timeView = t; dateView = d
        applyFormats()
        addView(col, LayoutParams(-1, -2, Gravity.TOP))
    }

    /** Patterns by the system language and region; the 12/24-hour choice is the system's (TextClock reads it live). */
    fun applyFormats() {
        val loc = context.resources.configuration.locales[0] ?: Locale.getDefault()
        timeView?.apply {
            format12Hour = DateFormat.getBestDateTimePattern(loc, "hm")
            format24Hour = DateFormat.getBestDateTimePattern(loc, "Hm")
        }
        dateView?.apply {
            val p = DateFormat.getBestDateTimePattern(loc, "EEEMMMMd")
            format12Hour = p; format24Hour = p
        }
        timeView?.requestLayout()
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
        addView(hv, LayoutParams(-1, -1))
    }

    /** The height the content needs when it is [widthPx] wide; 0 for nothing and for a widget that cannot be shown. */
    fun autoHeight(widthPx: Int): Int = when (content) {
        TopContent.NOTHING -> 0
        TopContent.CLOCK -> clock?.let {
            it.measure(MeasureSpec.makeMeasureSpec(widthPx.coerceAtLeast(1), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            it.measuredHeight
        } ?: 0
        TopContent.WIDGET -> TopWidgets.info(context, widgetId)?.takeIf { widgetView != null }?.let { it.minHeight.coerceAtLeast(it.minResizeHeight) } ?: 0
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val hv = widgetView ?: return
        if (w <= 0 || h <= 0) return
        val d = resources.displayMetrics.density
        val wd = (w / d).toInt(); val hd = (h / d).toInt()
        try { hv.updateAppWidgetSize(null, wd, hd, wd, hd) } catch (e: Exception) { /* sizes are only a hint */ }
    }

    // ------------------------------------------------------------------ lifecycle

    /** Home's onStart / onStop: the host receives widget updates only while the launcher is visible. */
    fun start() {
        listening = true; updateListening()
        if (content == TopContent.WIDGET && (widgetView == null || TopWidgets.info(context, widgetId) == null)) {
            val before = widgetView != null
            rebuildWidget()
            if (before != (widgetView != null)) onContentChanged()
        }
    }
    fun stop() { listening = false; updateListening() }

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

    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }
}
