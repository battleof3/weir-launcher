package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Task 012 A: the matching wallpapers as data, in the frame of A2 (390 x 844 units, y down). Pure Kotlin, no platform types:
 * unit tests check the geometry and colors. [WallpaperRenderer] turns a [Wallpaper] into pixels. Nothing here is touched at
 * the launcher's start; only the settings rows and the wallpaper screen use it.
 */

const val FRAME_W = 390f
const val FRAME_H = 844f

/** An sRGB color with channels 0..255 (not rounded) and alpha 0..1. */
data class Rgba(val r: Float, val g: Float, val b: Float, val a: Float = 1f) {
    fun alpha(x: Float) = copy(a = x)
    companion object {
        fun hex(rgb: Int, a: Float = 1f) = Rgba(((rgb shr 16) and 0xFF).toFloat(), ((rgb shr 8) and 0xFF).toFloat(), (rgb and 0xFF).toFloat(), a)

        /** The usual hue (degrees), saturation and lightness (0..1) notation. */
        fun hsl(h: Float, s: Float, l: Float, a: Float = 1f): Rgba {
            val c = (1f - abs(2f * l - 1f)) * s
            val hp = ((h % 360f + 360f) % 360f) / 60f
            val x = c * (1f - abs(hp % 2f - 1f))
            val (r, g, b) = when (hp.toInt()) {
                0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
                3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
            }
            val m = l - c / 2f
            return Rgba((r + m) * 255f, (g + m) * 255f, (b + m) * 255f, a)
        }
    }
}

/** A gradient stop at [at] (0..1). */
data class Stop(val at: Float, val color: Rgba)

/** The color of [stops] (sorted) at [t], interpolated per channel in sRGB; the ends keep their colors. */
fun colorAt(stops: List<Stop>, t: Float): Rgba {
    if (t <= stops.first().at) return stops.first().color
    for (i in 1 until stops.size) {
        val b = stops[i]
        if (t <= b.at) {
            val a = stops[i - 1]
            val f = (t - a.at) / (b.at - a.at)
            return Rgba(a.color.r + (b.color.r - a.color.r) * f, a.color.g + (b.color.g - a.color.g) * f,
                a.color.b + (b.color.b - a.color.b) * f, a.color.a + (b.color.a - a.color.a) * f)
        }
    }
    return stops.last().color
}

/**
 * The CSS gradient line for [angle] degrees (0 = up, clockwise) over the box at [x], [y] of size [w] x [h]: [t] is 0 at the
 * line's start and 1 at its end.
 */
class GradientLine(angle: Float, x: Float, y: Float, w: Float, h: Float) {
    val dx = sin(Math.toRadians(angle.toDouble())).toFloat()
    val dy = -cos(Math.toRadians(angle.toDouble())).toFloat()
    val length = abs(w * dx) + abs(h * dy)
    private val cx = x + w / 2f
    private val cy = y + h / 2f
    fun t(px: Float, py: Float) = ((px - cx) * dx + (py - cy) * dy) / length + 0.5f
}

/** Cover-scaling of the frame onto a [width] x [height] screen: one factor for both directions, centered. */
class Cover(width: Int, height: Int) {
    val scale = max(width / FRAME_W, height / FRAME_H)
    /** Where the frame's origin lands, in pixels (never positive: the overflow is cut off). */
    val offX = (width - FRAME_W * scale) / 2f
    val offY = (height - FRAME_H * scale) / 2f
    fun frameX(px: Float) = (px - offX) / scale
    fun frameY(py: Float) = (py - offY) / scale
}

/** A circle given as A2 does: the top left corner of its bounding square and its diameter. */
data class Circle(val x: Float, val y: Float, val size: Float) {
    val cx get() = x + size / 2f
    val cy get() = y + size / 2f
    val r get() = size / 2f
}

