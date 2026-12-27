package dev.cleanroom.launcher.theme

import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Task 012 B (answer 020 §1): of a group of accent swatches, those that look alike on the current theme are offered once.
 * Colors are compared as their swatches show them, by CIE76: the plain distance in CIE L*a*b*.
 */
object AccentOffer {
    const val LIMIT = 6.0

    /**
     * The places in [shown] (one group, in its order) that are offered, in that order. [chosen] (-1: none of this group) is kept
     * first; then each other color is kept if it is at least [limit] from every one kept before it.
     */
    fun kept(shown: List<Int>, chosen: Int, limit: Double = LIMIT): List<Int> {
        val lab = shown.map(::lab)
        val out = ArrayList<Int>()
        if (chosen in shown.indices) out += chosen
        for (i in shown.indices) if (i != chosen && out.all { distance(lab[i], lab[it]) >= limit }) out += i
        return out.sorted()
    }

    /** CIE L*a*b* of an sRGB color, white point D65. */
    fun lab(color: Int): DoubleArray {
        fun linear(shift: Int): Double {
            val c = (color shr shift and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = linear(16); val g = linear(8); val b = linear(0)
        fun f(t: Double) = if (t > 216.0 / 24389.0) cbrt(t) else (24389.0 / 27.0 * t + 16.0) / 116.0
        val x = f((0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047)
        val y = f(0.2126729 * r + 0.7151522 * g + 0.0721750 * b)
        val z = f((0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883)
        return doubleArrayOf(116 * y - 16, 500 * (x - y), 200 * (y - z))
    }

    fun distance(a: DoubleArray, b: DoubleArray): Double =
        sqrt((a[0] - b[0]).pow(2) + (a[1] - b[1]).pow(2) + (a[2] - b[2]).pow(2))

    /**
     * The offered set of one visit of the settings: decided for a theme, its variant and the colors shown ([key]) and then kept,
     * so that a tap never moves a swatch. A new one is made when the settings are opened.
     */
    class Memory {
        private var key: String? = null
        private var ids: Set<String> = emptySet()

        /** [decide] is asked when [key] is another one, or the [chosen] color (null: none of the groups') is not among those kept. */
        fun offered(key: String, chosen: String?, decide: () -> Set<String>): Set<String> {
            if (key != this.key || chosen != null && chosen !in ids) { this.key = key; ids = decide() }
            return ids
        }

        fun clear() { key = null; ids = emptySet() }

        /** For the activity's saved state: the settings recreated are not the settings opened again. */
        fun save(): ArrayList<String>? = key?.let { k -> ArrayList(listOf(k) + ids) }
        fun restore(saved: List<String>?) {
            key = saved?.firstOrNull()
            ids = saved?.drop(1)?.toSet() ?: emptySet()
        }
    }
}
