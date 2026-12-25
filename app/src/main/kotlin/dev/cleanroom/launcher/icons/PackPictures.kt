package dev.cleanroom.launcher.icons

import android.annotation.SuppressLint
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.DisplayMetrics
import android.util.TypedValue
import org.xmlpull.v1.XmlPullParser

/**
 * Task 011 C2: the only way a drawable of an icon pack is loaded. Resources are read as data: a drawable that names a class is
 * refused, and a picture's size is read before anything is decoded, so that a very large one can't exhaust the memory.
 */
object PackPictures {
    /** Up to this many decoded pixels a picture is the platform's to load. */
    const val MAX_PIXELS = 2048L * 2048
    /** A larger one is decoded down to at most this side; one with a side above [MAX_SIDE] is not used at all. */
    const val TARGET_SIDE = 1024
    const val MAX_SIDE = 8192
    private const val MAX_DEPTH = 8

    /**
     * How a [width] x [height] file of a [density] folder is decoded on a screen of [screenDpi]: 0 = not at all, 1 = as the
     * platform does, else the sample size to decode it with, unscaled.
     */
    fun plan(width: Int, height: Int, density: Int, screenDpi: Int): Int {
        if (width <= 0 || height <= 0) return 0
        val from = when (density) { TypedValue.DENSITY_NONE -> 0; TypedValue.DENSITY_DEFAULT -> DisplayMetrics.DENSITY_DEFAULT; else -> density }
        // The platform scales a file of a density folder to the screen's density as it decodes it (anydpi and nodpi: not).
        val scale = if (from == 0 || from >= 0xfffe || screenDpi <= 0) 1.0 else screenDpi.toDouble() / from
        if (width * scale * height * scale <= MAX_PIXELS) return 1
        val side = maxOf(width, height)
        if (side > MAX_SIDE) return 0
        var sample = 1
        while (side / sample > TARGET_SIDE) sample *= 2
        return maxOf(sample, 2) // 2: a file that is small itself and large only once scaled
    }

    /** The pack's drawable [id], or null when it can't or must not be loaded. */
    @SuppressLint("UseCompatLoadingForDrawables")
    fun load(res: Resources, id: Int): Drawable? = try {
        val v = TypedValue()
        res.getValue(id, v, true)
        val path = if (v.type == TypedValue.TYPE_STRING) v.string?.toString() else null
        when {
            path == null -> res.getDrawable(id, null) // a color
            path.endsWith(".xml") -> if (fits(res, id, HashSet(), LongArray(1), 0)) res.getDrawable(id, null) else null
            else -> {
                val o = bounds(res, id)
                when (val sample = plan(o.outWidth, o.outHeight, v.density, res.displayMetrics.densityDpi)) {
                    0 -> null
                    1 -> res.getDrawable(id, null)
                    else -> res.openRawResource(id).use { s ->
                        BitmapFactory.decodeStream(s, null, BitmapFactory.Options().apply { inSampleSize = sample; inScaled = false })
                    }?.let { BitmapDrawable(res, it) }
                }
            }
        }
    } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null } catch (e: StackOverflowError) { null }

    private fun bounds(res: Resources, id: Int) = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        res.openRawResource(id).use { BitmapFactory.decodeStream(it, null, this) }
    }

    /**
     * Whether the XML drawable [id] may be loaded: no class named in it, and the pictures it refers to (through further XML
     * drawables too) are each small enough for the platform to load, and not too much all together.
     */
    private fun fits(res: Resources, id: Int, seen: HashSet<Int>, total: LongArray, depth: Int): Boolean {
        if (!seen.add(id)) return true
        val v = TypedValue()
        res.getValue(id, v, true)
        val path = if (v.type == TypedValue.TYPE_STRING) v.string?.toString() ?: return true else return true
        if (!path.endsWith(".xml")) {
            val o = bounds(res, v.resourceId.takeIf { it != 0 } ?: id)
            if (o.outWidth <= 0) return true // not a picture (the platform can't decode it either)
            if (plan(o.outWidth, o.outHeight, v.density, res.displayMetrics.densityDpi) != 1) return false
            total[0] += o.outWidth.toLong() * o.outHeight
            return total[0] <= 2 * MAX_PIXELS
        }
        if (depth >= MAX_DEPTH) return false
        res.getXml(id).use { p ->
            while (true) {
                val event = p.next()
                if (event == XmlPullParser.END_DOCUMENT) return true
                if (event != XmlPullParser.START_TAG) continue
                if ('.' in p.name || p.getAttributeValue(null, "class") != null) return false
                for (i in 0 until p.attributeCount) {
                    val ref = p.getAttributeResourceValue(i, 0)
                    if (ref == 0) continue
                    val type = try { res.getResourceTypeName(ref) } catch (e: Resources.NotFoundException) { continue }
                    if ((type == "drawable" || type == "mipmap" || type == "raw") && !fits(res, ref, seen, total, depth + 1)) return false
                }
            }
        }
    }
}
