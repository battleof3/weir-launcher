package dev.cleanroom.launcher.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect

/** Task 019 A2: a picture scaled to exactly the size it is shown at, cropped at its middle where its shape is another one. */
internal object MediaArt {
    /** The part of [w] x [h] that fills a place of [toW] x [toH]: left, top, width, height. */
    fun crop(w: Int, h: Int, toW: Int, toH: Int): IntArray {
        val cw = minOf(w.toLong(), h.toLong() * toW / toH).toInt().coerceAtLeast(1)
        val ch = minOf(h.toLong(), w.toLong() * toH / toW).toInt().coerceAtLeast(1)
        return intArrayOf((w - cw) / 2, (h - ch) / 2, cw, ch)
    }

    fun fit(source: Bitmap, toW: Int, toH: Int): Bitmap {
        // A picture that lies in the graphics memory can't be drawn here.
        val from = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
        val c = crop(from.width, from.height, toW, toH)
        var part = Rect(c[0], c[1], c[0] + c[2], c[1] + c[3])
        var now = from
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        // By halves: one large step would leave most of the picture's points out.
        while (true) {
            val last = part.width() < 2 * toW * 1.01f || part.height() < 2 * toH * 1.01f
            val w = if (last) toW else part.width() / 2; val h = if (last) toH else part.height() / 2
            val next = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(next).drawBitmap(now, part, Rect(0, 0, w, h), paint)
            if (now !== source) now.recycle()
            if (last) return next
            now = next; part = Rect(0, 0, w, h)
        }
    }
}
