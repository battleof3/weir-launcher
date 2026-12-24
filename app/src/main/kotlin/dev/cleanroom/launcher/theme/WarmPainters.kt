package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable

/** Task 016 B3 to B5, C1: what Skeuomorphic, Hive and Cat café draw. */
internal object WarmPainters {
    fun groove(c: Context, l: GrooveLook): PanelPainter = PanelPainters.flat(c, l, l.left)
    fun metal(l: MetalLook): ButtonPainter = PanelPainters.flat(l)
    fun hexagon(l: HexagonLook): ButtonPainter = PanelPainters.flat(l)
    fun disc(l: DiscLook): ButtonPainter = PanelPainters.flat(l)
    fun stitched(c: Context, l: StitchTrim, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable = base
    fun shaded(c: Context, l: ShadowTrim, base: GradientDrawable, radiusPx: Float, topOnly: Boolean): Drawable = base
    fun beveledTile(c: Canvas, p: IconPlate, size: Float) = PanelPainters.flat(c, p, size)
    fun hexagonCell(c: Canvas, p: IconPlate, size: Float) = PanelPainters.flat(c, p, size)
    fun earedTile(c: Canvas, p: IconPlate, size: Float) = PanelPainters.flat(c, p, size)
}
