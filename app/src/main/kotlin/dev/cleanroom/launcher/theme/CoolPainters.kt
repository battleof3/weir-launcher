package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.LruCache
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Task 016 B1, B2, C1: what Glass and Aero draw. Lengths are "units" (A3), used as dp. Everything that depends on a size is built
 * once for it and kept; drawing a row or a scrub frame allocates nothing on our side. Nothing is mirrored in right-to-left.
 */
internal object CoolPainters {
    fun pane(c: Context, l: PaneLook): PanelPainter = PanePainter(l, ThemeKit.dp(c, 1f))
    fun gloss(c: Context, l: GlossLook): PanelPainter = GlossPainter(l, ThemeKit.dp(c, 1f))

    private const val CLEAR = 0x00FFFFFF
    private const val HALF_SQRT2 = 0.70710678f
    private const val WHITE = 0xFFFFFFFF.toInt()
    /** A Gaussian of standard deviation [sigma] px as BlurMaskFilter and setShadowLayer take it: a radius. */
    private fun blurRadius(sigma: Float) = ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.01f)

    private fun fill() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private fun line(width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = width }

    /** [color] with its alpha scaled by [alpha] of 255. */
    private fun Paint.tone(color: Int, alpha: Int) { this.color = color; this.alpha = (color ushr 24) * alpha / 255 }

    private fun roundPath(into: Path, left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
        into.rewind()
        into.addRoundRect(left, top, right, bottom, maxOf(0f, radius), maxOf(0f, radius), Path.Direction.CW)
    }

    /** A3: the fringe of the rounded rectangle: a copy 1 unit smaller, moved 2 units by [dir], only outside the shape. */
    private fun fringe(shape: Path, left: Float, top: Float, right: Float, bottom: Float, radius: Float, d: Float, dir: Int,
                       more: Float = 0f, down: Float = 0f): Path {
        val move = (2f + more) * d * dir
        val drop = (2f + down) * d * dir
        val p = Path()
        roundPath(p, left + d + move, top + d + drop, right - d + move, bottom - d + drop, radius - d)
        p.op(shape, Path.Op.DIFFERENCE)
        return p
    }

    /**
     * B1's fill over a box [w] by [h] whose top left is the origin: one color whose opacity falls, stays and rises again along the
     * CSS line at 115 degrees. It is laid down as the flat middle opacity and, on it, one two-color gradient at either end; they
     * don't overlap, so together they are the same as one gradient of four stops. That one, on a rounded shape, crashes the Android
     * emulator's software renderer (docs/DECISIONS.md).
     */
    private class PaneFill(private val stops: List<Tint>) {
        private val flat = stops[1].color
        private var start: Shader? = null
        private var end: Shader? = null

        fun size(w: Float, h: Float) {
            val g = GradientLine(115f, 0f, 0f, w, h)
            fun ramp(from: Tint, to: Tint): Shader {
                val a = (from.at - 0.5f) * g.length; val b = (to.at - 0.5f) * g.length
                return LinearGradient(w / 2f + g.dx * a, h / 2f + g.dy * a, w / 2f + g.dx * b, h / 2f + g.dy * b, over(from.color), over(to.color), Shader.TileMode.CLAMP)
            }
            start = ramp(stops[0], stops[1]); end = ramp(stops[2], stops[3]); line = g
        }

        /** What has to lie on the flat part for the two to have [color]'s opacity. */
        private fun over(color: Int): Int {
            val under = (flat ushr 24) / 255f
            return Contrast.withAlpha(color, (255f * (1f - (1f - (color ushr 24) / 255f) / (1f - under))).roundToInt().coerceIn(0, 255))
        }

        /** The fill's color at [x], [y] of the box. */
        private fun at(g: GradientLine, x: Float, y: Float): Int {
            val t = g.t(x, y)
            val i = stops.indexOfFirst { t <= it.at }
            if (i < 0) return stops.last().color
            if (i == 0) return stops[0].color
            val a = stops[i - 1]; val b = stops[i]
            return androidx.core.graphics.ColorUtils.blendARGB(a.color, b.color, ((t - a.at) / (b.at - a.at)).coerceIn(0f, 1f))
        }

        /**
         * The fill of a bent band as a strip of triangles, two corners for each of [n] heights in [xy]. Nothing outside the band is worked on, where an outline costs the whole box
         * around the bulge (020 T25). Its sides aren't smoothed; the edge line lies on them.
         */
        fun strip(c: Canvas, p: Paint, alpha: Int, xy: FloatArray, n: Int) {
            val g = line ?: return
            if (colors.size < xy.size) colors = IntArray(xy.size) // the platform asks for room for as many as there are coordinates
            for (i in 0 until 2 * n) colors[i] = at(g, xy[2 * i], xy[2 * i + 1])
            p.shader = null; p.color = android.graphics.Color.WHITE; p.alpha = alpha // theme-ok: the corners bring the colors
            c.drawVertices(Canvas.VertexMode.TRIANGLE_STRIP, 4 * n, xy, 0, null, 0, colors, 0, null, 0, 0, p)
        }
        private var colors = IntArray(0)
        private var line: GradientLine? = null

        inline fun draw(p: Paint, alpha: Int, shape: (Paint) -> Unit) {
            p.shader = null; p.color = flat; p.alpha = (flat ushr 24) * alpha / 255; shape(p)
            p.color = Contrast.OPAQUE_BLACK; p.alpha = alpha
            p.shader = start; shape(p)
            p.shader = end; shape(p)
        }
    }

    // ------------------------------------------------------------------ B1: the pane

    private class PanePainter(private val look: PaneLook, private val d: Float) : PanelPainter {
        override val radius = look.radiusDp * d
        private val fill = fill()
        private val sliver = fill()
        private val edge = line(d).apply { color = look.edge }
        private var w = -1f
        private var h = -1f
        private var r = -1f
        private val pane = PaneFill(look.fill)
        private val shape = Path()
        private var fringe1 = Path()
        private var fringe2 = Path()
        private var band: Band? = null
        /** 017 A4: the further move of the two copies, and the one the paths were made with. */
        private var moreX = 0f
        private var moreY = 0f
        private var madeX = 0f
        private var madeY = 0f

        override fun fringe(x: Float, y: Float) { moreX = x; moreY = y }
        /** The bent band's own: while the bulge grows, [draw] and [ribbon] take turns within a frame. */
        private val bentPane = PaneFill(look.fill)
        private var bentW = -1f
        private var bentH = -1f

        private fun size(width: Float, height: Float, rad: Float) {
            if (width != w || height != h) pane.size(width, height)
            if (width == w && height == h && rad == r && moreX == madeX && moreY == madeY) return
            madeX = moreX; madeY = moreY
            w = width; h = height; r = rad
            roundPath(shape, 0f, 0f, w, h, r)
            fringe1 = fringe(shape, 0f, 0f, w, h, r, d, 1, moreX, moreY)
            fringe2 = fringe(shape, 0f, 0f, w, h, r, d, -1, moreX, moreY)
        }

        private fun paints(alpha: Int) {
            edge.tone(look.edge, alpha)
        }

        override fun draw(c: Canvas, rect: RectF, rad: Float, alpha: Int) {
            size(rect.width(), rect.height(), rad)
            paints(alpha)
            c.save()
            c.translate(rect.left, rect.top)
            pane.draw(fill, alpha) { c.drawRoundRect(0f, 0f, w, h, r, r, it) }
            sliver.tone(look.fringe1, alpha); c.drawPath(fringe1, sliver)
            sliver.tone(look.fringe2, alpha); c.drawPath(fringe2, sliver)
            c.drawRoundRect(d / 2f, d / 2f, w - d / 2f, h - d / 2f, r - d / 2f, r - d / 2f, edge)
            c.restore()
        }

        override fun ribbon(c: Canvas, path: Path, width: Float, alpha: Int) {
            val b = band ?: Band(d).also { band = it }
            if (!b.set(path, width / 2f)) return
            val height = b.bottom - b.top
            val ox = b.left(b.top); val oy = b.top
            if (width != bentW || height != bentH) { bentPane.size(width, height); bentW = width; bentH = height }
            paints(alpha)
            c.save()
            c.translate(ox, oy)
            if (android.os.Build.VERSION.SDK_INT >= 29) bentPane.strip(c, fill, alpha, b.corners, b.strip(radius, ox, oy))
            else { b.outline(0f, radius); b.path.offset(-ox, -oy); bentPane.draw(fill, alpha) { c.drawPath(b.path, it) } } // triangles can't be drawn by the graphics chip before
            for (dir in DIRECTIONS) {
                b.outside((2f + moreX) * d * dir, (2f + moreY) * d * dir, -d, radius); b.path.offset(-ox, -oy)
                sliver.tone(if (dir > 0) look.fringe1 else look.fringe2, alpha); c.drawPath(b.path, sliver)
            }
            b.outline(d / 2f, radius); b.path.offset(-ox, -oy); c.drawPath(b.path, edge)
            c.restore()
        }
    }

    /** The two ways a fringe moves (kept, so the loop allocates nothing). */
    private val DIRECTIONS = intArrayOf(1, -1)

    // ------------------------------------------------------------------ B2: the gloss

    /** B2's drop shadow: 6 down, blur 8. */
    private const val SHADOW_DOWN = 6f
    private const val SHADOW_BLUR = 8f
    /** Shadow pictures are made at this share of the real size: a blur this wide loses nothing. */
    private const val SHADOW_SCALE = 0.25f
    private val shadows = object : LruCache<String, Bitmap>(8) {}

    /**
     * The blurred coverage of a rounded rectangle [w] by [h] px that lies [down] px below its panel, with [pad] px around it,
     * at [SHADOW_SCALE].
     */
    private fun shadowPicture(w: Int, h: Int, rad: Float, pad: Float, sigma: Float, down: Float): Bitmap {
        val key = "$w,$h,$rad,$sigma,$down"
        return shadows.get(key) ?: run {
            val k = SHADOW_SCALE
            val bmp = Bitmap.createBitmap(ceil((w + 2 * pad) * k).toInt(), ceil((h + 2 * pad) * k).toInt(), Bitmap.Config.ALPHA_8)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Contrast.OPAQUE_BLACK; maskFilter = BlurMaskFilter(blurRadius(sigma * k), BlurMaskFilter.Blur.NORMAL) }
            val canvas = Canvas(bmp)
            canvas.drawRoundRect(pad * k, pad * k, (pad + w) * k, (pad + h) * k, rad * k, rad * k, p)
            // The shadow is outside the panel only (the glass would show it): the panel, where it stands above its shadow, is
            // taken out of the picture.
            p.maskFilter = null
            p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
            canvas.drawRoundRect(pad * k, (pad - down) * k, (pad + w) * k, (pad - down + h) * k, rad * k, rad * k, p)
            shadows.put(key, bmp)
            bmp
        }
    }

    /**
     * B2's inner highlight, 1 unit below the hairline of a rounded box: what lies between the shape inside the hairline and the same
     * shape 1 unit lower. Drawn as the space between two rounded rectangles, whose edges the GPU smooths, and reaching a little under
     * the hairline: a path cut out by subtraction showed steps and a gap at the corners (QA r26 p1).
     */
    private class InnerLight(private val d: Float) {
        private val outer = RectF()
        private val inner = RectF()
        private var ro = 0f
        private var ri = 0f
        private val cut = Path()

        fun set(left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
            val o = d - UNDER
            outer.set(left + o, top + o, right - o, bottom - o); ro = maxOf(0f, radius - o)
            inner.set(left + o, top + 2f * d, right - o, bottom - o); ri = ro
            if (android.os.Build.VERSION.SDK_INT < 29) {
                roundPath(cut, outer.left, outer.top, outer.right, outer.bottom, ro)
                val low = Path(); roundPath(low, inner.left, inner.top, inner.right, inner.bottom, ri)
                cut.op(low, Path.Op.DIFFERENCE)
            }
        }

        fun draw(c: Canvas, p: Paint) {
            if (inner.height() <= 0f) return
            if (android.os.Build.VERSION.SDK_INT >= 29) c.drawDoubleRoundRect(outer, ro, ro, inner, ri, ri, p) else c.drawPath(cut, p)
        }

        private companion object { const val UNDER = 0.5f }
    }

    private class GlossPainter(private val look: GlossLook, private val d: Float) : PanelPainter {
        override val radius = look.radiusDp * d
        private val tint = fill()
        private val gloss = fill()
        private val shade = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val soft = fill()
        private val outer = line(d)
        private val hair = line(d)
        private val high = fill()
        private val highLine = line(d)
        private var w = -1f
        private var h = -1f
        private var r = -1f
        private var shader: Shader? = null
        private val half = Path()
        private val highlight = InnerLight(d)
        private var shadow: Bitmap? = null
        private val pad = (SHADOW_DOWN + 2.5f * SHADOW_BLUR) * d
        private val dst = RectF()
        private val radii = FloatArray(8)
        private var band: Band? = null
        /** As the pane's: the bent band keeps its own. */
        private var bentShader: Shader? = null
        private var bentW = -1f
        private var bentH = -1f

        private fun glossShader(height: Float) = LinearGradient(0f, 0f, 0f, height / 2f, look.glossTop, look.glossMiddle, Shader.TileMode.CLAMP)

        private fun size(width: Float, height: Float, rad: Float) {
            if (width == w && height == h && rad == r) return
            w = width; h = height; r = rad
            shader = glossShader(h)
            val top = minOf(r, h / 2f)
            radii.fill(0f); radii.fill(top, 0, 4)
            half.rewind(); half.addRoundRect(0f, 0f, w, h / 2f, radii, Path.Direction.CW)
            // The inner highlight: what the shape inside the hairline leaves uncovered when it is moved down by 1 unit.
            highlight.set(0f, 0f, w, h, r)
            shadow = shadowPicture(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1), r, pad, SHADOW_BLUR * d, SHADOW_DOWN * d)
        }

        private fun paints(alpha: Int) {
            tint.tone(look.tint, alpha)
            gloss.color = Contrast.OPAQUE_BLACK; gloss.alpha = alpha; gloss.shader = shader
            outer.tone(look.outer, alpha); hair.tone(look.hairline, alpha)
            high.tone(look.highlight, alpha); highLine.tone(look.highlight, alpha)
        }

        override fun draw(c: Canvas, rect: RectF, rad: Float, alpha: Int) {
            size(rect.width(), rect.height(), rad)
            paints(alpha)
            c.save()
            c.translate(rect.left, rect.top)
            shade.tone(look.shadow, alpha)
            dst.set(-pad, -pad + SHADOW_DOWN * d, w + pad, h + pad + SHADOW_DOWN * d)
            c.drawBitmap(shadow!!, null, dst, shade)
            c.drawRoundRect(-d / 2f, -d / 2f, w + d / 2f, h + d / 2f, r + d / 2f, r + d / 2f, outer)
            c.drawRoundRect(0f, 0f, w, h, r, r, tint)
            c.drawPath(half, gloss)
            highlight.draw(c, high)
            c.drawRoundRect(d / 2f, d / 2f, w - d / 2f, h - d / 2f, r - d / 2f, r - d / 2f, hair)
            c.restore()
        }

        override fun ribbon(c: Canvas, path: Path, width: Float, alpha: Int) {
            val b = band ?: Band(d).also { band = it }
            if (!b.set(path, width / 2f)) return
            val height = b.bottom - b.top
            val ox = b.left(b.top); val oy = b.top
            if (width != bentW || height != bentH) { bentShader = glossShader(height); bentW = width; bentH = height }
            paints(alpha)
            gloss.shader = bentShader
            c.save()
            c.translate(ox, oy)
            // The same shadow in steps: copies moved down and grown, each adding its share of the Gaussian's fall.
            val a = (look.shadow ushr 24) * alpha / 255f / 255f
            var had = 0f
            for (i in SHADOW_STEPS.indices) {
                val want = a * SHADOW_COVER[i]
                val add = (want - had) / (1f - had)
                had = want
                b.outside(0f, SHADOW_DOWN * d, SHADOW_STEPS[i] * SHADOW_BLUR * d, radius); b.path.offset(-ox, -oy)
                soft.color = look.shadow; soft.alpha = (add * 255f).roundToInt(); c.drawPath(b.path, soft)
            }
            b.outline(-d / 2f, radius); b.path.offset(-ox, -oy); c.drawPath(b.path, outer)
            b.outline(0f, radius); b.path.offset(-ox, -oy); c.drawPath(b.path, tint)
            b.outline(0f, radius, b.top + height / 2f); b.path.offset(-ox, -oy); c.drawPath(b.path, gloss)
            b.outline(d / 2f, radius); b.path.offset(-ox, -oy); c.drawPath(b.path, hair)
            val y = 1.5f * d
            c.drawLine(b.left(b.top) - ox + radius * 0.6f, y, b.right(b.top) - ox - radius * 0.6f, y, highLine)
            c.restore()
        }
    }

    /** Steps of the bent panel's shadow, outermost first: growth in standard deviations, and the coverage reached inside it. */
    private val SHADOW_STEPS = floatArrayOf(1.6f, 0.9f, 0.3f, -0.3f, -1.0f)
    private val SHADOW_COVER = floatArrayOf(0.08f, 0.25f, 0.50f, 0.72f, 0.90f)

    // ------------------------------------------------------------------ the panel bent with the letters

    /**
     * The region a stroke of the strip's width covers along the spine, as its left and right side at every height (the spine
     * only goes down), with flat ends and the panel's corners instead of round caps: straight, it is the panel at rest.
     * Arrays and the path are reused from frame to frame.
     */
    private class Band(private val d: Float) {
        val path = Path()
        var top = 0f
            private set
        var bottom = 0f
            private set
        private val measure = android.graphics.PathMeasure()
        private val pos = FloatArray(2)
        private val spine = FloatArray(SIZE)
        private val lefts = FloatArray(SIZE)
        private val rights = FloatArray(SIZE)
        private val reach = FloatArray(32)
        private val ys = FloatArray(SIZE + 24)
        private var step = 1f
        private var rows = 0
        /** How many rows apart the drawn points may be at each row: all of them in a narrow bend, few where the sides are straight. */
        private val apart = IntArray(SIZE)
        private var half = 0f

        fun set(source: Path, halfWidth: Float): Boolean {
            half = halfWidth
            measure.setPath(source, false)
            val length = measure.length
            if (length <= 0f || half <= 0f) return false
            val k = ceil(half / (3f * d)).toInt().coerceIn(1, reach.size - 1)
            step = half / k
            for (i in 0..k) reach[i] = kotlin.math.sqrt(maxOf(0f, half * half - i * step * (i * step)))
            measure.getPosTan(0f, pos, null)
            var x0 = pos[0]; var y0 = pos[1]
            val first = y0
            measure.getPosTan(length, pos, null)
            val last = pos[1]
            val n = (ceil((last - first) / step).toInt() + 1).coerceIn(2, SIZE - 2 * reach.size)
            // The spine at even heights, from points measured along it.
            var at = 0f
            var m = 0
            var x1 = x0; var y1 = y0
            while (m < n) {
                val y = minOf(first + m * step, last)
                while (y1 < y && at < length) {
                    x0 = x1; y0 = y1
                    at = minOf(length, at + step)
                    measure.getPosTan(at, pos, null)
                    x1 = pos[0]; y1 = pos[1]
                }
                spine[m] = if (y1 > y0) x0 + (x1 - x0) * ((y - y0) / (y1 - y0)).coerceIn(0f, 1f) else x1
                m++
            }
            top = first - half; bottom = last + half
            rows = n + 2 * k
            for (i in 0 until rows) {
                var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
                for (j in -k..k) {
                    val x = spine[(i - k + j).coerceIn(0, n - 1)]
                    val w = reach[if (j < 0) -j else j]
                    if (x - w < lo) lo = x - w
                    if (x + w > hi) hi = x + w
                }
                lefts[i] = lo; rights[i] = hi
            }
            for (i in 0 until rows) {
                val a = maxOf(0, i - POINTS); val b = minOf(rows - 1, i + POINTS)
                val bent = maxOf(kotlin.math.abs(lefts[a] - 2f * lefts[i] + lefts[b]), kotlin.math.abs(rights[a] - 2f * rights[i] + rights[b]))
                apart[i] = if (b - a < 2 * POINTS) POINTS else if (bent > d) 1 else if (bent > d / 8f) POINTS else STRAIGHT
            }
            return true
        }

        private fun at(a: FloatArray, y: Float): Float {
            val f = ((y - top) / step).coerceIn(0f, rows - 1f)
            val i = f.toInt().coerceAtMost(rows - 2)
            return a[i] + (a[i + 1] - a[i]) * (f - i)
        }
        fun left(y: Float) = at(lefts, y)
        fun right(y: Float) = at(rights, y)

        /** How far a corner of radius [r] pulls a side in at [y] of a shape from [a] to [b]. */
        private fun corner(y: Float, a: Float, b: Float, r: Float): Float {
            val dist = minOf(y - a, b - y)
            if (dist >= r) return 0f
            val q = r - maxOf(0f, dist)
            return r - kotlin.math.sqrt(maxOf(0f, r * r - q * q))
        }

        /** The heights to draw between [from] and [to], closer near the ends of a shape [a]..[b] with corners [r]. */
        private fun heights(from: Float, to: Float, a: Float, b: Float, r: Float): Int {
            var n = 0
            ys[n++] = from
            for (i in CORNER.indices) {
                val low = a + r * CORNER[i]; val high = b - r * CORNER[i]
                if (low > from && low < to) ys[n++] = low
                if (high > from && high < to) ys[n++] = high
            }
            var y = from + step; var since = 1
            while (y < to && n < ys.size - 1) {
                if (since >= apart[((y - top) / step).toInt().coerceIn(0, rows - 1)]) { if (y > a + r && y < b - r) ys[n++] = y; since = 0 }
                y += step; since++
            }
            ys[n++] = to
            java.util.Arrays.sort(ys, 0, n)
            return n
        }

        val corners = FloatArray(4 * SIZE + 96)
        /** The band as left and right corners, height by height from ([ox], [oy]), in [corners]; returns the number of heights. */
        fun strip(radius: Float, ox: Float, oy: Float): Int {
            val r = maxOf(0f, minOf(radius, half))
            val n = heights(top, bottom, top, bottom, r)
            for (i in 0 until n) {
                val y = ys[i]; val c = corner(y, top, bottom, r)
                corners[4 * i] = left(y) + c - ox; corners[4 * i + 1] = y - oy
                corners[4 * i + 2] = right(y) - c - ox; corners[4 * i + 3] = y - oy
            }
            return n
        }

        /** The band's shape [inset] px inside (negative: outside), down to [until] at most. */
        fun outline(inset: Float, radius: Float, until: Float = Float.MAX_VALUE) {
            path.rewind()
            val a = top + inset; val b = bottom - inset
            val r = maxOf(0f, minOf(radius - inset, half - inset))
            val n = heights(a, minOf(b, until), a, b, r)
            for (i in 0 until n) {
                val x = right(ys[i]) - inset - corner(ys[i], a, b, r)
                if (i == 0) path.moveTo(x, ys[i]) else path.lineTo(x, ys[i])
            }
            for (i in n - 1 downTo 0) path.lineTo(left(ys[i]) + inset + corner(ys[i], a, b, r), ys[i])
            path.close()
        }

        /**
         * What a copy of the band, grown by [grow] and moved by [dx], [dy], shows outside the band itself: the slivers beside it
         * and the pieces above and below.
         */
        fun outside(dx: Float, dy: Float, grow: Float, radius: Float) {
            path.rewind()
            val a = top + dy - grow; val b = bottom + dy + grow
            if (b <= a) return
            val r = maxOf(0f, minOf(radius + grow, half + grow))
            val own = minOf(radius, half)
            if (a < top) piece(a, minOf(b, top), a, b, r, dx, dy, grow, own, WHOLE)
            if (maxOf(a, top) < minOf(b, bottom)) {
                piece(maxOf(a, top), minOf(b, bottom), a, b, r, dx, dy, grow, own, LEFT)
                piece(maxOf(a, top), minOf(b, bottom), a, b, r, dx, dy, grow, own, RIGHT)
            }
            if (b > bottom) piece(maxOf(a, bottom), b, a, b, r, dx, dy, grow, own, WHOLE)
        }

        private fun piece(from: Float, to: Float, a: Float, b: Float, r: Float, dx: Float, dy: Float, grow: Float, own: Float, side: Int) {
            val n = heights(from, to, a, b, r)
            // One side down, the other up.
            for (i in 0 until n) {
                val y = ys[i]
                val x = when (side) {
                    LEFT -> left(y) + corner(y, top, bottom, own)
                    else -> {
                        val copy = right(y - dy) + dx + grow - corner(y, a, b, r)
                        if (side == RIGHT) maxOf(copy, right(y) - corner(y, top, bottom, own)) else copy
                    }
                }
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            for (i in n - 1 downTo 0) {
                val y = ys[i]
                val x = when (side) {
                    RIGHT -> right(y) - corner(y, top, bottom, own)
                    else -> {
                        val copy = left(y - dy) + dx - grow + corner(y, a, b, r)
                        if (side == LEFT) minOf(copy, left(y) + corner(y, top, bottom, own)) else copy
                    }
                }
                path.lineTo(x, y)
            }
            path.close()
        }

        private companion object {
            const val SIZE = 1024
            /** The side of a bend is drawn through every so many of its measured points. */
            const val POINTS = 3
            const val STRAIGHT = 15
            const val WHOLE = 0
            const val LEFT = 1
            const val RIGHT = 2
            val CORNER = floatArrayOf(0f, 0.04f, 0.15f, 0.35f, 0.65f, 1f)
        }
    }

    // ------------------------------------------------------------------ dot buttons

    /** B1: the pane, turned by 45 degrees, its fringes and gradient with it. */
    fun diamond(l: DiamondLook): ButtonPainter = object : ButtonPainter {
        private var pane: PanePainter? = null
        private var unit = 0f
        private val rect = RectF()
        private var moreX = 0f
        private var moreY = 0f
        // The pane is turned by 45 degrees: a move along the screen's axes is turned back into the pane's own.
        override fun fringe(x: Float, y: Float) { moreX = (x + y) * HALF_SQRT2; moreY = (y - x) * HALF_SQRT2 }
        override fun draw(c: Canvas, cx: Float, cy: Float, d: Float) {
            if (d != unit) { unit = d; pane = PanePainter(l.pane, d); val h = l.sideDp * d / 2f; rect.set(-h, -h, h, h) }
            pane!!.fringe(moreX, moreY)
            c.save()
            c.translate(cx, cy)
            c.rotate(45f)
            pane!!.draw(c, rect, l.pane.radiusDp * d, 255)
            c.restore()
        }
    }

    /** B2's gloss orb button. */
    fun orb(l: OrbLook): ButtonPainter = object : WarmPainters.Cached(l.aroundDp + 20f) {
        override fun paint(c: Canvas, m: Float, d: Float) {
            val r = l.aroundDp * d
            // A disc's shadow with a blur of 6, as a radial fall: half the strength at the disc's edge, faded out two deviations
            // past it. Not dithered: dithering left specks along the rim of the fully faded circle.
            val sigma = 6f * d
            val end = r + 2.5f * sigma
            val a = l.shadow ushr 24
            fun at(share: Float) = Contrast.withAlpha(l.shadow, (a * share).roundToInt())
            val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
            shadow.shader = RadialGradient(0f, 5f * d, end, intArrayOf(at(0.98f), at(0.84f), at(0.5f), at(0.16f), at(0f), at(0f)),
                floatArrayOf(0f, (r - sigma) / end, r / end, (r + sigma) / end, (r + 2f * sigma) / end, 1f), Shader.TileMode.CLAMP)
            // The body: centered 50% across and 115% down; 40% of the way to the farthest corner (a top one).
            val body = fill()
            body.shader = RadialGradient(0f, -r + 2.3f * r, kotlin.math.hypot(r, 2.3f * r), intArrayOf(l.light, l.deep, l.deep), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            val shine = fill()
            shine.shader = LinearGradient(0f, -r, 0f, -r / 2f, l.shine, l.shine and CLEAR, Shader.TileMode.CLAMP)
            val rim = line(d)
            c.translate(m, m)
            c.drawCircle(0f, 5f * d, r + 14f * d, shadow)
            rim.color = l.outer; c.drawCircle(0f, 0f, r + d / 2f, rim)
            c.drawCircle(0f, 0f, r, body)
            c.drawCircle(0f, 0f, r, shine)
            rim.color = l.hairline; c.drawCircle(0f, 0f, r - d / 2f, rim)
        }
    }

    // ------------------------------------------------------------------ sheets and cards

    fun fringed(c: Context, l: FringeTrim, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable =
        object : Trimmed(base, ThemeKit.dp(c, 1f), radiusPx, topOnly) {
            private val sliver = fill()
            private var one = Path()
            private var two = Path()
            override fun build(box: RectF) {
                val shape = Path(); roundPath(shape, box.left, box.top, box.right, box.bottom, radiusPx)
                one = fringe(shape, box.left, box.top, box.right, box.bottom, radiusPx, d, 1)
                two = fringe(shape, box.left, box.top, box.right, box.bottom, radiusPx, d, -1)
            }
            override fun draw(c: Canvas) {
                base.draw(c)
                sliver.tone(l.fringe1, faded); c.drawPath(one, sliver)
                sliver.tone(l.fringe2, faded); c.drawPath(two, sliver)
            }
        }

    fun glossed(c: Context, l: GlossTrim, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable =
        object : Trimmed(base, ThemeKit.dp(c, 1f), radiusPx, topOnly) {
            private val gloss = fill()
            private val outer = line(d)
            private val high = fill()
            private val box = RectF()
            private val top = Path()
            private val highlight = InnerLight(d)
            override fun build(box: RectF) {
                this.box.set(box)
                // The top 48 units; on a low card its top half, as on a panel.
                val end = box.top + minOf(48f * d, box.height() / 2f)
                val r = minOf(radiusPx, end - box.top)
                top.rewind()
                top.addRoundRect(box.left, box.top, box.right, end, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
                gloss.shader = LinearGradient(0f, box.top, 0f, end, l.glossTop, l.glossMiddle, Shader.TileMode.CLAMP)
                highlight.set(box.left, box.top, box.right, box.bottom, radiusPx)
            }
            override fun draw(c: Canvas) {
                val h = d / 2f
                outer.tone(l.outer, faded)
                c.drawRoundRect(box.left - h, box.top - h, box.right + h, box.bottom + h, radiusPx + h, radiusPx + h, outer)
                base.draw(c)
                gloss.color = Contrast.OPAQUE_BLACK; gloss.alpha = faded
                c.drawPath(top, gloss)
                high.tone(l.highlight, faded); highlight.draw(c, high)
            }
        }

    /**
     * A surface with a trim around it: [base] is drawn 1 unit inside the bounds, where the trim has its place. A bottom sheet's
     * ([topOnly]) lower edge lies beyond the bounds.
     */
    private abstract class Trimmed(val base: GradientDrawable, val d: Float, private val radius: Float, private val topOnly: Boolean) : Drawable() {
        protected var faded = 255
        private val box = Rect()

        abstract fun build(box: RectF)

        override fun onBoundsChange(bounds: Rect) {
            val u = d.roundToInt().coerceAtLeast(1)
            box.set(bounds.left + u, bounds.top + u, bounds.right - u, if (topOnly) bounds.bottom + 2 * u else bounds.bottom - u)
            base.bounds = box
            build(RectF(box))
        }
        override fun setAlpha(alpha: Int) { faded = alpha; base.alpha = alpha; invalidateSelf() }
        override fun getAlpha() = faded
        override fun setColorFilter(cf: ColorFilter?) { base.colorFilter = cf }
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
        override fun getOutline(outline: Outline) = outline.setRoundRect(box, radius)
    }

    // ------------------------------------------------------------------ plates (C1, C3, C4)

    /**
     * How far a plate draws beyond its square, as a share of its side: the lens ring's fringes, the orb's outer line and shadow.
     * Its bitmap is this much larger on every side.
     */
    fun margin(p: IconPlate): Float = when (p.kind) { PlateKind.LENS -> 1.5f / 36f; PlateKind.ORB -> 7f / 36f; else -> 0f }

    fun lensRing(c: Canvas, p: IconPlate, size: Float) {
        val u = size / 36f; val m = size / 2f
        val shape = PlatePainter.path(p.shape, m, m, size)
        val paint = fill()
        if (p.under > 0) { paint.color = Contrast.withAlpha(0, p.under); c.drawPath(shape, paint) }
        paint.color = p.fillA; c.drawPath(shape, paint)
        lensFringes(c, p, size)
        val width = p.edgeUnits * u
        val ring = line(width).apply { color = p.edge }
        c.drawPath(PlatePainter.path(p.shape, m, m, size - width), ring)
    }

    /** The lens ring's two fringes of a plate [size] wide at the origin, each copy moved [moreX], [moreY] plate units further. */
    fun lensFringes(c: Canvas, p: IconPlate, size: Float, moreX: Float = 0f, moreY: Float = 0f) {
        val u = size / 36f; val m = size / 2f
        val shape = PlatePainter.path(p.shape, m, m, size)
        val paint = fill()
        for (dir in DIRECTIONS) {
            val copy = PlatePainter.path(p.shape, m + (2f + moreX) * u * dir, m + (2f + moreY) * u * dir, size - 2f * u)
            copy.op(shape, Path.Op.DIFFERENCE)
            paint.color = if (dir > 0) p.fringe1 else p.fringe2; c.drawPath(copy, paint)
        }
    }

    /** C1: the orb in the plate's two colors ([IconPlate.fillA] light, [IconPlate.fillB] deep), as [PlateTones.orb] describes it. */
    fun glossOrb(c: Canvas, p: IconPlate, size: Float) {
        val u = size / 36f; val m = size / 2f
        val shape = PlatePainter.path(p.shape, m, m, size)
        val shadow = fill().apply { color = 0x73041E46; maskFilter = BlurMaskFilter(blurRadius(3f * u), BlurMaskFilter.Blur.NORMAL) }
        c.drawPath(PlatePainter.path(p.shape, m, m + 3f * u, size), shadow)
        val around = line(u).apply { color = 0x80041E46.toInt() }
        c.drawPath(PlatePainter.path(p.shape, m, m, size + u), around)
        val body = fill().apply {
            color = Contrast.OPAQUE_BLACK
            shader = RadialGradient(18f * u, 41.4f * u, 18f * u, p.fillA, p.fillB, Shader.TileMode.CLAMP)
        }
        c.drawPath(shape, body)
        c.drawPath(PlatePainter.path(p.shape, m, m, size - u), line(u).apply { color = 0xBFFFFFFF.toInt() })
        val gloss = Path().apply { addOval(5f * u, 2f * u, 31f * u, 17f * u, Path.Direction.CW); op(shape, Path.Op.INTERSECT) }
        val stops = PlateTones.GLOSS
        val shine = fill().apply {
            color = Contrast.OPAQUE_BLACK
            shader = LinearGradient(0f, 2f * u, 0f, 17f * u, IntArray(stops.size / 2) { Contrast.withAlpha(WHITE, (stops[2 * it + 1] * 255).roundToInt()) },
                FloatArray(stops.size / 2) { stops[2 * it] }, Shader.TileMode.CLAMP)
        }
        c.drawPath(gloss, shine)
    }
}
