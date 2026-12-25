package dev.cleanroom.launcher.motion

import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.Wallpaper

/**
 * Task 017 A4, C3: how far each layer moves. Amounts are in units of the wallpapers' frame (390 x 844): the shift at p = 1,
 * negative upward. Pure Kotlin.
 */
object Amounts {
    /**
     * One run of a wallpaper's layers that move together: [layers] are indices into [Wallpaper.layers], [amount] the shift at
     * p = 1, [tiltX] the sideways shift at r = 1 and [tiltY] the vertical one at q = 1 (C3, Full).
     */
    data class Group(val name: String, val layers: IntRange, val amount: Float, val tiltX: Float, val tiltY: Float)

    private fun other(name: String, layers: IntRange, amount: Float) =
        Group(name, layers, amount, 0.37f * kotlin.math.abs(amount), 0.11f * amount)

    /** The layers of [w] bottom to top. The first group is the still base. */
    fun art(w: Wallpaper): List<Group> {
        val last = w.layers.size - 1
        val base = Group("base", 0..0, 0f, 0f, 0f)
        val rest: List<Group> = when (w.themeId) {
            Themes.DAYLIGHT_ID -> listOf(other("clouds", 1..3, -48f), other("large ring", 4..4, -28f), other("small ring", 5..5, -20f))
            Themes.NIGHT_ID -> listOf(other("top glow", 1..1, -24f), other("low glow", 2..2, -48f), other("moon", 3..3, -16f), other("edge darkening", 4..4, 0f))
            Themes.WALLPAPER_TINT_ID -> listOf(other("sun and ring", 1..2, -12f), other("far hill", 3..3, -24f), other("hill 1", 4..4, -36f),
                other("hill 2", 5..5, -52f), other("hill 3", 6..6, -70f))
            Themes.PAPER_ID -> listOf(other("dots", 1..1, -14f), other("rings", 2..last, -40f))
            Themes.FROSTED_GLASS_ID -> listOf(other("glows", 1..3, -56f), other("orb", 4..4, -36f), other("circles and ring", 5..last, -20f))
            Themes.GLASS_ID -> listOf(Group("main beam", 1..1, -100f, 26f, -8f), Group("second beam", 2..2, 19f, -18f, 0f), other("pane", 3..3, 0f))
            Themes.AERO_ID -> listOf(other("light streaks", 1..3, -60f), other("bubbles", 4..last, -30f))
            Themes.SKEUOMORPHIC_ID -> listOf(other("linen", 1..1, -16f))
            Themes.HIVE_ID -> listOf(other("honeycomb", 1..1, -40f))
            Themes.CAT_CAFE_ID -> listOf(other("cup", 1..4, -28f), other("paw prints", 5..last, -48f))
            else -> emptyList() // Pure black's plain black and white
        }
        return listOf(base) + rest.filter { it.layers.last <= last }
    }

    /** Whether anything of [w] can move. */
    fun moves(w: Wallpaper) = art(w).any { it.amount != 0f || it.tiltX != 0f }

    /** Panels of the chosen theme [themeId] (A4; a theme listed with none that draws one moves it by 4). */
    fun panel(themeId: String): Float = when (themeId) {
        Themes.FROSTED_GLASS_ID, Themes.GLASS_ID, Themes.AERO_ID -> -6f
        else -> -4f
    }
    const val PLATE = -2f
    /**
     * 017 D: the share of a plate's shift ([x], [y], units) that is kept, so that its edge stays clear of the icon's lines. Straight
     * up and down it may go 2 units (the scroll amount), and less the more it also goes sideways, the icons' corners being where
     * the edge is nearest: |x| + |y| stays within 2 however scroll, stretch and tilt add up. Nothing for the eared tile, whose
     * outline lies close around the icon.
     */
    fun plateKeep(x: Float, y: Float, eared: Boolean): Float {
        val way = kotlin.math.abs(x) + kotlin.math.abs(y)
        return if (eared) 0f else if (way <= -PLATE) 1f else -PLATE / way
    }
    /** A4: copy 1 of a fringe moves this far down at p = 1, copy 2 as far up; in the units 016 A3 gives the fringes. */
    const val FRINGE = 4f
    const val PANEL_TILT = 4f
    const val PLATE_TILT = 1.5f
    const val FRINGE_TILT = 4f
    const val SUBTLE = 0.4f
    /** The linen's shift at p = 1 in pixels must not be a whole number of thread spacings. */
    fun linenPixels(amountPx: Float, step: Int): Int {
        var px = Math.round(amountPx)
        if (step > 1 && px % step == 0) px += if (px < 0) -(step / 3).coerceAtLeast(1) else (step / 3).coerceAtLeast(1)
        return px
    }
}