/** An ellipse by the top left corner and size of its bounding box. */
data class Oval(val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx get() = x + w / 2f
    val cy get() = y + h / 2f
    val rx get() = w / 2f
    val ry get() = h / 2f
}

/** The night moon (A3): the part of a circle not covered by an equal one; [dx], [dy] is where that one's center lies. */
data class CrescentShape(val cx: Float, val cy: Float, val r: Float, val dx: Float, val dy: Float) {
    companion object {
        /** The equal circle is moved by ([moveX], [moveY]); the pair is then turned [ccw] degrees counterclockwise (as seen). */
        fun of(cx: Float, cy: Float, size: Float, moveX: Float, moveY: Float, ccw: Float): CrescentShape {
            val c = cos(Math.toRadians(ccw.toDouble())).toFloat()
            val s = sin(Math.toRadians(ccw.toDouble())).toFloat()
            return CrescentShape(cx, cy, size / 2f, moveX * c + moveY * s, -moveX * s + moveY * c) // y points down
        }
    }

    fun contains(x: Float, y: Float): Boolean {
        fun d(a: Float, b: Float) = sqrt(a * a + b * b)
        return d(x - cx, y - cy) <= r && d(x - cx - dx, y - cy - dy) > r
    }
}

/** One layer of a wallpaper, bottom to top. */
sealed class Layer {
    /** A layer that brings its own painter (task 016 D: WallpapersCool.kt, WallpapersWarm.kt). */
    abstract class Drawn : Layer() { internal abstract fun painter(): WallpaperRenderer.Painter }
    data class Fill(val color: Rgba) : Layer()
    /** Stops down or across the whole frame at a CSS [angle]. */
    data class FrameGradient(val angle: Float, val stops: List<Stop>) : Layer()
    /** A filled ellipse under a Gaussian blur of standard deviation [sigma] frame units (0: sharp). */
    data class Shape(val oval: Oval, val color: Rgba, val sigma: Float = 0f) : Layer()
    /** A ring: the band between the radii [inner] and [outer] around the circle's center. */
    data class Ring(val cx: Float, val cy: Float, val inner: Float, val outer: Float, val color: Rgba) : Layer()
    /** A circle filled with a CSS linear gradient over its bounding square. */
    data class LinearDisc(val circle: Circle, val angle: Float, val stops: List<Stop>) : Layer()
    /** A circle filled with a radial gradient around ([gx], [gy]) that reaches its last stop at [radius]. */
    data class RadialDisc(val circle: Circle, val gx: Float, val gy: Float, val radius: Float, val stops: List<Stop>) : Layer()
    data class Crescent(val shape: CrescentShape, val color: Rgba) : Layer()
    /** An elliptical radial gradient over the whole frame: stops are shares of the way out to the ellipse. */
    data class Vignette(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val stops: List<Stop>) : Layer()
    /** Dots every [step] units from ([start], [start]), of radius [radius] with an edge softened over [soft] units. */
    data class Dots(val start: Float, val step: Float, val radius: Float, val soft: Float, val color: Rgba) : Layer()
}

/**
 * One wallpaper: [id] is stable (saved state, debug files: "themeId-id"). [dark]: the variant of the theme it is meant for
 * (task 014 C). [tone]: the main color the platform reports for it, near enough for the preview's veil and Wallpaper tint.
 */
data class Wallpaper(val themeId: String, val id: String, val nameRes: Int, val layers: List<Layer>, val tone: Rgba? = null, val dark: Boolean = true)

/**
 * Task 012 A3 and 014 C: the wallpapers, theme by theme, the light ones before the dark ones, each group in the order given
 * there. Daylight and Night are a pair: either offers all six. Default (and the debug test theme) have none.
 */
