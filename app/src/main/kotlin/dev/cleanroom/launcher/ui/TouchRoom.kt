package dev.cleanroom.launcher.ui

import android.view.View
import kotlin.math.max
import kotlin.math.min

/** A rectangle in px, without the platform's class, so that the rules below can be tested by themselves. */
data class Box(val l: Int, val t: Int, val r: Int, val b: Int) {
    val w get() = r - l
    val h get() = b - t
    fun meets(o: Box) = l < o.r && o.l < r && t < o.b && o.t < b
}

/**
 * Task 025 M1: the area that takes a touch for something drawn small. It holds what is drawn and grows to the least size where there is room:
 * inside the bounds and never into a neighbor. It needn't be centered. Where the neighbors leave less, it takes all there is in that direction.
 */
object TouchRoom {
    fun grow(drawn: Box, bounds: Box, neighbors: List<Box>, least: Int): Box {
        val up = wider(taller(drawn, bounds, neighbors, least), bounds, neighbors, least)
        val across = taller(wider(drawn, bounds, neighbors, least), bounds, neighbors, least)
        fun score(b: Box) = min(b.w, least).toLong() * min(b.h, least)
        return if (score(across) > score(up)) across else up
    }

    private fun taller(d: Box, bounds: Box, all: List<Box>, least: Int): Box {
        if (d.h >= least) return d
        var from = min(bounds.t, d.t); var to = max(bounds.b, d.b)
        for (n in all) if (n.l < d.r && n.r > d.l) { // one that touches what is drawn already ends at its edge
            if (n.t + n.b < d.t + d.b) from = max(from, min(n.b, d.t)) else to = min(to, max(n.t, d.b))
        }
        val (a, b) = around(d.t, d.b, from, to, least)
        return d.copy(t = a, b = b)
    }

    private fun wider(d: Box, bounds: Box, all: List<Box>, least: Int): Box = turned(taller(turned(d), turned(bounds), all.map(::turned), least))
    private fun turned(b: Box) = Box(b.t, b.l, b.b, b.r)

    /** [a]..[b] grown to [least] evenly to both sides, and to one side where the other ends. */
    private fun around(a: Int, b: Int, from: Int, to: Int, least: Int): Pair<Int, Int> {
        val need = least - (b - a)
        val before = a - from; val after = to - b
        val up = min(before, max(need / 2, need - after))
        return a - up to b + min(after, need - up)
    }

    /** The letters of a clock text without the empty room above, below and beside them (px, in [v]). */
    fun letters(v: android.widget.TextView): Box {
        val all = Box(0, 0, v.width, v.height)
        val l = v.layout ?: return all
        val r = android.graphics.Rect(); var box: Box? = null
        for (i in 0 until l.lineCount) {
            val s = l.text.subSequence(l.getLineStart(i), l.getLineVisibleEnd(i)).toString()
            if (s.isBlank()) continue
            v.paint.getTextBounds(s, 0, s.length, r)
            val base = v.totalPaddingTop + l.getLineBaseline(i)
            val x = Box(v.totalPaddingLeft + l.getLineLeft(i).toInt(), base + r.top, v.totalPaddingLeft + l.getLineRight(i).toInt() + 1, base + r.bottom)
            box = box?.let { Box(min(it.l, x.l), min(it.t, x.t), max(it.r, x.r), max(it.b, x.b)) } ?: x
        }
        return box ?: all
    }

    /** Where [v] ([part] of it) is drawn in [root], with the scales and shifts on the way; null: it isn't inside. */
    fun of(v: View, root: View, part: Box = Box(0, 0, v.width, v.height)): Box? {
        var l = part.l.toFloat(); var t = part.t.toFloat(); var r = part.r.toFloat(); var b = part.b.toFloat()
        var x = v
        while (x !== root) {
            val m = x.matrix
            if (!m.isIdentity) { val q = android.graphics.RectF(l, t, r, b); m.mapRect(q); l = q.left; t = q.top; r = q.right; b = q.bottom }
            val p = x.parent as? View ?: return null
            val dx = (x.left - p.scrollX).toFloat(); val dy = (x.top - p.scrollY).toFloat()
            l += dx; r += dx; t += dy; b += dy
            x = p
        }
        return Box(Math.floor(l.toDouble()).toInt(), Math.floor(t.toDouble()).toInt(), Math.ceil(r.toDouble()).toInt(), Math.ceil(b.toDouble()).toInt())
    }
}

/**
 * A view that only takes the touches for something small ([TouchRoom]). [beside]: another such target at its side. The border between the two is
 * sharp (029 A3): a touch that goes down in one of them and ends in the other does nothing, though the platform would let it reach a little out.
 */
open class TouchTarget(context: android.content.Context) : View(context) {
    var beside: View? = null

    @android.annotation.SuppressLint("ClickableViewAccessibility") // the click itself stays the platform's
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        val o = beside
        if (e.actionMasked == android.view.MotionEvent.ACTION_UP && o != null && o.visibility == VISIBLE) {
            val x = left + e.x; val y = top + e.y
            if (x >= o.left && x < o.right && y >= o.top && y < o.bottom) e.action = android.view.MotionEvent.ACTION_CANCEL
        }
        return super.onTouchEvent(e)
    }
}
