package dev.cleanroom.launcher.weather

import android.app.Activity
import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import dev.cleanroom.launcher.Intents
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.settings.SettingsCategory
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.HomeDialogs
import dev.cleanroom.launcher.ui.SheetWindow
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.dpi
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Task 024 D2: the weather card, a bottom card in the materials of the options sheet. It shows what is stored and asks for nothing
 * by itself; the arrow in its corner is the refresh by hand with its limits (029 B), played on the card's symbol.
 */
object WeatherCard {
    var isOpen = false
        private set

    /** [from]: the weather on Home that was pressed; the weather app's launch comes out of it when the card's row has gone. */
    fun show(activity: Activity, from: View, left: () -> Unit, say: (Int) -> Unit) {
        val app = activity.application as LauncherApp
        val weather = app.weather
        if (isOpen || weather.display.value == null) return
        val sheet = SheetWindow(activity)
        val dialog = sheet.dialog
        val texts = ArrayList<TextView>(); val dims = ArrayList<TextView>(); val rows = ArrayList<View>()
        fun text(sp: Float, into: ArrayList<TextView> = texts) = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * UiScale.factor); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            into.add(this)
        }
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun part(v: View, top: Float = 0f) = body.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = activity.dpi(top) })
        fun side(v: TextView) = v.apply { setPaddingRelative(dpi(24f), 0, dpi(24f), 0) }

        // A long name gives way to the arrow.
        val place = side(text(20f)).apply { ViewCompat.setAccessibilityHeading(this, true); setPaddingRelative(paddingStart, 0, dpi(72f), 0) }
        val updated = side(text(13f, dims))
        val badge = WeatherBadge(activity, card = true)
        badge.setPaddingRelative(activity.dpi(24f), 0, activity.dpi(24f), 0)
        // The condition is in the badge's spoken description already.
        val condition = side(text(20f)).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val highLow = side(text(16f, dims)).apply { textDirection = View.TEXT_DIRECTION_FIRST_STRONG }
        val failed = side(text(14f)).apply { visibility = View.GONE; setText(R.string.weather_refresh_failed); ViewCompat.setAccessibilityLiveRegion(this, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE) }

        fun row(into: ViewGroup, run: () -> Unit) = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(24f), dpi(6f), dpi(24f), dpi(6f)); minimumHeight = dpi(48f)
            isFocusable = true; defaultFocusHighlightEnabled = false
            setOnClickListener { run() }
            rows.add(this); into.addView(this, LinearLayout.LayoutParams(-1, -2))
        }

        part(place, 12f); part(updated); part(badge, 12f); part(condition, 4f); part(highLow); part(failed, 8f)

        // The credit is a link to the source's site (answer 008 W3); opening it is the browser's request, not ours.
        var site = WeatherLinks.OPEN_METEO
        val credit = text(14f, ArrayList()).apply { paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG }
        row(body) { WeatherLinks.open(activity, site) { say(R.string.weather_link_none) } }.apply {
            addView(credit, LinearLayout.LayoutParams(-1, -2))
            (layoutParams as LinearLayout.LayoutParams).topMargin = activity.dpi(8f)
        }

        fun action(label: CharSequence, note: CharSequence?, run: () -> Unit) = row(body, run).apply {
            addView(text(16f).apply { text = label }, LinearLayout.LayoutParams(-1, -2))
            if (note != null) addView(text(13f, dims).apply { text = note }, LinearLayout.LayoutParams(-1, -2))
        }
        fun settings(target: String, expand: Boolean) {
            dialog.dismiss()
            activity.startActivity(Intents.settings(activity, SettingsCategory.CLOCK, target).putExtra(Intents.EXTRA_EXPAND, expand))
        }
        val target = WeatherApps.cardTarget(activity)
        if (target != null) action(activity.getString(R.string.weather_card_app), WeatherApps.name(activity, target)) {
            dialog.dismiss()
            if (WeatherApps.open(activity, target, from)) left() else say(R.string.launch_failed)
        } else action(activity.getString(R.string.weather_card_choose), null) { settings("weather_tap", true) }
        action(activity.getString(R.string.weather_card_settings), null) { settings("weather", false) }

        fun bind() {
            val d = weather.display.value
            val info = weather.info()
            if (d == null || info == null) { dialog.dismiss(); return }
            val title = info.placeName ?: activity.getString(R.string.weather_card_near)
            place.text = title
            val far = !android.text.format.DateUtils.isToday(info.fetchedAt)
            val time = android.text.format.DateUtils.formatDateTime(activity, info.fetchedAt, android.text.format.DateUtils.FORMAT_SHOW_TIME or
                (if (far) android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_ABBREV_ALL else 0))
            updated.text = if (info.fetchedAt == 0L) activity.getString(R.string.weather_card_none) else activity.getString(if (info.old) R.string.weather_card_updated_old else R.string.weather_card_updated, time)
            badge.bind(d)
            condition.text = activity.getString(WeatherRepository.conditionName(d.condition)).replaceFirstChar { it.titlecase(Locale.getDefault()) }
            condition.visibility = if (d.dash) View.GONE else View.VISIBLE // there is none to name
            highLow.text = d.hiLo; highLow.visibility = if (d.hiLo == null) View.GONE else View.VISIBLE
            val source = activity.getString(if (info.source == WeatherSource.MET_NORWAY) R.string.weather_credit_met else R.string.weather_credit_om)
            credit.text = source
            (credit.parent as View).contentDescription = source + ", " + activity.getString(R.string.weather_link_note)
            site = WeatherLinks.siteOf(info.source)
        }

        val scroll = object : ScrollView(activity) {
            /** Large text on a small screen: the card ends below the status bar and scrolls. */
            override fun onMeasure(w: Int, h: Int) {
                val cap = resources.displayMetrics.heightPixels - context.dpi(96f)
                val most = if (MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED) cap else minOf(cap, MeasureSpec.getSize(h))
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST))
            }
        }
        val arrow = RefreshArrow(activity, card = true).apply { setOnClickListener { failed.visibility = View.GONE; weather.requestManual() } }
        val inside = android.widget.FrameLayout(activity).apply {
            addView(body, android.widget.FrameLayout.LayoutParams(-1, -2))
            // Its drawing ends where the texts do at the other side, level with the name's first line.
            addView(arrow, android.widget.FrameLayout.LayoutParams(activity.dpi(48f), activity.dpi(48f), Gravity.TOP or Gravity.END).apply { marginEnd = activity.dpi(12f) })
        }
        val spare = (activity.dpi(48f) - activity.dpi(RefreshArrow.CARD_DP)) / 2
        arrow.place(dev.cleanroom.launcher.ui.Box(spare, spare, activity.dpi(48f) - spare, activity.dpi(48f) - spare))
        place.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val line = place.layout?.let { place.top + place.totalPaddingTop + (it.getLineTop(0) + it.getLineBottom(0)) / 2 } ?: return@addOnLayoutChangeListener
            arrow.translationY = (line - activity.dpi(24f)).coerceAtLeast(0).toFloat()
        }
        scroll.addView(inside)
        sheet.root.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        sheet.root.scrolled = { scroll.canScrollVertically(-1) }
        ViewCompat.setAccessibilityPaneTitle(sheet.root, activity.getString(R.string.weather_card_title))
        dialog.setTitle(R.string.weather_card_title)

        val restyle = { t: Theme ->
            for (v in texts) { v.setTextColor(t.colors.textPrimary); v.typeface = ThemeKit.typeface(activity, t.type.body) }
            for (v in dims) { v.setTextColor(t.colors.textSecondary); v.typeface = ThemeKit.typeface(activity, t.type.body) }
            credit.setTextColor(t.colors.link); credit.typeface = ThemeKit.typeface(activity, t.type.body)
            badge.applyTheme(t); arrow.applyTheme(t)
            badge.bind(weather.display.value)
            for (v in rows) v.background = ThemeKit.ripple(t.colors.rippleSubtle)
        }
        bind()
        val scope = (activity as ComponentActivity).lifecycleScope
        // Started at once, so that a refresh that needs no request is not missed.
        val jobs = listOf(
            scope.launch(start = CoroutineStart.UNDISPATCHED) { weather.display.collect { bind() } },
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                weather.manual.collect { ev ->
                    WeatherUi.say(arrow, ev)
                    if (ev is ManualEvent.Finished) {
                        bind()
                        badge.playRefresh()
                        failed.visibility = if (ev.outcome == ManualOutcome.FAILED) View.VISIBLE else View.GONE
                        if (ev.outcome == ManualOutcome.FAILED) failed.post { failed.requestRectangleOnScreen(android.graphics.Rect(0, 0, failed.width, failed.height)) }
                    }
                }
            },
            scope.launch(start = CoroutineStart.UNDISPATCHED) { weather.refreshing.collect { arrow.turning = it } },
        )
        isOpen = true
        sheet.show(restyle) { isOpen = false; badge.cancelAnim(); jobs.forEach { it.cancel() } }
        HomeDialogs.track(dialog)
        arrow.post { if (!arrow.isInTouchMode) arrow.requestFocus() }
    }
}
