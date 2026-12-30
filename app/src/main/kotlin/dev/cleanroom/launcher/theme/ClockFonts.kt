package dev.cleanroom.launcher.theme

import kotlin.math.abs

/** Task 024 C1: how the clock on Home is drawn. A weight of 0 is the theme's own; [size] in percent of today's. Left and right are the screen's sides. */
data class ClockLook(val timeWeight: Int = 0, val textWeight: Int = 0, val size: Int = 100, val align: ClockAlign = ClockAlign.OWN) {
    val scale get() = size / 100f

    companion object {
        val WEIGHTS = listOf(200, 300, 400, 500, 700, 900)
        const val SIZE_FROM = 60
        const val SIZE_TO = 140
        const val SIZE_STEP = 10
    }
}

enum class ClockAlign(val id: String) {
    OWN("own"), LEFT("left"), CENTER("center"), RIGHT("right");

    /** How far from the start edge a line of [line] begins in a room of [room]; [own]: where the layout itself puts it. */
    fun lead(room: Float, line: Float, rtl: Boolean, own: Float = 0f): Float = when (this) {
        OWN -> own
        CENTER -> (room - line) / 2f
        LEFT -> if (rtl) room - line else 0f
        RIGHT -> if (rtl) 0f else room - line
    }

    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: OWN }
}

/**
 * The clock's fonts where one theme's differ: [time], [line] (the time in One line), [day] (Analog's day of the month), [period] (the day period where it isn't
 * drawn in the time's font) and [flip] (the digits on flip cards). [timeShades], [textShades]: how often their shadow is drawn, more
 * than once for letters thinner than the theme's own (T14: a thin letter casts a weaker shadow). All other texts of the clock take the copied theme's own fonts, see [forClock].
 */
data class ClockFonts(val time: FontSpec, val line: FontSpec, val day: FontSpec, val period: FontSpec?, val flip: FontSpec?,
    val timeShades: Int = 1, val textShades: Int = 1)

/** The weight as drawn, also of the platform's fonts that have it in their name. */
private val FontSpec.drawn: Int get() = when { asset != null || weight != 400 -> weight; family.endsWith("-light") -> 300; family.endsWith("-medium") -> 500; else -> weight }

private fun shades(now: FontSpec, own: FontSpec) = if (now.drawn >= own.drawn) 1 else if (now.drawn < 300) 3 else 2

/**
 * The dark variants in which the thinnest letters stayed under 014 E1's contrast over a busy wallpaper even so (QA r38 part D): their
 * shadow is drawn more often, [THIN_TIME] and [THIN_TEXT] times.
 */
private val THIN_NEEDS_MORE = setOf(Themes.WALLPAPER_TINT_ID, Themes.AERO_ID, Themes.SKEUOMORPHIC_ID, Themes.HIVE_ID)
private const val THIN_TIME = 4
private const val THIN_TEXT = 6

/** The weights the font can draw; null: every one of [ClockLook.WEIGHTS] (the platform's own font). */
private fun FontSpec.weights(): IntRange? = when {
    asset == null -> null
    asset.contains("atkinson") -> 400..700
    asset.contains("Quicksand") || asset.contains("dm_sans") -> 300..700
    asset.contains("Nunito") -> 200..1000
    else -> 200..700
}

/** The weight nearest to [w] that the font has. */
fun FontSpec.nearest(w: Int): Int {
    val r = weights() ?: return w
    return if (!variable) (if (abs(w - r.first) <= abs(w - r.last)) r.first else r.last) else w.coerceIn(r)
}

/** The same font in the weight nearest to [w]. */
fun FontSpec.at(w: Int): FontSpec {
    val n = nearest(w)
    if (asset == null) return if (family.startsWith("sans-serif")) copy(family = "sans-serif", weight = n) else copy(weight = n)
    if (!variable) return copy(weight = n, asset = if (n >= 600) "fonts/atkinson_bold.ttf" else "fonts/atkinson_regular.ttf")
    return copy(weight = n)
}

/** Those of [ClockLook.WEIGHTS] that look different in this font, each once: where two would look the same, the one the font really has. */
fun FontSpec.offered(): List<Int> = ClockLook.WEIGHTS.groupBy { nearest(it) }.map { (has, all) -> all.firstOrNull { it == has } ?: all.first() }

/** The one of [offered] that a stored [w] is drawn as. */
fun FontSpec.offeredFor(w: Int): Int = if (w == 0) 0 else nearest(w).let { n -> offered().first { nearest(it) == n } }

/** The font of the time in [t]'s clock, for the control. */
fun clockTimeFont(t: Theme): FontSpec = t.type.clock
/** The font of the clock's other texts. */
fun clockTextFont(t: Theme): FontSpec = t.type.clockText ?: t.type.medium

/** The weekday's font beside texts of weight [w], for a theme that makes it bolder: by 200 or more where the font has that, else its boldest. */
private fun FontSpec.bolder(w: Int): FontSpec {
    val more = offered().map { nearest(it) }.filter { it > nearest(w) }
    return at(more.firstOrNull { it >= nearest(w) + 200 } ?: more.lastOrNull() ?: w)
}

/** Task 024 C1: this theme as the clock is drawn in it: the texts beside the time are its [Typography.medium]. */
fun Theme.forClock(look: ClockLook): Theme {
    val ty = type
    fun time(f: FontSpec) = if (look.timeWeight == 0) f else f.at(look.timeWeight)
    val text = clockTextFont(this).let { if (look.textWeight == 0) it else it.at(look.textWeight) }
    val changed = look.textWeight != 0 || ty.clockText != null
    // The day is a date, not the clock's digits (016 B5): it follows the texts' weight in its own font.
    val day = (if (ty.digits != null) ty.medium else ty.clockText ?: ty.clock).let { if (look.textWeight == 0) it else it.at(look.textWeight) }
    fun shades(now: FontSpec, own: FontSpec, thinnest: Int) =
        shades(now, own).let { if (it > 1 && dark && id in THIN_NEEDS_MORE && now.weight == now.nearest(ClockLook.WEIGHTS.first())) thinnest else it }
    val fonts = ClockFonts(time(ty.clock), time(ty.digits ?: ty.medium), day, ty.digits?.let { time(ty.medium) }, this.look.materials?.flip?.font?.let { time(it) },
        timeShades = shades(time(ty.clock), ty.clock, THIN_TIME), textShades = shades(text, ty.medium, THIN_TEXT))
    return copy(type = ty.copy(medium = text, body = if (changed) text else ty.body, bold = if (look.textWeight == 0) ty.bold else ty.bold.bolder(look.textWeight),
        light = if (changed && text.weight <= 300) text else ty.light, onClock = fonts))
}

val Theme.clockFonts: ClockFonts get() = type.onClock ?: forClock(ClockLook()).type.onClock!!
