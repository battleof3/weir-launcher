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
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.IconPlate
import dev.cleanroom.launcher.theme.Legibility
import dev.cleanroom.launcher.theme.PlateKind
import dev.cleanroom.launcher.theme.PlatePainter
import dev.cleanroom.launcher.theme.PlateTones
import dev.cleanroom.launcher.theme.Plates
import dev.cleanroom.launcher.theme.Themes
import java.util.concurrent.ConcurrentHashMap

/**
 * Everything that decides how icons look (tasks 010 B and C, 015), fixed for one moment: a new [IconStyle] is made whenever any
 * input changes, and its keys name every cached copy of an icon (E3: nothing stays in an old state). With System icons chosen
 * [pack] is null and both keys are empty (or [NOTE], as a note needs the icon smaller and its work badge apart).
 */
data class IconStyle(
    val pack: String?,
    val version: String = "",
    val profile: PackProfile? = null,
    /** C2: the theme's dark value; the resources of full-color icons are loaded with this night flag (line icons: [IconPlate.light]). */
    val dark: Boolean = true,
    /** B2: "match the theme" applies (single-color pack): lines are drawn in the plate's line color. */
    val match: Boolean = false,
    val uncovered: Uncovered = Uncovered.CATEGORY,
    /** C4/11 §B7: the theme's shadow under text over the wallpaper; tinted icons keep it where no plate is under them. */
    val shadow: Int = 0,
    /** C3: the system palette (Android 12 and later), so icons drawn from it are drawn again when it changes. */
    val palette: String = "",
    /** C5: today's date (yyyymmdd) for calendar icons. */
    val day: Int = 0,
    /** Task 013 A3: the icons chosen for single apps. */
    val picked: PickSet = PickSet.NONE,
    /** Task 015: the plate in use, and the one without a plate for the dot button (A2). */
    val plate: IconPlate = SYSTEM_PLATE,
    val barePlate: IconPlate = plate,
    /** The chosen pack with its installed siblings (015 C1). */
    val source: PickSource? = null,
    /** The theme's surface color: what siblings are compared on when no plate is in use. */
    val surface: Int = 0,
) {
    /** Lines of the launcher's own choice, and of packs that match the theme. */
    val tint: Int? get() = if (match) plate.line else null
    private val end = if (plate.kind == PlateKind.NOTE) NOTE else ""
    /** Everything about the look of a pack's icon but the pack. */
    private val look: String = ";d=$dark;l=${plate.artKey};s=${Integer.toHexString(shadow)}" + (if (match) ";match" else "")

    private val packKey: String = if (pack == null) "" else buildString {
        append("|p=").append(pack).append('@').append(version).append(look).append(judged(pack, profile?.tone))
        source?.let { sibling(it) }?.let { append(";sib=").append(it.pkg).append('@').append(it.stamp) }
        append(";u=").append(uncovered.id)
        if (profile?.adaptive == true || uncovered == Uncovered.MONO) append(";pal=").append(palette)
    }
    val baseKey: String = packKey + end
    /** Changes with the date only when the pack has calendar icons. */
    val fullKey: String = (if (pack != null && profile?.hasCalendar == true) "$packKey;day=$day" else packKey) +
        (if (picked.picks.isEmpty()) "" else "|c=" + picked.key + look + ";pal=" + palette + (if (picked.calendar) ";day=$day" else "")) + end

    /** The key of one entry's icon: with the date for apps that have calendar icons ([calendar]), and its chosen icon. */
    fun entryKey(key: EntryKey, calendar: Boolean): String {
        val p = pickFor(key)
        if (p != null && p.own) return end
        return (if (calendar) "$packKey;day=$day" else packKey) + (if (p != null) pickKey(p) else "") + end
    }

    /** The chosen icon in effect for an entry: null when there is none, or its pack is not there now. */
    fun pickFor(key: EntryKey): IconPick? = picked.picks[key.id]?.takeIf { it.own || it.pkg in picked.sources }

    private fun pickKey(p: IconPick): String {
        val src = picked.sources[p.pkg]
        return "|c=" + p.pkg + '@' + src?.stamp + '#' + p.name + look + judged(p.pkg, src?.tone) + (src?.let { sibling(it) }?.let { ";sib=" + it.pkg + '@' + it.stamp } ?: "") +
            ";pal=" + palette + (if (p.calendar) ";day=$day" else "")
    }

    /**
     * 015 C1: the variant [src]'s icons are taken from because its own lines are the wrong ones for the plate; null when they are
     * right, when the lines get the theme's color anyway, or when no such variant is installed (they are tinted then).
     */
    fun sibling(src: PickSource): PickSource? {
        if ((match && src.singleColor) || !src.singleColor || Families.suits(src.tone, plate.light)) return null
        val c = src.siblings.filter { Families.suits(it.tone, plate.light) }
        if (c.size < 2) return c.firstOrNull()
        val grounds = plate.grounds.ifEmpty { listOf(surface) }
        // Equal ones: the first in the family table.
        return c.maxByOrNull { v -> val l = v.lines(plate.light); grounds.minOf { Contrast.ratio(l, it) } }
    }

    /** Task 016 C2: this style with the plate of an app that declares [category]. For drawing only: the keys are the shared style's. */
    fun forCategory(category: Int): IconStyle = if (!plate.byCategory) this else byRow.getOrPut(PlateTones.row(category)) { copy(plate = plate.forCategory(category)) }
    private val byRow by lazy(LazyThreadSafetyMode.PUBLICATION) { ConcurrentHashMap<Int, IconStyle>() }

    /** This style on the dot button, a surface of its own: no plate. */
    val bare: IconStyle by lazy(LazyThreadSafetyMode.PUBLICATION) { if (plate == barePlate) this else copy(plate = barePlate) }

    companion object {
        /** Marks the keys of icons drawn for a sticky note: smaller, and without the work badge, which is drawn upright on top. */
        const val NOTE = "|note"
        /** A pack the launcher has judged as single-color itself: its icons are drawn again when that judgment changes (QA r28 p1). */
        private fun judged(pkg: String, tone: Tone?) = if (tone == null || tone == Tone.MULTI || Families.variant(pkg) != null) "" else ";t=" + tone.name
        private val SYSTEM_PLATE: IconPlate = Plates.of(Themes.defaultResolved, PlateKind.NONE.id, "", "", false, 0)
        val SYSTEM = IconStyle(null, barePlate = Plates.none(Themes.defaultResolved))
    }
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
    fun entryKey(key: EntryKey, bare: Boolean = false): String = entryKey(key, if (bare) style.bare else style)

    /** [given]: the full style the icon is drawn in, which need not be the current one. */
    fun entryKey(key: EntryKey, s: IconStyle): String =
        s.entryKey(key, s.pack != null && table.rows[key.component]?.any { it.first == AppFilter.CALENDAR } == true)

    /** Whether the current pack's rows for [component] have been read. */
    fun known(component: String): Boolean = style.pack == null || table.rows.containsKey(component)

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
    private class Loaded(val version: String, val palette: String, val res: Resources)
    private val loaded = ConcurrentHashMap<String, Loaded>()
    private val main = Handler(Looper.getMainLooper())
    private val release = Runnable { loaded.clear() }

    /** [pkg]'s resources with the night flag [night] (010 C2, 015 C1). */
    private fun res(pkg: String, version: String, s: IconStyle, night: Boolean): Resources? {
        main.removeCallbacks(release)
        main.postDelayed(release, KEEP_MS)
        val k = if (night) "$pkg|n" else pkg
        loaded[k]?.let { if (it.version == version && it.palette == s.palette) return it.res }
        return try { PackIndex.resources(context, pkg, night).also { loaded[k] = Loaded(version, s.palette, it) } } catch (e: Exception) { null }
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
    class Styled(val bitmap: Bitmap, val key: String?,
                 /** Task 027: which source it came from ([CHOSEN], [PACK] or [TREATED]), and whether the launcher gave it its color. */
                 val from: Int = 0, val colored: Boolean = false)
    /** Task 027: what [compose] and its like did to the icon being drawn on this thread. */
    private val colored = ThreadLocal<Boolean>()

    /**
     * The styled icon of [e], badged for the work profile (not for a note: the badge is drawn upright on top of it), or null when
     * the system's own icon is to be used (System icons chosen, or an uncovered app with B3 value 1, or value 2 without a
     * monochrome layer). [info] is null while a paused profile does not answer: a pack icon can still be drawn then. [bare]: for
     * the dot button (015 A2). [skip]: sources whose picture turned out to be empty; the next one is asked (027 A2).
     */
    fun render(e: AppEntry, info: LauncherActivityInfo?, user: UserHandle?, size: Int, bare: Boolean = false, given: IconStyle? = null, skip: Int = 0): Styled? {
        colored.set(false)
        var st = given ?: style
        fun of(x: IconStyle) = if (bare) x.bare else x
        var s = of(st)
        fun done(b: Bitmap) = if (e.isWork && user != null && s.plate.kind != PlateKind.NOTE) badge(b, user, size) else b
        if (skip and CHOSEN == 0) s.pickFor(e.key)?.let { p ->
            val src = s.picked.sources[p.pkg] ?: return null // the app's own icon
            // A drawable that is gone (a pack update) is drawn below as if nothing had been chosen; the choice stays.
            drawPick(src, p, s.forCategory(e.category), size)?.let { return Styled(done(it), entryKey(e.key, s), CHOSEN, colored.get() == true) }
        }
        var rows = if (s.pack == null) null else rowsFor(s, e.key.component)
        while (given == null && rows == null && st !== style) { st = style; s = of(st); rows = if (s.pack == null) null else rowsFor(s, e.key.component) } // changed meanwhile
        val pkg = s.pack ?: return null
        val known = rows != null
        val r = rows ?: emptyList()
        // C5: an icon that fails to load is treated as not covered.
        val src = s.source ?: PickSource(pkg, s.version, s.profile?.singleColor == true, s.profile?.tone ?: Tone.MULTI)
        var from = PACK
        var bmp = if (r.isEmpty() || skip and PACK != 0) null else drawFrom(src, r, s.forCategory(e.category), size)
        if (bmp == null) { from = TREATED; colored.set(false) }
        if (bmp == null) bmp = if (skip and TREATED != 0) null else when (s.uncovered) {
            Uncovered.OWN -> null
            Uncovered.MONO -> info?.let { mono(it, s.forCategory(e.category), size) }
            Uncovered.GRAY -> info?.let { gray(it, s, size) }
            Uncovered.CATEGORY -> category(e, info, s.forCategory(e.category), size)
        }
        return Styled(done(bmp ?: return null), if (known) entryKey(e.key, s) else null, from, colored.get() == true)
    }

    private fun newBitmap(size: Int) = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)

    private fun row(p: IconPick) = listOf((if (p.calendar) AppFilter.CALENDAR else AppFilter.ITEM) to p.name)

    /**
     * Task 013 A3: [p] as it is drawn on Home in the style [s]; the chooser's previews are drawn by this too. A single-color pack's
     * icon takes the plate's line color only when the launcher-wide icons do ([IconStyle.match]). Null: no such drawable now.
     */
    fun drawPick(src: PickSource, p: IconPick, s: IconStyle, size: Int, id: Int = 0): Bitmap? = drawFrom(src, row(p), s, size, id)

    /** Whether the pack of [p] has its drawable now. */
    fun exists(src: PickSource, p: IconPick, s: IconStyle): Boolean = res(src.pkg, src.stamp, s, s.dark)?.let { resolve(it, src.pkg, row(p), s.day) != 0 } == true

    private fun load(src: PickSource, r: List<Pair<Byte, String>>, s: IconStyle, night: Boolean, id: Int = 0): Drawable? {
        val res = res(src.pkg, src.stamp, s, night) ?: return null
        val rid = if (id != 0) id else resolve(res, src.pkg, r, s.day)
        return if (rid == 0) null else PackPictures.load(res, rid)
    }

    /** One icon of a pack in the style [s]; null when the pack cannot draw it. */
    private fun drawFrom(src: PickSource, r: List<Pair<Byte, String>>, s: IconStyle, size: Int, id: Int = 0): Bitmap? = try {
        var d = load(src, r, s, s.plate.light, id)
        when {
            d == null -> null
            d is AdaptiveIconDrawable -> adaptive(src, d, s, size) ?: full(if (s.plate.light == s.dark) d else load(src, r, s, s.dark, id) ?: d, s, size)
            !src.singleColor -> {
                if (s.plate.light != s.dark) d = load(src, r, s, s.dark, id) ?: d
                full(d, s, size)
            }
            else -> singleColor(src, d, r, s, size)
        }
    } catch (e: Exception) { null }

    // ------------------------------------------------------------------ line icons (015 A1, C)

    /** The icon [d] of a single-color pack: as drawn, from the family's other variant, or in another color (015 C1, C2). */
    private fun singleColor(src: PickSource, d: Drawable, r: List<Pair<Byte, String>>, s: IconStyle, size: Int): Bitmap {
        val plate = s.plate
        var scale = lineScale(src, plate)
        var art = layer(d, size, scale)
        if (s.match) return compose(art, plate.line, s, size)
        val suits = Families.suits(src.tone, plate.light)
        if (suits && plate.grounds.isEmpty() && plate.colored.isEmpty()) return compose(art, null, s, size)
        var lines = LineArt.color(art)
        if (!LineArt.hued(lines) && !suits) {
            val sib = s.sibling(src)
            val other = sib?.let { load(it, r, s, plate.light) }
            if (other == null) return compose(art, plate.line, s, size)
            scale = lineScale(sib, plate)
            art.recycle(); art = layer(other, size, scale)
            lines = LineArt.color(art)
        }
        return compose(art, lineColor("icon lines of ${src.pkg}", lines, true, plate), s, size)
    }

    /**
     * C2: the color lines measured as [lines] get on [plate], or null when they stay as drawn. Lines with a hue only move in tone;
     * white, black and gray ones that fall short, or are the wrong ones, take the plate's line color.
     */
    private fun lineColor(name: String, lines: Int, right: Boolean, plate: IconPlate): Int? {
        val g = plate.grounds
        if (LineArt.hued(lines)) {
            if (g.isEmpty()) return if (plate.colored.isEmpty()) null else Legibility.fitLines(name, lines, plate.colored).takeIf { it != lines } // answer 016
            return Legibility.fit(name, lines, g, Legibility.MARK).takeIf { it != lines }
        }
        if (!right || (g.isNotEmpty() && !Legibility.passes(lines, g, Legibility.MARK))) return plate.line
        Legibility.note(name, lines, lines, g, Legibility.MARK)
        return null
    }

    /** An adaptive icon whose foreground has one color (015 A1.2, 014 E2); null when it has several and is a full-color icon. */
    private fun adaptive(src: PickSource, d: AdaptiveIconDrawable, s: IconStyle, size: Int): Bitmap? {
        val fg = d.foreground ?: return null
        val plate = s.plate
        val name = "icon lines of ${src.pkg}"
        var art = layer(fg, size, 1.5f) // the layer's visible window is its middle 72/108
        val single = LineArt.single(art)
        if (plate.kind == PlateKind.NONE || !single) {
            val grounds = d.background?.let { LineArt.grounds(layer(it, size, 1.5f)) } ?: emptyList()
            val lines = LineArt.color(art)
            if (!single) { Legibility.note(name, lines, lines, grounds, Legibility.MARK, "several colors, drawn as its pack draws it"); return null }
            val c = (if (s.match && src.singleColor) plate.line else if (grounds.isEmpty()) (if (LineArt.hued(lines) && plate.colored.isNotEmpty()) Legibility.fitLines(name, lines, plate.colored) else lines) else Legibility.fit(name, lines, grounds, Legibility.MARK))
            if (c == lines) return null // as the pack draws it, in the device's shape
            val moved = fg.constantState?.newDrawable()?.mutate() ?: fg.mutate()
            moved.colorFilter = PorterDuffColorFilter(c, PorterDuff.Mode.SRC_IN)
            return full(AdaptiveIconDrawable(d.background, moved), s, size)
        }
        val lines = LineArt.color(art)
        val right = plate.light == Contrast.luminance(lines) >= 0.18
        val c = if (s.match && src.singleColor) plate.line else lineColor(name, lines, right, plate)
        art = layer(fg, size, 1.5f * lineScale(src, plate))
        return compose(art, c, s, size)
    }

    /** [d] drawn at [scale] times the box, centered in it. */
    private fun layer(d: Drawable, size: Int, scale: Float): Bitmap {
        val b = newBitmap(size)
        val w = Math.round(size * scale); val off = Math.round((size - w) / 2f)
        d.setBounds(off, off, off + w, off + w)
        d.draw(Canvas(b))
        return b
    }

    /** A3: one scale for all icons of a pack: its typical line art takes the plate's share. Without a plate, as the pack draws them. */
    private fun lineScale(src: PickSource, plate: IconPlate): Float =
        if (plate.kind == PlateKind.NONE) 1f else Plates.lineShare(plate) / PackArt.of(context, src.pkg, src.stamp).extent

    /** Line art on its plate: in [color], or as it is (null). A note is drawn under it when it is put on screen. */
    private fun compose(art: Bitmap, color: Int?, s: IconStyle, size: Int): Bitmap {
        val k = s.plate.kind
        // Without a filled plate the lines may lie over the wallpaper: tinted ones keep the theme's shadow (11 §B7).
        if (color != null) colored.set(true)
        val lines = if (color == null) art else tinted(art, color, if (k == PlateKind.NONE || k == PlateKind.OUTLINE) s.shadow else 0, size)
        if (k == PlateKind.NONE || k == PlateKind.NOTE) return lines
        // 016 C1: fringes and shadows reach beyond the plate's square: such a bitmap is wider by [pad] on every side, and one row
        // taller than wide, by which FacePainter knows it (the persisted pictures keep that).
        // While the plate is drawn apart (017 A) the extra row also says that a plate belongs under the picture: full-color icons have none.
        val pad = Math.round(size * PlatePainter.margin(s.plate))
        val out = if (pad == 0 && !s.plate.apart) newBitmap(size) else Bitmap.createBitmap(size + 2 * pad, size + 2 * pad + 1, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.translate(pad.toFloat(), pad.toFloat())
        if (!s.plate.apart) PlatePainter.draw(c, s.plate, size.toFloat())
        // 016 C1: on the beveled tile light lines throw a hard shadow, black at 50%, 1 down.
        if (k == PlateKind.TILE && s.plate.light) c.drawBitmap(lines, 0f, size / 36f, Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Contrast.OPAQUE_BLACK, PorterDuff.Mode.SRC_IN); alpha = 0x80 })
        c.drawBitmap(lines, 0f, size * Plates.lineDrop(s.plate), null)
        lines.recycle()
        return out
    }

    /** A full-color icon (A1): as before this task, smaller on a note. */
    private fun full(d: Drawable, s: IconStyle, size: Int): Bitmap = layer(d, size, if (s.plate.kind == PlateKind.NOTE) Plates.FULL_ON_NOTE else 1f)

    /** The launcher's own line icon [d] (artwork taking [extent] of its box) on the plate, as category icons are (A2: the settings entry). */
    fun own(d: Drawable, extent: Float, s: IconStyle, size: Int): Bitmap =
        compose(layer(d, size, if (s.plate.kind == PlateKind.NONE) 1f else Plates.lineShare(s.plate) / extent), s.plate.line, s, size)

    /** Task 013 A5: the launcher's own line icon for the app's declared category, in the plate's line color; shaped like [mono]. */
    private fun category(e: AppEntry, info: LauncherActivityInfo?, s: IconStyle, size: Int): Bitmap? {
        val d = context.getDrawable(CategoryIcons.drawable(e.category)) ?: return null
        if (s.plate.kind != PlateKind.NONE || s.profile?.adaptive != true) return own(d, CategoryIcons.EXTENT, s, size)
        val layer = layer(d, size, 2f / 3f)
        val out = newBitmap(size)
        val c = Canvas(out)
        colored.set(true)
        shape(c, AdaptiveIconDrawable(null, null).iconMask, s, size)
        c.drawBitmap(layer, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(s.plate.line, PorterDuff.Mode.SRC_IN) })
        layer.recycle()
        return out
    }

    /** The device's icon shape with a faint wash of the theme's icon color. */
    private fun shape(c: Canvas, mask: android.graphics.Path, s: IconStyle, size: Int) {
        val path = android.graphics.Path(mask)
        val b = android.graphics.RectF().also { path.computeBounds(it, true) }
        path.transform(Matrix().apply { setRectToRect(b, android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()), Matrix.ScaleToFit.CENTER) })
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Contrast.withAlpha(s.plate.line, 0x38) })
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
     * B3 value 2: the app's monochrome layer (Android 13 and later) in the plate's line color, on the plate. With None: on the
     * pack's shape (the device's adaptive-icon mask, filled with a faint wash of the same color) when the pack draws adaptive
     * icons, without a shape for line-art packs. Null without a monochrome layer (value 1 then applies).
     */
    private fun mono(info: LauncherActivityInfo, s: IconStyle, size: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < 33) return null
        val icon = try { info.getIcon(0) } catch (e: Exception) { null } as? AdaptiveIconDrawable ?: return null
        val m = icon.monochrome ?: return null
        val d = m.constantState?.newDrawable()?.mutate() ?: m.mutate()
        // The layer's visible window is its middle 72/108; draw it 1.5 times the box, centered.
        val layer = layer(d, size, 1.5f)
        if (s.plate.kind != PlateKind.NONE) return compose(layer, s.plate.line, s, size)
        val out = newBitmap(size)
        val c = Canvas(out)
        colored.set(true)
        if (s.profile?.adaptive == true) shape(c, icon.iconMask, s, size)
        c.drawBitmap(layer, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(s.plate.line, PorterDuff.Mode.SRC_IN) })
        layer.recycle()
        return out
    }

    /** B3 value 3: the app's own icon without color. */
    private fun gray(info: LauncherActivityInfo, s: IconStyle, size: Int): Bitmap? {
        val d = try { info.getIcon(0) } catch (e: Exception) { null } ?: return null
        val src = full(d, s, size)
        val out = newBitmap(size)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) })
        src.recycle()
        return out
    }

    /** C5: the system's work badge on top, as on system icons. */
    fun badge(b: Bitmap, user: UserHandle, size: Int): Bitmap {
        val pad = (b.width - size) / 2 // the room a plate has around its square (compose): it stays, the badge goes on the square
        val framed = b.height != b.width // the extra row stays too: it says what the picture is (compose)
        val square = if (framed) Bitmap.createBitmap(b, pad, pad, size, size) else b
        val d = try { context.packageManager.getUserBadgedIcon(BitmapDrawable(context.resources, square), user) } catch (e: Exception) { return b }
        val out = if (framed) b.copy(Bitmap.Config.ARGB_8888, true) else newBitmap(size)
        d.setBounds(pad, pad, pad + size, pad + size); d.draw(Canvas(out))
        return out
    }

    companion object {
        private const val KEEP_MS = 4000L
        const val CHOSEN = 1
        const val PACK = 2
        const val TREATED = 4
    }
}
