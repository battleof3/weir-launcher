package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable

/** Draws one kind of panel (a favorite row's, the strip's). Nothing is mirrored in right-to-left (016 E). Main thread. */
interface PanelPainter {
    /** Corner radius in px. */
    val radius: Float
    /** 017 A4: what is added to the fringes' places (copy 1; copy 2 the opposite), in dp, along the painter's own axes. */
    fun fringe(x: Float, y: Float) {}
    fun draw(c: Canvas, rect: RectF, rad: Float = radius, alpha: Int = 255)
    /** The strip's panel while the letters bulge: a band [width] px wide along [path], bent with them. */
    fun ribbon(c: Canvas, path: Path, width: Float, alpha: Int)
}

/** Draws the dot button's shape. */
interface ButtonPainter {
    /** Centered at [cx], [cy]; [d] is how many pixels one dp is (previews draw it smaller). */
    fun draw(c: Canvas, cx: Float, cy: Float, d: Float)
    /** 017 A4: as [PanelPainter.fringe], along the screen's axes. */
    fun fringe(x: Float, y: Float) {}
}

/** Task 016: which painter draws which of [Materials]. The painters are in CoolPainters.kt (Glass, Aero) and WarmPainters.kt (the other three). */
object PanelPainters {
    fun panel(c: Context, l: PanelLook): PanelPainter = when (l) {
        is PaneLook -> CoolPainters.pane(c, l)
        is GlossLook -> CoolPainters.gloss(c, l)
        is GrooveLook -> WarmPainters.groove(c, l)
    }

    fun button(l: ButtonLook): ButtonPainter = when (l) {
        is DiamondLook -> CoolPainters.diamond(l)
        is OrbLook -> CoolPainters.orb(l)
        is MetalLook -> WarmPainters.metal(l)
        is HexagonLook -> WarmPainters.hexagon(l)
        is DiscLook -> WarmPainters.disc(l)
    }

    /** Sheets, cards and the panel's cards: [base] is the plain surface with its color, corners and edge; [topOnly]: a bottom sheet. */
    fun surface(c: Context, l: TrimLook, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable = when (l) {
        is FringeTrim -> CoolPainters.fringed(c, l, base, radiusPx, topOnly)
        is GlossTrim -> CoolPainters.glossed(c, l, base, radiusPx, topOnly)
        is StitchTrim -> WarmPainters.stitched(c, l, base, radiusPx, topOnly)
        is ShadowTrim -> WarmPainters.shaded(c, l, base, radiusPx, topOnly)
    }

    /** A plain panel until its own painter exists. */
    internal fun flat(c: Context, l: PanelLook, color: Int) = object : PanelPainter {
        override val radius = ThemeKit.dp(c, l.radiusDp)
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(c: Canvas, rect: RectF, rad: Float, alpha: Int) {
            p.style = Paint.Style.FILL; p.color = Contrast.withAlpha(color, (color ushr 24) * alpha / 255); c.drawRoundRect(rect, rad, rad, p)
        }
        override fun ribbon(c: Canvas, path: Path, width: Float, alpha: Int) {
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = width
            p.color = Contrast.withAlpha(color, (color ushr 24) * alpha / 255); c.drawPath(path, p)
        }
    }
    internal fun flat(l: ButtonLook): ButtonPainter = object : ButtonPainter {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = l.grounds(0)[0] }
        override fun draw(c: Canvas, cx: Float, cy: Float, d: Float) = c.drawCircle(cx, cy, l.aroundDp * d, p)
    }
    internal fun flat(c: Canvas, p: IconPlate, size: Float) {
        c.drawPath(PlatePainter.path(p.shape, size / 2f, size / 2f, size), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.fillB })
    }
}
