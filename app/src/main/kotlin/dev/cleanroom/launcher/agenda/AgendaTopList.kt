package dev.cleanroom.launcher.agenda

import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import dev.cleanroom.launcher.ui.sdp
import dev.cleanroom.launcher.ui.sdpi

/**
 * Task 005 C2: the next few events under the clock. Each child is one row (the top area hides trailing rows that don't fit,
 * so rows must be direct children of equal role). Groundwork version (lead); the agenda worker owns this file.
 */
class AgendaTopList(context: Context) : LinearLayout(context) {
    var onEvent: (AgendaEvent, View) -> Unit = { _, _ -> }

    init { orientation = VERTICAL }

    /** Shows up to [MAX_ROWS] of [events]; returns whether anything is shown. */
    fun bind(events: List<AgendaEvent>): Boolean {
        removeAllViews()
        for (e in events.take(MAX_ROWS)) {
            addView(TextView(context).apply {
                text = e.title
                setTextColor(Color.WHITE); textSize = 15f * dev.cleanroom.launcher.ui.UiScale.factor
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setShadowLayer(sdp(6f), 0f, sdp(1f), 0xE6000000.toInt())
                setPaddingRelative(0, sdpi(3f), 0, sdpi(3f))
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setOnClickListener { v -> onEvent(e, v) }
            }, LayoutParams(-1, -2))
        }
        return childCount > 0
    }

    companion object { const val MAX_ROWS = 3 }
}
