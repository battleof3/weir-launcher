package dev.cleanroom.launcher.companion

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import dev.cleanroom.launcher.theme.CompanionInk
import kotlin.math.cos
import kotlin.math.sin

/**
 * Task 018 E: draws shapes in the frame's units. With [edgeWidth] > 0 every shape is first drawn once more, that much wider, in
 * the edge's color, so that a 1 dp edge goes around the whole silhouette.
 */
internal class Pen(private val canvas: Canvas, private val edge: Int, private val edgeWidth: Float) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    var edging = false

    /** Filled, and outlined when [stroke] != 0. */
    fun shape(p: Path, fill: Int, stroke: Int = 0, width: Float = 0f) {
        if (edging) {
            paint.style = Paint.Style.FILL_AND_STROKE; paint.color = edge; paint.strokeWidth = (if (stroke != 0) width else 0f) + 2 * edgeWidth
            canvas.drawPath(p, paint); return
        }
        if (fill != 0) { paint.style = Paint.Style.FILL; paint.color = fill; canvas.drawPath(p, paint) }
        if (stroke != 0) line(p, stroke, width)
    }

    fun line(p: Path, color: Int, width: Float, dash: Float = 0f) {
        paint.style = Paint.Style.STROKE
        paint.color = if (edging) edge else color
        paint.strokeWidth = width + if (edging) 2 * edgeWidth else 0f
        if (dash > 0f) paint.pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
        canvas.drawPath(p, paint)
        paint.pathEffect = null
    }

    /** A detail inside a shape: not part of the silhouette. */
    fun inner(p: Path, fill: Int, stroke: Int = 0, width: Float = 0f) { if (!edging) shape(p, fill, stroke, width) }
    fun innerLine(p: Path, color: Int, width: Float) { if (!edging) line(p, color, width) }
    fun clipped(clip: Path, draw: () -> Unit) {
        if (edging) return
        canvas.save(); canvas.clipPath(clip); draw(); canvas.restore()
    }
}

internal fun oval(cx: Float, cy: Float, w: Float, h: Float, degrees: Float = 0f): Path {
    val p = Path().apply { addOval(RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), Path.Direction.CW) }
    if (degrees != 0f) p.transform(Matrix().apply { setRotate(degrees, cx, cy) })
    return p
}
internal fun circle(cx: Float, cy: Float, r: Float) = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
internal fun seg(x0: Float, y0: Float, x1: Float, y1: Float) = Path().apply { moveTo(x0, y0); lineTo(x1, y1) }
internal fun poly(vararg xy: Float) = Path().apply { moveTo(xy[0], xy[1]); for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1]); close() }

/**
 * The drawings of E2 (the cat's are in [CatArt]), for a strip on the right edge. A picture is made of one or two parts so that
 * F's movements can move one part against the other: the bee's wings (picture 0 up, 1 down), the sun's disc (part 0) and rays
 * (part 1), the kite's sail (part 0) and tail (part 1).
 */
internal object Art {
    fun parts(k: CompanionKind) = if (k == CompanionKind.SUN || k == CompanionKind.KITE) 2 else 1

    /** The outline of the drawing's extent in frame units (x,y pairs): its drawn bounds under any turn follow from these. */
    fun hull(k: CompanionKind): FloatArray = when (k) {
        CompanionKind.BEE -> floatArrayOf(6f, 14f, 10f, 10f, 27f, 6f, 36f, 14f, 39f, 27f, 34f, 35f, 24f, 38f, 13f, 34f, 10f, 28f)
        CompanionKind.PENCIL -> floatArrayOf(9f, 39f, 11.5f, 28f, 34.5f, 5.5f, 42.5f, 13.5f, 20f, 36.5f)
        CompanionKind.BUBBLE -> floatArrayOf(8f, 24f, 13f, 13f, 24f, 8f, 35f, 13f, 40f, 24f, 44f, 40f, 40f, 44f, 24f, 40f, 5f, 41f)
        CompanionKind.NEEDLE -> floatArrayOf(39f, 6.5f, 41f, 18f, 37f, 30f, 6f, 45f, 5f, 42f, 13f, 34f, 33f, 9f)
        CompanionKind.PAW -> floatArrayOf(7f, 20f, 16f, 10f, 24f, 9f, 32f, 10f, 41f, 20f, 33f, 37f, 24f, 39f, 15f, 37f)
        CompanionKind.SUN -> floatArrayOf(5f, 24f, 10.5f, 10.5f, 24f, 5f, 37.5f, 10.5f, 43f, 24f, 37.5f, 37.5f, 24f, 43f, 10.5f, 37.5f)
        CompanionKind.CAT -> floatArrayOf(7f, 2f, 23f, 2f, 31f, 21f, 30f, 30f, 7f, 30f)
        CompanionKind.MOON -> floatArrayOf(6f, 25f, 11f, 13f, 23f, 8f, 26f, 9f, 40f, 27f, 36f, 36f, 23f, 42f, 11f, 37f)
        CompanionKind.KITE -> floatArrayOf(12f, 19f, 24f, 4f, 36f, 19f, 27f, 34f, 26f, 46f, 18f, 46f, 21f, 34f)
        CompanionKind.SPARK -> floatArrayOf(10f, 23f, 23f, 10f, 25f, 10f, 38f, 23f, 38f, 25f, 25f, 38f, 23f, 38f, 10f, 25f)
    }

