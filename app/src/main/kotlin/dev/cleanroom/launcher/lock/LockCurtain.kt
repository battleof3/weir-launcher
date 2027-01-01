package dev.cleanroom.launcher.lock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.view.View
import dev.cleanroom.launcher.lock.LockMath as M
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * Task 032 A: the black (and CRT's light) above everything in the window, at [t]. [content] is what CRT and Shrink squeeze: the launcher's own
 * views, drawn by the GPU at another size; the wallpaper below them stays until black covers it. Nothing is read from the screen.
 */
@SuppressLint("ViewConstructor")
class LockCurtain(c: Context, private val content: View, private val style: LockStyle, private val px: Float, private val py: Float) : View(c) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dp = c.resources.displayMetrics.density
    private val hole = RectF()
    private val all = RectF()
    private val path by lazy { Path() }
    private val order: IntArray? by lazy { if (style != LockStyle.TILES) null else IntArray(M.TILES_ACROSS * M.rows(width, height)) { it }.also { it.shuffle() } }

    private val layer = content.layerType

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; isFocusable = false
    }
    override fun hasOverlappingRendering() = false

    var t = 0f
        set(v) { field = v.coerceIn(0f, 1f); squeeze(); invalidate() }

    private fun squeeze() {
        if (t <= 0f) return
        // Drawn once and then only moved or covered, for as long as this lasts.
        if (content.layerType != LAYER_TYPE_HARDWARE) content.setLayerType(LAYER_TYPE_HARDWARE, null)
        val (x, y) = when {
            t >= 1f -> 1f to 1f // black lies over it
            style == LockStyle.CRT -> 1f to 1f - M.squeeze(t)
            style == LockStyle.CRT_SIDEWAYS -> 1f - M.squeeze(t) to 1f
            style == LockStyle.SHRINK -> M.shrink(t).let { it to it }
            else -> return
        }
        content.pivotX = content.width / 2f; content.pivotY = content.height / 2f
        content.scaleX = x; content.scaleY = y
    }

    fun letGo() { content.scaleX = 1f; content.scaleY = 1f; if (content.layerType != layer) content.setLayerType(layer, null) }

    private fun black(a: Float = 1f) { ink.color = Color.BLACK; ink.alpha = Math.round(255 * a) } // theme-ok: a screen that goes dark, in no theme's colors
    private fun white(a: Float) { ink.color = Color.WHITE; ink.alpha = Math.round(255 * a) } // theme-ok: as above

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        ink.style = Paint.Style.FILL
        if (t >= 1f) { c.drawColor(Color.BLACK); return } // theme-ok: as above
        if (t <= 0f) return
        val e = M.ease(t)
        when (style) {
            LockStyle.CRT -> crt(c, w, h)
            LockStyle.CRT_SIDEWAYS -> { c.save(); c.rotate(90f); c.translate(0f, -w); crt(c, h, w); c.restore() }
            LockStyle.FADE -> { black(e); c.drawRect(0f, 0f, w, h, ink) }
            LockStyle.SHRINK -> {
                val s = M.shrink(t); val x = ceil(w * (1 - s) / 2); val y = ceil(h * (1 - s) / 2) // whole pixels: no thread between two blacks
                black(); c.drawRect(0f, 0f, w, y, ink); c.drawRect(0f, h - y, w, h, ink); c.drawRect(0f, y, x, h - y, ink); c.drawRect(w - x, y, w, h - y, ink)
                black(M.darken(t)); c.drawRect(x, y, w - x, h - y, ink)
            }
            LockStyle.IRIS -> {
                val open = M.farthest(px, py, w, h) * (1 - e)
                hole.set(px - open, py - open, px + open, py + open)
                black()
                // A square of whole pixels around the opening; beside it there is only black, which costs the GPU nothing to work out.
                all.set(floor(hole.left), floor(hole.top), ceil(hole.right), ceil(hole.bottom))
                c.drawRect(0f, 0f, w, all.top, ink); c.drawRect(0f, all.bottom, w, h, ink)
                c.drawRect(0f, all.top, all.left, all.bottom, ink); c.drawRect(all.right, all.top, w, all.bottom, ink)
                if (Build.VERSION.SDK_INT >= 29) c.drawDoubleRoundRect(all, 0f, 0f, hole, open, open, ink)
                else { path.rewind(); path.fillType = Path.FillType.EVEN_ODD; path.addRect(all, Path.Direction.CW); path.addOval(hole, Path.Direction.CW); c.drawPath(path, ink) }
            }
            LockStyle.SHUTTER -> { black(); c.drawRect(0f, 0f, w, h / 2 * e, ink); c.drawRect(0f, h - h / 2 * e, w, h, ink) }
            LockStyle.TILES -> {
                val n = order ?: return; val s = w / M.TILES_ACROSS
                for (i in n.indices) {
                    val a = M.tile(t, n[i], n.size)
                    if (a <= 0f) continue
                    val x = i % M.TILES_ACROSS; val y = i / M.TILES_ACROSS
                    // On whole pixels: no thread of light between two black ones.
                    black(a); c.drawRect(Math.round(x * s).toFloat(), Math.round(y * s).toFloat(), Math.round((x + 1) * s).toFloat(), Math.round((y + 1) * s).toFloat(), ink)
                }
            }
            LockStyle.BLINDS -> { black(); for (i in 0 until M.BANDS) { val y = Math.round(h * i / M.BANDS).toFloat(); c.drawRect(0f, y, w, y + h / M.BANDS * e + 0.5f, ink) } }
            else -> Unit
        }
    }

    /** Drawn lying; the upright one is the same turned. */
    private fun crt(c: Canvas, w: Float, h: Float) {
        val thick = 4 * dp
        val band = max(thick, h * (1 - M.squeeze(t)))
        val y = ceil((h - band) / 2)
        black(); c.drawRect(0f, 0f, w, y, ink); c.drawRect(0f, h - y, w, h, ink)
        if (t < M.SQUEEZED) { white(M.white(t)); c.drawRect(0f, y, w, h - y, ink); return }
        black(); c.drawRect(0f, y, w, h - y, ink)
        val long = max(thick, w * M.line(t)); val x = (w - long) / 2; val light = M.light(t)
        val near = if (long >= w) 0f else 3 * dp
        white(0.16f * light); c.drawRoundRect(x - near, y - 3 * dp, x + long + near, y + thick + 3 * dp, 4 * dp, 4 * dp, ink) // theme-ok: light on a screen, in no theme's colors
        white(light); c.drawRoundRect(x, y, x + long, y + thick, 2 * dp, 2 * dp, ink) // theme-ok: as above
    }
}
