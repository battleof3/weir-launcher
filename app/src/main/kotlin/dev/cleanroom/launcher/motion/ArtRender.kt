package dev.cleanroom.launcher.motion

import android.graphics.Bitmap
import android.graphics.RectF
import dev.cleanroom.launcher.theme.Cover
import dev.cleanroom.launcher.theme.Layer
import dev.cleanroom.launcher.theme.Rgba
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.Wallpaper
import dev.cleanroom.launcher.theme.WallpaperRenderer
import dev.cleanroom.launcher.theme.WallpapersCool
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Task 017 A3: a wallpaper's layers, each run that moves together drawn once into a picture of its own by the wallpaper
 * renderer, cropped to what it covers. Soft layers are kept at a lower resolution, layers of one color as their coverage
 * alone. Background thread only.
 */
internal object ArtRender {
    class Picture(val group: Amounts.Group, val bitmap: Bitmap, /** Where it lies on screen at rest, px. */ val at: RectF, /** For [Bitmap.Config.ALPHA_8]. */ val color: Int)

    /** The layers for a screen of [width] x [height], base first. The fringes of Glass's [pane] move by themselves and are not in them. */
    class Art(val wallpaper: Wallpaper, val width: Int, val height: Int, val pictures: List<Picture>, val pane: WallpapersCool.Square?,
        /** The pane's fringes at rest as the renderer draws them; moved, they are drawn as shapes. */
        val rest: Picture?) {
        val scale = Cover(width, height).scale
        val bytes get() = pictures.sumOf { it.bitmap.allocationByteCount.toLong() } + (rest?.bitmap?.allocationByteCount?.toLong() ?: 0L)
        fun free() { for (p in pictures) p.bitmap.recycle(); rest?.bitmap?.recycle() }
    }

    /** The resolution a layer is kept at: smooth ones are stretched without a visible difference. */
    private fun resolution(l: Layer): Float = when (l) {
        is Layer.Fill, is Layer.FrameGradient, is Layer.Vignette -> 0.25f
        is Layer.Shape -> if (l.sigma >= 40f) 0.125f else if (l.sigma >= 12f) 0.25f else 1f
        is Layer.RadialDisc -> if (l.stops.last().color.a == 0f) 0.25f else 1f // a glow that fades out, not a disc with an edge
        is WallpapersCool.Band, is WallpapersCool.Streak -> 0.25f
        else -> 1f
    }

    fun render(w: Wallpaper, width: Int, height: Int): Art {
        val cover = Cover(width, height)
        val pane = if (w.themeId == Themes.GLASS_ID) w.layers.filterIsInstance<WallpapersCool.Square>().firstOrNull() else null
        val pictures = ArrayList<Picture>()
        for (g in Amounts.art(w)) {
            val layers = w.layers.slice(g.layers).map { if (it === pane) pane.copy(fringe1 = NONE, fringe2 = NONE) else it }
            val base = g.name == "base"
            val res = if (layers.all { resolution(it) < 1f }) layers.maxOf { resolution(it) } else 1f
            // Room for the largest shift this group makes: P from -0.35 to 1.35, and the tilt.
            val mx = if (base) 0f else ceil(abs(g.tiltX) * cover.scale) + 2f
            val my = if (base) 0f else ceil((abs(g.amount) * 1.35f + abs(g.tiltY)) * cover.scale) + 2f
            picture(g, layers, cover, width, height, mx, my, res, base)?.let { pictures += it }
        }
        val rest = pane?.let { picture(Amounts.Group("fringes", 0..0, 0f, 0f, 0f), listOf(it.copy(color = NONE)), cover, width, height, 2f, 2f, 1f, false) }
        return Art(w, width, height, pictures, pane, rest)
    }

    private fun picture(g: Amounts.Group, layers: List<Layer>, cover: Cover, width: Int, height: Int, mx: Float, my: Float, res: Float,
                        base: Boolean): Picture? {
        val pw = ceil((width + 2 * mx) * res).toInt()
        val ph = ceil((height + 2 * my) * res).toInt()
        val pixels = IntArray(pw * ph)
        val painters = WallpaperRenderer.painters(Wallpaper("", "", 0, layers))
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 3)
        var failure: Throwable? = null
        val workers = (0 until threads).map { n ->
            Thread({
                try {
                    val row = WallpaperRenderer.Row(pw, cover.scale * res, (cover.offX + mx) * res, (cover.offY + my) * res)
                    row.cover = FloatArray(pw)
                    for (py in ph * n / threads until ph * (n + 1) / threads) {
                        row.y = (py + 0.5f - row.offY) / row.scale
                        row.clear()
                        for (p in painters) p.paint(row)
                        val a = row.cover!!
                        for (i in 0 until pw) {
                            val alpha = (a[i] * 255f + 0.5f).toInt().coerceIn(0, 255)
                            if (alpha == 0) continue
                            val k = 1f / a[i]
                            pixels[py * pw + i] = (alpha shl 24) or ((row.r[i] * k + 0.5f).toInt().coerceIn(0, 255) shl 16) or
                                ((row.g[i] * k + 0.5f).toInt().coerceIn(0, 255) shl 8) or (row.b[i] * k + 0.5f).toInt().coerceIn(0, 255)
                        }
                    }
                } catch (e: Throwable) { failure = e }
            }, "art-$n").apply { priority = Thread.NORM_PRIORITY - 1; start() }
        }
        workers.forEach { it.join() }
        failure?.let { throw it }

        // Cropped to what is covered (the base keeps the screen).
        var left = pw; var top = ph; var right = 0; var bottom = 0
        var first = 0; var oneColor = true
        for (y in 0 until ph) for (x in 0 until pw) {
            val p = pixels[y * pw + x]
            if (p ushr 24 == 0) continue
            if (x < left) left = x
            if (x >= right) right = x + 1
            if (y < top) top = y
            bottom = y + 1
            if (first == 0) first = p
            else if (oneColor && (p ushr 24) > 8 && far(p, first)) oneColor = false
        }
        if (right <= left) return null
        if (base) { left = 0; top = 0; right = pw; bottom = ph }
        else { left = max(0, left - 1); top = max(0, top - 1); right = min(pw, right + 1); bottom = min(ph, bottom + 1) }
        val w = right - left; val h = bottom - top
        val at = RectF(left / res - mx, top / res - my, right / res - mx, bottom / res - my)
        val bitmap: Bitmap
        if (oneColor && !base) {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
            val stride = bitmap.rowBytes
            val bytes = ByteArray(stride * h)
            for (y in 0 until h) for (x in 0 until w) bytes[y * stride + x] = (pixels[(y + top) * pw + x + left] ushr 24).toByte()
            bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        } else {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, top * pw + left, pw, 0, 0, w, h)
            if (base) bitmap.setHasAlpha(false)
        }
        bitmap.prepareToDraw()
        return Picture(g, bitmap, at, first or (0xFF shl 24))
    }

    private fun far(a: Int, b: Int) = abs((a shr 16 and 255) - (b shr 16 and 255)) > 2 || abs((a shr 8 and 255) - (b shr 8 and 255)) > 2 ||
        abs((a and 255) - (b and 255)) > 2

    private val NONE = Rgba(0f, 0f, 0f, 0f)
}
