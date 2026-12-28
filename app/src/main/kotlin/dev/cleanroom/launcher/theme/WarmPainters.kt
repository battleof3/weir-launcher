package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Task 016 B3 to B5, C1: what Skeuomorphic, Hive and Cat café draw. Nothing here is mirrored in right-to-left. Blurs are only
 * ever computed into bitmaps (BlurMaskFilter does not work on hardware canvases before API 28); shaders, paths and bitmaps are
 * kept by size, so a frame that changes nothing allocates nothing.
 */
internal object WarmPainters {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()

    /** BlurMaskFilter takes a radius: its standard deviation is 0.57735 x radius + 0.5. */
    private fun blurred(sigmaPx: Float) = BlurMaskFilter(((sigmaPx - 0.5f) / 0.57735f).coerceAtLeast(0.3f), BlurMaskFilter.Blur.NORMAL)
    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun fade(c: Int, alpha: Int) = Contrast.withAlpha(c, (c ushr 24) * alpha / 255)

    // ------------------------------------------------------------------ shadows

    /**
     * A blurred rounded rectangle's shadow, painted once into a small picture and stretched from its middle like a nine-patch.
     * [radius] and [sigma] in pixels. Draws the shadow of [rect] (already moved by the shadow's offset); works on any canvas.
     */
    class SoftShadow(private val radius: Float, private val sigma: Float, private val color: Int) {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var tile: Bitmap? = null
        private var cornerX = 0
        private var cornerY = 0
        val pad = ceil(3f * sigma).toInt()
        private val src = Rect()
        private val dst = Rect()
        private val xs = IntArray(4); private val ys = IntArray(4); private val cx = IntArray(4); private val cy = IntArray(4)

        fun draw(c: Canvas, rect: RectF, alpha: Int = 255) {
            val w = rect.width().roundToInt(); val h = rect.height().roundToInt()
            if (w <= 0 || h <= 0) return
            val whole = ceil(radius).toInt() + pad
            val mx = min(whole, (w + 1) / 2); val my = min(whole, (h + 1) / 2)
            var t = tile
            if (t == null || mx != cornerX || my != cornerY) { cornerX = mx; cornerY = my; t = paintTile(mx, my); tile = t }
            paint.alpha = alpha
            val l = rect.left.roundToInt(); val tp = rect.top.roundToInt()
            xs[0] = l - pad; xs[1] = l + mx; xs[2] = max(l + w - mx, l + mx); xs[3] = max(l + w, l + 2 * mx) + pad
            ys[0] = tp - pad; ys[1] = tp + my; ys[2] = max(tp + h - my, tp + my); ys[3] = max(tp + h, tp + 2 * my) + pad
            cx[0] = 0; cx[1] = pad + mx; cx[2] = pad + mx + MID; cx[3] = t.width
            cy[0] = 0; cy[1] = pad + my; cy[2] = pad + my + MID; cy[3] = t.height
            for (y in 0 until 3) for (x in 0 until 3) {
                src.set(cx[x], cy[y], cx[x + 1], cy[y + 1]); dst.set(xs[x], ys[y], xs[x + 1], ys[y + 1])
                if (!dst.isEmpty) c.drawBitmap(t, src, dst, paint)
            }
        }

        private fun paintTile(mx: Int, my: Int): Bitmap {
            val b = Bitmap.createBitmap(2 * (pad + mx) + MID, 2 * (pad + my) + MID, Bitmap.Config.ARGB_8888)
            val p = paint()
            p.color = color
            if (sigma > 0.5f) p.maskFilter = blurred(sigma)
            val r = min(radius, min(mx, my).toFloat())
            Canvas(b).drawRoundRect(pad.toFloat(), pad.toFloat(), (b.width - pad).toFloat(), (b.height - pad).toFloat(), r, r, p)
            return b
        }

        private companion object { const val MID = 2 }
    }