    fun draw(pen: Pen, k: CompanionKind, i: CompanionInk, part: Int, picture: Int) {
        when (k) {
            CompanionKind.BEE -> bee(pen, i, picture)
            CompanionKind.PENCIL -> pencil(pen, i)
            CompanionKind.BUBBLE -> bubble(pen, i)
            CompanionKind.NEEDLE -> needle(pen, i, picture == 0)
            CompanionKind.PAW -> paw(pen, i)
            CompanionKind.SUN -> sun(pen, i, part)
            CompanionKind.MOON -> moon(pen, i)
            CompanionKind.KITE -> kite(pen, i, part)
            CompanionKind.SPARK -> spark(pen, i)
            CompanionKind.CAT -> CatArt.draw(pen, i, CatPose.SIT, 0)
        }
    }

    private fun bee(pen: Pen, i: CompanionInk, picture: Int) {
        val rim = if (i.outlined) i.line else 0
        val up = if (picture == 0) 0f else 1f
        pen.shape(oval(14f + 1f * up, 17f + 2f * up, 16f, 10f - 2.5f * up, -25f + 13f * up), i.extra, rim, 1.5f)
        pen.shape(oval(27f, 13f + 3f * up, 16f, 10f - 2.5f * up, 20f - 8f * up), i.extra, rim, 1.5f)
        val body = oval(24f, 28f, 26f, 18f)
        pen.shape(body, i.main)
        pen.clipped(body) { for (x in floatArrayOf(18.5f, 24.5f, 30.5f)) pen.innerLine(seg(x + 1.8f, 17f, x - 1.8f, 39f), i.detail, 3f) }
        if (rim != 0) pen.shape(body, 0, rim, 1.5f)
        pen.shape(circle(37f, 27f, 1.6f), i.detail)
    }

    private fun pencil(pen: Pen, i: CompanionInk) {
        val body = poly(10f, 38f, 12.8f, 28.1f, 34.5f, 6.5f, 41.5f, 13.5f, 19.9f, 35.2f)
        pen.shape(body, i.main, i.line, 2f)
        pen.innerLine(seg(12.8f, 28.1f, 19.9f, 35.2f), i.detail, 1.2f)
        pen.innerLine(seg(27f, 14f, 34f, 21f), i.detail, 1.4f)
        pen.inner(poly(10f, 38f, 11.1f, 34.1f, 13.9f, 36.9f), i.detail, i.line, 0.9f)
    }

    private fun bubble(pen: Pen, i: CompanionInk) {
        pen.shape(circle(24f, 24f, 15f), i.extra, i.line, 1.8f)
        pen.innerLine(Path().apply { addArc(RectF(12.8f, 12.8f, 35.2f, 35.2f), 190f, 75f) }, i.line, 2.5f)
        pen.shape(circle(40f, 40f, 3.5f), 0, i.line, 1.4f)
        pen.shape(circle(7f, 41f, 2f), 0, i.line, 1.2f)
    }

    private fun needle(pen: Pen, i: CompanionInk, thread: Boolean) {
        // The thread first: it leaves the eye and winds in two soft curves to the lower left corner.
        if (thread) pen.line(Path().apply { moveTo(36f, 10.5f); cubicTo(45f, 17f, 42f, 30f, 33f, 32f); cubicTo(22f, 34f, 22f, 46f, 6f, 43.5f) }, i.extra, 2f, dash = 4f)
        // A tapered needle: 3 units at the eye's end, a point at the other.
        pen.shape(Path().apply { moveTo(14f, 36f); lineTo(34.7f, 9.3f); cubicTo(37f, 6f, 41f, 8.6f, 38.3f, 10.9f); close() }, i.main)
        pen.inner(oval(36f, 10.5f, 4.4f, 1.3f, -49f), i.detail)
    }

