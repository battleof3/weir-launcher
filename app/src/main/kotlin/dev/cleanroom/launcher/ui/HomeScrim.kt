package dev.cleanroom.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeManager

/**
 * Round 8: a soft black veil behind Home's top zone (status bar, top area, favorites) so white text stays legible on a
 * bright wallpaper. It reaches down to [contentBottom] and fades out over [END_DP], gently at both ends of the fade so that no
 * lower edge shows (QA r28 p4b); its strength comes from the wallpaper
 * ([strength], see WallpaperTone.scrimAlpha). It draws nothing itself that touches layout.
 */
class HomeScrim(context: Context) : View(context) {
    var strength = WallpaperTone.SCRIM_MIN
        set(v) { if (field != v) { field = v; rebuild(); invalidate() } }
    /** Y (px) where the content ends; the veil is solid above it. */
    var contentBottom = 0
        set(v) { if (field != v) { field = v; rebuild(); invalidate() } }
    /**
     * Height (px) of a navigation bar with buttons, or 0. Default's veil ends with the favorites; over a light wallpaper the bar's
     * white buttons then get a veil of their own, about 3:1 on white (QA r24 p1 visual 2). None over a dark wallpaper.
     */
    var navHeight = 0
        set(v) { if (field != v) { field = v; rebuild(); invalidate() } }
    /** Y (px) where the top area (clock, date, agenda) ends; 0 without one. */
    var topAreaBottom = 0
        set(v) { if (field != v) { field = v; rebuild(); if (pane > 0f) invalidate() } }
    /** How much of the veil behind the top area is there, 0 to 1. */
    private var pane = 0f
    private var paneFade: ValueAnimator? = null
    private val panePaint = Paint()
    private val belowPaint = Paint()

    /**
     * 017 D: while the launcher draws Glass's wallpaper itself, at its real size, the pane's bright outline lies behind the date or the
     * time. Then the veil is stronger behind the top area, so that their white text keeps 4.5:1 (QA r27 p1, T24). Not under a light veil, whose
     * text is dark, and not in Default.
     */
    fun shadeTop(on: Boolean, fadeMs: Long) {
        paneFade?.cancel(); paneFade = null
        val to = if (on) 1f else 0f
        if (pane == to) return
        if (fadeMs <= 0L) { pane = to; invalidate(); return }
        paneFade = ValueAnimator.ofFloat(pane, to).setDuration(fadeMs).apply { addUpdateListener { pane = it.animatedValue as Float; invalidate() }; start() }
    }
    private var paneWanted = false

    private val navPaint = Paint()
    private var navTop = 0f
    private val paint = Paint()
    private var veil = ThemeManager.current.colors.homeVeil and 0xFFFFFF

    fun applyTheme(t: Theme) { veil = t.colors.homeVeil and 0xFFFFFF; paneWanted = t.look.veilOnDark >= 0 && t.look.cover == null && t.dark; rebuild(); invalidate() }
    private val fade = context.dp(FADE_DP)
    private val endFade = context.dp(END_DP)
    /** The veil's alpha below the content. */
    private var below = 0

    init { isClickable = false; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { rebuild() }

    private fun rebuild() {
        val end = (contentBottom + endFade).coerceIn(1f, height.toFloat().coerceAtLeast(1f))
        val solidTo = (contentBottom.toFloat() / end).coerceIn(0f, 1f)
        // Over a dark wallpaper the veil ends with the content; the lighter the wallpaper, the more of it goes on to the bottom edge (QA r27 p1 V6).
        val light = ((strength - WallpaperTone.SCRIM_MIN).toFloat() / (WallpaperTone.SCRIM_MAX - WallpaperTone.SCRIM_MIN)).coerceIn(0f, 1f)
        below = if (contentBottom >= height) 0 else (strength * light).toInt()
        val ramp = veilRamp(strength, below, RAMP_STEPS)
        val colors = IntArray(ramp.size + 1) { (ramp[maxOf(0, it - 1)] shl 24) or veil }
        val at = FloatArray(ramp.size + 1) { if (it == 0) 0f else solidTo + (1f - solidTo) * (it - 1) / RAMP_STEPS }
        paint.shader = LinearGradient(0f, 0f, 0f, end, colors, at, Shader.TileMode.CLAMP)
        val low = topAreaBottom + fade
        panePaint.shader = LinearGradient(0f, 0f, 0f, low, intArrayOf(veil or (0xFF shl 24), veil or (0xFF shl 24), veil), floatArrayOf(0f, topAreaBottom / low, 1f), Shader.TileMode.CLAMP)
        val a = (NAV_ALPHA * light * (1f - below / 255f)).toInt()
        navTop = if (navHeight == 0 || a == 0) height.toFloat() else (height - 1.5f * navHeight)
        if (navTop < height) navPaint.shader = LinearGradient(0f, navTop, 0f, (height - navHeight).toFloat(), veil, (a shl 24) or veil, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        if (height == 0) return
        val end = (contentBottom + endFade).coerceIn(1f, height.toFloat())
        canvas.drawRect(0f, 0f, width.toFloat(), end, paint)
        if (below > 0 && end < height) canvas.drawRect(0f, end, width.toFloat(), height.toFloat(), belowPaint.apply { color = (below shl 24) or veil })
        if (pane > 0f && paneWanted && topAreaBottom > 0) {
            panePaint.alpha = (PANE_ALPHA * pane).toInt()
            canvas.drawRect(0f, 0f, width.toFloat(), topAreaBottom + fade, panePaint)
        }
        if (navTop < height) canvas.drawRect(0f, navTop, width.toFloat(), height.toFloat(), navPaint)
    }

    private companion object { const val FADE_DP = 56f; const val END_DP = 160f; const val RAMP_STEPS = 8; const val NAV_ALPHA = 0x78; const val PANE_ALPHA = 0x58 }
}

/** The veil's alpha from [from] to [to] in [steps] + 1 values along an S curve: it leaves [from] and reaches [to] without a corner. */
internal fun veilRamp(from: Int, to: Int, steps: Int) = IntArray(steps + 1) {
    val t = it.toFloat() / steps
    kotlin.math.round(from + (to - from) * t * t * (3f - 2f * t)).toInt()
}
