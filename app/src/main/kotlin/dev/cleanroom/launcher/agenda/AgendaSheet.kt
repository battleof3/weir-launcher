package dev.cleanroom.launcher.agenda

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.sheetBackground
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.sdpi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Task 005 C1: the agenda sheet, a view over Home or the app list (not another Activity, so it opens in the same frame
 * as the gesture with the events already in it). Back, a tap on the scrim or a swipe down closes it; a Home press closes it
 * and shows plain Home (C4).
 *
 * The data comes from [AgendaRepository], which keeps it ready. If it is not (the process just started, or the permission
 * was just granted) the sheet asks for a read and opens when it arrives (up to [LOAD_WAIT_MS]); only after that does it open
 * with a quiet loading line.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class AgendaSheet(context: Context) : FrameLayout(context) {
    /** Set by Home. */
    var host: AgendaHost? = null

    private val app = context.applicationContext as LauncherApp
    private val repo get() = app.agenda
    private var pending = false
    private var collector: Job? = null
    private var lastRendered: AgendaState? = null

    private var th: Theme = ThemeManager.current
    private val scrim = View(context).apply { setOnClickListener { close() } }
    private val handle = View(context)
    private val card = Card(context)
    private val title = TextView(context)
    private val range = TextView(context)
    private val openCal = TextView(context)
    /** The list's viewport never ends on a day header whose first event is (almost) out of view (QA r12 visual 3). */
    private val scroll = object : ScrollView(context) {
        init { defaultFocusHighlightEnabled = false }
        override fun onMeasure(w: Int, h: Int) {
            super.onMeasure(w, h)
            val c = getChildAt(0) as? ViewGroup ?: return
            val vh = measuredHeight
            if (c.measuredHeight <= vh) return
            // QA r13 part 2: nor on a half-cut event row (seen above the 3-button bar at large sizes): it ends at the top of the
            // row that would be cut, or above that row's day header when the header would be left alone at the bottom.
            // A fading edge shows that the list goes on.
            val peek = dpi(32f)
            var y = 0
            var headerTop = -1
            for (i in 0 until c.childCount) {
                val v = c.getChildAt(i)
                if (v.visibility == View.GONE) continue
                val isHeader = v.tag == DAY_HEADER
                if (isHeader && y < vh && y + v.measuredHeight + peek > vh) { setMeasuredDimension(measuredWidth, y); break }
                if (!isHeader && y < vh && y + v.measuredHeight > vh) {
                    val end = if (headerTop >= 0 && headerTop > 0) headerTop else y
                    if (end > 0) setMeasuredDimension(measuredWidth, end)
                    break
                }
                headerTop = if (isHeader) y else -1
                y += v.measuredHeight
            }
        }
    }
    private val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    init {
        visibility = View.GONE
        isClickable = true; defaultFocusHighlightEnabled = false
        androidx.core.view.ViewCompat.setAccessibilityPaneTitle(this, context.getString(R.string.agenda_title))
        addView(scrim, LayoutParams(-1, -1))

        card.orientation = LinearLayout.VERTICAL
        card.isClickable = true; card.defaultFocusHighlightEnabled = false // touches on the card never reach the scrim
        // Drag handle.
        card.addView(handle, LinearLayout.LayoutParams(dpi(36f), dpi(4f)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dpi(10f); bottomMargin = dpi(2f) })

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dpi(24f), dpi(8f), dpi(12f), dpi(8f))
        }
        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        title.apply { setText(R.string.agenda_title); textSize = 20f * UiScale.factor; maxLines = 1; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }
        range.apply { textSize = 13f * UiScale.factor; maxLines = 1; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }
        titles.addView(title, LinearLayout.LayoutParams(-1, -2)); titles.addView(range, LinearLayout.LayoutParams(-1, -2))
        openCal.apply {
            setText(R.string.agenda_open_calendar); textSize = 14f * UiScale.factor
            gravity = Gravity.CENTER; minHeight = sdpi(44f); setPaddingRelative(dpi(12f), 0, dpi(12f), 0)
            maxLines = 2
            isClickable = true
            setOnClickListener { host?.let { h -> AgendaActions.openCalendar(h, it) } }
        }
        header.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(openCal, LinearLayout.LayoutParams(-2, -2))
        card.addView(header, LinearLayout.LayoutParams(-1, -2))

        scroll.isVerticalScrollBarEnabled = false
        scroll.isVerticalFadingEdgeEnabled = true; scroll.setFadingEdgeLength(dpi(20f))
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.addView(body, FrameLayout.LayoutParams(-1, -2))
        card.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        card.scroll = scroll
        card.onDismiss = { close() }
        addView(card, LayoutParams(-1, -2, Gravity.BOTTOM))
        applyTheme(th)
    }

    /** Task 007 B: scrim, sheet, handle, header and (when open) the event rows follow the theme (live). */
    fun applyTheme(t: Theme) {
        th = t
        scrim.setBackgroundColor(t.colors.scrimAgenda)
        card.background = t.sheetBackground(context)
        handle.background = ThemeKit.rounded(t.colors.handle, dp(t.shapes.smallDp))
        title.setTextColor(t.colors.textPrimary); title.typeface = ThemeKit.typeface(context, t.type.body)
        range.setTextColor(t.colors.textSecondary); range.typeface = ThemeKit.typeface(context, t.type.body)
        openCal.setTextColor(t.colors.accent); openCal.typeface = ThemeKit.typeface(context, t.type.body); openCal.background = ripple()
        if (isOpen) lastRendered?.let { render(it) }
    }

    val isOpen get() = visibility == View.VISIBLE

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        collector?.cancel()
        collector = app.scope.launch { repo.state.collect { onState(it) } }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow(); collector?.cancel(); collector = null
    }

    private fun onState(st: AgendaState) {
        if (pending && st.status != AgendaState.Status.LOADING) { pending = false; removeCallbacks(loadingShow); present(st) }
        else if (isOpen && st != lastRendered) render(st)
    }

    private val loadingShow = Runnable { if (pending) { pending = false; present(repo.state.value) } }

    /** Opens the sheet with the data kept ready; if there is none yet, waits briefly for it (no frame shows the sheet without its content). */
    fun open() {
        if (isOpen || pending) return
        repo.recheckPermission()
        val st = repo.state.value
        if (st.status != AgendaState.Status.LOADING) { present(st); return }
        repo.ensureReady()
        val now = repo.state.value
        if (now.status != AgendaState.Status.LOADING) { present(now); return }
        pending = true
        postDelayed(loadingShow, LOAD_WAIT_MS)
    }

    private fun present(st: AgendaState) {
        render(st)
        applyInsets()
        card.translationY = 0f
        visibility = View.VISIBLE
        host?.onSheetClosed() // Home re-applies which of its views are hidden from accessibility services
        if (!Motion.enabled(context)) { scrim.alpha = 1f; card.alpha = 1f; return }
        scrim.alpha = 0f; card.alpha = 0f
        scrim.animate().cancel(); scrim.animate().alpha(1f).setDuration(Motion.FAST).start()
        // The card slides in from its own height once it is measured (the first draw after being shown).
        card.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                card.viewTreeObserver.removeOnPreDrawListener(this)
                Motion.slideFadeIn(card, card.height * 0.35f)
                return true
            }
        })
    }

    fun close(animate: Boolean = true) {
        if (pending) { pending = false; removeCallbacks(loadingShow) }
        if (!isOpen) return
        scrim.animate().cancel(); card.animate().cancel()
        if (!animate || !Motion.enabled(context)) { hide(); return }
        scrim.animate().alpha(0f).setDuration(Motion.EXIT).start()
        Motion.slideFadeOut(card, card.height * 0.5f) { hide() }
        host?.onSheetClosed()
    }

    private fun hide() {
        visibility = View.GONE
        scrim.alpha = 1f; card.alpha = 1f; card.translationY = 0f
        host?.onSheetClosed()
    }

    /** Back: closes when open; returns whether it handled Back. */
    fun onBack(): Boolean { if (!isOpen && !pending) return false; close(); return true }

    private fun applyInsets() {
        val h = host
        card.setPaddingRelative(0, 0, 0, (h?.bottomInset() ?: 0) + dpi(8f))
        val total = height.takeIf { it > 0 } ?: (parent as? View)?.height?.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        card.maxHeightPx = (total * 0.85f).toInt()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); if (isOpen) applyInsets() }

    // ------------------------------------------------------------------ content

    private fun render(st: AgendaState) {
        lastRendered = st
        val days = app.settings.state.value?.agendaRangeDays ?: 7
        // Texts are set here, not only at construction: the system language can change while Home runs (QA r12 visual 2).
        title.setText(R.string.agenda_title); openCal.setText(R.string.agenda_open_calendar)
        range.text = AgendaFormat.rangeText(context, days)
        openCal.visibility = View.VISIBLE
        body.removeAllViews()
        when (st.status) {
            AgendaState.Status.LOADING -> body.addView(note(context.getString(R.string.agenda_loading)))
            AgendaState.Status.NO_PERMISSION -> renderNoPermission()
            AgendaState.Status.READY -> if (st.events.isEmpty()) {
                body.addView(note(if (days == 1) context.getString(R.string.agenda_empty_today) else context.resources.getQuantityString(R.plurals.agenda_empty, days, days)))
            } else renderEvents(st.events)
        }
    }

    private fun note(text: String) = TextView(context).apply {
        this.text = text; textSize = 16f * UiScale.factor; setTextColor(th.colors.textSecondary); typeface = ThemeKit.typeface(context, th.type.body)
        setPaddingRelative(dpi(24f), dpi(16f), dpi(24f), dpi(24f)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }

    private fun renderNoPermission() {
        body.addView(note(context.getString(R.string.agenda_no_permission)))
        val blocked = repo.blockedForever(context as? Activity)
        body.addView(TextView(context).apply {
            setText(if (blocked) R.string.agenda_open_app_info else R.string.agenda_allow)
            textSize = 16f * UiScale.factor; setTextColor(th.colors.accent); typeface = ThemeKit.typeface(context, th.type.body); gravity = Gravity.CENTER
            minHeight = sdpi(48f); setPaddingRelative(dpi(24f), 0, dpi(24f), 0)
            background = ripple(); isClickable = true
            setOnClickListener {
                val h = host ?: return@setOnClickListener
                if (repo.blockedForever(context as? Activity)) {
                    h.startFromHome(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)), null)
                } else h.requestCalendarPermission { render(repo.state.value) }
            }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dpi(12f); bottomMargin = dpi(12f) })
        openCal.visibility = View.GONE
    }

    private fun renderEvents(events: List<AgendaEvent>) {
        val now = System.currentTimeMillis()
        var day = Long.MIN_VALUE
        for (e in events) {
            val d = AgendaFormat.listDay(e, now)
            if (d != day) {
                day = d
                body.addView(TextView(context).apply {
                    tag = DAY_HEADER
                    text = AgendaFormat.dayLabel(context, d, now); textSize = 13f * UiScale.factor
                    setTextColor(th.colors.accent); typeface = ThemeKit.typeface(context, th.type.bold)
                    setPaddingRelative(dpi(24f), dpi(14f), dpi(24f), dpi(4f)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                    androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
                })
            }
            body.addView(eventRow(e, now))
        }
    }

    private fun eventRow(e: AgendaEvent, now: Long): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = sdpi(52f)
            setPaddingRelative(dpi(24f), sdpi(8f), dpi(24f), sdpi(8f))
            background = ripple(); isClickable = true
            setOnClickListener { v -> host?.let { h -> AgendaActions.openEvent(h, e, v) } }
        }
        row.addView(View(context).apply {
            background = ThemeKit.rounded(e.color, context.dp(th.shapes.smallDp)) // the calendar's own colour
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dpi(4f), -1).apply { marginEnd = dpi(14f) })
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun line(text: String, size: Float, color: Int, bold: Boolean = false, lines: Int = 1) = TextView(context).apply {
            this.text = text; textSize = size * UiScale.factor; setTextColor(color); maxLines = lines
            ellipsize = TextUtils.TruncateAt.END; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            typeface = ThemeKit.typeface(context, if (bold) th.type.bold else th.type.body)
        }
        val dim = th.colors.textSecondary
        col.addView(line(AgendaFormat.sheetTime(context, e, now), 13f, dim), LinearLayout.LayoutParams(-1, -2))
        col.addView(line(e.title.ifBlank { context.getString(R.string.agenda_untitled) }, 16f, th.colors.textPrimary, lines = 2), LinearLayout.LayoutParams(-1, -2))
        if (e.location.isNotEmpty()) col.addView(line(e.location, 13f, dim), LinearLayout.LayoutParams(-1, -2))
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    private fun ripple() = ThemeKit.ripple(th.colors.rippleSubtle)

    // ------------------------------------------------------------------ the card: capped height, swipe down to close

    private class Card(context: Context) : LinearLayout(context) {
        var maxHeightPx = Int.MAX_VALUE
        var onDismiss: () -> Unit = {}
        var scroll: ScrollView? = null
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downY = 0f
        private var downX = 0f
        private var dragging = false
        private var tracker: VelocityTracker? = null

        override fun onMeasure(w: Int, h: Int) {
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(maxHeightPx.coerceAtMost(MeasureSpec.getSize(h).takeIf { it > 0 } ?: maxHeightPx), MeasureSpec.AT_MOST))
        }

        private fun begin(e: MotionEvent) {
            downY = e.rawY; downX = e.rawX; dragging = false
            tracker?.recycle(); tracker = VelocityTracker.obtain().also { it.addMovement(e) }
        }

        private fun startDrag(e: MotionEvent): Boolean {
            val dy = e.rawY - downY
            // A list that is not at its top scrolls instead of dragging the sheet.
            if (!dragging && dy > slop && dy > abs(e.rawX - downX) && scroll?.canScrollVertically(-1) != true) dragging = true
            return dragging
        }

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(e)
                MotionEvent.ACTION_MOVE -> { tracker?.addMovement(e); if (startDrag(e)) return true }
            }
            return false
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) begin(e) else tracker?.addMovement(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (startDrag(e)) translationY = (e.rawY - downY).coerceAtLeast(0f)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    tracker?.recycle(); tracker = null
                    if (dragging && (translationY > height / 4f || vy > 1500f)) onDismiss()
                    else animate().translationY(0f).setDuration(150).start()
                    dragging = false
                }
            }
            return true
        }
    }

    companion object { const val LOAD_WAIT_MS = 400L; const val DAY_HEADER = "day-header" }
}

/** What the agenda (sheet and top area) needs from Home. */
interface AgendaHost {
    /** Starts an activity like a launch from Home (animation, "left the launcher" bookkeeping); false if nothing can handle it. */
    fun startFromHome(i: android.content.Intent, from: View?): Boolean
    /** Short non-blocking message. */
    fun message(res: Int)
    /** Asks for the calendar permission (the result comes back to the repository through permissionChanged). */
    fun requestCalendarPermission(onResult: (Boolean) -> Unit)
    /** Bottom inset (navigation bar) and the dot button's band, so the sheet's content stays clear of both. */
    fun bottomInset(): Int
    fun onSheetClosed()
}
