package dev.cleanroom.launcher.ui

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import dev.cleanroom.launcher.ui.clock.AnalogFace
import kotlin.math.max
import kotlin.math.min

/**
 * Task 020 B2: the top area's content and the favorites as one block, as a pure function (unit-tested). All values are px measured from
 * the top of the full screen.
 */
object BlockPlacement {
    /** Where the content's first drawn line is, and the first row without content, as shares of the screen's height. */
    const val CONTENT_AT = 0.2f
    const val ROWS_AT = 0.3f
    /** dp at the default step, from the content's last drawn line to the first icon; and the least to a theme's panel above that icon. */
    const val GAP = 24f
    const val PANEL_GAP = 16f

    class Place(val inkTop: Int, val firstRow: Int)

    /**
     * [ink]: the content's height as drawn, 0 for none. [rowsAfter]: from its last drawn line to the first row's top. [rows]: the height
     * of all favorites as plain rows, which end at [bottomLine] or above it if the block can start higher for it, up to [least].
     */
    fun place(screenH: Int, ink: Int, rowsAfter: Int, rows: Int, bottomLine: Int, least: Int): Place {
        val at = (screenH * if (ink > 0) CONTENT_AT else ROWS_AT).toInt()
        val below = if (ink > 0) ink + rowsAfter else 0
        val over = at + below + rows - bottomLine
        val top = if (over > 0) max(min(at, least), at - over) else at
        return Place(top, top + below)
    }

    /** From the content's last drawn line to the first row's top; [panelTop]: where a panel begins from that row's top, null without one. */
    fun rowsAfter(gap: Int, iconTop: Int, panelGap: Int, panelTop: Int?): Int = max(gap - iconTop, if (panelTop == null) Int.MIN_VALUE else panelGap - panelTop)
}

/**
 * What is really drawn of a column of views: letters stand below their line's top and beside their view's edge, by more the larger they
 * are. Shadows don't count.
 */
object Ink {
    private val r = Rect()

    /** The first and the last line drawn in [root], which has been laid out, in its own coordinates; [out] gets top and bottom. */
    fun vertical(root: ViewGroup, out: IntArray) {
        out[0] = Int.MAX_VALUE; out[1] = 0
        walk(root, 0f, 1f, out)
        if (out[0] == Int.MAX_VALUE) out[0] = 0
    }

    private fun walk(v: View, y: Float, k: Float, out: IntArray) {
        if (v.visibility != View.VISIBLE || v.height == 0 || v.width == 0) return
        fun add(a: Float, b: Float) { out[0] = min(out[0], Math.floor(a.toDouble()).toInt()); out[1] = max(out[1], Math.ceil(b.toDouble()).toInt()) }
        when {
            v is TextView -> {
                val l = v.layout ?: return
                for (i in 0 until l.lineCount) {
                    val s = l.text.subSequence(l.getLineStart(i), l.getLineVisibleEnd(i)).toString()
                    if (s.isBlank()) continue
                    v.paint.getTextBounds(s, 0, s.length, r)
                    val base = v.totalPaddingTop + l.getLineBaseline(i)
                    add(y + k * (base + r.top), y + k * (base + r.bottom))
                }
            }
            v is AnalogFace -> add(y + AnalogFace.inset(v), y + v.height - AnalogFace.inset(v))
            v is ViewGroup && v.background == null -> for (i in 0 until v.childCount) v.getChildAt(i).let { walk(it, y + k * it.top, k * it.scaleY, out) }
            else -> add(y, y + k * v.height)
        }
    }

    /** Every line and picture [root] draws once it has been laid out, as left, right and bottom, moved by [dx], one after the other. */
    fun boxes(root: ViewGroup, dx: Int): IntArray = ArrayList<Int>().also { boxes(root, dx.toFloat(), 0f, 1f, it) }.toIntArray()

