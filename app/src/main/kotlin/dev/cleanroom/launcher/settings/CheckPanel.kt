package dev.cleanroom.launcher.settings

import android.view.View
import android.widget.LinearLayout
import dev.cleanroom.launcher.R

/** One check mark of a merged row (task 025 A4). */
class Check(val id: String, val title: CharSequence, val note: CharSequence?, val on: Boolean, val words: List<CharSequence> = emptyList(),
    /** Why it has no effect now or can't be had: dimmed with that reason. */
    val why: CharSequence? = null,
    /** It is wanted, but its access is gone. */
    val attention: Boolean = false,
    /** What is asked below it when [set] says no: an explanation of the access; the second argument closes it. */
    val ask: ((PanelScope, () -> Unit) -> View)? = null,
    /** Takes the new state; false: access has to be given first. */
    val set: (Boolean) -> Boolean)

/** The check marks of a merged row. The section stays open while they are set, and follows what changes elsewhere (an access just given). */
class CheckPanel(private val p: PanelScope, private val checks: () -> List<Check>) : LinearLayout(p.activity) {
    private var asking: String? = null
    private var shown = ""

    init { orientation = VERTICAL; setPadding(0, 0, 0, (8 * resources.displayMetrics.density).toInt()); p.changed = { follow() }; fill() }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) { super.onWindowFocusChanged(hasWindowFocus); if (hasWindowFocus) follow() }

    /** What the rows are made of; a mark alone changes where it stands. */
    private fun sig(all: List<Check>) = all.joinToString { "${it.id}${it.why}${it.attention}" } + asking
    private fun follow() { if (asking != null && checks().any { it.id == asking && it.on }) asking = null; fill() }

    private fun fill() {
        val all = checks()
        if (sig(all) == shown) { // a row built again would lose the next quick tap: it has no place until it is laid out (QA r42 part A, F3)
            for (c in all) findViewWithTag<View>(c.id)?.let { (it as? android.view.ViewGroup)?.getChildAt(0) as? android.widget.CompoundButton }?.isChecked = c.on
            return
        }
        val focused = findFocus()?.let { f -> (0 until childCount).firstOrNull { getChildAt(it) === f }?.let { getChildAt(it).tag } }
        removeAllViews()
        shown = sig(all)
        for (c in all) {
            val note = if (c.attention) resources.getString(R.string.setting_access_missing) else c.why ?: c.note
            val row = p.views.optionRow(c.title, note, null, c.on, multi = true, on = c.why == null || c.attention, part = c.id) {
                val now = checks().firstOrNull { it.id == c.id } ?: c
                asking = if (now.set(!now.on)) null else c.id
                post { fill() }
            }
            row.tag = c.id
            addView(row, LayoutParams(-1, -2))
            if (focused == c.id) row.requestFocus()
            if (asking == c.id && c.ask != null) {
                val q = c.ask.invoke(p) { asking = null; fill() }
                addView(q, LayoutParams(-1, -2))
                q.postDelayed({ if (q.isAttachedToWindow) q.requestRectangleOnScreen(android.graphics.Rect(0, 0, q.width, q.height)) }, 60)
            }
        }
    }
}
