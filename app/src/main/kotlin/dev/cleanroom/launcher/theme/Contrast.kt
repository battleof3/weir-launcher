package dev.cleanroom.launcher.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Task 007 B7: contrast ratios (WCAG 2 relative luminance) on ARGB ints, pure maths so unit tests can run it. */
object Contrast {
    const val BODY = 4.5

    private fun channel(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(argb: Int): Double =
        0.2126 * channel((argb shr 16) and 0xFF) + 0.7152 * channel((argb shr 8) and 0xFF) + 0.0722 * channel(argb and 0xFF)

    /** [fg] drawn over [bg] (both may be translucent; [bg] is first composited over [base]). */
    fun over(fg: Int, bg: Int): Int {
        val a = ((fg ushr 24) and 0xFF) / 255.0
        fun mix(sh: Int) = (((fg shr sh) and 0xFF) * a + ((bg shr sh) and 0xFF) * (1 - a)).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** Ratio of [fg] on [bg]; translucent colours are composited ([bg] over [base], then [fg] over that). */
    fun ratio(fg: Int, bg: Int, base: Int = OPAQUE_BLACK): Double {
        val b = over(bg, base)
        val f = over(fg, b)
        val l1 = luminance(f); val l2 = luminance(b)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    /** [fg] moved toward white or black (whichever gives more contrast on [bg]) until it reaches [target]. */
    fun ensure(fg: Int, bg: Int, target: Double = BODY): Int {
        if (ratio(fg, bg) >= target) return fg
        val towardWhite = ratio(OPAQUE_WHITE, bg) >= ratio(OPAQUE_BLACK, bg)
        val end = if (towardWhite) OPAQUE_WHITE else OPAQUE_BLACK
        var c = fg
        for (i in 1..20) {
            c = blend(fg, end, i / 20f)
            if (ratio(c, bg) >= target) return c
        }
        return end
    }

    /** Straight blend of two opaque-ish colours, [t] = share of [b]. Alpha is blended too. */
    fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(sh: Int) = (((a shr sh) and 0xFF) * (1 - t) + ((b shr sh) and 0xFF) * t).toInt().coerceIn(0, 255)
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** [c] with alpha [a] (0-255). */
    fun withAlpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    const val OPAQUE_BLACK = 0xFF000000.toInt()
    const val OPAQUE_WHITE = 0xFFFFFFFF.toInt()

    /** An opaque color from hue (degrees), saturation and lightness (0..1). Plain math, so unit tests can use it. */
    fun hsl(h: Float, s: Float, l: Float): Int {
        val c = (1 - kotlin.math.abs(2 * l - 1)) * s
        val hp = ((h % 360f + 360f) % 360f) / 60f
        val x = c * (1 - kotlin.math.abs(hp % 2 - 1))
        val (r1, g1, b1) = when (hp.toInt()) {
            0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
        }
        val m = l - c / 2
        fun ch(v: Float) = Math.round((v + m) * 255f).coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }
}
