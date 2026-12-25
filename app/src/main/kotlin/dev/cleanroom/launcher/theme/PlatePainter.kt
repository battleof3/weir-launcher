package dev.cleanroom.launcher.theme

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Task 015: draws plates and notes from their descriptions (A4, B2, D1); no image files. Nothing here is mirrored in right-to-left. */
object PlatePainter {
    /** [s] of the width [w], centered at [cx], [cy]. */
    fun path(s: PlateShape, cx: Float, cy: Float, w: Float): Path {
        val p = Path(); val r = w / 2f
        fun rect(radius: Float) = p.addRoundRect(cx - r, cy - r, cx + r, cy + r, radius, radius, Path.Direction.CW)
        when (s) {
            PlateShape.CIRCLE -> p.addCircle(cx, cy, r, Path.Direction.CW)
            PlateShape.SHARP -> p.addRect(cx - r, cy - r, cx + r, cy + r, Path.Direction.CW)
            PlateShape.SQUARE -> rect(w * 3f / 36f)
            PlateShape.ROUNDED -> rect(w * 11f / 36f)
            PlateShape.SQUIRCLE -> { // |x|^4 + |y|^4 = 1
                for (i in 0 until 96) {
                    val a = 2 * Math.PI * i / 96
                    val x = cx + r * (sign(cos(a)) * abs(cos(a)).pow(0.5)).toFloat(); val y = cy + r * (sign(sin(a)) * abs(sin(a)).pow(0.5)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
            }
            PlateShape.HEXAGON -> {
                fun x(v: Float) = cx + (v - 0.5f) * w
                fun y(v: Float) = cy + (v - 0.5f) * w
                p.moveTo(x(0.25f), y(0.03f)); p.lineTo(x(0.75f), y(0.03f)); p.lineTo(x(1f), y(0.5f))
                p.lineTo(x(0.75f), y(0.97f)); p.lineTo(x(0.25f), y(0.97f)); p.lineTo(x(0f), y(0.5f)); p.close()
            }
            PlateShape.BEVELED -> rect(w * 9f / 36f)
            PlateShape.EARED -> p.addPath(WarmPainters.eared(cx - r, cy - r, w))
        }
        return p
    }

    /** How far a plate draws beyond its square, as a share of its side. */
    fun margin(p: IconPlate): Float = if (p.kind == PlateKind.TILE) WarmPainters.TILE_MARGIN else CoolPainters.margin(p)

    /** Every plate but the note, filling a square of [size] pixels. */
    fun draw(c: Canvas, p: IconPlate, size: Float) {
        when (p.kind) { // task 016 C
            PlateKind.LENS -> return CoolPainters.lensRing(c, p, size)
            PlateKind.ORB -> return CoolPainters.glossOrb(c, p, size)
            PlateKind.TILE -> return WarmPainters.beveledTile(c, p, size)
            PlateKind.CELL -> return WarmPainters.hexagonCell(c, p, size)
            PlateKind.EARED -> return WarmPainters.earedTile(c, p, size)
            else -> Unit
        }
        val m = size / 2f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val shape = path(p.shape, m, m, size)
        if (p.under > 0) { fill.color = Contrast.withAlpha(0, p.under); c.drawPath(shape, fill) }
        if (p.fillA != 0 || p.fillB != 0) {
            fill.color = p.fillA
            if (p.fillA != p.fillB) {
                val g = GradientLine(160f, 0f, 0f, size, size); val h = g.length / 2f
                fill.color = Contrast.OPAQUE_BLACK
                fill.shader = LinearGradient(m - g.dx * h, m - g.dy * h, m + g.dx * h, m + g.dy * h, p.fillA, p.fillB, Shader.TileMode.CLAMP)
            }
            c.drawPath(shape, fill)
        }
        edge(c, p.shape, m, m, size, p.edge, size * p.edgeUnits / 36f)
    }

    /** A line of [width] inside the outline. */
    private fun edge(c: Canvas, s: PlateShape, cx: Float, cy: Float, w: Float, color: Int, width: Float) {
        if (color ushr 24 == 0 || width <= 0f) return
        c.drawPath(path(s, cx, cy, w - width), Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = width; this.color = color })
    }

    /** The room a note's shadows and tilt need around it, as a share of its side. */
    const val NOTE_MARGIN = 0.30f

    /** One upright note with its shadows: [side] pixels wide, in the middle of a bitmap with [NOTE_MARGIN] around it. */
    fun note(look: NoteLook, color: Int, shape: PlateShape, side: Int): Bitmap {
        val margin = ceil(side * NOTE_MARGIN).toInt()
        val b = Bitmap.createBitmap(side + 2 * margin, side + 2 * margin, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); val m = b.width / 2f; val w = side.toFloat(); val u = w / 38f
        val soft = if (look.dark) 0x99000000.toInt() else 0x731A1A1A // 60% black; 45% of the light notes' line color
        val hard = if (look.dark) 0x66000000 else 0x291A1A1A
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // BlurMaskFilter takes a radius: its standard deviation is 0.57735 x radius + 0.5.
        paint.maskFilter = BlurMaskFilter(((4f * u - 0.5f) / 0.57735f).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        paint.color = soft; c.drawPath(path(shape, m, m + 6f * u, w - 8f * u), paint)
        paint.maskFilter = null
        paint.color = hard; c.drawPath(path(shape, m + u, m + 2f * u, w), paint)
        val body = path(shape, m, m, w)
        paint.color = color; c.drawPath(body, paint)
        // The fold: the part beyond a 45 degree line across the lower right.
        val at = Plates.foldAt(shape) * w * Plates.SQRT2 // x + y on that line, from the center
        val fold = Path().apply { moveTo(m + at - w, m + w); lineTo(m + w, m + at - w); lineTo(m + w, m + w); close() }
        fold.op(body, Path.Op.INTERSECT)
        paint.color = look.plain; c.drawPath(fold, paint)
        paint.color = Contrast.withAlpha(look.line, 0x38); c.drawPath(fold, paint)
        edge(c, shape, m, m, w, Contrast.withAlpha(look.line, 0x4D), u)
        return b
    }
}
