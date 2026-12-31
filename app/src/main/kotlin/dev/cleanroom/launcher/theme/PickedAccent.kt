package dev.cleanroom.launcher.theme

/**
 * Task 028 and answer 024: the two places that the themes work out for a narrower set of accents are checked once more for a
 * color chosen in the accent setting, a picked one or a fixed one ([appliesTo]): marks on Home against the veil over every
 * wallpaper (not only a white and a black one), and the fill of a chosen tile under its text. The wallpaper's colors and a
 * theme's own accent don't go through this. A color that passes is not touched.
 */
object PickedAccent {
    /** Whether the accent setting's value [id] stands for a color that is checked. */
    fun appliesTo(id: String) = id == CustomAccent.ID || Accents.byId(id) != null

    fun readable(t: Theme): Theme = tile(marks(t))

    /** Everything a mark in the accent can lie on: Home behind its content, the app list, and the theme's panels over them. */
    internal fun markGrounds(t: Theme): List<Int> {
        val home = HomeKit.homeGrounds(t); val list = Legibility.over(t.colors.scrimList, Legibility.WALLPAPERS)
        val m = t.look.materials
        val rows = m?.leather?.grounds() ?: m?.row?.let { r -> home.flatMap { r.grounds(it) } }.orEmpty()
        val strip = m?.strip?.let { s -> (home + list).flatMap { s.grounds(it) } }.orEmpty()
        val plate = t.look.plate?.let { Legibility.over(it.fill, list + home) }.orEmpty()
        val all = home + list + rows + strip + plate
        // A contrast depends on the lightness alone, so the darkest and the lightest ground of each side stand for the rest.
        return all.distinct().sortedBy { Contrast.luminance(it) }
    }

    private fun marks(t: Theme): Theme {
        val old = t.markAccent
        val new = Legibility.fit("marks of a chosen color", old, markGrounds(t), Legibility.MARK)
        if (new == old) return t
        fun moved(c: Int?) = if (c == old) new else c
        val c = t.colors
        return t.copy(
            colors = c.copy(dotHalo = moved(c.dotHalo)!!, stripTextActive = moved(c.stripTextActive)!!),
            look = t.look.copy(homeMark = new, colon = moved(t.look.colon), star = moved(t.look.star)))
    }

    /** The accent's share of a chosen tile is lowered until the tile's text reads on it. */
    private fun tile(t: Theme): Theme {
        val c = t.colors
        var a = c.tileSelected ushr 24
        while (a > 0 && tileContrast(c, Contrast.withAlpha(c.tileSelected, a)) < Legibility.TEXT) a--
        return if (a == c.tileSelected ushr 24) t else t.copy(colors = c.copy(tileSelected = Contrast.withAlpha(c.tileSelected, a)))
    }

    /** The lowest contrast of a chosen tile's text, with the tile filled with [fill]. */
    internal fun tileContrast(c: Palette, fill: Int): Double = listOf(c.background, c.sheetSolid).minOf { Contrast.ratio(c.textPrimary, Contrast.over(fill, it)) }
}
