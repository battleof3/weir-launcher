package dev.cleanroom.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.ThemeManager

/**
 * Task 024 F1: "this can be changed", a pencil on a 16 dp disc. The disc is in the theme's text color with the pencil in the
 * sheet's own, and a ring of the sheet's color sets it off from whatever icon lies under it.
 */
@SuppressLint("ViewConstructor")
class PencilBadge(context: Context) : View(context) {
    /** The disc with its ring. */
    val size = context.dpi(DISC_DP + 2 * RING_DP)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pencil = Path()

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onDraw(c: Canvas) {
        val t = ThemeManager.current
        val ground = Contrast.withAlpha(t.colors.sheetSolid, 0xFF)
        val half = width / 2f
        paint.color = ground; c.drawCircle(half, half, half, paint)
        paint.color = Contrast.withAlpha(t.colors.textPrimary, 0xFF); c.drawCircle(half, half, half - dp(RING_DP), paint)
        // Drawn upright on a 16-unit disc, then tilted: point, shaft and the end apart from it.
        val u = (width - 2 * dp(RING_DP)) / DISC_DP
        pencil.rewind()
        pencil.moveTo(0f, 5f * u); pencil.lineTo(-1.6f * u, 2.6f * u); pencil.lineTo(1.6f * u, 2.6f * u); pencil.close()
        pencil.addRect(-1.6f * u, -3f * u, 1.6f * u, 2f * u, Path.Direction.CW) // theme-ok: a symbol's shape
        pencil.addRect(-1.6f * u, -5f * u, 1.6f * u, -3.7f * u, Path.Direction.CW) // theme-ok: a symbol's shape
        paint.color = ground
        c.save(); c.translate(half, half); c.rotate(45f); c.drawPath(pencil, paint); c.restore()
    }

    private companion object {
        const val DISC_DP = 16f
        const val RING_DP = 1.5f
    }
}
