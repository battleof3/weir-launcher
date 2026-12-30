package dev.cleanroom.launcher.dot

import android.content.Context
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.annotation.DrawableRes
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.icons.PackIconSource
import dev.cleanroom.launcher.model.AppEntry
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.LinkedHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Task 027: the pictures of the dot button, its menu, its picker and the symbol chooser, each drawn so that its shape, not its box, has the
 * size of the place. A [Found] is a picture's source with its measured shape; [make] draws it for one place at its final size. Everything that
 * measures is called off the main thread; [own] knows the launcher's own drawings by heart.
 */
class DotPictures(private val context: Context, private val app: LauncherApp, private val shortcuts: DotShortcuts) {
    /** [colored]: the launcher gives it its color; [mono]: when it is put on screen. [draw]: the whole picture, that many pixels wide. */
    class Found(val shape: IconShape, val colored: Boolean, val mono: Boolean, val badge: Bitmap? = null, val draw: (Int) -> Bitmap?)

    private val density get() = context.resources.displayMetrics.density
    private fun px(dp: Float) = (dp * density).toInt()

    // ---- sources

    /** One of the launcher's own drawings, in one color. */
    fun symbol(@DrawableRes res: Int): Found {
        val shape = OwnArt.shape(res) ?: measured(null) { vector(res, it) }.shape ?: IconShape(0f, 0f, 1f, 1f, 1f, 0f)
        return Found(shape, colored = true, mono = true) { vector(res, it) }
    }

    private fun vector(res: Int, n: Int): Bitmap = draw(context.getDrawable(res)!!.mutate(), n)

    /** The app's icon in the chosen pack's look or the one chosen for it; null: it has its own icon, or nothing else that shows anything. */
    fun styled(e: AppEntry): Found? {
        val key = app.repo.iconStyleKey(e.key, true)
        if (key.isEmpty()) return null
        val stamp = app.repo.stampOf(e.key)
        val source = app.iconPacks.source
        fun render(n: Int, skip: Int) = try { source.render(e, app.repo.infoOf(e.key), null, n, bare = true, skip = skip) } catch (x: Exception) { null }
        val id = if (stamp == null) null else "s|${e.key.id}|$stamp|$key"
        var m = id?.let { shapes.get(it) }
        if (m == null) {
            var skip = 0; var colored = false; var shape: IconShape? = null; var sure = true
            while (true) {
                val s = render(PROBE, skip) ?: break
                sure = sure && s.key == key
                shape = measure(s.bitmap); colored = s.colored
                if (shape != null || s.from == 0) break
                skip = skip or s.from // empty: the next source (A2)
            }
            m = Measured(shape, skip, colored)
            if (id != null && sure) shapes.put(id, m)
        }
        val shape = m.shape ?: return null
        val skip = m.skip
        return Found(shape, m.colored, false, badge(e)) { render(it, skip)?.bitmap }
    }

    /** The app's own icon in its colors. */
    fun plain(e: AppEntry): Found? {
        val m = measured(app.repo.stampOf(e.key)?.let { "o|${e.key.id}|$it" }) { app.repo.plainIcon(e, it) }
        return Found(m.shape ?: return null, colored = false, mono = false, badge = badge(e)) { app.repo.plainIcon(e, it) }
    }

    /** The app's single-color layer (Android 13 and later): its visible window, the middle 72 of its 108 units. */
    fun layer(e: AppEntry): Found? {
        if (Build.VERSION.SDK_INT < 33) return null
        val layer = (app.repo.infoOf(e.key)?.getIcon(0) as? AdaptiveIconDrawable)?.monochrome ?: return null
        val d = layer.constantState?.newDrawable()?.mutate() ?: layer.mutate()
        val draw = { n: Int ->
            val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val big = (n * 1.5f).roundToInt(); val off = Math.floorDiv(n - big, 2)
            d.setBounds(off, off, off + big, off + big); d.draw(Canvas(b))
            white(b)
        }
        val m = measured(app.repo.stampOf(e.key)?.let { "m|${e.key.id}|$it" }, draw)
        return Found(m.shape ?: return null, colored = true, mono = true, draw = draw)
    }

