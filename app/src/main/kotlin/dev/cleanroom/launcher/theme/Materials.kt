package dev.cleanroom.launcher.theme

/*
 * Task 016 B: what the surfaces of the five themes of [FiveLooks] are made of, as values only. Sizes are dp ("units"), a blur is a
 * standard deviation, angles are CSS angles. [grounds] give what text on a surface is checked against (014 E1). The painters are
 * in PanelPainters.kt; nothing here is drawn or loaded while another theme is shown.
 */

/** A shadow or a halo under text: [down] dp below it (negative: above), blurred by [blur]. */
data class TextShade(val color: Int, val down: Float, val blur: Float)

/** A gradient stop with an ARGB color. */
data class Tint(val at: Float, val color: Int)

/** A panel behind a favorite row or behind the strip. */
sealed interface PanelLook {
    val radiusDp: Float
    /** The strip's panel widens with the bulge (013 B); otherwise it stays as it is. */
    val follows: Boolean
    /** The panel over [below], where it reads worst: every tone that text can lie on. */
    fun grounds(below: Int): List<Int>
}

/** B1: clear glass with a thin edge and two fringes. */
data class PaneLook(val fill: List<Tint>, val edge: Int, val fringe1: Int, val fringe2: Int, override val radiusDp: Float = 4f) : PanelLook {
    override val follows get() = true
    override fun grounds(below: Int) = fill.map { Contrast.over(it.color, below) }
}

/** B2: tinted glass with a gloss on its top half. */
data class GlossLook(val tint: Int, val glossTop: Int, val glossMiddle: Int, val hairline: Int, val highlight: Int, val outer: Int,
                     val shadow: Int,
                     /** Where the topmost text begins, as a share of the gloss's height: a row's label under a preview is the highest at 0.35, the strip's first letter at 0. */
                     val textFrom: Float, override val radiusDp: Float = 9f) : PanelLook {
    override val follows get() = true
    override fun grounds(below: Int) = Contrast.over(tint, below).let { t -> listOf(t, Contrast.over(Contrast.blend(glossTop, glossMiddle, textFrom), t), Contrast.over(glossMiddle, t)) }
}

/** B3: the groove the strip's letters sit in, 22 wide with round ends. */
data class GrooveLook(val left: Int, val right: Int, val inner: Int, val under: Int, val widthDp: Float = 22f) : PanelLook {
    override val radiusDp get() = widthDp / 2f
    override val follows get() = false
    override fun grounds(below: Int) = listOf(left, right)
}

/** B3: one stitched leather panel behind all favorites, and the grooves between its rows. */
data class LeatherLook(val top: Int, val bottom: Int, val edge: Int, val highlight: Int, val shadow: Int, val stitch: Int,
                       val grooveUpper: Int, val grooveLower: Int, val radiusDp: Float = 22f, val paddingDp: Float = 12f) {
    fun grounds() = listOf(top, bottom)
}

/** The dot button's own shape and material. [symbol] colors its symbol; [grounds] is what the symbol lies on. */
sealed interface ButtonLook {
    fun grounds(below: Int): List<Int>
    /** Radius (dp) of the smallest circle around the drawn shape: the halo starts from it (B1, B4). */
    val aroundDp: Float
}
/** B1: a square pane of [sideDp] turned by 45 degrees. */
data class DiamondLook(val pane: PaneLook, val sideDp: Float = 48f) : ButtonLook {
    override fun grounds(below: Int) = pane.grounds(below)
    override val aroundDp get() = sideDp / 2f * Plates.SQRT2 - pane.radiusDp * (Plates.SQRT2 - 1f)
}
/** B2's gloss orb. */
data class OrbLook(val light: Int, val deep: Int, val hairline: Int, val outer: Int, val shadow: Int, val shine: Int) : ButtonLook {
    // The symbol lies in the middle: from 28% up to 72% of the button, below the shine.
    override fun grounds(below: Int) = listOf(deep, Contrast.blend(light, deep, ORB_SYMBOL))
    override val aroundDp get() = 26f
    private companion object { const val ORB_SYMBOL = 0.72f }
}
/** B3's polished metal. */
data class MetalLook(val center: Int, val middle: Int, val far: Int, val edge: Int, val highlight: Int, val shadow: Int) : ButtonLook {
    override fun grounds(below: Int) = listOf(center, middle)
    override val aroundDp get() = 26f
}
/** B4: a flat-top hexagon [widthDp] wide, a gradient at 160 degrees. */
data class HexagonLook(val from: Int, val to: Int, val widthDp: Float = 56f) : ButtonLook {
    override fun grounds(below: Int) = listOf(from, to)
    override val aroundDp get() = widthDp / 2f * 1.066f // its farthest corners: (25%, 3%) from the center
}
/** B5: a plain disc with a soft shadow. */
data class DiscLook(val fill: Int, val shadow: Int) : ButtonLook {
    override fun grounds(below: Int) = listOf(fill)
    override val aroundDp get() = 26f
}

/** What sheets, cards and the panel's cards carry besides their color, radius and [Look.edge]. */
sealed interface TrimLook
/** B1: the pane's fringes, on two opposite edges. */
data class FringeTrim(val fringe1: Int, val fringe2: Int) : TrimLook
/** B2: the highlight and the outer line all around, the gloss on the top 48 units only. */
data class GlossTrim(val glossTop: Int, val glossMiddle: Int, val highlight: Int, val outer: Int) : TrimLook
/** B3: the highlight under the top edge and a stitch line on surfaces at least 96 dp tall. */
data class StitchTrim(val highlight: Int, val stitch: Int) : TrimLook
/** B5: a soft shadow below. */
data class ShadowTrim(val shadow: Int) : TrimLook

/** B3: the flip cards of the Big clock. */
data class FlipLook(val top: Int, val beforeFold: Int, val afterFold: Int, val bottom: Int, val edge: Int, val highlight: Int,
                    val shadow: Int, val digit: Int, val font: FontSpec)

/** Everything a theme's surfaces are made of; a null part is drawn as in the older themes. */
data class Materials(
    val row: PanelLook? = null,
    val leather: LeatherLook? = null,
    val strip: PanelLook? = null,
    val button: ButtonLook,
    val trim: TrimLook? = null,
    val flip: FlipLook? = null,
    /** The shadow under text on a row panel or on the leather. */
    val text: TextShade? = null,
    /** Space between two row panels. */
    val gapDp: Float = 0f,
)
