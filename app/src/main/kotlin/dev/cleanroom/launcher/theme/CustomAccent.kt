package dev.cleanroom.launcher.theme

/**
 * Task 028: the custom accent color as plain values, so unit tests can run it: its stored and typed form, and the picker's
 * model (HSL). Nothing here draws; the chosen color is made readable where it is used, by the themes ([Legibility]).
 */
object CustomAccent {
    /** The accent setting's value while the custom color is chosen; the color itself is stored beside it. */
    const val ID = "custom"

    /** The steps of the keyboard and of screen readers: degrees of hue, and percent of saturation and lightness. */
    const val STEP_HUE = 5f
    const val STEP = 0.05f

    /** What the text of the hex field is: a color, something that may still become one, or something that can't. */
    enum class Entry { COMPLETE, UNFINISHED, WRONG }

    private fun digits(text: String) = text.trim().removePrefix("#")
    private fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    fun entry(text: String): Entry {
        val d = digits(text)
        return when {
            d.length > 6 || !d.all(::isHex) -> Entry.WRONG
            d.length == 6 -> Entry.COMPLETE
            else -> Entry.UNFINISHED
        }
    }

    /** #RRGGBB, upper or lower case, with or without #, spaces around it ignored; null for everything else. */
    fun parse(text: String): Int? = if (entry(text) != Entry.COMPLETE) null else (0xFF shl 24) or digits(text).toInt(16)

    /** The stored and shown form of [color]. */
    fun format(color: Int): String = "#" + Integer.toHexString(color and 0xFFFFFF or 0x1000000).substring(1).uppercase()

    /** The custom color as chosen: [stored] while the accent setting is [accentId]; null where another accent is chosen or the color can't be read. */
    fun chosen(accentId: String, stored: String): Int? = if (accentId == ID) parse(stored) else null

    /** The English name's place in the list of color words for [hue] (degrees): 0 red, 1 orange, and on around the circle. */
    fun hueWord(hue: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val from = floatArrayOf(15f, 45f, 70f, 90f, 150f, 175f, 200f, 255f, 285f, 320f, 345f)
        val at = from.indexOfFirst { h < it }
        return if (at < 0) 0 else at
    }
    const val HUE_WORDS = 11

    /**
     * The picker's color: hue (0 until 360), saturation and lightness (0..1). A color without a hue keeps the last hue, and black
     * and white also keep the last saturation, so that the handle on the wheel stays; without an earlier one both are 0.
     */
    class Hsl(hue: Float = 0f, saturation: Float = 0f, lightness: Float = 0f) {
        var hue = hue
            private set
        var saturation = saturation
            private set
        var lightness = lightness
            private set

        val color: Int get() = Contrast.hsl(hue, saturation, lightness)

        fun set(rgb: Int) {
            val (h, s, l) = ThemeLooks.hslOf(rgb)
            val r = rgb shr 16 and 0xFF; val g = rgb shr 8 and 0xFF; val b = rgb and 0xFF
            lightness = l
            if (r == g && g == b) { if (r != 0 && r != 255) saturation = 0f } // gray: the handle goes to the middle
            else { hue = h % 360f; saturation = s.coerceIn(0f, 1f) }
        }

        /** The same color keeps the hue and saturation it was made with: rounding to eight bits would move them. */
        fun follow(rgb: Int) { if (color != rgb) set(rgb) }

        fun wheel(h: Float, s: Float) { hue = ((h % 360f) + 360f) % 360f; saturation = s.coerceIn(0f, 1f) }
        fun light(l: Float) { lightness = l.coerceIn(0f, 1f) }

        fun save() = floatArrayOf(hue, saturation, lightness)
        fun restore(v: FloatArray?) { if (v != null && v.size == 3) { hue = v[0]; saturation = v[1]; lightness = v[2] } }
    }
}
