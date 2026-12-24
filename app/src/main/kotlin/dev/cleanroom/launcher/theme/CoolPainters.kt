package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable

/** Task 016 B1, B2, C1: what Glass and Aero draw. */
internal object CoolPainters {
    fun pane(c: Context, l: PaneLook): PanelPainter = PanelPainters.flat(c, l, l.fill[1].color)
    fun gloss(c: Context, l: GlossLook): PanelPainter = PanelPainters.flat(c, l, l.tint)
    fun diamond(l: DiamondLook): ButtonPainter = PanelPainters.flat(l)
    fun orb(l: OrbLook): ButtonPainter = PanelPainters.flat(l)
    fun fringed(c: Context, l: FringeTrim, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable = base
    fun glossed(c: Context, l: GlossTrim, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable = base
    fun lensRing(c: Canvas, p: IconPlate, size: Float) = PanelPainters.flat(c, p, size)
    fun glossOrb(c: Canvas, p: IconPlate, size: Float) = PanelPainters.flat(c, p, size)
}
