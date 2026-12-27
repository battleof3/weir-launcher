package dev.cleanroom.launcher.motion

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.ui.AppRowView
import java.util.Locale

/**
 * Task 017 E "contrast in the picture" (debug builds): Home is drawn twice into pictures of the screen's size. In the first
 * every piece of text and every icon's lines is left out, but the text's shadow stays; while doing so, each piece is noted
 * with the pixels it covers. Each is then compared with the lightest and the darkest pixel under it and up to 2 pixels around.
 * The media controls' texts and symbols have their names (task 019 C). [ground]: what the system draws behind Home, for wallpapers
 * the launcher doesn't draw itself.
 */
class ContrastInPicture(private val app: LauncherApp, private val home: Parallax, private val ground: Bitmap? = null) {
    private var media: dev.cleanroom.launcher.media.MediaCard? = null
    private fun mediaName(s: String) = media?.texts?.firstOrNull { s.length > 2 && s.trim('\u2026').trim() in it.second }?.let { "media ${it.first} " } ?: ""

    private class Piece(val name: String, val color: Int, val target: Double, val mask: Bitmap, val at: Rect)

    private val pieces = ArrayList<Piece>()

    /** A canvas that keeps text and icon lines out of its picture and notes them. */
    private inner class Sieve(picture: Bitmap, private val faces: Set<Bitmap>) : Canvas(picture) {
        private fun piece(name: String, color: Int, target: Double, local: RectF, draw: (Canvas, Matrix) -> Unit) {
            @Suppress("DEPRECATION") val m = matrix
            val r = RectF(local); m.mapRect(r)
            val at = Rect(); r.roundOut(at); at.inset(-3, -3)
            val clip = Rect(); if (!getClipBounds(clip)) return
            val c = RectF(clip); m.mapRect(c)
            if (!at.intersect(c.left.toInt(), c.top.toInt(), c.right.toInt(), c.bottom.toInt()) || !at.intersect(0, 0, width, height) || at.isEmpty) return
            val mask = Bitmap.createBitmap(at.width(), at.height(), Bitmap.Config.ARGB_8888)
            val to = Canvas(mask)
            to.translate(-at.left.toFloat(), -at.top.toFloat())
            to.concat(m)
            draw(to, m)
            pieces += Piece(name, color, target, mask, at)
        }

        private fun text(s: String, x: Float, y: Float, paint: Paint, draw: (Canvas, Paint, Float) -> Unit) {
            if (s.isBlank() || Color.alpha(paint.color) < 24) return
            if (paint.style == Paint.Style.STROKE) { draw(this, paint, 0f); return } // an outline lies under the text, it is none
            val w = paint.measureText(s)
            val left = when (paint.textAlign) { Paint.Align.CENTER -> x - w / 2f; Paint.Align.RIGHT -> x - w; else -> x }
            val sp = paint.textSize / app.resources.displayMetrics.scaledDensity
            val large = sp >= 24f || (sp >= 18.5f && paint.typeface?.isBold == true)
            val plain = Paint(paint).apply { clearShadowLayer(); shader = null }
            piece("${mediaName(s)}\"${s.take(28)}\" ${sp.toInt()}sp", paint.color, if (large || s == "★") 3.0 else 4.5, // 014 E1: the strip's star is a mark
                RectF(left, y + paint.ascent(), left + w, y + paint.descent())) { c, _ -> draw(c, plain.apply { color = color or (0xFF shl 24) }, 0f) }
            // The shadow alone: the glyphs are drawn far away and their shadow brought back.
            // (Android 10 and later can be asked for a paint's shadow; the helper runs on the test emulator.)
            val radius = if (android.os.Build.VERSION.SDK_INT >= 29) paint.shadowLayerRadius else 0f
            if (android.os.Build.VERSION.SDK_INT >= 29 && radius > 0f) {
                val only = Paint(paint).apply { setShadowLayer(radius, paint.shadowLayerDx - FAR, paint.shadowLayerDy, paint.shadowLayerColor) }
                draw(this, only, FAR)
            }
        }

        override fun drawText(text: String, x: Float, y: Float, paint: Paint) = if (passing) super.drawText(text, x, y, paint) else text(text, x, y, paint) { c, p, dx -> raw(c) { c.drawText(text, x + dx, y, p) } }
        override fun drawText(text: String, start: Int, end: Int, x: Float, y: Float, paint: Paint) =
            if (passing) super.drawText(text, start, end, x, y, paint) else text(text.substring(start, end), x, y, paint) { c, p, dx -> raw(c) { c.drawText(text, start, end, x + dx, y, p) } }
        override fun drawText(text: CharSequence, start: Int, end: Int, x: Float, y: Float, paint: Paint) =
            if (passing) super.drawText(text, start, end, x, y, paint) else text(text.subSequence(start, end).toString(), x, y, paint) { c, p, dx -> raw(c) { c.drawText(text, start, end, x + dx, y, p) } }
        override fun drawText(text: CharArray, index: Int, count: Int, x: Float, y: Float, paint: Paint) =
            if (passing) super.drawText(text, index, count, x, y, paint) else text(String(text, index, count), x, y, paint) { c, p, dx -> raw(c) { c.drawText(text, index, count, x + dx, y, p) } }
        override fun drawTextRun(text: CharArray, index: Int, count: Int, contextIndex: Int, contextCount: Int, x: Float, y: Float, isRtl: Boolean, paint: Paint) =
            if (passing) super.drawTextRun(text, index, count, contextIndex, contextCount, x, y, isRtl, paint) else text(String(text, index, count), x, y, paint) { c, p, dx -> raw(c) { c.drawTextRun(text, index, count, contextIndex, contextCount, x + dx, y, isRtl, p) } }
        override fun drawTextRun(text: CharSequence, start: Int, end: Int, contextStart: Int, contextEnd: Int, x: Float, y: Float, isRtl: Boolean, paint: Paint) =
            if (passing) super.drawTextRun(text, start, end, contextStart, contextEnd, x, y, isRtl, paint) else text(text.subSequence(start, end).toString(), x, y, paint) { c, p, dx -> raw(c) { c.drawTextRun(text, start, end, contextStart, contextEnd, x + dx, y, isRtl, p) } }

        /** While set, the text calls below draw for real (the shadow alone). */
        private var passing = false
        private fun raw(c: Canvas, draw: () -> Unit) {
            if (c !== this) { draw(); return }
            passing = true
            try { draw() } finally { passing = false }
        }

        override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {
            if (bitmap in faces) { icon(bitmap, src, dst); return }
            super.drawBitmap(bitmap, src, dst, paint)
        }

        override fun drawPath(path: android.graphics.Path, paint: Paint) {
            val symbol = media?.symbols?.firstOrNull { it.second === paint } ?: return super.drawPath(path, paint)
            val box = RectF(); path.computeBounds(box, true)
            piece("media symbol ${symbol.first}", paint.color, 3.0, box) { c, _ -> c.drawPath(path, Paint(paint).apply { color = color or (0xFF shl 24) }) }
        }

        private fun icon(b: Bitmap, src: Rect?, dst: RectF) {
            // The lines' own color: the average of the solid pixels.
            var r = 0L; var g = 0L; var bl = 0L; var n = 0
            val line = IntArray(b.width)
            for (y in 0 until b.height step 2) {
                b.getPixels(line, 0, b.width, 0, y, b.width, 1)
                for (p in line) if (p ushr 24 > 240) { r += p shr 16 and 255; g += p shr 8 and 255; bl += p and 255; n++ }
            }
            if (n == 0) return
            val color = Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
            piece("icon lines", color, 3.0, dst) { c, _ -> c.drawBitmap(b, src, dst, null) }
        }
    }

