package dev.cleanroom.launcher.agenda

import android.content.Context
import android.graphics.Typeface
import android.text.BidiFormatter
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.StyleSpan
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.sdp
import dev.cleanroom.launcher.ui.sdpi

/**
 * Task 005 C2: the next few events under the clock, one line each ("time  title"), in the clock's white text with its shadow.
 * Each child is one row (the top area hides trailing rows that don't fit). A row is as wide as its text, so a tap beside it
 * reaches this list, which opens the sheet; a tap on a row opens that event.
 */
class AgendaTopList(context: Context) : LinearLayout(context) {
    var onEvent: (AgendaEvent, View) -> Unit = { _, _ -> }
    private var shown: List<AgendaEvent> = emptyList()

    private var th: Theme = ThemeManager.current

    init { orientation = VERTICAL }

    /** Task 007 B: the rows' text, shadow and fonts follow the theme (live). */
    fun applyTheme(t: Theme) { th = t; for (i in 0 until childCount) (getChildAt(i) as? TextView)?.let { style(it) } }

    private fun style(v: TextView) {
        v.setTextColor(th.colors.homeText)
        v.typeface = ThemeKit.typeface(context, th.type.body)
        v.setShadowLayer(sdp(6f), 0f, sdp(1f), th.colors.homeShadowClock)
    }

    /** Task 024 C3: the lines stand with the clock's; [own]: where the clock's own arrangement puts them. */
    fun side(align: dev.cleanroom.launcher.theme.ClockAlign, own: Int) {
        gravity = when (align) {
            dev.cleanroom.launcher.theme.ClockAlign.OWN -> own
            dev.cleanroom.launcher.theme.ClockAlign.LEFT -> android.view.Gravity.LEFT
            dev.cleanroom.launcher.theme.ClockAlign.CENTER -> android.view.Gravity.CENTER_HORIZONTAL
            dev.cleanroom.launcher.theme.ClockAlign.RIGHT -> android.view.Gravity.RIGHT
        }
        middle = gravity and android.view.Gravity.HORIZONTAL_GRAVITY_MASK == android.view.Gravity.CENTER_HORIZONTAL
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        atEnd = align == (if (rtl) dev.cleanroom.launcher.theme.ClockAlign.LEFT else dev.cleanroom.launcher.theme.ClockAlign.RIGHT)
        for (i in 0 until childCount) pad(getChildAt(i))
    }
    private var middle = false
    private var atEnd = false
    /** A little room to touch behind the text; none at the side it stands on, on both sides alike where it is centered. */
    private fun pad(v: android.view.View) {
        val x = sdpi(8f); val y = sdpi(4f)
        if (middle) v.setPaddingRelative(x / 2, y, x / 2, y) else if (atEnd) v.setPaddingRelative(x, y, 0, y) else v.setPaddingRelative(0, y, x, y)
    }

    /** Shows up to [MAX_ROWS] of [events]; returns whether anything is shown. */
    fun bind(events: List<AgendaEvent>): Boolean {
        removeAllViews()
        shown = events.take(MAX_ROWS)
        val now = System.currentTimeMillis()
        for (e in shown) {
            addView(dev.cleanroom.launcher.ui.HomeTextView(context).apply {
                text = rowText(e, now)
                textSize = 15f * UiScale.factor
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                style(this)
                pad(this)
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setOnClickListener { v -> onEvent(e, v) }
                contentDescription = null
            }, LayoutParams(-2, -2))
        }
        return childCount > 0
    }

    /** The minute changed, or the locale or the 12/24-hour setting: the rows' texts are made again (a day label such as "Tomorrow" moves on at midnight). */
    fun refreshLabels() {
        val now = System.currentTimeMillis()
        for (i in 0 until childCount.coerceAtMost(shown.size)) {
            val t = getChildAt(i) as? TextView ?: continue
            val s = rowText(shown[i], now)
            if (t.text.toString() != s.toString()) t.text = s
        }
    }

    private fun rowText(e: AgendaEvent, now: Long): CharSequence {
        val time = AgendaFormat.topTime(context, e, now)
        val sb = SpannableStringBuilder(time)
        sb.setSpan(StyleSpan(Typeface.BOLD), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) // the time part in bold
        sb.append("  ").append(BidiFormatter.getInstance().unicodeWrap(e.title.ifBlank { context.getString(dev.cleanroom.launcher.R.string.agenda_untitled) }))
        return sb
    }

    companion object { const val MAX_ROWS = 3 }
}
