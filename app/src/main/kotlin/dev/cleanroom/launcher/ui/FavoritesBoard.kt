package dev.cleanroom.launcher.ui

import android.graphics.Canvas
import android.graphics.RectF
import dev.cleanroom.launcher.theme.LeatherLook
import dev.cleanroom.launcher.theme.WarmPainters
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** What the board has to stay clear of, in the favorites list's own coordinates: the dot button's face and the screen's lower edge. */
class BoardLimits {
    var buttonX = 0f
    var buttonY = 0f
    /** 0: no button. */
    var buttonR = 0f
    var bottom = Float.MAX_VALUE
    /** The lower end of a card shown above the favorites. */
    var top = 0f
    /** The lower end of the media controls, which nothing of the panel may reach; 0 without them. */
    var clear = 0f
}

/**
 * Task 016 B3: the one leather panel behind all favorites, drawn by their list behind its rows. It changes no row's place: its
 * padding reaches out from where the rows are, and gets smaller where there is no room. As tall as the rows; while they scroll
 * it stays at the list's own space and they are cut off at the stitch line. No rows, no panel.
 */
class FavoritesBoard(private val look: LeatherLook, private val density: Float, private val limits: (BoardLimits) -> Unit) {
    private val painter = WarmPainters.Leather(look, density)
    private val room = BoardLimits()
    /** Where the panel is, after [measure]; empty without rows. */
    val panel = RectF()
    var scrolling = false
        private set
    /** [BoardLimits.clear] as of the last [measure]. */
    val clear get() = room.clear
    private var seen = 0L
    private val pad = look.paddingDp * density

    /** Places the panel for [list] as it is now; returns whether anything it draws has moved since the last call. */
    fun measure(list: RowRecyclerView): Boolean {
        var top = Float.MAX_VALUE; var bottom = -Float.MAX_VALUE; var mark = 17L
        var row: AppRowView? = null
        for (i in 0 until list.childCount) {
            val v = list.getChildAt(i) as? AppRowView ?: continue
            row = v
            top = min(top, v.y); bottom = max(bottom, v.y + v.height)
            mark = mark * 31 + java.lang.Float.floatToIntBits(v.y) * 8191L + v.height
        }
        val first = row
        if (first == null || (list.adapter?.itemCount ?: 0) == 0) {
            val had = !panel.isEmpty; panel.setEmpty(); scrolling = false; return had
        }
        scrolling = list.canScrollVertically(-1) || list.canScrollVertically(1)
        if (scrolling) { top = list.paddingTop.toFloat(); bottom = (list.height - list.paddingBottom).toFloat() }
        limits(room)
        val edge = EDGE * density
        val rtl = first.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        // From the icons' line outward on the start side; to the rows' end on the other, where their text ends a padding short of it.
        // An icon's plate is a little wider than the icon: the padding counts from the plate.
        val out = pad + PLATE * density
        val left = if (rtl) max(first.left.toFloat(), edge) else max(first.left + first.iconInset - out, edge)
        val right = if (rtl) min(first.right - first.iconInset + out, list.width - edge) else min(first.right.toFloat(), list.width - edge)
        val above = max(top - pad, min(top, room.top + MIN_PAD * density))
        val below = lowestBottom(left, right, bottom)
        mark = mark * 31 + java.lang.Float.floatToIntBits(left) * 7L + java.lang.Float.floatToIntBits(right) * 13L +
            java.lang.Float.floatToIntBits(above) * 19L + java.lang.Float.floatToIntBits(below) * 23L + if (scrolling) 1 else 0
        panel.set(Math.round(left).toFloat(), Math.round(above).toFloat(), Math.round(right).toFloat(), Math.round(below).toFloat())
        val moved = mark != seen
        seen = mark
        return moved
    }

    /** The padding below, made smaller until the panel's rounded corners stay clear of the button and the screen's edge. */
    private fun lowestBottom(left: Float, right: Float, rows: Float): Float {
        var b = min(rows + pad, room.bottom)
        val radius = look.radiusDp * density
        val clear = room.buttonR + CLEAR * density
        while (b > rows + MIN_PAD * density && room.buttonR > 0f) {
            // Distance from the button's middle to the rounded rectangle's lower part.
            val dx = room.buttonX - room.buttonX.coerceIn(left + radius, right - radius)
            val dy = room.buttonY - min(room.buttonY, b - radius)
            if (sqrt(dx * dx + dy * dy) - radius >= clear) break
            b -= 1f
        }
        return max(b, rows + MIN_PAD * density)
    }

    /** The panel and the grooves, under the rows of [list]. */
    fun draw(c: Canvas, list: RowRecyclerView) {
        measure(list)
        if (panel.isEmpty) return
        // 017 A: the leather, its stitching and grooves move together; the rows' places don't.
        val moved = c.save()
        c.translate(Fx.panelX, Fx.panelY)
        painter.draw(c, panel, room.clear)
        val count = list.adapter?.itemCount ?: 0
        val from = panel.left + pad + GROOVE_SHORT * density; val to = panel.right - pad - GROOVE_SHORT * density
        val cut = WarmPainters.Stitch.INSET * density
        for (i in 0 until list.childCount) {
            val v = list.getChildAt(i)
            val at = list.getChildAdapterPosition(v)
            if (at < 0 || at >= count - 1) continue
            val y = v.y + v.height
            if (y > panel.top + cut && y < panel.bottom - cut) painter.groove(c, from, to, y)
        }
        c.restoreToCount(moved)
    }

    /** Cuts the rows at the stitch line while they scroll. */
    fun clip(c: Canvas, list: RowRecyclerView) {
        val cut = WarmPainters.Stitch.INSET * density
        c.clipRect(0f, panel.top + cut, list.width.toFloat(), panel.bottom - cut)
    }

    private companion object {
        /** Units kept to the screen's sides, between the button and the panel, and the least padding below. */
        const val EDGE = 8f
        const val PLATE = 2f
        const val CLEAR = 2f
        const val MIN_PAD = 2f
        const val GROOVE_SHORT = 4f
    }
}
