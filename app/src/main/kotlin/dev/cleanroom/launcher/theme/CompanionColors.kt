package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.companion.CompanionKind

/**
 * Task 018 E3: the companions' colors. [main] is the body or shape, [line] its outline or line color, [detail] the small parts
 * drawn on it, [extra] a further part (the bee's wings, the bubble's fill, the needle's thread). [edge] != 0: a 1 dp edge around
 * the shape, where no single tone passes on every ground. [shadow] != 0: the shadow text gets over the wallpaper (11 §B7).
 * Loaded only while a companion is on or its pictures are shown in settings.
 */
data class CompanionInk(val main: Int, val line: Int, val detail: Int, val extra: Int, val edge: Int = 0, val shadow: Int = 0,
                        /** The outline around body and wings (the bee on a light background). */ val outlined: Boolean = false)

object CompanionColors {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private fun c(rgb: Int) = rgb or BLACK

    /** E3's table: the column for a dark or a light background. [primary]: the theme's primary text color (the moon on light). */
    fun own(k: CompanionKind, dark: Boolean, primary: Int): CompanionInk = when (k) {
        CompanionKind.BEE -> CompanionInk(c(0xe3bd6a), c(0x1f1712), c(0x1f1712), Contrast.withAlpha(WHITE, 0xBF), outlined = !dark)
        CompanionKind.PENCIL -> CompanionInk(c(0xf7e27a), if (dark) c(0xf3f0e7) else c(0x1a1a1a), c(0x1a1a1a), c(0x1a1a1a))
        CompanionKind.BUBBLE -> (if (dark) WHITE else c(0x0a4fa8)).let { CompanionInk(it, it, it, Contrast.withAlpha(it, if (dark) 0x2E else 0x1F)) }
        CompanionKind.NEEDLE -> if (dark) CompanionInk(c(0xe6e6e6), c(0xe6e6e6), c(0x3e2e25), c(0xf6e2bc)) else CompanionInk(c(0x4d4d4d), c(0x4d4d4d), c(0xf6ecd9), c(0x74401f))
        CompanionKind.PAW -> if (dark) CompanionInk(c(0xe8c659), c(0xe8c659), c(0x3e2e25), 0) else CompanionInk(c(0x6f470d), c(0x6f470d), c(0xf6ecd9), 0)
        CompanionKind.SUN -> (if (dark) WHITE else c(0x1b1d23)).let { CompanionInk(it, it, it, 0) }
        CompanionKind.MOON -> (if (dark) c(0xf2f2f2) else c(primary)).let { CompanionInk(it, it, it, 0) }
        CompanionKind.KITE -> CompanionInk(c(0xe58a5c), if (dark) c(0xf2f2f2) else c(0x2a2a2a), 0, 0)
        CompanionKind.SPARK -> (if (dark) WHITE else BLACK).let { CompanionInk(it, it, it, 0) }
        CompanionKind.CAT -> CompanionInk(c(0xf3ece6), c(0x3a2a22), c(0x3a2a22), 0)
    }

    /** The flare's three rays (F3). */
    fun flare(dark: Boolean): IntArray = intArrayOf(c(0xff4d6d), if (dark) c(0xf9f871) else c(0xb87a00), c(0x4dabff))

    /**
     * The grounds of task 014 E1 for something that may lie anywhere on Home or in the app list: the theme's opaque surface where
     * it has one, else what the theme lays over every wallpaper from black to white (the veil on Home, the list's scrim), each with
     * the panels it may lie on.
     */
    fun grounds(t: Theme): List<Int> {
        val cols = t.colors
        val m = t.look.materials
        val below = t.look.cover?.let { listOf(it) }
        val home = below ?: (0..255 step 15).map { g ->
            val wall = (0xFF shl 24) or (g * 0x010101)
            val strength = if (t.look.veilOnDark < 0) HomeKit.veilStrength(0x40, 0x8C, Contrast.luminance(wall)) else HomeKit.veilStrength(t.look.veilOnDark, t.look.veilOnLight, Contrast.luminance(wall))
            Contrast.over(Contrast.withAlpha(cols.homeVeil, strength), wall)
        }
        val list = below ?: listOf(WHITE, BLACK).map { Contrast.over(cols.scrimList, it) }
        val out = ArrayList<Int>(home); out += list
        m?.leather?.let { out += it.grounds() }
        m?.row?.let { r -> home.forEach { out += r.grounds(it) } }
        m?.strip?.let { s -> home.forEach { out += s.grounds(it) } }
        t.look.plate?.let { p -> home.forEach { out += Contrast.over(p.fill, it) } }
        home.forEach { out += Contrast.over(cols.card, it) }
        // Only the darkest, the lightest and enough in between decide a contrast.
        val sorted = out.distinct().sortedBy { Contrast.luminance(it) }
        if (sorted.size <= 24) return sorted
        return (0 until 24).map { sorted[it * (sorted.size - 1) / 23] }.distinct()
    }

    /** What of a companion counts as "its main shape or its outline". */
    private fun candidates(k: CompanionKind, i: CompanionInk): IntArray = when {
        k == CompanionKind.BEE && i.outlined -> intArrayOf(i.line, i.main)
        k == CompanionKind.PENCIL -> intArrayOf(i.line, i.main)
        k == CompanionKind.KITE -> intArrayOf(i.line, i.main)
        k == CompanionKind.CAT -> intArrayOf(i.line, i.main)
        else -> intArrayOf(i.main)
    }

    /** The lowest ratio over [grounds] of the best of the candidates and the edge. */
    fun ratio(k: CompanionKind, i: CompanionInk, grounds: List<Int>): Double {
        val set = candidates(k, i)
        return grounds.minOf { g -> maxOf(set.maxOf { Contrast.ratio(it, g) }, if (i.edge != 0) Contrast.ratio(i.edge, g) else 0.0) }
    }

    /** E3: the colors of [k] in [t]: as given where they pass, else the tone moved, else with an edge. */
    fun of(k: CompanionKind, t: Theme): CompanionInk {
        val grounds = grounds(t)
        val shadow = if (t.look.cover != null) 0 else t.look.materials?.text?.color ?: t.colors.homeShadow
        var ink = own(k, t.dark, t.colors.textPrimary).copy(shadow = shadow)
        if (ratio(k, ink, grounds) >= Legibility.MARK) return ink
        // The color that stands for the companion: the bee's outline on light, the kite's and pencil's lines, else the body.
        val set = candidates(k, ink)
        val first = set[0]
        val uncovered = grounds.filter { g -> set.drop(1).none { Contrast.ratio(it, g) >= Legibility.MARK } }
        val moved = Legibility.fitOrNull(first, uncovered, Legibility.MARK)
        if (moved != null) {
            val m = when {
                first == ink.main && first == ink.line -> ink.copy(main = moved, line = moved, detail = if (ink.detail == first) moved else ink.detail)
                first == ink.line -> ink.copy(line = moved)
                else -> ink.copy(main = moved)
            }
            if (ratio(k, m, grounds) >= Legibility.MARK) return m
        }
        // No single tone: a 1 dp edge. Its tone is what reads best where the companion's own color fails.
        val failing = grounds.filter { g -> set.none { Contrast.ratio(it, g) >= Legibility.MARK } }
        val edge = listOf(BLACK, WHITE).maxByOrNull { e -> failing.minOf { Contrast.ratio(e, it) } }!!
        ink = ink.copy(edge = edge)
        if (ratio(k, ink, grounds) >= Legibility.MARK) return ink
        return Legibility.fitOrNull(edge, failing, Legibility.MARK)?.let { ink.copy(edge = it) } ?: ink
    }
}
