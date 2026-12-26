package dev.cleanroom.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.view.ViewGroup
import android.widget.ImageView
import dev.cleanroom.launcher.data.IconFace
import dev.cleanroom.launcher.theme.CoolPainters
import dev.cleanroom.launcher.theme.IconPlate
import dev.cleanroom.launcher.theme.NoteLook
import dev.cleanroom.launcher.theme.PlateKind
import dev.cleanroom.launcher.theme.PlatePainter
import dev.cleanroom.launcher.theme.PlateShape
import dev.cleanroom.launcher.theme.Plates
import kotlin.math.min

/**
 * Task 015: puts an icon on screen at the size its plate asks for. A sticky note is drawn here and not with the icon, because its
 * tilt and color belong to the row (D1's rule for which row), not to the app. Main thread.
 */
object FacePainter {
    private val rect = RectF()
    private val source = android.graphics.Rect()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private const val TAKE = 1.6f // the box around a note that its shadows and tilt stay within

    /** The few notes in use: a color, a shape and a size each. */
    private val notes = LruCache<String, Bitmap>(24)
    private fun note(look: NoteLook, i: Int, shape: PlateShape, side: Int): Bitmap {
        val k = "${look.key}/$i/${shape.id}/$side"
        return notes.get(k) ?: PlatePainter.note(look, look.colors[i], shape, side).also { notes.put(k, it) }
    }

    /** 017 A: plates drawn apart, one picture per look and size. */
    private val plates = LruCache<String, Bitmap>(48)
    private fun plate(p: IconPlate, size: Int, pad: Int): Bitmap {
        val k = "${p.artKey}/$size"
        return plates.get(k) ?: Bitmap.createBitmap(size + 2 * pad, size + 2 * pad, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it)
            c.translate(pad.toFloat(), pad.toFloat())
            // The lens ring's fringes are left out: they are drawn by themselves, where they can move further.
            PlatePainter.draw(c, if (p.kind == PlateKind.LENS) p.copy(fringe1 = 0, fringe2 = 0) else p, size.toFloat())
            plates.put(k, it)
        }
    }

    /**
     * The plate under [f]'s picture, whose square is [rect] on screen. [moves]: a row of Home or the app list, where plates and
     * fringes are moved by [Fx].
     */
    private fun under(c: Canvas, f: IconFace, alpha: Int, moves: Boolean) {
        val p = f.under
        val w = f.bmp.width
        val m = PlatePainter.margin(p)
        val size = Math.round(w / (1f + 2f * m))
        val pad = Math.round(size * m)
        val bmp = plate(p, size, pad)
        val scale = rect.width() / size
        val dx = if (moves) Fx.plateX else 0f; val dy = if (moves) Fx.plateY else 0f
        paint.alpha = alpha
        under.set(rect.left - pad * scale + dx, rect.top - pad * scale + dy, rect.right + pad * scale + dx, rect.bottom + pad * scale + dy)
        c.drawBitmap(bmp, null, under, paint)
        if (p.kind == PlateKind.LENS) {
            val s = c.save()
            c.translate(rect.left + dx, rect.top + dy)
            CoolPainters.lensFringes(c, p.copy(fringe1 = fade(p.fringe1, alpha), fringe2 = fade(p.fringe2, alpha)), rect.width(),
                if (moves) Fx.fringeX else 0f, if (moves) Fx.fringeY else 0f)
            c.restoreToCount(s)
        }
    }
    private val under = RectF()
    private fun fade(color: Int, alpha: Int) = if (alpha >= 255) color else dev.cleanroom.launcher.theme.Contrast.withAlpha(color, (color ushr 24) * alpha / 255)

    /** A3: the side of the plate (or of a full-color icon beside plates) where an icon of [icon] pixels was, at most [max]. */
    fun side(p: IconPlate, icon: Float, max: Float): Float = if (p.kind == PlateKind.NONE) icon else min(icon * Plates.GROW, max)

    /**
     * A note's shadow (015 A3) and a gloss panel's (016 B2) reach a little beyond their row: the list doesn't cut them off.
     * Otherwise lists draw as before.
     */
    fun cuts(p: IconPlate) = p.note == null && Fx.panelY == 0f && Fx.plateY == 0f && Fx.fringeY == 0f && dev.cleanroom.launcher.theme.ThemeManager.current.look.materials?.row !is dev.cleanroom.launcher.theme.GlossLook
    /** A row being swiped keeps its list unclipped: the indicator is drawn beside the row, outside its bounds. */
    fun clips(list: ViewGroup, p: IconPlate) = cuts(p) && !HorizontalSwipe.holds(list)
    fun clip(list: ViewGroup, p: IconPlate) { val cut = clips(list, p); if (list.clipChildren != cut) list.clipChildren = cut }

    /**
     * Draws [f] centered at [cx], [cy], where an icon [icon] pixels wide belongs. [place] and [id]: the entry's place and identity,
     * for the tilt and the color of a note.
     */
    fun draw(c: Canvas, f: IconFace, cx: Float, cy: Float, icon: Float, max: Float, place: Int, id: String, alpha: Int, moves: Boolean = false) {
        val w = side(f.plate, icon, max)
        rect.set(cx - w / 2f, cy - w / 2f, cx + w / 2f, cy + w / 2f)
        val look = f.plate.note
        if (look == null) {
            if (f.plate.under(f.bmp)) under(c, f, alpha, moves)
            paint.alpha = alpha
            if (f.bmp.height == f.bmp.width) { c.drawBitmap(f.bmp, null, rect, paint); return }
            // 016 C1: a plate with room around it for what reaches beyond its square (PackIconSource.compose).
            val more = w * PlatePainter.margin(f.plate)
            rect.inset(-more, -more)
            source.set(0, 0, f.bmp.width, f.bmp.width)
            c.drawBitmap(f.bmp, source, rect, paint)
            return
        }
        paint.alpha = 255
        val n = note(look, look.color(place, id), f.plate.shape, w.toInt().coerceAtLeast(1))
        val r = w * TAKE / 2f
        // A paused app's note fades as one with its icon.
        val s = if (alpha < 255) c.saveLayerAlpha(cx - r, cy - r, cx + r, cy + r, alpha) else c.save()
        val dx = if (moves) Fx.plateX else 0f; val dy = if (moves) Fx.plateY else 0f
        c.translate(dx, dy) // a note is a plate: it moves along the screen's axes, what is written on it stays (017 A2)
        c.rotate(Plates.tilt(place), cx, cy)
        c.drawBitmap(n, cx - n.width / 2f, cy - n.height / 2f, paint)
        c.rotate(-Plates.tilt(place), cx, cy)
        c.translate(-dx, -dy)
        c.rotate(Plates.tilt(place), cx, cy)
        c.drawBitmap(f.bmp, null, rect, paint)
        if (f.badge != null) { c.rotate(-Plates.tilt(place), cx, cy); c.drawBitmap(f.badge, null, rect, paint) }
        c.restoreToCount(s)
    }
}

