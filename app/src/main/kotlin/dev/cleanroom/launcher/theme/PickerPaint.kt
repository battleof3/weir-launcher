package dev.cleanroom.launcher.theme

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient

/**
 * Task 028: the pictures of the custom color's picker, whose colors are the colors themselves and no theme's: the wheel of
 * all hues, the slider from black to white, and the two-toned handle that has 3:1 against any color under it (one of black
 * and white always has at least 4.5:1).
 */
object PickerPaint {
    /** The hues every 60 degrees at full saturation and middle lightness: between two of them a straight mix is exact. */
    private val HUES = IntArray(7) { Contrast.hsl(it * 60f, 1f, 0.5f) }
    /** The gray of middle lightness: the wheel's middle. Mixed with a hue by the distance from the center it gives that saturation. */
    private val MIDDLE = Contrast.hsl(0f, 0f, 0.5f)

    /** The same, starting and ending on the left. */
    private val HUES_LEFT = IntArray(7) { Contrast.hsl(180f + it * 60f, 1f, 0.5f) }

    /** The wheel: hue around (red on the right, clockwise), saturation from gray in the middle to full at the edge. */
    class Wheel {
        private val hues = Paint(Paint.ANTI_ALIAS_FLAG)
        /** Where a sweep starts over, some renderers draw a line: a second one, started on the left, covers the first one's on the right. */
        private val huesRight = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()
        private val gray = Paint(Paint.ANTI_ALIAS_FLAG)
        private var madeFor = ""

        fun draw(c: Canvas, x: Float, y: Float, r: Float) {
            val key = "$x,$y,$r"
            if (key != madeFor) {
                madeFor = key
                hues.shader = SweepGradient(x, y, HUES, null)
                huesRight.shader = SweepGradient(x, y, HUES_LEFT, null).apply { setLocalMatrix(android.graphics.Matrix().apply { setRotate(180f, x, y) }) }
                box.set(x - r, y - r, x + r, y + r)
                gray.shader = RadialGradient(x, y, r, MIDDLE, MIDDLE and 0xFFFFFF, Shader.TileMode.CLAMP)
            }
            c.drawCircle(x, y, r, hues)
            c.drawArc(box, -90f, 180f, true, huesRight)
            c.drawCircle(x, y, r, gray)
        }
    }

    /** A round handle at [x], [y] of radius [r]: black, white and black rings around [fill]. [d]: one dp in px. */
    fun handle(c: Canvas, p: Paint, x: Float, y: Float, r: Float, fill: Int, d: Float) {
        p.style = Paint.Style.FILL; p.color = fill; c.drawCircle(x, y, r, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f * d; p.color = Contrast.OPAQUE_BLACK; c.drawCircle(x, y, r - 2f * d, p)
        p.strokeWidth = 2f * d; p.color = Contrast.OPAQUE_WHITE; c.drawCircle(x, y, r - 2f * d, p)
        p.style = Paint.Style.FILL
    }

    /** The lightness slider's track in [box]: black, the chosen hue and saturation in the middle, white. [mirrored]: black on the right. */
    class Lightness {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var madeFor = ""

        fun draw(c: Canvas, box: RectF, hue: Float, saturation: Float, mirrored: Boolean) {
            val key = "$box,$hue,$saturation,$mirrored"
            if (key != madeFor) {
                madeFor = key
                // Twelve steps of the lightness: between them a straight mix is close enough to the colors themselves.
                val colors = IntArray(13) { Contrast.hsl(hue, saturation, (if (mirrored) 12 - it else it) / 12f) }
                paint.shader = LinearGradient(box.left, 0f, box.right, 0f, colors, null, Shader.TileMode.CLAMP)
            }
            c.drawRoundRect(box, box.height() / 2f, box.height() / 2f, paint)
        }
    }
}
