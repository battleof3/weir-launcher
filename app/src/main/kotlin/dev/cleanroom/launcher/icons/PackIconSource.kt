package dev.cleanroom.launcher.icons

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import java.util.concurrent.ConcurrentHashMap

/**
 * Everything that decides how icons look while a pack is chosen (task 010 B and C), fixed for one moment: a new [IconStyle]
 * is made whenever any input changes, and its keys name every cached copy of an icon (E3: nothing stays in an old state).
 * With System icons chosen [pack] is null and both keys are empty, so icons and their cache files are exactly as before.
 */
data class IconStyle(
    val pack: String?,
    val version: String = "",
    val profile: PackProfile? = null,
    /** C2: the theme's dark value; the pack's resources are loaded with this night flag. */
    val dark: Boolean = true,
    /** B2: the theme's icon color when "match the theme" applies (single-color pack), else null. */
    val tint: Int? = null,
    val uncovered: Uncovered = Uncovered.OWN,
    /** C4: the theme's icon color (monochrome layers of uncovered apps). */
    val iconColor: Int = 0,
    /** C4/11 §B7: the theme's shadow under text over the wallpaper; tinted icons keep it. */
    val shadow: Int = 0,
    /** C3: the system palette (Android 12 and later), so icons drawn from it are drawn again when it changes. */
    val palette: String = "",
    /** C5: today's date (yyyymmdd) for calendar icons. */
    val day: Int = 0,
    /** Task 013 A3: the icons chosen for single apps. */
    val picked: PickSet = PickSet.NONE,
) {
    val baseKey: String = if (pack == null) "" else buildString {
        append("|p=").append(pack).append('@').append(version).append(";d=").append(dark)
        if (tint != null) append(";t=").append(Integer.toHexString(tint)).append(";s=").append(Integer.toHexString(shadow))
        append(";u=").append(uncovered.id)
        if (uncovered == Uncovered.MONO || uncovered == Uncovered.CATEGORY) append(";m=").append(Integer.toHexString(iconColor))
        if (uncovered == Uncovered.CATEGORY && tint == null) append(";s=").append(Integer.toHexString(shadow))
        if (profile?.adaptive == true || uncovered == Uncovered.MONO) append(";pal=").append(palette)
    }
    /** Changes with the date only when the pack has calendar icons. */
    val fullKey: String = (if (pack != null && profile?.hasCalendar == true) "$baseKey;day=$day" else baseKey) +
        (if (picked.picks.isEmpty()) "" else "|c=" + picked.key + pickLook + (if (picked.calendar) ";day=$day" else ""))

    /** Everything about the theme a chosen icon's look depends on. */
    private val pickLook: String get() = ";d=$dark" + (if (tint != null) ";t=" + Integer.toHexString(tint) + ";s=" + Integer.toHexString(shadow) else "") + ";pal=" + palette

    /** The chosen icon in effect for an entry: null when there is none, or its pack is not there now. */
    fun pickFor(key: EntryKey): IconPick? = picked.picks[key.id]?.takeIf { it.own || it.pkg in picked.sources }

    /** Added to an entry's own key for its chosen icon. */
    fun pickKey(p: IconPick): String = "|c=" + p.pkg + '@' + picked.sources[p.pkg]?.stamp + '#' + p.name + pickLook + (if (p.calendar) ";day=$day" else "")

    companion object { val SYSTEM = IconStyle(null) }
}

/**
 * Task 010 C: draws an app's icon from the chosen pack (or the B3 treatment of an uncovered app) into a bitmap, off the main
 * thread. Rows of the pack's index are fetched for all installed apps in one pass ([rowsFor]); the pack's resources are kept
 * only while icons are being drawn from it (E1) and let go a few seconds after the last one.
 */
class PackIconSource(private val context: Context, private val components: () -> Collection<String>) {
    @Volatile var style: IconStyle = IconStyle.SYSTEM
        set(v) {
            if (field.pack != v.pack || field.version != v.version) table = Table(v.pack, v.version)
            field = v
        }