object Wallpapers {
    fun of(themeId: String): List<Wallpaper> = when (themeId) {
        Themes.DAYLIGHT_ID, Themes.NIGHT_ID -> listOf(
            daylight("sand", R.string.wallpaper_sand, 0xf5f0e9, 0xf3d4bd, 0xdce6d2, 0xe6def0),
            daylight("mist", R.string.wallpaper_mist, 0xeef2f6, 0xcfe0f1, 0xe3e6f2, 0xd8ebe7),
            daylight("sage", R.string.wallpaper_sage, 0xeff3eb, 0xd4e4cc, 0xede6d0, 0xd2e5e0),
            night("ember", R.string.wallpaper_ember, 0x17121a, 0x3b2140, 0x5c2a1b, 0xe9d6bd),
            night("dusk", R.string.wallpaper_dusk, 0x121425, 0x2f2a55, 0x57303d, 0xdcd3e6),
            night("pine", R.string.wallpaper_pine, 0x0f1613, 0x1f3a2f, 0x4a3418, 0xe2d8c0),
        )
        Themes.PURE_BLACK_ID -> listOf(white(), Wallpaper(themeId, "black", R.string.wallpaper_black, listOf(Layer.Fill(Rgba.hex(0x000000)))))
        Themes.WALLPAPER_TINT_ID -> listOf(
            tintLight("teal-light", R.string.wallpaper_teal, 178f), tintLight("indigo-light", R.string.wallpaper_indigo, 235f),
            tintLight("rose-light", R.string.wallpaper_rose, 340f),
            tint("teal", R.string.wallpaper_teal, 178f), tint("indigo", R.string.wallpaper_indigo, 235f), tint("rose", R.string.wallpaper_rose, 340f),
        )
        Themes.PAPER_ID -> listOf(paper(), paperDark())
        Themes.FROSTED_GLASS_ID -> listOf(glassLight(), glass())
        Themes.GLASS_ID -> WallpapersCool.beam()
        Themes.AERO_ID -> WallpapersCool.sky()
        Themes.SKEUOMORPHIC_ID -> WallpapersWarm.linen()
        Themes.HIVE_ID -> WallpapersWarm.honeycomb()
        Themes.CAT_CAFE_ID -> WallpapersWarm.latte()
        else -> emptyList()
    }

    /** Task 014 C1: the list as the screen shows it, the wallpapers of the variant shown now first. */
    fun shownFirst(themeId: String, dark: Boolean): List<Wallpaper> = of(themeId).sortedBy { it.dark != dark }

    private fun white() = Wallpaper(Themes.PURE_BLACK_ID, "white", R.string.wallpaper_white, listOf(Layer.Fill(Rgba.hex(0xffffff))),
        Rgba.hex(0xffffff), dark = false)

    private fun daylight(id: String, name: Int, base: Int, a: Int, b: Int, c: Int): Wallpaper {
        fun cloud(x: Float, y: Float, size: Float, color: Int, blur: Float, opacity: Float) =
            Layer.Shape(Oval(x, y, size, size), Rgba.hex(color, opacity), blur)
        fun ring(x: Float, y: Float, size: Float, alpha: Float) = centeredRing(Circle(x, y, size), 1f, Rgba.hex(0x1d2330, alpha))
        return Wallpaper(Themes.DAYLIGHT_ID, id, name, listOf(
            Layer.Fill(Rgba.hex(base)),
            cloud(150f, -110f, 360f, a, 56f, 0.9f),
            cloud(-140f, 420f, 380f, b, 64f, 0.85f),
            cloud(190f, 560f, 280f, c, 60f, 0.8f),
            ring(236f, 64f, 210f, 0.05f),
            ring(266f, 94f, 150f, 0.04f),
        ), Rgba.hex(base), dark = false)
    }

    /** An outline centered on the circle of the stated size (A2). */
    private fun centeredRing(c: Circle, width: Float, color: Rgba) = Layer.Ring(c.cx, c.cy, c.r - width / 2f, c.r + width / 2f, color)