    fun shortcut(si: ShortcutInfo): Found? {
        val d = shortcuts.icon(si) ?: return null
        val draw = { n: Int -> draw(d, n) }
        return Found(measured(null, draw).shape ?: return null, colored = false, mono = false, draw = draw)
    }

    /** What stands for an app whose pictures are all missing or empty. */
    fun neutral(): Found = symbol(R.drawable.ic_appcat_general)

    private fun badge(e: AppEntry): Bitmap? = if (e.isWork) app.repo.workBadge(e.key.serial, app.icons.sizePx) else null

    private fun draw(d: Drawable, n: Int): Bitmap = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, n, n); d.draw(Canvas(it)) }

    /** Only the opacity stays, for the places to give it their color. */
    private fun white(b: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = PorterDuffColorFilter(0xFFFFFFFF.toInt(), PorterDuff.Mode.SRC_IN) }) // theme-ok: opacity only, the places tint it
        b.recycle()
        return out
    }

    // ---- for a place

    /** For the button's face: as wide as the button only when something faint reaches that far. */
    fun forButton(f: Found): DotIcon? {
        val whole = px(BUTTON_DP)
        val b = make(f, IconSize.BUTTON, whole) ?: return null
        var small = px(MIDDLE_DP); if ((whole - small) % 2 != 0) small++
        val off = (whole - small) / 2
        val p = opacity(b)
        var beyond = false
        for (y in 0 until whole) for (x in 0 until whole) if (p[y * whole + x] > 1 && (x < off || y < off || x >= off + small || y >= off + small)) beyond = true
        val out = if (beyond) b else Bitmap.createBitmap(b, off, off, small, small)
        return DotIcon(out, f.mono, out.width / density)
    }

    fun forMenu(f: Found): DotIcon? = make(f, IconSize.MENU, px(24f))?.let { DotIcon(it, f.mono, 24f) }

    /** [f] in a square of [place] pixels, its shape in the middle and as long as [size] says. */
    fun make(f: Found, size: IconSize, place: Int): Bitmap? {
        val n = size.times(density).box(f.shape, f.colored).roundToInt().coerceIn(1, MAX_PX)
        var src = f.draw(n) ?: return null
        if (f.shape.strays) {
            val p = IntArray(src.width * src.width).also { src.getPixels(it, 0, src.width, 0, 0, src.width, src.width) }
            IconShape.strays(IntArray(p.size) { p[it] ushr 24 }, src.width)?.let { gone ->
                for (i in p.indices) if (gone[i]) p[i] = 0
                src = Bitmap.createBitmap(p, src.width, src.width, Bitmap.Config.ARGB_8888)
            }
        }
        val out = Bitmap.createBitmap(place, place, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val x = (place / 2f - f.shape.middleX * n).roundToInt().toFloat(); val y = (place / 2f - f.shape.middleY * n).roundToInt().toFloat()
        if (src.width == n) c.drawBitmap(src, x, y, paint) else c.drawBitmap(src, null, RectF(x, y, x + n, y + n), paint)
        // The badge keeps its corner of the icon: of the square around what is seen of it.
        f.badge?.let { val h = f.shape.long * n / 2f; val m = place / 2f; c.drawBitmap(it, null, RectF(m - h, m - h, m + h, m + h), paint) }
        return out
    }

    // ---- the launcher's own drawings and the picker's rows

    private val made = LruCache<String, DotIcon>(160)

    /** One of the launcher's own drawings for a place of [place] pixels. Any thread; nothing is measured. */
    fun own(@DrawableRes res: Int, size: IconSize, place: Int): DotIcon =
        "$res|$size|$place|$density".let { k -> made.get(k) ?: DotIcon(make(symbol(res), size, place)!!, true, place / density).also { made.put(k, it) } }

    fun ownForButton(@DrawableRes res: Int): DotIcon = "$res|button|$density".let { k -> made.get(k) ?: forButton(symbol(res))!!.also { made.put(k, it) } }

    private fun rowKey(e: AppEntry, size: IconSize, place: Int) = "${e.key.id}|${app.repo.stampOf(e.key)}|${app.repo.iconStyleKey(e.key, true)}|${app.repo.infoFor(e.key) != null}|$size|$place"
    /** An app's icon in the picker, if it is ready. */
    fun rowReady(e: AppEntry, size: IconSize, place: Int): DotIcon? = made.get(rowKey(e, size, place))
    /** Off the main thread. */
    fun row(e: AppEntry, size: IconSize, place: Int): DotIcon {
        val k = rowKey(e, size, place)
        val f = styled(e) ?: plain(e) ?: neutral()
        return DotIcon(make(f, size, place) ?: make(neutral(), size, place)!!, f.mono, place / density).also { made.put(k, it) }
    }

    // ---- measuring, once for each picture

    private class Measured(val shape: IconShape?, val skip: Int = 0, val colored: Boolean = false)

    private fun opacity(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height); for (i in it.indices) it[i] = it[i] ushr 24 }
    private fun measure(b: Bitmap): IconShape? = if (b.width != b.height) null else IconShape.measure(opacity(b), b.width)

    private fun measured(id: String?, draw: (Int) -> Bitmap?): Measured = id?.let { shapes.get(it) } ?: run {
        val b = draw(PROBE) ?: return Measured(null) // not there now: nothing to remember
        Measured(measure(b)).also { if (id != null) shapes.put(id, it) }
    }

    /** The measured shapes, kept on disk; the names change with the app, its icon and the style, so that no old one is used. */
    private inner class Shapes {
        private val file = File(context.cacheDir, "dot-shapes")
        private val max = 1500
        private var map: LinkedHashMap<String, Measured>? = null
        private var changed = false

        @Synchronized fun get(id: String): Measured? = all()[id]
        @Synchronized fun put(id: String, m: Measured) { all()[id] = m; changed = true }

        private fun all(): LinkedHashMap<String, Measured> = map ?: read().also { map = it }

        private fun read(): LinkedHashMap<String, Measured> {
            val m = object : LinkedHashMap<String, Measured>(64, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Measured>?) = size > max }
            try {
                if (file.exists()) DataInputStream(file.inputStream().buffered()).use { i ->
                    if (i.readInt() == FORMAT) repeat(i.readInt().coerceIn(0, max)) {
                        val id = i.readUTF(); val skip = i.readByte().toInt(); val colored = i.readBoolean()
                        val s = if (i.readBoolean()) IconShape(i.readFloat(), i.readFloat(), i.readFloat(), i.readFloat(), i.readFloat(), i.readFloat(), i.readBoolean()) else null
                        if (s == null || (s.long in IconShape.EMPTY..1f && s.fill in 0f..1f)) m[id] = Measured(s, skip, colored)
                    }
                }
            } catch (e: Exception) { m.clear() }
            return m
        }

        @Synchronized fun save() {
            if (!changed) return
            changed = false
            try {
                val tmp = File(file.path + ".new")
                DataOutputStream(tmp.outputStream().buffered()).use { o ->
                    o.writeInt(FORMAT); o.writeInt(all().size)
                    for ((id, m) in all()) {
                        o.writeUTF(id); o.writeByte(m.skip); o.writeBoolean(m.colored); o.writeBoolean(m.shape != null)
                        m.shape?.let { s -> for (v in floatArrayOf(s.left, s.top, s.right, s.bottom, s.fill, s.faint)) o.writeFloat(v); o.writeBoolean(s.strays) }
                    }
                }
                tmp.renameTo(file)
            } catch (e: Exception) { /* measured again */ }
        }
    }
    private val shapes = Shapes()
    /** Off the main thread, after some pictures were made. */
    fun save() = shapes.save()

    companion object {
        /** The width at which a picture is measured. */
        const val PROBE = 256
        private const val MAX_PX = 1200
        private const val FORMAT = 1
        /** The button at its normal size. */
        const val BUTTON_DP = 52f
        /** What the button keeps of a picture that has nothing further out: a little more than faint parts may take. */
        const val MIDDLE_DP = 34f
    }
}
