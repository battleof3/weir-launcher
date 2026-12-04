package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeManager

/**
 * Round 8: a soft black veil behind Home's top zone (status bar, top area, favourites) so white text stays legible on a
 * bright wallpaper. It reaches down to [contentBottom] and fades out over [FADE_DP]; its strength comes from the wallpaper
 * ([strength], see WallpaperTone.scrimAlpha). It draws nothing itself that touches layout.
 */
class HomeScrim(context: Context) : View(context) {
    var strength = WallpaperTone.SCRIM_MIN
        set(v) { if (field != v) { field = v; rebuild(); invalidate() } }
    /** Y (px) where the content ends; the veil is solid above it. */
    var contentBottom = 0
        set(v) { if (field != v) { field = v; rebuild(); invalidate() } }
    private val paint = Paint()
    private var veil = ThemeManager.current.colors.homeVeil and 0xFFFFFF

    fun applyTheme(t: Theme) { veil = t.colors.homeVeil and 0xFFFFFF; rebuild(); invalidate() }
    private val fade = context.dp(FADE_DP)

    init { isClickable = false; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { rebuild() }

    private fun rebuild() {
        val end = (contentBottom + fade).coerceIn(1f, height.toFloat().coerceAtLeast(1f))
        val solidTo = (contentBottom.toFloat() / end).coerceIn(0f, 1f)
        val c = (strength shl 24) or veil
        paint.shader = LinearGradient(0f, 0f, 0f, end, intArrayOf(c, c, veil), floatArrayOf(0f, solidTo, 1f), Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        if (height == 0) return
        val end = (contentBottom + fade).coerceIn(1f, height.toFloat())
        canvas.drawRect(0f, 0f, width.toFloat(), end, paint)
    }

    private companion object { const val FADE_DP = 56f }
}