    private fun night(id: String, name: Int, base: Int, top: Int, low: Int, moon: Int) = Wallpaper(Themes.NIGHT_ID, id, name, listOf(
        Layer.Fill(Rgba.hex(base)),
        Layer.Shape(Oval(120f, -160f, 420f, 420f), Rgba.hex(top, 0.75f), 80f),
        Layer.Shape(Oval(-180f, 600f, 520f, 420f), Rgba.hex(low, 0.7f), 90f),
        Layer.Crescent(CrescentShape.of(309f, 101f, 46f, -9f, 5f, 18f), Rgba.hex(moon, 0.55f)),
        Layer.Vignette(195f, 380f, 1.2f * FRAME_W, 0.7f * FRAME_H, listOf(Stop(0.4f, Rgba.hex(0, 0f)), Stop(1f, Rgba.hex(0, 0.35f)))),
    ), Rgba.hex(base))

    /** The colors of one variant of the landscape (012 A3, 014 C2). */
    private class Land(val sky: List<Rgba>, val ring: Rgba, val sun: List<Rgba>, val far: Rgba, val hill1: Rgba, val hill2: Rgba, val hill3: Rgba)

    /** The second hue: the sun's, the ring's and the nearest hill's. */
    private fun second(h: Float) = (h + 215f) % 360f

    private fun tint(id: String, name: Int, h: Float): Wallpaper {
        val s = second(h)
        return landscape(id, name, dark = true, Rgba.hsl(h, 0.38f, 0.25f), Land(
            listOf(Rgba.hsl(h, 0.46f, 0.22f), Rgba.hsl(h, 0.50f, 0.17f), Rgba.hsl(h, 0.54f, 0.11f)),
            Rgba.hsl(s, 0.80f, 0.62f, 0.32f),
            listOf(Rgba.hsl(s, 0.92f, 0.70f), Rgba.hsl(s, 0.84f, 0.56f), Rgba.hsl(s, 0.78f, 0.47f)),
            Rgba.hsl(h, 0.38f, 0.25f), Rgba.hsl(h, 0.40f, 0.27f), Rgba.hsl(h, 0.44f, 0.20f), Rgba.hsl(s, 0.36f, 0.21f),
        ))
    }

    private fun tintLight(id: String, name: Int, h: Float): Wallpaper {
        val s = second(h)
        return landscape(id, name, dark = false, Rgba.hsl(h, 0.42f, 0.71f), Land(
            listOf(Rgba.hsl(h, 0.52f, 0.84f), Rgba.hsl(h, 0.50f, 0.89f), Rgba.hsl(h, 0.44f, 0.93f)),
            Rgba.hsl(s, 0.70f, 0.55f, 0.35f),
            listOf(Rgba.hsl(s, 0.96f, 0.84f), Rgba.hsl(s, 0.90f, 0.76f), Rgba.hsl(s, 0.84f, 0.69f)),
            Rgba.hsl(h, 0.42f, 0.78f), Rgba.hsl(h, 0.42f, 0.71f), Rgba.hsl(h, 0.40f, 0.62f), Rgba.hsl(s, 0.48f, 0.78f),
        ))
    }

    private fun landscape(id: String, name: Int, dark: Boolean, tone: Rgba, l: Land): Wallpaper {
        fun hill(x: Float, y: Float, w: Float, ht: Float, color: Rgba) = Layer.Shape(Oval(x, y, w, ht), color)
        val sun = Circle(214f, 48f, 210f)
        val gx = sun.x + 0.38f * sun.size
        val gy = sun.y + 0.36f * sun.size
        val farX = 0.62f * sun.size
        val farY = 0.64f * sun.size
        return Wallpaper(Themes.WALLPAPER_TINT_ID, id, name, listOf(
            Layer.FrameGradient(180f, listOf(Stop(0f, l.sky[0]), Stop(0.45f, l.sky[1]), Stop(1f, l.sky[2]))),
            centeredRing(Circle(190f, 24f, 258f), 1f, l.ring),
            Layer.RadialDisc(sun, gx, gy, sqrt(farX * farX + farY * farY), listOf(Stop(0f, l.sun[0]), Stop(0.62f, l.sun[1]), Stop(1f, l.sun[2]))),
            hill(150f, 206f, 540f, 420f, l.far),
            hill(-300f, 452f, 780f, 620f, l.hill1),
            hill(40f, 618f, 720f, 520f, l.hill2),
            hill(-220f, 756f, 620f, 420f, l.hill3),
        ), tone, dark)
    }