    /**
     * A shadow inside [shape] on the software canvas [c], from the edge that the offset ([dx], [dy]) moves away from: what lies
     * outside the moved shape, blurred, laid on what is already painted (SRC_ATOP keeps the shape's smooth outline).
     */
    private fun innerShadow(c: Canvas, shape: Path, dx: Float, dy: Float, sigma: Float, color: Int) {
        val b = RectF().also { shape.computeBounds(it, true) }
        val m = abs(dx) + abs(dy) + 4f * sigma + 4f
        val hole = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(b.left - m, b.top - m, b.right + m, b.bottom + m, Path.Direction.CW)
            addPath(shape, dx, dy)
        }
        val p = paint()
        p.color = color
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        if (sigma > 0.5f) p.maskFilter = blurred(sigma)
        c.drawPath(hole, p)
    }

    /** The part of [shape] that the same shape moved by [dy] does not cover: a line of light (or shade) along one edge. */
    private fun crescent(shape: Path, dy: Float) = Path().also { out ->
        val moved = Path().apply { addPath(shape, 0f, dy) }
        out.op(shape, moved, Path.Op.DIFFERENCE)
    }

    private fun roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) =
        Path().apply { addRoundRect(l, t, r, b, rad, rad, Path.Direction.CW) }

    // ------------------------------------------------------------------ B3: the strip's groove

    fun groove(c: Context, l: GrooveLook): PanelPainter = Groove(ThemeKit.dp(c, 1f), l)

    private class Groove(private val d: Float, private val l: GrooveLook) : PanelPainter {
        override val radius = l.widthDp / 2f * d
        private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var bitmap: Bitmap? = null

        override fun draw(c: Canvas, rect: RectF, rad: Float, alpha: Int) {
            val w = (l.widthDp * d).roundToInt()
            val h = rect.height().roundToInt()
            if (h < w) return
            var b = bitmap
            if (b == null || b.height != h + extra()) { b = render(w, h); bitmap = b }
            bitmapPaint.alpha = alpha
            c.drawBitmap(b, (rect.centerX() - w / 2f).roundToInt().toFloat(), rect.top.roundToInt().toFloat(), bitmapPaint)
        }

        private fun extra() = ceil(d).toInt() + 1

        private fun render(w: Int, h: Int): Bitmap {
            val b = Bitmap.createBitmap(w, h + extra(), Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val pill = roundRect(0f, 0f, w.toFloat(), h.toFloat(), w / 2f)
            val p = paint()
            p.color = BLACK
            p.shader = LinearGradient(0f, 0f, w.toFloat(), 0f, l.left, l.right, Shader.TileMode.CLAMP)
            c.drawPath(pill, p)
            innerShadow(c, pill, 0f, 2f * d, 2f * d, l.inner)
            // The light line under the bottom edge lies behind the groove.
            p.shader = null; p.color = l.under; p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER)
            c.drawRoundRect(0f, d, w.toFloat(), h + d, w / 2f, w / 2f, p)
            return b
        }

        /** The groove never bends (016 B3); nothing is drawn along the bulge. */
        override fun ribbon(c: Canvas, path: Path, width: Float, alpha: Int) {}
    }

    // ------------------------------------------------------------------ B3 to B5: the dot button

    /**
     * A button drawn once per scale into a picture reaching [halfDp] dp from its middle, room for its shadow included. Drawn straight
     * to the screen, gradients of more than two colors on round shapes crash the Android emulator's renderer (docs/DECISIONS.md).
     */
    internal abstract class Cached(private val halfDp: Float) : ButtonPainter {
        private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var bitmap: Bitmap? = null
        private var scale = 0f

        override fun draw(c: Canvas, cx: Float, cy: Float, d: Float) {
            var b = bitmap
            if (b == null || scale != d) {
                val n = ceil(2f * halfDp * d).toInt()
                b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
                paint(Canvas(b), n / 2f, d)
                bitmap = b; scale = d
            }
            c.drawBitmap(b, cx - b.width / 2f, cy - b.height / 2f, bitmapPaint)
        }

        protected abstract fun paint(c: Canvas, m: Float, d: Float)
    }

    fun metal(l: MetalLook): ButtonPainter = object : Cached(l.aroundDp + 14f) {
        override fun paint(c: Canvas, m: Float, d: Float) {
            val r = l.aroundDp * d
            val p = paint()
            p.color = l.shadow; p.maskFilter = blurred(4f * d)
            c.drawCircle(m, m + 4f * d, r, p)
            p.maskFilter = null
            p.color = BLACK
            val gx = m - r + 0.35f * 2f * r; val gy = m - r + 0.28f * 2f * r
            val far = sqrt((0.65f * 2f * r).pow(2) + (0.72f * 2f * r).pow(2))
            p.shader = RadialGradient(gx, gy, far, intArrayOf(l.center, l.middle, l.far), floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP)
            // The radial gradient is shaped by the circle; the farthest corner is that of its square.
            c.drawCircle(m, m, r, p)
            p.shader = null
            val inner = Path().apply { addCircle(m, m, r - d, Path.Direction.CW) }
            p.color = l.highlight
            c.drawPath(crescent(inner, d), p)
            p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = l.edge
            c.drawCircle(m, m, r - d / 2f, p)
        }
    }

    fun hexagon(l: HexagonLook): ButtonPainter = object : Cached(l.aroundDp + 2f) {
        override fun paint(c: Canvas, m: Float, d: Float) {
            val w = l.widthDp * d
            val p = paint()
            p.color = BLACK
            p.shader = gradient160(m, m, w, l.from, l.to)
            c.drawPath(PlatePainter.path(PlateShape.HEXAGON, m, m, w), p)
        }
    }

    fun disc(l: DiscLook): ButtonPainter = object : Cached(l.aroundDp + 20f) {
        override fun paint(c: Canvas, m: Float, d: Float) {
            val r = l.aroundDp * d
            val p = paint()
            p.color = l.shadow; p.maskFilter = blurred(5f * d)
            c.drawCircle(m, m + 4f * d, r, p)
            p.maskFilter = null
            p.color = l.fill
            c.drawCircle(m, m, r, p)
        }
    }

    /** A CSS linear gradient at 160 degrees over the square of side [w] centered at [cx], [cy]. */
    private fun gradient160(cx: Float, cy: Float, w: Float, from: Int, to: Int): Shader {
        val g = GradientLine(160f, 0f, 0f, w, w); val h = g.length / 2f
        return LinearGradient(cx - g.dx * h, cy - g.dy * h, cx + g.dx * h, cy + g.dy * h, from, to, Shader.TileMode.CLAMP)
    }

    // ------------------------------------------------------------------ B3: stitches and the leather

    /** The dashed line [inset] dp inside the edge of a panel; dashes and gaps are made to go around an even number of times. */
    class Stitch(private val d: Float, color: Int) {
        private val paint = paint().apply { style = Paint.Style.STROKE; strokeWidth = WIDTH * d; this.color = color; strokeCap = Paint.Cap.BUTT }
        private val path = Path()
        private var key: RectF? = null

        fun draw(c: Canvas, edge: RectF, topOnly: Boolean, alpha: Int = 255) {
            if (key != edge) {
                key = RectF(edge)
                val i = INSET * d; val r = RADIUS * d
                path.rewind()
                if (topOnly) { // a bottom sheet goes on below the screen's edge: up one side, across the top, down the other
                    val l = edge.left + i; val rt = edge.right - i; val t = edge.top + i; val b = edge.bottom
                    path.moveTo(l, b); path.lineTo(l, t + r); path.arcTo(l, t, l + 2 * r, t + 2 * r, 180f, 90f, false)
                    path.lineTo(rt - r, t); path.arcTo(rt - 2 * r, t, rt, t + 2 * r, 270f, 90f, false); path.lineTo(rt, b)
                } else path.addRoundRect(edge.left + i, edge.top + i, edge.right - i, edge.bottom - i, r, r, Path.Direction.CW)
                val length = PathMeasure(path, false).length
                val period = (DASH + GAP) * d
                val n = max(1, (length / period).roundToInt())
                val each = length / n
                paint.pathEffect = DashPathEffect(floatArrayOf(each * DASH / (DASH + GAP), each * GAP / (DASH + GAP)), 0f)
            }
            val a = paint.alpha
            if (alpha != 255) paint.alpha = a * alpha / 255
            c.drawPath(path, paint)
            paint.alpha = a
        }

        companion object {
            const val INSET = 5f
            const val RADIUS = 17f
            const val WIDTH = 1.5f
            private const val DASH = 6f
            private const val GAP = 4f
        }
    }

    /** B3: the board behind the favorites, at any scale: [d] is how many pixels one unit is (previews draw it smaller). */
    class Leather(private val l: LeatherLook, private val d: Float) {
        private val fill = paint()
        private val line = paint().apply { style = Paint.Style.STROKE; strokeWidth = d; color = l.edge }
        private val light = paint().apply { color = l.highlight }
        private val upper = Paint().apply { color = l.grooveUpper }
        private val lower = Paint().apply { color = l.grooveLower }
        private val shadow = SoftShadow(l.radiusDp * d, 9f * d, l.shadow)
        private val stitch = Stitch(d, l.stitch)
        private val body = Path()
        private var shine = Path()
        private val at = RectF()
        private val moved = RectF()
        /** Inside the stitch line: what the rows are cut to while they scroll. */
        val inside = Path()

        private fun place(r: RectF) {
            if (r == at) return
            at.set(r)
            val rad = l.radiusDp * d
            body.rewind(); body.addRoundRect(r, rad, rad, Path.Direction.CW)
            fill.color = BLACK
            fill.shader = LinearGradient(0f, r.top, 0f, r.bottom, l.top, l.bottom, Shader.TileMode.CLAMP)
            shine = crescent(roundRect(r.left + d, r.top + d, r.right - d, r.bottom - d, rad - d), d)
            val i = Stitch.INSET * d
            inside.rewind()
            inside.addRoundRect(r.left + i, r.top + i, r.right - i, r.bottom - i, Stitch.RADIUS * d, Stitch.RADIUS * d, Path.Direction.CW)
        }

        /** [clear]: the shadow doesn't reach above this y, where the media controls end (019 A1). */
        fun draw(c: Canvas, r: RectF, clear: Float = 0f) {
            place(r)
            moved.set(r); moved.offset(0f, 8f * d)
            if (clear > 0f) moved.top = shadowTop(moved.top, moved.bottom, clear, shadow.pad)
            shadow.draw(c, moved)
            c.drawPath(body, fill)
            val rad = l.radiusDp * d - d / 2f
            c.drawRoundRect(r.left + d / 2f, r.top + d / 2f, r.right - d / 2f, r.bottom - d / 2f, rad, rad, line)
            c.drawPath(shine, light)
            stitch.draw(c, r, false)
        }

        companion object {
            /** Where a shadow that fades out over [reach] starts so that nothing of it lies above [clear]: lower, not cut along a line. */
            internal fun shadowTop(top: Float, bottom: Float, clear: Float, reach: Int) = max(top, min(ceil(clear) + reach, bottom - 1f))
        }

        /** The groove between two rows whose shared edge is at [y]: two lines of one unit, from [left] to [right]. */
        fun groove(c: Canvas, left: Float, right: Float, y: Float) {
            val h = max(1f, d.roundToInt().toFloat())
            val t = y.roundToInt() - h
            c.drawRect(left, t, right, t + h, upper)
            c.drawRect(left, t + h, right, t + 2 * h, lower)
        }
    }

    // ------------------------------------------------------------------ B3: the flip cards

    /** The cards and colon dots of the Big clock, in units of a card [WIDTH] wide and [HEIGHT] high, drawn at [s] pixels per unit. */
    class Flip(val look: FlipLook, private val s: Float, typeface: android.graphics.Typeface) {
        private val fill = Paint(Paint.FILTER_BITMAP_FLAG)
        /** The card's face, drawn once (as [Cached] says). */
        private val faceOf: Bitmap
        private val edge = paint().apply { style = Paint.Style.STROKE; color = look.edge }
        private val light = paint().apply { color = look.highlight }
        private val dotPaint = paint().apply { color = look.digit }
        private val digit = paint().apply { color = look.digit; this.typeface = typeface; textSize = DIGIT * s; textAlign = Paint.Align.CENTER }
        private val shadow = SoftShadow(RADIUS * s, 4f * s, look.shadow)
        private val dotShadow = SoftShadow(DOT / 2f * s, 1.5f * s, look.shadow)
        private val card: Path
        private val shine: Path
        private val moved = RectF()
        private val baseline: Float

        init {
            val w = WIDTH * s; val h = HEIGHT * s; val r = RADIUS * s; val u = s
            card = roundRect(0f, 0f, w, h, r)
            val face = paint(); face.color = BLACK
            face.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(look.top, look.beforeFold, look.afterFold, look.bottom),
                floatArrayOf(0f, 0.49f, 0.50f, 1f), Shader.TileMode.CLAMP)
            faceOf = Bitmap.createBitmap(ceil(w).toInt().coerceAtLeast(1), ceil(h).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { Canvas(it).drawPath(card, face) }
            edge.strokeWidth = u
            shine = crescent(roundRect(u, u, w - u, h - u, r - u), u)
            val box = Rect().also { digit.getTextBounds("0", 0, 1, it) }
            baseline = h / 2f - box.exactCenterY()
        }

        fun card(c: Canvas, left: Float, top: Float, value: String) {
            val w = WIDTH * s; val h = HEIGHT * s
            moved.set(left, top + 4f * s, left + w, top + h + 4f * s)
            shadow.draw(c, moved)
            val save = c.save()
            c.translate(left, top)
            c.drawBitmap(faceOf, 0f, 0f, fill)
            c.drawRoundRect(s / 2f, s / 2f, w - s / 2f, h - s / 2f, RADIUS * s - s / 2f, RADIUS * s - s / 2f, edge)
            c.drawPath(shine, light)
            c.drawText(value, w / 2f, baseline, digit)
            c.restoreToCount(save)
        }

        /** The two round dots that stand for the colon, in a column [DOT] wide at [left] beside a card at [top]. */
        fun dots(c: Canvas, left: Float, top: Float) {
            val d = DOT * s
            val cx = left + d / 2f; val middle = top + HEIGHT * s / 2f
            val apart = (DOT_BETWEEN + DOT) / 2f * s
            for (cy in floatArrayOf(middle - apart, middle + apart)) {
                moved.set(left, cy - d / 2f + 1.5f * s, left + d, cy + d / 2f + 1.5f * s)
                dotShadow.draw(c, moved)
                c.drawCircle(cx, cy, d / 2f, dotPaint)
            }
        }

        companion object {
            const val WIDTH = 58f
            const val HEIGHT = 84f
            const val APART = 6f
            const val DOT = 8f
            const val DOT_BETWEEN = 14f
            /** Room under the cards for their shadow. */
            const val BELOW = 8f
            private const val DIGIT = 64f
            private const val RADIUS = 8f
        }
    }

    // ------------------------------------------------------------------ sheets and cards

    /** A theme's surface with more drawn around or on it; the surface itself stays [base]. */
    private open class Trimmed(protected val base: GradientDrawable) : Drawable(), Drawable.Callback {
        protected val at = RectF()
        init { base.callback = this }
        override fun onBoundsChange(b: Rect) { base.bounds = b; at.set(b) }
        override fun draw(c: Canvas) { base.draw(c) }
        override fun getOutline(o: Outline) = base.getOutline(o)
        override fun getPadding(padding: Rect) = base.getPadding(padding)
        override fun getIntrinsicWidth() = base.intrinsicWidth
        override fun getIntrinsicHeight() = base.intrinsicHeight
        override fun setAlpha(alpha: Int) { base.alpha = alpha }
        override fun getAlpha() = base.alpha
        override fun setColorFilter(cf: ColorFilter?) { base.colorFilter = cf }
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
        override fun invalidateDrawable(who: Drawable) = invalidateSelf()
        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) = scheduleSelf(what, `when`)
        override fun unscheduleDrawable(who: Drawable, what: Runnable) = unscheduleSelf(what)
    }

    fun stitched(c: Context, l: StitchTrim, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable {
        val d = ThemeKit.dp(c, 1f)
        return object : Trimmed(base) {
            private val light = paint().apply { color = l.highlight }
            private val stitch = Stitch(d, l.stitch)
            private val shine = Path()

            override fun onBoundsChange(b: Rect) {
                super.onBoundsChange(b)
                val r = max(0f, radiusPx - d)
                val bottom = if (topOnly) 0f else r
                val inner = Path().apply {
                    addRoundRect(b.left + d, b.top + d, b.right - d, b.bottom - d, floatArrayOf(r, r, r, r, bottom, bottom, bottom, bottom), Path.Direction.CW)
                }
                // Only under the top edge: the lower half of the difference would be a line along the bottom.
                shine.rewind()
                shine.op(crescent(inner, d), Path().apply { addRect(at.left, at.top, at.right, at.top + max(radiusPx, 2 * d) + d, Path.Direction.CW) }, Path.Op.INTERSECT)
            }

            override fun draw(c: Canvas) {
                base.draw(c)
                val a = base.alpha
                light.color = fade(l.highlight, a)
                c.drawPath(shine, light)
                if (at.height() >= MIN_STITCHED * d) stitch.draw(c, at, topOnly, a)
            }
        }
    }

    /** B5 (light): a soft shadow, 4 down with blur 8, around the surface. */
    fun shaded(c: Context, l: ShadowTrim, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable {
        val d = ThemeKit.dp(c, 1f)
        return object : Trimmed(base) {
            private val shadow = SoftShadow(radiusPx, 8f * d, l.shadow)
            private val moved = RectF()

            override fun draw(c: Canvas) {
                unclip(callback as? View)
                moved.set(at); moved.offset(0f, 4f * d)
                if (topOnly) moved.bottom += radiusPx + 16f * d // the sheet goes on below: no lower corners to shade
                val a = base.alpha
                if (a > 0) {
                    // Only around the surface, so a surface that is see-through (one fading) does not show it beneath.
                    val s = c.save()
                    c.clipOutPath(hole)
                    shadow.draw(c, moved, a)
                    c.restoreToCount(s)
                }
                base.draw(c)
            }
            private val hole = Path()
            override fun onBoundsChange(b: Rect) {
                super.onBoundsChange(b)
                val r = max(0f, radiusPx - 1f); val low = if (topOnly) 0f else r
                hole.rewind()
                hole.addRoundRect(at.left + 1f, at.top + 1f, at.right - 1f, at.bottom - if (topOnly) 0f else 1f, floatArrayOf(r, r, r, r, low, low, low, low), Path.Direction.CW)
            }
        }
    }

    /** The shadow reaches beyond the view: its parent must not cut it off. */
    private fun unclip(v: View?) {
        val parent = v?.parent as? ViewGroup ?: return
        if (parent.clipChildren) parent.post { parent.clipChildren = false; (parent.parent as? View)?.invalidate(); parent.invalidate() }
    }

    private const val MIN_STITCHED = 96f

    // ------------------------------------------------------------------ C1: the plates

    /** The room the beveled tile's shadow needs, as a share of the plate's width: 2 down with blur 1.5. */
    const val TILE_MARGIN = 4f / 36f

    fun beveledTile(c: Canvas, p: IconPlate, size: Float) {
        val u = size / 36f
        val m = size / 2f
        val shape = PlatePainter.path(p.shape, m, m, size)
        val inner = PlatePainter.path(p.shape, m, m, size - 2f * u)
        val paint = paint()
        // The shadow below; it reaches beyond the square, into the room the picture has around it (PlatePainter.margin).
        paint.color = fade(BLACK, 0x8C); paint.maskFilter = blurred(1.5f * u)
        // (A unit narrower at each side, so that it fades out inside the picture instead of being cut at its edges.)
        c.drawPath(PlatePainter.path(p.shape, m, m + 3f * u, size - 2f * u), paint)
        paint.maskFilter = null

        // The body and what lies on it, painted apart so the inner shade can be laid on the body alone.
        val body = Bitmap.createBitmap(ceil(size).toInt(), ceil(size).toInt(), Bitmap.Config.ARGB_8888)
        val b = Canvas(body)
        val knee = Contrast.blend(p.fillA, p.fillB, 0.7f)
        paint.color = BLACK
        paint.shader = LinearGradient(0f, 0f, 0f, size, intArrayOf(p.fillA, knee, p.fillB), floatArrayOf(0f, 0.22f, 1f), Shader.TileMode.CLAMP)
        b.drawPath(shape, paint)
        innerShadow(b, inner, 0f, -2f * u, 1.5f * u, fade(BLACK, 0x59))
        c.drawBitmap(body, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        body.recycle()

        // The shine: 16 high, 1 inside the top and sides, corners 8 at its top and 12 at its bottom, cut to the shape.
        val shine = Path().apply {
            addRoundRect(u, u, size - u, 17f * u, floatArrayOf(8f * u, 8f * u, 8f * u, 8f * u, 12f * u, 12f * u, 12f * u, 12f * u), Path.Direction.CW)
        }
        shine.op(inner, Path.Op.INTERSECT)
        val at = PlateTones.SHINE
        paint.shader = LinearGradient(0f, u, 0f, 17f * u, IntArray(at.size / 2) { Contrast.withAlpha(WHITE, (at[2 * it + 1] * 255).roundToInt()) },
            FloatArray(at.size / 2) { at[2 * it] }, Shader.TileMode.CLAMP)
        c.drawPath(shine, paint)
        paint.shader = null
        paint.color = fade(WHITE, 0x99)
        c.drawPath(crescent(inner, u), paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = u; paint.color = fade(BLACK, 0x99)
        c.drawPath(PlatePainter.path(p.shape, m, m, size - u), paint)
    }

    fun hexagonCell(c: Canvas, p: IconPlate, size: Float) {
        val m = size / 2f
        val paint = paint()
        paint.color = BLACK
        paint.shader = gradient160(m, m, size, p.fillA, p.fillB)
        c.drawPath(PlatePainter.path(p.shape, m, m, size), paint)
    }

    fun earedTile(c: Canvas, p: IconPlate, size: Float) {
        val line = size * p.edgeUnits / 40f
        val outline = earedOutline(p.shape, size)
        val paint = paint()
        paint.color = p.fillA
        c.drawPath(outline, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = line; paint.color = p.edge
        paint.strokeJoin = Paint.Join.ROUND; paint.strokeCap = Paint.Cap.ROUND
        c.drawPath(outline, paint)
    }

    /** C1's outline, on a plate of 40 units filling a square of [size] pixels with its corner at [left], [top]. */
    fun eared(left: Float, top: Float, size: Float): Path {
        val u = size / 40f
        return Path().apply {
            fun x(v: Float) = left + v * u
            fun y(v: Float) = top + v * u
            moveTo(x(6f), y(15f))
            lineTo(x(8f), y(3f)); lineTo(x(16f), y(9f)); lineTo(x(24f), y(9f)); lineTo(x(32f), y(3f)); lineTo(x(34f), y(15f))
            lineTo(x(34f), y(30f))
            arcTo(x(22f), y(24f), x(34f), y(36f), 0f, 90f, false)
            lineTo(x(12f), y(36f))
            arcTo(x(6f), y(24f), x(18f), y(36f), 90f, 90f, false)
            close()
        }
    }

    /**
     * C4: the eared tile on a chosen shape, on a square of [size] pixels: the shape, a bit smaller and lower
     * ([Plates.EARED_BODY]), with two ears of C1's size rising from its upper left and upper right, joined as one outline.
     * [PlateShape.EARED] is C1's own outline.
     */
    fun earedOutline(s: PlateShape, size: Float): Path {
        if (s == PlateShape.EARED) return eared(0f, 0f, size)
        val u = size / 40f
        val cx = 20f * u
        val cy = Plates.EARED_BODY_Y * size
        val w = Plates.EARED_BODY * size - 0.8f * u // the outline's outer half stays inside the square
        val body = PlatePainter.path(s, cx, cy, w)
        /** Where the body's outline lies at [deg] counterclockwise from the right, as seen from its middle. */
        fun reach(deg: Float): Float {
            val a = Math.toRadians(deg.toDouble()); val x = abs(cos(a)).toFloat(); val y = abs(sin(a)).toFloat(); val r = w / 2f
            return when (s) {
                PlateShape.CIRCLE -> r
                PlateShape.SQUIRCLE -> r / (x.pow(4) + y.pow(4)).pow(0.25f)
                // PlatePainter's hexagon: top at 47% of the width from the middle, side corners at 50%.
                PlateShape.HEXAGON -> min(0.47f * w / y.coerceAtLeast(1e-4f), 0.5f * w / (x + y * (0.25f / 0.47f)))
                else -> r / max(x, y)
            }
        }
        fun at(deg: Float, far: Float): Pair<Float, Float> {
            val a = Math.toRadians(deg.toDouble())
            return cx + (far * cos(a)).toFloat() to cy - (far * sin(a)).toFloat()
        }
        var out = body
        for (mirror in listOf(false, true)) {
            fun m(deg: Float) = if (mirror) 180f - deg else deg
            // The base runs along the outline; its ends and a point further in keep the union in one piece.
            val a = at(m(EAR_LOW), reach(EAR_LOW) * 0.97f)
            val b = at(m(EAR_HIGH), reach(EAR_HIGH) * 0.97f)
            var tip = at(m(EAR_TIP), reach(EAR_TIP) + EAR_RISE * u)
            tip = tip.first.coerceIn(1.5f * u, size - 1.5f * u) to max(tip.second, 2f * u)
            val ear = Path().apply {
                moveTo(a.first, a.second); lineTo(tip.first, tip.second); lineTo(b.first, b.second); lineTo(cx, cy); close()
            }
            out = Path().also { it.op(out, ear, Path.Op.UNION) }
        }
        return out
    }

    private const val EAR_LOW = 160f
    private const val EAR_TIP = 129f
    private const val EAR_HIGH = 105f
    private const val EAR_RISE = 8f
}