    private fun paw(pen: Pen, i: CompanionInk) {
        pen.shape(oval(24f, 31f, 18f, 15f), i.main)
        pen.shape(oval(11f, 21f, 7f, 10f, -28f), i.main)
        pen.shape(oval(19.5f, 14f, 7f, 10f, -9f), i.main)
        pen.shape(oval(28.5f, 14f, 7f, 10f, 9f), i.main)
        pen.shape(oval(37f, 21f, 7f, 10f, 28f), i.main)
        pen.inner(circle(21f, 32f, 1.7f), i.detail)
        pen.inner(circle(27.5f, 29.5f, 1.3f), i.detail)
    }

    private fun sun(pen: Pen, i: CompanionInk, part: Int) {
        if (part == 0) { pen.shape(circle(24f, 24f, 8f), i.main); return }
        for (n in 0 until 8) {
            val a = Math.PI / 4 * n
            val x = cos(a).toFloat(); val y = sin(a).toFloat()
            // From 4 units outside the disc, 7 long; the round ends take 1 unit at each end.
            pen.line(seg(24f + 13f * x, 24f + 13f * y, 24f + 18f * x, 24f + 18f * y), i.main, 2f)
        }
    }

    private fun moon(pen: Pen, i: CompanionInk) {
        val p = circle(23f, 25f, 17f)
        p.op(circle(30.5f, 18.5f, 15f), Path.Op.DIFFERENCE)
        pen.shape(p, i.main)
    }

    private fun kite(pen: Pen, i: CompanionInk, part: Int) {
        if (part == 0) {
            pen.shape(poly(24f, 5f, 35f, 19f, 24f, 37f, 13f, 19f), i.main, i.line, 1.8f)
            pen.innerLine(seg(24f, 5f, 24f, 37f), i.line, 1.4f)
            pen.innerLine(seg(13f, 19f, 35f, 19f), i.line, 1.4f)
        } else pen.line(Path().apply { moveTo(24f, 37f); quadTo(29f, 39.5f, 24f, 41.5f); quadTo(19f, 43.5f, 23f, 45.5f) }, i.line, 1.6f)
    }

    private fun spark(pen: Pen, i: CompanionInk) {
        pen.shape(circle(24f, 24f, 4f), i.main)
        // 6 units long from 8 units off the center, round ends included.
        for ((x, y) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f))
            pen.line(seg(24f + 9f * x, 24f + 9f * y, 24f + 13f * x, 24f + 13f * y), i.main, 2f)
    }
}

/**
 * The pictures of one companion in one set of colors, painted when first needed into bitmaps of the frame's full size plus a
 * margin for edge and shadow. The last few are kept: a walking cat alternates two.
 */
internal class Pictures(val kind: CompanionKind, val ink: CompanionInk, private val density: Float, val framePx: Float) {
    val pad = Math.ceil(8.0 * density).toInt()
    val size = Math.ceil(framePx.toDouble()).toInt() + 2 * pad
    private val keys = IntArray(KEPT) { -1 }
    private val used = LongArray(KEPT)
    private val kept = arrayOfNulls<Bitmap>(KEPT)
    private var clock = 0L
    /** Pictures painted (debug output). */
    var painted = 0
        private set

    /** Part [part] of picture [picture]; for the cat, [picture] is pose * 4 + step. */
    fun get(part: Int, picture: Int): Bitmap {
        val key = picture * 2 + part
        var free = 0
        for (i in 0 until KEPT) {
            if (keys[i] == key) { used[i] = ++clock; return kept[i]!! }
            if (used[i] < used[free]) free = i
        }
        val b = paint(part, picture)
        keys[free] = key; kept[free] = b; used[free] = ++clock
        return b
    }

    private fun paint(part: Int, picture: Int): Bitmap {
        painted++
        val art = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(art)
        c.translate(pad.toFloat(), pad.toFloat())
        val unit = framePx / kind.units
        c.scale(unit, unit)
        val pen = Pen(c, ink.edge, if (ink.edge != 0) density / unit else 0f)
        fun all() = if (kind == CompanionKind.CAT) CatArt.draw(pen, ink, CatPose.entries[picture / 4], picture % 4) else Art.draw(pen, kind, ink, part, picture)
        if (ink.edge != 0) { pen.edging = true; all(); pen.edging = false }
        all()
        if (ink.shadow == 0) return art
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val o = Canvas(out)
        val blur = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(2.5f * density, BlurMaskFilter.Blur.NORMAL) }
        val at = IntArray(2)
        val alpha = art.extractAlpha(blur, at)
        val shade = Paint().apply { color = ink.shadow }
        o.drawBitmap(alpha, at[0].toFloat(), at[1] + density, shade)
        o.drawBitmap(art, 0f, 0f, null)
        alpha.recycle(); art.recycle()
        return out
    }

    private companion object { const val KEPT = 4 }
}
