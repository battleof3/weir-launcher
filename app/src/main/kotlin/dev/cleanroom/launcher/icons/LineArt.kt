package dev.cleanroom.launcher.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.util.Log
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Task 015 A1, C: what the launcher reads from drawn line art: its color, whether it is a single one, and how far it reaches. */
object LineArt {
    /** Pixels less solid than this belong to an antialiased edge. */
    private const val SOLID = 160

    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    /** The average color of the solid pixels (of all visible ones when a line is too thin to have any). */
    fun color(b: Bitmap): Int = color(pixels(b))
    fun color(px: IntArray): Int {
        for (limit in intArrayOf(SOLID, 1)) {
            var r = 0L; var g = 0L; var bl = 0L; var n = 0
            for (p in px) if ((p ushr 24) >= limit) { r += (p shr 16) and 255; g += (p shr 8) and 255; bl += p and 255; n++ }
            if (n > 0) return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (bl / n).toInt()
        }
        return 0
    }

    /** Nearly all solid pixels share one color (010 B2's judgment, for one icon). */
    fun single(b: Bitmap): Boolean = single(pixels(b))
    fun single(px: IntArray): Boolean {
        val m = color(px); if (m == 0) return false
        var n = 0; var off = 0
        for (p in px) if ((p ushr 24) >= SOLID) { n++; if (distance(p, m) > 48) off++ }
        return off <= n * 0.03
    }

    private fun distance(a: Int, b: Int) = max(abs(((a shr 16) and 255) - ((b shr 16) and 255)), max(abs(((a shr 8) and 255) - ((b shr 8) and 255)), abs((a and 255) - (b and 255))))

    /** A color with a hue of its own; the others are white, black or gray (C2). */
    fun hued(c: Int): Boolean { val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255; return max(r, max(g, b)) - min(r, min(g, b)) > 24 }

    /** What lines on this background are checked against: its color, or its darkest and lightest where it has several. */
    fun grounds(b: Bitmap): List<Int> {
        val px = pixels(b)
        if (single(px)) return listOf(color(px))
        var lo = 0; var hi = 0; var least = 256 * 1000; var most = -1
        for (p in px) if ((p ushr 24) >= SOLID) {
            val y = ((p shr 16) and 255) * 213 + ((p shr 8) and 255) * 715 + (p and 255) * 72
            if (y < least) { least = y; lo = p }; if (y > most) { most = y; hi = p }
        }
        return if (most < 0) emptyList() else listOf(lo or (0xFF shl 24), hi or (0xFF shl 24))
    }

    /** The larger side of what is drawn, as a share of the box; 0 when nothing is. */
    fun extent(b: Bitmap): Float {
        val w = b.width; val px = pixels(b)
        var x0 = w; var x1 = -1; var y0 = b.height; var y1 = -1
        for (i in px.indices) if ((px[i] ushr 24) >= 64) { val x = i % w; val y = i / w; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
        return if (x1 < 0) 0f else max(x1 - x0 + 1, y1 - y0 + 1).toFloat() / w
    }
}

/**
 * What a sample of a pack's icons shows, worked out once for each version and kept in a small file next to its index: how much of
 * the box its line art takes ([extent], one value for the whole pack, 015 A3), and its line color without and with the night flag.
 */
data class PackArt(val extent: Float, val day: Int, val night: Int) {
    companion object {
        private const val FORMAT = "1"
        private const val SAMPLE = 16
        private const val PX = 72
        private val known = java.util.concurrent.ConcurrentHashMap<String, PackArt>()

        /** Not on the main thread. */
        fun of(c: Context, pkg: String, stamp: String): PackArt {
            val key = "$pkg@$stamp"
            known[key]?.let { return it }
            return synchronized(this) { known[key] ?: (read(c, pkg, stamp) ?: measure(c, pkg, stamp)).also { known[key] = it } }
        }

        private fun file(c: Context, pkg: String) = File(PackIndex.dir(c), "$pkg.art")

        private fun read(c: Context, pkg: String, stamp: String): PackArt? = try {
            file(c, pkg).takeIf { it.exists() }?.readText()?.split(';')?.takeIf { it.size == 5 && it[0] == FORMAT && it[1] == stamp }
                // An extent that is not one (NaN, zero, huge) would scale the icons away: measured again.
                ?.let { s -> s[2].toFloat().takeIf { it in 0.4f..1f }?.let { PackArt(it, Integer.parseUnsignedInt(s[3], 16), Integer.parseUnsignedInt(s[4], 16)) } }
        } catch (e: Exception) { null }

        private fun measure(c: Context, pkg: String, stamp: String): PackArt {
            val names = PackIndex.names(c, pkg)?.let { all -> val step = max(1, all.size / SAMPLE); all.filterIndexed { i, _ -> i % step == 0 }.take(SAMPLE) } ?: emptyList()
            val extents = ArrayList<Float>()
            fun color(night: Boolean): Int {
                val res = try { PackIndex.resources(c, pkg, night) } catch (e: Exception) { return 0 }
                val colors = ArrayList<Int>()
                for (n in names) try {
                    val id = res.getIdentifier(n, "drawable", pkg); if (id == 0) continue
                    var d = PackPictures.load(res, id) ?: continue
                    val b = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888)
                    if (d is AdaptiveIconDrawable) { d = d.foreground ?: continue; d.setBounds(-PX / 4, -PX / 4, PX * 5 / 4, PX * 5 / 4) } else d.setBounds(0, 0, PX, PX)
                    d.draw(Canvas(b))
                    if (!night) LineArt.extent(b).takeIf { it > 0f }?.let { extents += it }
                    LineArt.color(b).takeIf { it != 0 }?.let { colors += it }
                    b.recycle()
                } catch (e: Exception) { continue }
                return colors.sortedBy { ((it shr 16) and 255) + ((it shr 8) and 255) + (it and 255) }.getOrNull(colors.size / 2) ?: 0
            }
            val day = color(false); val night = color(true)
            // The middle one: a few icons that reach further, or less far, don't change the pack's scale.
            val a = PackArt((extents.sorted().getOrNull(extents.size / 2) ?: 0.9f).coerceIn(0.4f, 1f), day.or(0xFF shl 24), night.or(0xFF shl 24))
            try { file(c, pkg).writeText(listOf(FORMAT, stamp, a.extent, Integer.toHexString(a.day), Integer.toHexString(a.night)).joinToString(";")) } catch (e: Exception) { }
            Log.i(PackIndex.TAG, "line art of $pkg: $a")
            return a
        }
    }
}
