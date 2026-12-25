package dev.cleanroom.launcher.companion

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import kotlin.math.sqrt

/**
 * Task 018: the companion itself, a square view around its center that is only moved. It draws again when its picture, its
 * size or a part's place changes.
 */
internal class CompanionView(context: Context) : View(context) {
    var pictures: Pictures? = null
        set(v) { field = v; requestLayout(); invalidate() }

    /** How it is drawn now; [changed] after setting. */
    var picture = 0
    var size = 1f
    var angle = 0f
    var mirrored = false
    var scaleX1 = 1f
    var scaleY1 = 1f
    /** The direction, in degrees, along which it is stretched (the bubble in motion). */
    var along = 0f
    var stretch = 1f
    var rays = 1f
    var tail = 0f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var last = 0

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; isFocusable = false }

    /** Draws again only if something it shows differs from what it drew last. */
    fun changed() {
        var h = picture
        for (v in floatArrayOf(size, angle, scaleX1, scaleY1, stretch, along, rays, tail)) h = h * 31 + Math.round(v * 200f)
        h = h * 31 + if (mirrored) 1 else 0
        if (h != last) { last = h; invalidate() }
    }

    override fun onMeasure(w: Int, h: Int) { val s = pictures?.size ?: 0; setMeasuredDimension(s, s) }

    override fun onDraw(c: Canvas) {
        val p = pictures ?: return
        val mid = p.size / 2f
        c.translate(width / 2f, height / 2f)
        if (stretch != 1f) { c.rotate(along); c.scale(stretch, 1f / sqrt(stretch)); c.rotate(-along) }
        c.scale(size * scaleX1, size * scaleY1)
        c.rotate(angle)
        if (mirrored) c.scale(-1f, 1f)
        val unit = p.framePx / p.kind.units
        when (p.kind) {
            CompanionKind.SUN -> {
                c.drawBitmap(p.get(0, 0), -mid, -mid, paint)
                c.save(); c.scale(rays, rays); c.drawBitmap(p.get(1, 0), -mid, -mid, paint); c.restore()
            }
            CompanionKind.KITE -> {
                c.drawBitmap(p.get(0, 0), -mid, -mid, paint)
                // The tail swings about the sail's lower corner (24, 37).
                c.rotate(tail, 0f, 13f * unit); c.drawBitmap(p.get(1, 0), -mid, -mid, paint)
            }
            else -> c.drawBitmap(p.get(0, picture), -mid, -mid, paint)
        }
    }
}
