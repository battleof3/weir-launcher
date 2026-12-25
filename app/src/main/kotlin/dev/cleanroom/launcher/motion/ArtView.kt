package dev.cleanroom.launcher.motion

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import dev.cleanroom.launcher.theme.Cover
import dev.cleanroom.launcher.theme.Rgba
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.WallpapersWarm
import kotlin.math.roundToInt

/**
 * Task 017 A3: the launcher's own drawing of the wallpaper, full screen and opaque, under everything Home shows. A frame only
 * moves the layers' pictures.
 */
@SuppressLint("ViewConstructor")
internal class ArtView(context: Context, val art: ArtRender.Art) : View(context) {
    private var pk = 0f
    private var fr = 0f
    private var r = 0f
    private var q = 0f
    /** The last shifts drawn, px: x, y per picture (debug helpers read them). */
    val shifts = FloatArray(2 * art.pictures.size)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val at = RectF()
    private val square = Path()
    private val copy = Path()
    private val turn = Matrix()

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    /** [pk]: k times P; [fr]: k times P held between 0 and 1 (the fringes); [r], [q]: the tilt, already scaled by its strength. */
    fun set(pk: Float, fr: Float, r: Float, q: Float) {
        var changed = false
        for ((i, p) in art.pictures.withIndex()) {
            val g = p.group
            val x = quarter(g.tiltX * r * art.scale)
            var y = quarter((g.amount * pk + g.tiltY * q) * art.scale)
            if (art.wallpaper.themeId == Themes.SKEUOMORPHIC_ID && g.amount != 0f) {
                // 016 D3's threads: whole pixels, and a full move never lands on the pattern's own spacing.
                val full = Amounts.linenPixels(g.amount * art.scale, WallpapersWarm.stepPixels(art.scale))
                y = (full * pk + g.tiltY * q * art.scale).roundToInt().toFloat()
            }
            if (x != shifts[2 * i] || y != shifts[2 * i + 1]) { shifts[2 * i] = x; shifts[2 * i + 1] = y; changed = true }
        }
        if (art.pane != null && ((fr - this.fr) * Amounts.FRINGE * art.scale).let { kotlin.math.abs(it) >= 0.25f || (fr == 0f && this.fr != 0f) }) changed = true
        if (art.pane != null && ((r - this.r) * Amounts.FRINGE_TILT * art.scale).let { kotlin.math.abs(it) >= 0.25f || (r == 0f && this.r != 0f) }) changed = true
        if (!changed) return
        this.pk = pk; this.fr = fr; this.r = r; this.q = q
        invalidate()
    }

    private fun quarter(v: Float) = (v * 4f).roundToInt() / 4f

    override fun onDraw(c: Canvas) {
        for ((i, p) in art.pictures.withIndex()) {
            at.set(p.at); at.offset(shifts[2 * i], shifts[2 * i + 1])
            paint.color = p.color
            c.drawBitmap(p.bitmap, null, at, paint)
        }
        val still = art.rest
        if (still != null && fr == 0f && r == 0f) { paint.color = still.color; c.drawBitmap(still.bitmap, null, still.at, paint) }
        else if (art.pane != null) fringes(c)
    }

    /** Glass's pane (016 D1): its two fringe copies, outside the square only; further apart with p and sideways with tilt. */
    private fun fringes(c: Canvas) {
        val s = art.pane!!
        val cover = Cover(art.width, art.height)
        val cx = s.x + s.side / 2f; val cy = s.y + s.side / 2f
        turn.setScale(cover.scale, cover.scale)
        turn.preRotate(s.degrees, cx, cy)
        turn.postTranslate(cover.offX, cover.offY)
        square.rewind()
        square.addRect(s.x, s.y, s.x + s.side, s.y + s.side, Path.Direction.CW)
        square.transform(turn)
        for (dir in intArrayOf(1, -1)) {
            copy.rewind()
            copy.addRect(s.x + 1f + 2f * dir, s.y + 1f + 2f * dir, s.x + s.side - 1f + 2f * dir, s.y + s.side - 1f + 2f * dir, Path.Direction.CW)
            copy.transform(turn)
            copy.offset(dir * Amounts.FRINGE_TILT * r * cover.scale, dir * Amounts.FRINGE * fr * cover.scale)
            copy.op(square, Path.Op.DIFFERENCE)
            paint.color = argb(if (dir > 0) s.fringe1 else s.fringe2)
            paint.isAntiAlias = true
            c.drawPath(copy, paint)
        }
    }

    private fun argb(c: Rgba) = Color.argb((c.a * 255f + 0.5f).toInt(), c.r.toInt(), c.g.toInt(), c.b.toInt()) // theme-ok: the wallpaper's own fringe color
}
