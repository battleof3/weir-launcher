package dev.cleanroom.launcher.wallpaper

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Task 025 H: how a photo fills the screen: one factor for both directions, and the part chosen along its longer one. Pure. */
object PhotoCrop {
    /** The factor with which a [w] x [h] photo covers a [sw] x [sh] screen. */
    fun scale(w: Int, h: Int, sw: Int, sh: Int) = max(sw.toFloat() / w, sh.toFloat() / h)

    /** Where the photo's left or upper edge lies, in the screen's pixels (never positive), for the part [at] (0: its start, 1: its end). */
    fun offset(size: Int, scale: Float, screen: Int, at: Float) = -((size * scale - screen).coerceAtLeast(0f)) * at

    /** [at] after a finger went [by] pixels: the photo goes with it. */
    fun dragged(at: Float, by: Float, size: Int, scale: Float, screen: Int): Float {
        val over = size * scale - screen
        return if (over < 1f) at else (at - by / over).coerceIn(0f, 1f)
    }

    /** Whether there is a part to choose: more than a sliver is cut off. */
    fun chooses(w: Int, h: Int, sw: Int, sh: Int) = scale(w, h, sw, sh).let { max(w * it - sw, h * it - sh) } > 0.02f * max(sw, sh)

    /** The size to read a [w] x [h] photo at: no more than covers the screen, and never a side past [MAX_SIDE]. */
    fun target(w: Int, h: Int, sw: Int, sh: Int): Pair<Int, Int> {
        val f = min(min(1f, scale(w, h, sw, sh)), MAX_SIDE.toFloat() / max(w, h))
        return max(1, (w * f).roundToInt()) to max(1, (h * f).roundToInt())
    }

    const val MAX_SIDE = 8192
}

/** Reads the photo the user picked and draws the chosen part. Nothing of it is stored. */
object Photo {
    /** The photo, upright, at no more than the size needed for a [screen]; null: it can't be read. An animated one gives its first frame. Not on the main thread. */
    fun read(c: Context, uri: Uri, screen: Point): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
            val (w, h) = PhotoCrop.target(info.size.width, info.size.height, screen.x, screen.y)
            d.setTargetSize(w, h)
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        } else older(c, uri, screen)
    } catch (e: Throwable) { // damaged, not a picture, no longer there, or too large for the memory
        android.util.Log.w("Wallpaper", "photo not read: ${e.javaClass.simpleName}")
        null
    }

    private fun older(c: Context, uri: Uri, screen: Point): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        val turned = c.contentResolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } ?: ExifInterface.ORIENTATION_NORMAL
        val turn = turn(turned)
        val side = turned >= ExifInterface.ORIENTATION_TRANSPOSE // its width is the upright photo's height
        val (w, h) = if (side) PhotoCrop.target(o.outHeight, o.outWidth, screen.x, screen.y).let { it.second to it.first } else PhotoCrop.target(o.outWidth, o.outHeight, screen.x, screen.y)
        o.inJustDecodeBounds = false
        o.inSampleSize = 1
        while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2
        val b = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) } ?: return null
        turn.preScale(w.toFloat() / b.width, h.toFloat() / b.height)
        return if (turn.isIdentity) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, turn, true).also { if (it !== b) b.recycle() }
    }

    private fun turn(orientation: Int) = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(-90f)
        }
    }

    fun draw(c: Canvas, b: Bitmap, width: Int, height: Int, at: Float, paint: Paint) {
        val s = PhotoCrop.scale(b.width, b.height, width, height)
        c.drawColor(0xFF000000.toInt()) // theme-ok: below a picture with see-through parts, as the platform does it
        c.save()
        c.translate(PhotoCrop.offset(b.width, s, width, at), PhotoCrop.offset(b.height, s, height, at))
        c.scale(s, s)
        c.drawBitmap(b, 0f, 0f, paint)
        c.restore()
    }

    /** The part that is set, at the screen's size. */
    fun cut(b: Bitmap, at: Float, size: Point): Bitmap = Bitmap.createBitmap(size.x, size.y, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), b, size.x, size.y, at, Paint(Paint.FILTER_BITMAP_FLAG)) }
}

/** A wallpaper or a photo over the whole screen; a photo ([moves]) follows a finger along its longer direction. */
@SuppressLint("ViewConstructor")
class BackdropView(c: Context, val picture: Bitmap, var at: Float = 0.5f, private val moves: Boolean = false) : View(c) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var x0 = 0f
    private var y0 = 0f
    override fun onDraw(c: Canvas) = Photo.draw(c, picture, width, height, at, paint)

    /** Whether the picture is light at its upper and at its lower end, as it is shown. */
    fun lightEnds(): Pair<Boolean, Boolean> {
        val w = 8; val h = 40 // small is enough: an average of each end
        val s = Photo.cut(picture, at, Point(w, h))
        fun light(rows: IntRange): Boolean {
            var sum = 0.0
            for (y in rows) for (x in 0 until w) sum += androidx.core.graphics.ColorUtils.calculateLuminance(s.getPixel(x, y) or (0xFF shl 24))
            return sum / (rows.count() * w) > LIGHT
        }
        return (light(0..1) to light(h - 2 until h)).also { s.recycle() }
    }

    /** A touch beside the confirmation. */
    fun drag(ev: MotionEvent) {
        if (moves && ev.actionMasked == MotionEvent.ACTION_MOVE && width > 0) {
            val s = PhotoCrop.scale(picture.width, picture.height, width, height)
            at = if (picture.width * s - width >= picture.height * s - height) PhotoCrop.dragged(at, ev.x - x0, picture.width, s, width)
                else PhotoCrop.dragged(at, ev.y - y0, picture.height, s, height)
            invalidate()
        }
        x0 = ev.x; y0 = ev.y
    }

    /** From here on a dark symbol stands out more than a white one. */
    private companion object { const val LIGHT = 0.18 }
}
