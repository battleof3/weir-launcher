package dev.cleanroom.launcher.theme

import kotlin.math.abs
import kotlin.math.max

/**
 * Task 014 D: accents from the wallpaper's reported colors (primary, secondary, tertiary). Each candidate is one hue and chroma
 * with a tone for the variant shown. What the setting stores is the place (first, second or third), never a color.
 */
object WallpaperAccent {
    const val PREFIX = "wallpaper"
    /** Below this chroma a color is too gray to be an accent. */
    private const val MIN_CHROMA = 12.0
    /** Candidates closer in hue than this to an earlier one are left out (degrees). */
    private const val MIN_HUE_GAP = 20.0
    /** A candidate is drawn at least this colorful: a pale wallpaper still gives a visible accent of its hue. */
    private const val ACCENT_CHROMA = 40.0
    const val TONE_ON_LIGHT = 40.0
    const val TONE_ON_DARK = 80.0

    /** The stored id of a place (0, 1, 2) and back; -1 for every other accent. */
    fun id(place: Int) = PREFIX + (place + 1)
    fun place(accentId: String): Int = if (accentId.length == PREFIX.length + 1 && accentId.startsWith(PREFIX)) (accentId.last() - '1').takeIf { it in 0..2 } ?: -1 else -1

    /** Up to three accents for a light or a dark variant, in the platform's order; empty when no color suits. */
    fun candidates(wp: WallpaperTones?, dark: Boolean): List<Int> {
        if (wp == null) return emptyList()
        val base = "wp" + listOfNotNull(wp.primary, wp.secondary, wp.tertiary).joinToString("-") { Integer.toHexString(it and 0xFFFFFF) } + (if (dark) "d" else "l")
        return (0..2).map { i -> ColorMemo.get("$base:$i") { calc(wp, dark).getOrNull(i) ?: ColorMemo.NONE } }.filter { it != ColorMemo.NONE }
    }

    /** The accent for the stored [place]: that candidate, else the first, else null (the theme's own). */
    fun color(wp: WallpaperTones?, dark: Boolean, place: Int): Int? = candidates(wp, dark).let { it.getOrNull(place) ?: it.firstOrNull() }

    private fun calc(wp: WallpaperTones, dark: Boolean): List<Int> {
        val kept = ArrayList<DoubleArray>()
        for (c in listOfNotNull(wp.primary, wp.secondary, wp.tertiary)) {
            val h = Tones.hct(c)
            if (h[1] < MIN_CHROMA || kept.any { gap(it[0], h[0]) < MIN_HUE_GAP }) continue
            kept += h
        }
        return kept.map { Tones.tone(it[0], max(it[1], ACCENT_CHROMA), if (dark) TONE_ON_DARK else TONE_ON_LIGHT) }
    }

    private fun gap(a: Double, b: Double): Double = abs(a - b).let { if (it > 180) 360 - it else it }
}