    /** The rows looked up so far in one version of one pack (an empty list: the pack has none); a new pack starts a new table. */
    private class Table(val pack: String?, val stamp: String) {
        val rows = ConcurrentHashMap<String, List<Pair<Byte, String>>>()
        var savedRead = false // under the table's lock
    }
    @Volatile private var table = Table(null, "")

    /**
     * Key of one entry's cached bitmap file: the style's base key, plus the date for apps that have calendar icons, plus its chosen
     * icon; "" is the system's icon, also when that was chosen for the entry.
     */
    fun entryKey(key: EntryKey): String = entryKey(key, style)

    private fun entryKey(key: EntryKey, s: IconStyle): String {
        val p = s.pickFor(key) ?: return entryKey(key.component, s)
        return if (p.own) "" else entryKey(key.component, s) + s.pickKey(p)
    }

    /** Whether the current pack's rows for [component] have been read. */
    fun known(component: String): Boolean = style.pack == null || table.rows.containsKey(component)

    private fun entryKey(component: String, s: IconStyle): String {
        if (s.pack == null) return ""
        val r = table.rows[component]
        return if (r != null && r.any { it.first == AppFilter.CALENDAR }) s.baseKey + ";day=" + s.day else s.baseKey
    }

    /** The index rows of [component] (empty: none; null: not known now, the pack is changing or unreadable); unknown components (of every installed app at once) are looked up in one pass. */
    private fun rowsFor(s: IconStyle, component: String): List<Pair<Byte, String>>? {
        val t = table; val pkg = t.pack
        if (pkg == null || pkg != s.pack || t.stamp != s.version) return null
        t.rows[component]?.let { return it }
        synchronized(t) {
            if (!t.savedRead) { t.savedRead = true; PackIndex.readSelection(context, pkg, t.stamp)?.let { t.rows.putAll(it) } }
            t.rows[component]?.let { return it }
            val want = HashSet<String>()
            want.add(component)
            for (c in components()) if (!t.rows.containsKey(c)) want.add(c)
            val found = PackIndex.scan(context, pkg, want) ?: return null
            for (c in want) t.rows[c] = found[c] ?: emptyList()
            PackIndex.writeSelection(context, pkg, t.stamp, HashMap(t.rows))
        }
        return t.rows[component] ?: emptyList()
    }

    // ---- the pack's resources, kept while icons are being drawn (E1)
    private class Loaded(val version: String, val dark: Boolean, val palette: String, val res: Resources)
    private val loaded = ConcurrentHashMap<String, Loaded>()
    private val main = Handler(Looper.getMainLooper())
    private val release = Runnable { loaded.clear() }

    private fun res(pkg: String, version: String, s: IconStyle): Resources? {
        main.removeCallbacks(release)
        main.postDelayed(release, KEEP_MS)
        loaded[pkg]?.let { if (it.version == version && it.dark == s.dark && it.palette == s.palette) return it.res }
        return try { PackIndex.resources(context, pkg, s.dark).also { loaded[pkg] = Loaded(version, s.dark, s.palette, it) } } catch (e: Exception) { null }
    }

    private fun resolve(res: Resources, pkg: String, r: List<Pair<Byte, String>>, day: Int): Int {
        for ((kind, name) in r.sortedByDescending { it.first }) { // C5: a calendar entry comes before a plain row for the same app
            val n = if (kind == AppFilter.CALENDAR) name + (day % 100) else name
            val id = try { res.getIdentifier(n, "drawable", pkg) } catch (e: Exception) { 0 }
            if (id != 0) return id
        }
        return 0
    }

    /** A drawn icon and the key of the style it was drawn in (the style may change while it is being drawn); null: not to be saved. */
    class Styled(val bitmap: Bitmap, val key: String?)