/**
 * An icon for an [ImageView]: [icon] pixels wide as before, drawn beyond its bounds by a plate, so the view's parents must not clip
 * it. [max]: the most a plate may take.
 */
class FaceDrawable(private val face: IconFace, private val icon: Int, private val max: Float, private val place: Int, private val id: String) : Drawable() {
    private var a = 255
    override fun getIntrinsicWidth() = icon
    override fun getIntrinsicHeight() = icon
    override fun draw(c: Canvas) = FacePainter.draw(c, face, bounds.exactCenterX(), bounds.exactCenterY(), bounds.width().toFloat(), max, place, id, a)
    override fun setAlpha(alpha: Int) { a = alpha; invalidateSelf() }
    override fun setColorFilter(cf: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Shows [f] in this view; [place] 0 is also a single icon's (D1: the first tilt, the first color). */
fun ImageView.showFace(f: IconFace, icon: Int, id: String, place: Int = 0, max: Float = Float.MAX_VALUE) {
    clearColorFilter()
    if (f.plate.kind == PlateKind.NONE) setImageBitmap(f.bmp) else setImageDrawable(FaceDrawable(f, icon, max, place, id))
}

/** An app row's place in its list: which tilt and patterned color its note has. It follows inserted, removed and moved rows. */
class PlaceKeeper(private val rv: androidx.recyclerview.widget.RecyclerView, private val placeAt: (Int) -> Int = { it }) : android.view.View.OnLayoutChangeListener {
    private val icons = (rv.context.applicationContext as dev.cleanroom.launcher.LauncherApp).icons
    override fun onLayoutChange(v: android.view.View?, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
        FacePainter.clip(rv, icons.plate)
        for (i in 0 until rv.childCount) {
            val row = rv.getChildAt(i) as? AppRowView ?: continue
            val p = rv.getChildAdapterPosition(row)
            if (p >= 0) row.place = placeAt(p)
        }
    }
}
