package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable

/**
 * Task 008: drawing helpers for the six themes' extra values ([Look]): the cover over the wallpaper, surface edges, the veil's
 * strength, Glass plates. With Default's values each helper gives exactly what the surfaces drew before.
 */
object HomeKit {
    /** Paper's dots / Pure black's plain black over the whole surface (Home, app list, search). */
    /** 017 A: the moving dots' picture, one for every cover on screen; freed with the other layers. */
    private var dots: android.graphics.Bitmap? = null
    private var dotsKey = ""
    fun freeDots() { dots = null }

    class CoverDrawable(private val color: Int, private val dot: Int, private val stepPx: Float, private val dotPx: Float) : Drawable() {
        private val fill = Paint().apply { this.color = this@CoverDrawable.color }
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = dot }
        override fun draw(c: Canvas) {
            val b = bounds
            c.drawRect(b, fill)
            if (dot == 0 || stepPx <= 0f) return
            val dx = dev.cleanroom.launcher.ui.Fx.dotsX; val dy = dev.cleanroom.launcher.ui.Fx.dotsY
            if (dx != 0f || dy != 0f) { // 017 A4: the dots move; drawn once into a picture that is only moved
                c.drawBitmap(field(b.width(), b.height()), b.left - pad() + dx, b.top - pad() + dy, ink)
                return
            }
            // A regular grid, every other row shifted by half a step (reads as a quiet paper texture, not a grid of lines).
            var row = 0
            var y = b.top + stepPx / 2f
            while (y < b.bottom) {
                var x = b.left + (if (row % 2 == 0) stepPx / 2f else stepPx)
                while (x < b.right) { c.drawCircle(x, y, dotPx / 2f, ink); x += stepPx }
                y += stepPx; row++
            }
        }
        /** The room around the picture of the dots, beyond the largest shift. */
        private fun pad() = 6f * stepPx
        private fun field(w: Int, h: Int): android.graphics.Bitmap {
            val key = "$w,$h,$stepPx,$dotPx"
            dots?.let { if (dotsKey == key) return it }
            val pad = pad()
            val bmp = android.graphics.Bitmap.createBitmap(w + 2 * pad.toInt(), h + 2 * pad.toInt(), android.graphics.Bitmap.Config.ALPHA_8)
            val into = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            // The same grid as at rest, carried on past every edge (six steps are three rows of each shift).
            var row = -6
            var y = stepPx / 2f - 6 * stepPx + pad
            while (y < bmp.height) {
                var x = (if (Math.floorMod(row, 2) == 0) stepPx / 2f else stepPx) - 6 * stepPx + pad
                while (x < bmp.width) { into.drawCircle(x, y, dotPx / 2f, p); x += stepPx }
                y += stepPx; row++
            }
            dots = bmp; dotsKey = key
            return bmp
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
    }

    /** The cover of [t] (null when the wallpaper shows). */
    fun cover(c: Context, t: Theme): Drawable? {
        val col = t.look.cover ?: return null
        return CoverDrawable(col, t.look.coverDot, ThemeKit.dp(c, t.look.coverDotStepDp), ThemeKit.dp(c, t.look.coverDotDp))
    }

    /** Background of a full-screen layer over Home (app list, search, reorder): the cover, or the given scrim color. */
    fun layer(c: Context, t: Theme, scrim: Int): Drawable = cover(c, t) ?: ColorDrawable(scrim)

