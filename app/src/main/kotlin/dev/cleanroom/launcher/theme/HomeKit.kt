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
    class CoverDrawable(private val color: Int, private val dot: Int, private val stepPx: Float, private val dotPx: Float) : Drawable() {
        private val fill = Paint().apply { this.color = this@CoverDrawable.color }
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = dot }
        override fun draw(c: Canvas) {
            val b = bounds
            c.drawRect(b, fill)
            if (dot == 0 || stepPx <= 0f) return
            // A regular grid, every other row shifted by half a step (reads as a quiet paper texture, not a grid of lines).
            var row = 0
            var y = b.top + stepPx / 2f
            while (y < b.bottom) {
                var x = b.left + (if (row % 2 == 0) stepPx / 2f else stepPx)
                while (x < b.right) { c.drawCircle(x, y, dotPx / 2f, ink); x += stepPx }
                y += stepPx; row++
            }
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

    /** Background of a full-screen layer over Home (app list, search, reorder): the cover, or the given scrim colour. */
    fun layer(c: Context, t: Theme, scrim: Int): Drawable = cover(c, t) ?: ColorDrawable(scrim)

    /**
     * The weather symbols are light artwork for dark grounds. A light theme draws them darker ([SymbolTone.SHADED], Daylight) or as
     * ink, light parts darkest ([SymbolTone.INK], Paper); [faded] (an old value) takes the color out in every theme.
     */
    fun symbolFilter(t: Theme, faded: Boolean): ColorFilter? {
        val m = ColorMatrix()
        if (faded || t.look.symbols == SymbolTone.INK) m.setSaturation(0f)
        when (t.look.symbols) {
            SymbolTone.ARTWORK -> if (!faded) return null
            SymbolTone.SHADED -> m.postConcat(ColorMatrix().apply { setScale(0.52f, 0.56f, 0.66f, 1f) })
            SymbolTone.INK -> m.postConcat(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 262f, 0f, -1f, 0f, 0f, 262f, 0f, 0f, -1f, 0f, 262f, 0f, 0f, 0f, 1f, 0f)))
        }
        return ColorMatrixColorFilter(m)
    }

    /** Width in px of the theme's surface edge (at least one pixel when the theme has one). */
    fun edgePx(c: Context, t: Theme): Int = if (t.look.edge == 0) 0 else maxOf(1, Math.round(ThemeKit.dp(c, t.look.edgeDp)))

    /** A card or sheet surface: filled, rounded, with the theme's edge (none in Default). */
    fun surface(c: Context, t: Theme, color: Int, radiusPx: Float, topOnly: Boolean = false): GradientDrawable {
        val d = if (topOnly) ThemeKit.topRounded(color, radiusPx) else ThemeKit.rounded(color, radiusPx)
        val e = edgePx(c, t)
        if (e > 0) d.setStroke(e, t.look.edge)
        return d
    }

    /**
     * Alpha (0-255) of the veil behind Home's top area and favourites for wallpaper colours [colors] (primary, secondary,
     * tertiary; null when the platform reports none). Default's rule (WallpaperTone.scrimAlpha) unless the theme gives its own
     * range: a dark veil grows with the brightest colour, a light veil with the darkest one. Covered Homes need none.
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
        val k = ((lum - 0.1) / 0.5).coerceIn(0.0, 1.0).toFloat()
        return (l.veilOnDark + (l.veilOnLight - l.veilOnDark) * k).toInt().coerceIn(0, 255)
    }

    /** Paints for a Glass plate, set once per theme. */
    class PlatePainter(c: Context, p: Plate) {
        private val d = ThemeKit.dp(c, 1f)
        val radius = p.radiusDp * d
        // The soft shadow below is the fill's own shadow (drawn on Android 9+, where shapes get shadows on the GPU).
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.fill; setShadowLayer(6f * d, 0f, 2f * d, p.shadow) }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = p.edge }
        private val high = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * d; color = p.highlight }
        private val r = RectF()
        private var shadeTop = Float.NaN; private var shadeRad = 0f

        /** Draws the plate in [rect]: soft shadow below, see-through fill, thin light edge, a light line along the top inside. */
        fun draw(c: Canvas, rect: RectF, rad: Float = radius) {
            c.drawRoundRect(rect, rad, rad, fill)
            r.set(rect.left + d / 2f, rect.top + d / 2f, rect.right - d / 2f, rect.bottom - d / 2f)
            c.drawRoundRect(r, rad, rad, edge)
            // The inner highlight: the top edge only, clipped to the plate's upper part.
            val save = c.save()
            c.clipRect(rect.left, rect.top, rect.right, rect.top + rad)
            r.set(rect.left + 1.5f * d, rect.top + 1.5f * d, rect.right - 1.5f * d, rect.bottom - 1.5f * d)
            // The light fades out down the sides instead of ending in a cut.
            if (shadeTop != rect.top || shadeRad != rad) {
                shadeTop = rect.top; shadeRad = rad
                high.shader = android.graphics.LinearGradient(0f, rect.top, 0f, rect.top + rad, high.color, Contrast.withAlpha(high.color, 0), android.graphics.Shader.TileMode.CLAMP)
            }
            c.drawRoundRect(r, rad - d, rad - d, high)
            c.restoreToCount(save)
        }
    }
}
