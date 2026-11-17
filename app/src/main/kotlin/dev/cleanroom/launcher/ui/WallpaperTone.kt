package dev.cleanroom.launcher.ui


/** Decides whether the wallpaper is light enough that status-bar icons must be dark (item 1). */
object WallpaperTone {
    /** Relative luminance (0..1) above which a wallpaper colour counts as light. */
    const val LIGHT_LUMINANCE = 0.5f

    /**
     * Light when the system says the wallpaper supports dark text, or when its main colours are bright.
     * The colours are weighted 3:2:1 (primary, secondary, tertiary); missing ones are skipped.
     */
    fun isLight(supportsDarkText: Boolean, primary: Int?, secondary: Int?, tertiary: Int?): Boolean {
        if (supportsDarkText) return true
        var sum = 0f; var weight = 0f
        for ((c, w) in listOf(primary to 3f, secondary to 2f, tertiary to 1f)) {
            if (c == null) continue
            sum += luminance(c) * w; weight += w
        }
        return weight > 0f && sum / weight >= LIGHT_LUMINANCE
    }

    fun luminance(argb: Int): Float {
        fun lin(v: Int): Double { val c = v / 255.0; return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4) }
        return (0.2126 * lin((argb shr 16 and 0xFF)) + 0.7152 * lin((argb shr 8 and 0xFF)) + 0.0722 * lin((argb and 0xFF))).toFloat()
    }

    /** Alpha (0..255) of the black veil behind Home's labels, by the brightest of the wallpaper's main colours. */
    const val SCRIM_MIN = 0x40
    const val SCRIM_MAX = 0x8C

    /**
     * Home draws white text straight on the wallpaper, whose top part may be much brighter than its average colours.
     * So the veil follows the BRIGHTEST main colour: dark wallpapers get a light veil, near-white ones a strong one.
     * A wallpaper that asks for dark text counts as the brightest.
     */
    fun scrimAlpha(supportsDarkText: Boolean, primary: Int?, secondary: Int?, tertiary: Int?): Int {
        if (supportsDarkText) return SCRIM_MAX
        val peak = listOfNotNull(primary, secondary, tertiary).maxOfOrNull { luminance(it) } ?: return SCRIM_MIN
        val k = ((peak - 0.1f) / 0.5f).coerceIn(0f, 1f)
        return SCRIM_MIN + ((SCRIM_MAX - SCRIM_MIN) * k).toInt()
    }
}