    /**
     * The weather symbols are light artwork for dark grounds. A light theme draws them darker ([SymbolTone.SHADED], Daylight) or as
     * ink, light parts darkest ([SymbolTone.INK], Paper); [faded] (an old value) takes the color out in every theme.
     */
    fun symbolFilter(t: Theme, faded: Boolean): ColorFilter? {
        val m = ColorMatrix()
        if (faded || t.look.symbols == SymbolTone.INK || t.look.symbols == SymbolTone.LIGHT_INK) m.setSaturation(0f)
        when (t.look.symbols) {
            SymbolTone.ARTWORK -> if (!faded) return null
            SymbolTone.LIGHT_INK -> Unit
            SymbolTone.SHADED -> m.postConcat(ColorMatrix().apply { setScale(0.52f, 0.56f, 0.66f, 1f) })
            SymbolTone.INK -> m.postConcat(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 262f, 0f, -1f, 0f, 0f, 262f, 0f, 0f, -1f, 0f, 262f, 0f, 0f, 0f, 1f, 0f)))
        }
        return ColorMatrixColorFilter(m)
    }

    /** Width in px of the theme's surface edge (at least one pixel when the theme has one). */
    fun edgePx(c: Context, t: Theme): Int = if (t.look.edge == 0) 0 else maxOf(1, Math.round(ThemeKit.dp(c, t.look.edgeDp)))

    /** A card or sheet surface: filled, rounded, with the theme's edge (none in Default). */
    fun surface(c: Context, t: Theme, color: Int, radiusPx: Float, topOnly: Boolean = false, trim: Boolean = true): Drawable {
        val d = if (topOnly) ThemeKit.topRounded(color, radiusPx) else ThemeKit.rounded(color, radiusPx)
        val e = edgePx(c, t)
        if (e > 0) d.setStroke(e, t.look.edge)
        // Task 016: fringes, gloss, stitches or a soft shadow, on sheets and cards (not on fields and buttons).
        val m = t.look.materials?.trim
        return if (trim && m != null) PanelPainters.surface(c, m, d, radiusPx, topOnly) else d
    }

    /**
     * Task 025 A3: a card on a settings page: the theme's [surface], opaque. A theme whose surface can't be told from the page, and that has no edge of
     * its own, gets an edge in its line color.
     */
    fun settingsCard(c: Context, t: Theme, radiusPx: Float): Drawable {
        val d = surface(c, t, cardColor(t), radiusPx)
        val edge = cardEdge(t)
        if (edgePx(c, t) == 0 && t.look.materials?.trim == null && edge != null && d is android.graphics.drawable.GradientDrawable) d.setStroke(maxOf(1, Math.round(ThemeKit.dp(c, 1f))), edge)
        return d
    }
    /** The edge a card needs because its surface looks like the page; the theme's line color, or its secondary text's where that is too faint too. */
    fun cardEdge(t: Theme): Int? = if (Contrast.ratio(cardColor(t), t.colors.background) >= CARD_APART) null else
        t.colors.divider.takeIf { Contrast.ratio(Contrast.over(it, cardColor(t)), t.colors.background) >= EDGE_APART } ?: Contrast.withAlpha(t.colors.textSecondary, 0x66)
    /** What a settings card's text stands on. */
    fun cardColor(t: Theme): Int = Contrast.over(t.colors.surface, t.colors.background)
    /** A field on a settings card. Where its fill can't be told from the card's, and the theme gives it no edge, a line marks it (QA r41 part B, F3). */
    fun cardField(c: Context, t: Theme): Drawable {
        val d = surface(c, t, t.colors.field, ThemeKit.dp(c, t.shapes.fieldDp), trim = false)
        if (fieldNeedsEdge(t) && d is android.graphics.drawable.GradientDrawable) d.setStroke(maxOf(1, Math.round(ThemeKit.dp(c, 1f))), fieldEdge(t))
        return d
    }
    fun fieldNeedsEdge(t: Theme) = Contrast.ratio(Contrast.over(t.colors.field, cardColor(t)), cardColor(t)) < FIELD_APART
    /** The theme's line color where it is seen on the card, else its secondary text's. */
    fun fieldEdge(t: Theme): Int = t.colors.divider.takeIf { Contrast.ratio(Contrast.over(it, cardColor(t)), cardColor(t)) >= EDGE_APART } ?: Contrast.withAlpha(t.colors.textSecondary, 0x99)
    const val FIELD_APART = 1.25
    const val CARD_APART = 1.12
    const val EDGE_APART = 1.5

    /** What is drawn behind each favorite row of [t]: Frosted glass's plate, Glass's pane, Aero's gloss; null = nothing. */
    fun rowPanel(c: Context, t: Theme): PanelPainter? = t.look.plate?.let { PlatePainter(c, it) } ?: t.look.materials?.row?.let { PanelPainters.panel(c, it) }
    fun rowGapDp(t: Theme): Float = t.look.plate?.gapDp ?: t.look.materials?.gapDp ?: 0f

    /** What the strip's letters lie on. */
    fun stripPanel(c: Context, t: Theme): PanelPainter? = t.look.plate?.let { PlatePainter(c, it) } ?: t.look.materials?.strip?.let { PanelPainters.panel(c, it) }

    /**
     * Task 020 C2: the larger strip's letters at rest have the color of the labels, unless the theme's own panel or groove under them
     * leaves that less than 4.5:1 over some wallpaper; then they keep the theme's color for the strip.
     */
    fun stripLetters(t: Theme): Int {
        val panel: (Int) -> List<Int> = t.look.plate?.let { p -> { below: Int -> listOf(Contrast.over(p.fill, below)) } }
            ?: t.look.materials?.strip?.let { s -> { below: Int -> s.grounds(below) } } ?: return t.colors.homeText
        val below = homeGrounds(t) + Legibility.over(t.colors.scrimList, Legibility.WALLPAPERS)
        return if (below.all { b -> panel(b).all { Contrast.ratio(t.colors.homeText, it) >= Legibility.TEXT } }) t.colors.homeText else t.colors.stripText
    }

    /** Home behind its content: wallpapers from black to white, each under the veil it gets; or the cover. */
    fun homeGrounds(t: Theme): List<Int> = t.look.cover?.let { listOf(it) } ?: (0..255 step 15).map { g ->
        val wall = (0xFF shl 24) or (g * 0x010101) // theme-ok: test grays
        val lum = Contrast.luminance(wall)
        val strength = if (t.look.veilOnDark < 0) veilStrength(0x40, 0x8C, lum) else veilStrength(t.look.veilOnDark, t.look.veilOnLight, lum)
        Contrast.over(Contrast.withAlpha(t.colors.homeVeil, strength), wall)
    }

    /**
     * Task 029 A1: a quiet mark on Home, in the theme's secondary text color, moved where that isn't 3:1 on every wallpaper, and never clearer than
     * the clock's text. [onTile]: on a card of the clock (Glance's tile) instead of the wallpaper itself.
     */
    fun quietMark(t: Theme, onTile: Boolean): Int {
        val grounds = if (onTile) homeGrounds(t).flatMap { Legibility.over(t.colors.card, listOf(it)) }.distinct() else homeGrounds(t)
        val c = Legibility.fit("refresh arrow", t.colors.textSecondary, grounds, Legibility.MARK)
        return if (grounds.any { Contrast.ratio(c, it) > Contrast.ratio(t.colors.homeText, it) }) t.colors.homeText else c
    }

    /** The shadow (or halo) under text on a panel (016 B): setShadowLayer takes a radius, whose standard deviation is 0.57735 x radius + 0.5. */
    fun shade(p: android.graphics.Paint, c: Context, s: TextShade) =
        p.setShadowLayer(((ThemeKit.dp(c, s.blur) - 0.5f) / 0.57735f).coerceAtLeast(0.01f), 0f, ThemeKit.dp(c, s.down), s.color)

    /**
     * Alpha (0-255) of the veil behind Home's top area and favorites for wallpaper colors [colors] (primary, secondary,
     * tertiary; null when the platform reports none). Default's rule (WallpaperTone.scrimAlpha) unless the theme gives its own
     * range: a dark veil grows with the brightest color, a light veil with the darkest one. Covered Homes need none.
     */
    fun veilAlpha(t: Theme, supportsDarkText: Boolean, colors: List<Int>?, defaultRule: () -> Int): Int {
        val l = t.look
        if (l.cover != null) return 0
        if (l.veilOnDark < 0 || l.veilOnLight < 0) return defaultRule()
        val lightVeil = Contrast.luminance(t.colors.homeVeil) > 0.5
        val lums = colors?.map { Contrast.luminance(it) }
        val lum = when {
            lums.isNullOrEmpty() -> if (lightVeil) 0.0 else 1.0 // nothing known: the strongest veil
            lightVeil -> lums.min()
            supportsDarkText -> 1.0
            else -> lums.max()
        }
        return veilStrength(l.veilOnDark, l.veilOnLight, lum)
    }

    /** The veil's alpha over a wallpaper of the luminance [lum], between its two ends. */
    fun veilStrength(onDark: Int, onLight: Int, lum: Double): Int =
        (onDark + (onLight - onDark) * ((lum - 0.1) / 0.5).coerceIn(0.0, 1.0).toFloat()).toInt().coerceIn(0, 255)

    /**
     * Draws Glass plates: a soft shadow below, a see-through fill, a thin light edge and a light line along the top inside. The
     * look is painted once into a small picture (per radius) and stretched from its middle like a nine-patch, because a blurred
     * shadow drawn for every row in every frame made scrolling slower than in Default.
     */
    class PlatePainter(c: Context, private val p: Plate) : PanelPainter {
        private val d = ThemeKit.dp(c, 1f)
        override val radius = p.radiusDp * d
        private val paint = Paint()
        private val flat = Paint()
        private val src = android.graphics.Rect()
        private val dst = android.graphics.Rect()
        private val xs = IntArray(4); private val ys = IntArray(4); private val cut = IntArray(4)
        private var tile: Tile? = null

        private class Tile(val plate: Plate, val d: Float, val rad: Int, val pad: Int, val bitmap: android.graphics.Bitmap) {
            val middle = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        }

        private val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

        override fun ribbon(c: Canvas, path: android.graphics.Path, width: Float, alpha: Int) {
            band.strokeWidth = width; band.color = Contrast.withAlpha(p.fill, (p.fill ushr 24) * alpha / 255)
            c.drawPath(path, band)
        }

        override fun draw(c: Canvas, rect: RectF, rad: Float, alpha: Int) {
            paint.alpha = alpha
            val rr = Math.round(rad).coerceAtLeast(1)
            val t = tile?.takeIf { it.rad == rr } ?: tileFor(rr).also { tile = it }
            val corner = t.pad + rr
            cut[0] = 0; cut[1] = corner; cut[2] = corner + MID; cut[3] = t.bitmap.width
            val l = Math.round(rect.left); val tp = Math.round(rect.top)
            val r = maxOf(Math.round(rect.right), l + 2 * rr); val b = maxOf(Math.round(rect.bottom), tp + 2 * rr)
            xs[0] = l - t.pad; xs[1] = l + rr; xs[2] = r - rr; xs[3] = r + t.pad
            ys[0] = tp - t.pad; ys[1] = tp + rr; ys[2] = b - rr; ys[3] = b + t.pad
            for (y in 0 until 3) for (x in 0 until 3) {
                if (x == 1 && y == 1) { // the middle is one flat color: a plain rectangle costs less than a stretched picture
                    flat.color = Contrast.withAlpha(t.middle, (t.middle ushr 24) * alpha / 255)
                    c.drawRect(xs[1].toFloat(), ys[1].toFloat(), xs[2].toFloat(), ys[2].toFloat(), flat)
                    continue
                }
                src.set(cut[x], cut[y], cut[x + 1], cut[y + 1]); dst.set(xs[x], ys[y], xs[x + 1], ys[y + 1])
                if (!dst.isEmpty) c.drawBitmap(t.bitmap, src, dst, paint)
            }
        }

        private fun tileFor(rad: Int): Tile {
            synchronized(tiles) {
                tiles.firstOrNull { it.rad == rad && it.plate == p && it.d == d }?.let { return it }
                val t = paintTile(rad)
                if (tiles.size >= KEPT) tiles.removeAt(0)
                tiles += t
                return t
            }
        }

        private fun paintTile(rad: Int): Tile {
            val pad = Math.ceil(9.0 * d).toInt()
            val n = 2 * (pad + rad) + MID
            val bmp = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.fill; setShadowLayer(6f * d, 0f, 2f * d, p.shadow) }
            val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = p.edge }
            val lo = pad.toFloat(); val hi = (n - pad).toFloat(); val r = rad.toFloat()
            // The highlight: along the top edge only, fading out down the sides.
            val high = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 1.5f * d; color = p.highlight
                shader = android.graphics.LinearGradient(0f, lo, 0f, lo + r, p.highlight, Contrast.withAlpha(p.highlight, 0), android.graphics.Shader.TileMode.CLAMP)
            }
            c.drawRoundRect(lo, lo, hi, hi, r, r, fill)
            c.drawRoundRect(lo + d / 2f, lo + d / 2f, hi - d / 2f, hi - d / 2f, r, r, edge)
            c.drawRoundRect(lo + 1.5f * d, lo + 1.5f * d, hi - 1.5f * d, hi - 1.5f * d, r - d, r - d, high)
            return Tile(p, d, rad, pad, bmp)
        }

        private companion object {
            /** Width of the stretched middle, px. */
            const val MID = 2
            /** Pictures kept: rows, strip, dot button and the theme previews. */
            const val KEPT = 6
            val tiles = ArrayList<Tile>()
        }
    }
}