    private fun boxes(v: View, x: Float, y: Float, k: Float, out: ArrayList<Int>) {
        if (v.visibility != View.VISIBLE || v.height == 0 || v.width == 0) return
        fun add(l: Float, r: Float, b: Float) { out.add(l.toInt()); out.add(Math.ceil(r.toDouble()).toInt()); out.add(Math.ceil(b.toDouble()).toInt()) }
        when {
            v is TextView && v.background == null -> {
                val l = v.layout ?: return
                for (i in 0 until l.lineCount) if (l.getLineWidth(i) > 0f)
                    add(x + k * (v.totalPaddingLeft + l.getLineLeft(i)), x + k * (v.totalPaddingLeft + l.getLineRight(i)), y + k * (v.totalPaddingTop + l.getLineBaseline(i) + v.paint.fontMetrics.descent))
            }
            v is ViewGroup && v.background == null -> for (i in 0 until v.childCount) v.getChildAt(i).let { boxes(it, x + k * it.left, y + k * it.top, k * it.scaleX, out) }
            else -> add(x, x + k * v.width, y + k * v.height)
        }
    }

    /** The lowest edge in [boxes] of what lies between [x0] and [x1]; 0 for nothing there. */
    fun bottomBetween(boxes: IntArray, x0: Float, x1: Float): Int {
        var b = 0
        for (i in boxes.indices step 3) if (boxes[i] < x1 && boxes[i + 1] > x0) b = max(b, boxes[i + 2])
        return b
    }

    /** Moves the texts that begin at [root]'s start edge so that their first letter is drawn there; [on] false: puts them back. */
    fun flush(root: ViewGroup, on: Boolean) = flush(root, root, 0f, 1f, on)

    /** The paint of the letter at [at]: a day period is smaller than the digits beside it. */
    private fun sized(v: TextView, text: CharSequence, at: Int): android.text.TextPaint {
        val spans = (text as? android.text.Spanned)?.getSpans(at, at + 1, android.text.style.MetricAffectingSpan::class.java)
        if (spans.isNullOrEmpty()) return v.paint
        return android.text.TextPaint(v.paint).also { p -> for (s in spans) s.updateMeasureState(p) }
    }

    private fun flush(v: View, root: ViewGroup, x: Float, k: Float, on: Boolean) {
        val rtl = root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        when (v) {
            is TextView -> {
                var shift = 0f
                val l = v.layout
                if (on && l != null) {
                    var least = Float.MAX_VALUE
                    for (i in 0 until l.lineCount) {
                        val a = l.getLineStart(i); val b = l.getLineVisibleEnd(i)
                        if (b <= a) continue
                        val at = x + k * (v.totalPaddingLeft + if (rtl) l.getLineRight(i) else l.getLineLeft(i))
                        if (kotlin.math.abs(if (rtl) root.width - at else at) > 3f) { least = 0f; continue } // it begins somewhere else
                        val c = l.text.subSequence(if (rtl) b - 1 else a, if (rtl) b else a + 1).toString()
                        val p = sized(v, l.text, if (rtl) b - 1 else a)
                        p.getTextBounds(c, 0, 1, r)
                        least = min(least, if (rtl) p.measureText(c) - r.right else r.left.toFloat())
                    }
                    if (least != Float.MAX_VALUE) shift = if (rtl) k * least else -k * least
                }
                if (v.translationX != shift) v.translationX = shift
            }
            is dev.cleanroom.launcher.weather.WeatherBadge -> {
                val at = if (rtl) root.width - (x + k * v.width) else x
                val by = if (on && v.visibility == View.VISIBLE && kotlin.math.abs(at) <= 3f) k * v.symbolMargin(rtl) else 0f
                val shift = if (rtl) by else -by
                if (v.translationX != shift) v.translationX = shift
            }
            is AnalogFace -> v.translationX = if (!on) 0f else if (rtl) AnalogFace.inset(v) else -AnalogFace.inset(v)
            is ViewGroup -> for (i in 0 until v.childCount) v.getChildAt(i).let { flush(it, root, x + k * it.left, k * it.scaleX, on) }
        }
    }
}