    /**
     * The styled icon of [e], badged for the work profile, or null when the system's own icon is to be used (System icons
     * chosen, or an uncovered app with B3 value 1, or value 2 without a monochrome layer). [info] is null while a paused
     * profile does not answer: a pack icon can still be drawn then.
     */
    fun render(e: AppEntry, info: LauncherActivityInfo?, user: UserHandle?, size: Int): Styled? {
        var s = style
        s.pickFor(e.key)?.let { p ->
            val src = s.picked.sources[p.pkg] ?: return null // the app's own icon
            // A drawable that is gone (a pack update) is drawn below as if nothing had been chosen; the choice stays.
            drawPick(src, p, s, size)?.let { return Styled(if (e.isWork && user != null) badge(it, user, size) else it, entryKey(e.key, s)) }
        }
        var rows = if (s.pack == null) null else rowsFor(s, e.key.component)
        while (rows == null && s !== style) { s = style; rows = if (s.pack == null) null else rowsFor(s, e.key.component) } // changed meanwhile
        val pkg = s.pack ?: return null
        val known = rows != null
        val r = rows ?: emptyList()
        var bmp: Bitmap? = null
        if (r.isNotEmpty()) {
            val res = res(pkg, s.version, s)
            if (res != null) {
                val id = resolve(res, pkg, r, s.day)
                // C5: an icon that fails to load is treated as not covered.
                val d = if (id == 0) null else try { res.getDrawable(id, null) } catch (ex: Exception) { null }
                if (d != null) bmp = try { drawPack(d, s.tint, s.shadow, size) } catch (ex: Exception) { null }
            }
        }
        if (bmp == null) bmp = when (s.uncovered) {
            Uncovered.OWN -> null
            Uncovered.MONO -> info?.let { mono(it, s, size) }
            Uncovered.GRAY -> info?.let { gray(it, size) }
            Uncovered.CATEGORY -> category(e, info, s, size)
        }
        val b = bmp ?: return null
        return Styled(if (e.isWork && user != null) badge(b, user, size) else b, if (known) entryKey(e.key, s) else null)
    }