    fun run(lowTest: Boolean): List<String> {
        val root = home.debugRoot
        val d = app.resources.displayMetrics.density
        // Line icons drawn apart from their plates (parallax on): only those can be told from what they lie on. Full-color icons have no lines.
        val faces = HashSet<Bitmap>()
        fun walk(v: View) {
            if (v is AppRowView) v.entry?.let { e -> app.icons.cached(e)?.takeIf { it.plate.under(it.bmp) }?.let { faces += it.bmp } }
            if (v is dev.cleanroom.launcher.media.MediaCard && v.isShown) media = v
            if (v is ViewGroup) for (n in 0 until v.childCount) walk(v.getChildAt(n))
        }
        walk(root)
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val sieve = Sieve(picture, faces)
        ground?.let { sieve.drawBitmap(it, null, RectF(0f, 0f, root.width.toFloat(), root.height.toFloat()), null) }
        root.background?.draw(sieve)
        draw(sieve, root)
        val out = ArrayList<String>()
        out += "picture ${picture.width}x${picture.height} P=${home.shownP} r=${home.shownR} q=${home.shownQ} art=${home.art?.tag ?: "none"}" +
            if (ground == null && home.art == null && dev.cleanroom.launcher.theme.ThemeManager.current.look.cover == null) " (the system draws the wallpaper, so it is not in this picture: these readings don't count for text over it)" else ""
        if (lowTest) {
            // A deliberately low-contrast case: text in nearly the color of what is under it.
            val under = picture.getPixel(picture.width / 2, picture.height / 2)
            val mask = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
            val at = Rect(picture.width / 2 - 20, picture.height / 2 - 10, picture.width / 2 + 20, picture.height / 2 + 10)
            pieces += Piece("low-contrast test", Contrast.blend(under, Color.GRAY, 0.15f), 4.5, mask, at)
        }
        var fails = 0
        for (p in pieces) {
            val mask = IntArray(p.at.width() * p.at.height())
            p.mask.getPixels(mask, 0, p.at.width(), 0, 0, p.at.width(), p.at.height())
            val w = p.at.width(); val h = p.at.height()
            var light = -1.0; var dark = 2.0; var lc = 0; var dc = 0
            for (y in 0 until h) for (x in 0 until w) {
                var near = false
                loop@ for (dy in -2..2) for (dx in -2..2) {
                    val nx = x + dx; val ny = y + dy
                    if (nx in 0 until w && ny in 0 until h && mask[ny * w + nx] ushr 24 > 96) { near = true; break@loop }
                }
                if (!near) continue
                val c = picture.getPixel(p.at.left + x, p.at.top + y) or (0xFF shl 24)
                val l = Contrast.luminance(c)
                if (l > light) { light = l; lc = c }
                if (l < dark) { dark = l; dc = c }
            }
            if (light < 0) continue
            val onLight = Contrast.ratio(Contrast.over(p.color, lc), lc)
            val onDark = Contrast.ratio(Contrast.over(p.color, dc), dc)
            val bad = minOf(onLight, onDark) < p.target
            if (bad) fails++
            out += String.format(Locale.US, "%s %s: %.2f on lightest, %.2f on darkest, target %.1f (color %08x on %06x/%06x) at %d,%d",
                if (bad) "FAIL" else "ok  ", p.name, onLight, onDark, p.target, p.color, lc and 0xFFFFFF, dc and 0xFFFFFF, p.at.left, p.at.top)
        }
        out += "contrast done: ${pieces.size} pieces, $fails below target"
        return out
    }

    private fun draw(c: Canvas, root: View) = root.draw(c)

    private companion object { const val FAR = 10000f }
}