    private fun paper() = sheet("paper", dark = false, ground = 0xf3f0e7, ink = 0x141414, dots = 0.11f, rings = 0.22f)

    private fun paperDark() = sheet("paper-dark", dark = true, ground = 0x141311, ink = 0xf3f0e7, dots = 0.13f, rings = 0.24f)

    private fun sheet(id: String, dark: Boolean, ground: Int, ink: Int, dots: Float, rings: Float) =
        Wallpaper(Themes.PAPER_ID, id, R.string.wallpaper_paper, listOf(
            Layer.Fill(Rgba.hex(ground)),
            Layer.Dots(9f, 18f, 1f, 0.3f, Rgba.hex(ink, dots)),
        ) + listOf(56f, 86f, 116f, 146f).map { Layer.Ring(390f, 28f, it - 0.75f, it + 0.75f, Rgba.hex(ink, rings)) }, Rgba.hex(ground), dark)

    private val glassA = Rgba.hex(0xff4f9a)
    private val glassB = Rgba.hex(0xff9a3c)
    private val glassC = Rgba.hex(0x39c8ff)

    private fun glass() = glassScene("glass", dark = true, listOf(0x1b1144, 0x2a1260, 0x0f0b2a), glows = listOf(0.95f, 0.9f, 0.85f),
        solid = 1f, ring = 0.55f, tone = 0x2a1260)

    private fun glassLight() = glassScene("glass-light", dark = false, listOf(0xe6defa, 0xfbe3ef, 0xdcecfb), glows = listOf(0.5f, 0.5f, 0.5f),
        solid = 0.8f, ring = 0.8f, tone = 0xf0e0f2)

    private fun glassScene(id: String, dark: Boolean, ground: List<Int>, glows: List<Float>, solid: Float, ring: Float, tone: Int): Wallpaper {
        fun glow(x: Float, y: Float, size: Float, color: Rgba, alpha: Float): Layer {
            val c = Circle(x, y, size)
            return Layer.RadialDisc(c, c.cx, c.cy, c.r, listOf(Stop(0f, color.alpha(alpha)), Stop(1f, color.alpha(0f))))
        }
        fun disc(x: Float, y: Float, size: Float, color: Rgba) = Layer.Shape(Oval(x, y, size, size), color.alpha(solid))
        val around = Circle(50f, 552f, 116f)
        return Wallpaper(Themes.FROSTED_GLASS_ID, id, R.string.theme_frosted_glass, listOf(
            Layer.FrameGradient(165f, listOf(Stop(0f, Rgba.hex(ground[0])), Stop(0.48f, Rgba.hex(ground[1])), Stop(1f, Rgba.hex(ground[2])))),
            glow(70f, 0f, 520f, glassA, glows[0]),
            glow(-180f, 330f, 480f, glassB, glows[1]),
            glow(130f, 560f, 420f, glassC, glows[2]),
            Layer.LinearDisc(Circle(226f, 392f, 150f), 150f, listOf(Stop(0.1f, glassB.alpha(solid)), Stop(0.9f, glassA.alpha(solid)))),
            disc(62f, 352f, 58f, glassC),
            Layer.Ring(around.cx, around.cy, around.r - 2f, around.r, Rgba.hex(0xffffff, ring)), // inside its circle
            disc(250f, 650f, 40f, glassA),
        ), Rgba.hex(tone), dark)
    }
}