    private fun newBitmap(size: Int) = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)

    /**
     * Task 013 A3: [p] as it is drawn on Home in the style [s]; the chooser's previews are drawn by this too. A single-color pack's
     * icon takes the theme's icon color only when the launcher-wide icons do ([IconStyle.tint]). Null: no such drawable now.
     */
    fun drawPick(src: PickSource, p: IconPick, s: IconStyle, size: Int, id: Int = 0): Bitmap? {
        val res = res(src.pkg, src.stamp, s) ?: return null
        val rid = if (id != 0) id else resolve(res, src.pkg, listOf((if (p.calendar) AppFilter.CALENDAR else AppFilter.ITEM) to p.name), s.day)
        if (rid == 0) return null
        return try { res.getDrawable(rid, null)?.let { drawPack(it, if (src.singleColor) s.tint else null, s.shadow, size) } } catch (e: Exception) { null }
    }

    /** Whether the pack of [p] has its drawable now. */
    fun exists(src: PickSource, p: IconPick, s: IconStyle): Boolean =
        res(src.pkg, src.stamp, s)?.let { resolve(it, src.pkg, listOf((if (p.calendar) AppFilter.CALENDAR else AppFilter.ITEM) to p.name), s.day) != 0 } == true

    /** Task 013 A5: the launcher's own line icon for the app's declared category, in the theme's icon color; shaped like [mono]. */
    private fun category(e: AppEntry, info: LauncherActivityInfo?, s: IconStyle, size: Int): Bitmap? {
        val d = context.getDrawable(CategoryIcons.drawable(e.category)) ?: return null
        val layer = newBitmap(size)
        val shaped = s.profile?.adaptive == true
        val pad = if (shaped) size / 6 else 0
        d.setBounds(pad, pad, size - pad, size - pad)
        d.draw(Canvas(layer))
        if (!shaped) return tinted(layer, s.iconColor, s.shadow, size)
        val out = newBitmap(size)
        val c = Canvas(out)
        shape(c, AdaptiveIconDrawable(null, null).iconMask, s, size)
        c.drawBitmap(layer, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(s.iconColor, PorterDuff.Mode.SRC_IN) })
        layer.recycle()
        return out
    }

    /** The device's icon shape with a faint wash of the theme's icon color. */
    private fun shape(c: Canvas, mask: android.graphics.Path, s: IconStyle, size: Int) {
        val path = android.graphics.Path(mask)
        val b = android.graphics.RectF().also { path.computeBounds(it, true) }
        path.transform(Matrix().apply { setRectToRect(b, android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()), Matrix.ScaleToFit.CENTER) })
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dev.cleanroom.launcher.theme.Contrast.withAlpha(s.iconColor, 0x38) })
    }

    private fun drawPack(d: Drawable, tint: Int?, shadow: Int, size: Int): Bitmap {
        val out = newBitmap(size)
        // C3: adaptive icons are drawn in the device's own icon shape (the platform's mask), the same for every app.
        d.setBounds(0, 0, size, size)
        d.draw(Canvas(out))
        return if (tint == null) out else tinted(out, tint, shadow, size)
    }

    /** B2/C4: every solid pixel in [color], with the theme's shadow under it as labels over the wallpaper have. */
    private fun tinted(src: Bitmap, color: Int, shadow: Int, size: Int): Bitmap {
        val out = newBitmap(size)
        val c = Canvas(out)
        val radius = size / 32f
        if ((shadow ushr 24) != 0) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) }
            val off = IntArray(2)
            val alpha = src.extractAlpha(sp, off)
            c.drawBitmap(alpha, off[0].toFloat(), off[1] + radius / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = shadow })
            alpha.recycle()
        }
        c.drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) })
        src.recycle()
        return out
    }

    /**
     * B3 value 2: the app's monochrome layer (Android 13 and later) in the theme's icon color; on the pack's shape (the device's
     * adaptive-icon mask, filled with a faint wash of the same color) when the pack draws adaptive icons, without a shape for
     * line-art packs. Null without a monochrome layer (value 1 then applies).
     */
    private fun mono(info: LauncherActivityInfo, s: IconStyle, size: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < 33) return null
        val icon = try { info.getIcon(0) } catch (e: Exception) { null } as? AdaptiveIconDrawable ?: return null
        val m = icon.monochrome ?: return null
        val layer = newBitmap(size)
        val d = m.constantState?.newDrawable()?.mutate() ?: m.mutate()
        // The layer's visible window is its middle 72/108; draw it 1.5 times the box, centred.
        val big = (size * 1.5f).toInt(); val off = (size - big) / 2
        d.setBounds(off, off, off + big, off + big)
        d.draw(Canvas(layer))
        val out = newBitmap(size)
        val c = Canvas(out)
        if (s.profile?.adaptive == true) shape(c, icon.iconMask, s, size)
        c.drawBitmap(layer, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(s.iconColor, PorterDuff.Mode.SRC_IN) })
        layer.recycle()
        return out
    }

    /** B3 value 3: the app's own icon without color. */
    private fun gray(info: LauncherActivityInfo, size: Int): Bitmap? {
        val d = try { info.getIcon(0) } catch (e: Exception) { null } ?: return null
        val src = newBitmap(size)
        d.setBounds(0, 0, size, size); d.draw(Canvas(src))
        val out = newBitmap(size)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) })
        src.recycle()
        return out
    }

    /** C5: the system's work badge on top, as on system icons. */
    fun badge(b: Bitmap, user: UserHandle, size: Int): Bitmap {
        val d = try { context.packageManager.getUserBadgedIcon(BitmapDrawable(context.resources, b), user) } catch (e: Exception) { return b }
        val out = newBitmap(size)
        d.setBounds(0, 0, size, size); d.draw(Canvas(out))
        return out
    }

    private companion object { const val KEEP_MS = 4000L }
}
