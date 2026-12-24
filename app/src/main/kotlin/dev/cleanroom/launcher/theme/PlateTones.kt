package dev.cleanroom.launcher.theme

import kotlin.math.sqrt

/**
 * Task 016 C1 and C2: the colors of the gloss orb, the beveled tile and the hexagon cell at any point, as plain math in units of the
 * plate (36 or 38 on a side). [PlatePainter] draws the same numbers; the legibility rule asks here what the icon's lines lie on, so
 * it needs no picture.
 */
object PlateTones {
    class Tone(val light: Int, val deep: Int)
    private fun t(light: Int, deep: Int) = Tone(light or OPAQUE, deep or OPAQUE)
    private const val OPAQUE = 0xFF shl 24
    private const val WHITE = 0xFFFFFFFF.toInt()

    /** C2's table, in its order; the last row is for apps that declare nothing, or something unknown. */
    private val ORBS = listOf(t(0x7fe08a, 0x1f8f2c), t(0xff8fb1, 0xb8214f), t(0xc3b0ff, 0x5f43bd), t(0x86e2da, 0x127672), t(0x7cc4ff, 0x1565c0),
        t(0xff9a7e, 0xb93618), t(0xffc46b, 0xb8690a), t(0xf0cf62, 0x96700a), t(0xb9c0cb, 0x4c535e))
    private val TILES = listOf(t(0x6fd36b, 0x2a8a2b), t(0xff7f9f, 0xb0224c), t(0xb7a2f5, 0x573ca8), t(0x74d3cb, 0x106a66), t(0x6db7ff, 0x1d62b8),
        t(0xff8d73, 0xb0361a), t(0xf3b25c, 0xb0650f), t(0xe8c659, 0x8f6a0b), t(0xaab0b8, 0x4a4f57))

    /** The rows' index for a category of ApplicationInfo (their numbers are part of the platform's API). */
    fun row(category: Int): Int = when (category) {
        0 -> 0 // game
        1 -> 1 // audio
        2 -> 2 // video
        3 -> 3 // image
        4, 8 -> 4 // social, accessibility
        5 -> 5 // news
        6 -> 6 // maps
        7 -> 7 // productivity
        else -> 8
    }
    fun all(kind: PlateKind) = if (kind == PlateKind.TILE) TILES else ORBS
    fun of(kind: PlateKind, category: Int) = all(kind)[row(category)]

    /** The alpha of a gradient of white, linear between [stops] (share of the height to opacity). */
    private fun ramp(v: Float, stops: FloatArray): Float {
        var i = 0
        while (i + 2 < stops.size) {
            val a = stops[i]; val b = stops[i + 2]
            if (v <= b) return stops[i + 1] + (stops[i + 3] - stops[i + 1]) * ((v - a) / (b - a)).coerceIn(0f, 1f)
            i += 2
        }
        return stops[stops.size - 1]
    }
    private fun white(over: Int, a: Float) = Contrast.over(Contrast.withAlpha(WHITE, Math.round(a * 255)), over)

    /** The orb's gloss (an ellipse 26 x 15, its top 2 below the plate's) and the tile's shine (16 high from 1): share of the height, opacity. */
    val GLOSS = floatArrayOf(0f, 0.85f, 0.4f, 0.10f, 1f, 0.04f)
    val SHINE = floatArrayOf(0f, 0.50f, 0.4f, 0.05f, 1f, 0.05f)

    fun orb(light: Int, deep: Int, x: Float, y: Float): Int {
        val dx = x - 18f; val dy = y - 41.4f
        val c = Contrast.blend(light, deep, (sqrt(dx * dx + dy * dy) / 18f).coerceAtMost(1f))
        val ex = dx / 13f; val ey = (y - 9.5f) / 7.5f
        return if (ex * ex + ey * ey > 1f) c else white(c, ramp((y - 2f) / 15f, GLOSS))
    }

    fun tile(light: Int, deep: Int, y: Float): Int {
        val v = y / 36f
        val knee = Contrast.blend(light, deep, 0.7f)
        val c = if (v <= 0.22f) Contrast.blend(light, knee, (v / 0.22f).coerceIn(0f, 1f)) else Contrast.blend(knee, deep, ((v - 0.22f) / 0.78f).coerceIn(0f, 1f))
        return if (y < 1f || y > 17f) c else white(c, ramp((y - 1f) / 16f, SHINE))
    }

    fun cell(from: Int, to: Int, x: Float, y: Float): Int = Contrast.blend(from, to, GradientLine(160f, 0f, 0f, 38f, 38f).t(x, y).coerceIn(0f, 1f))

    /** The darkest and the lightest color anywhere in the icon's square (C1: 20 units in the center). */
    fun extremes(kind: PlateKind, a: Int, b: Int): List<Int> {
        var lo = 0; var hi = 0; var least = 2.0; var most = -1.0
        val from = if (kind == PlateKind.CELL) 9f else 8f
        for (j in 0..STEPS) for (i in 0..(if (kind == PlateKind.TILE) 0 else STEPS)) {
            val x = from + 20f * i / STEPS; val y = from + 20f * j / STEPS
            val c = when (kind) { PlateKind.ORB -> orb(a, b, x, y); PlateKind.TILE -> tile(a, b, y); else -> cell(a, b, x, y) }
            val l = Contrast.luminance(c)
            if (l < least) { least = l; lo = c }
            if (l > most) { most = l; hi = c }
        }
        return listOf(lo, hi).distinct()
    }
    private const val STEPS = 20
}
