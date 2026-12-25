package dev.cleanroom.launcher.dot

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import dev.cleanroom.launcher.theme.ThemeManager
import android.view.animation.DecelerateInterpolator

/** Halo strengths (spec 05 §7), relative to the inner radius. Design-choice values. */
enum class HaloStrength(val outerFactor: Float, val peakAlpha: Float, val durationMs: Long) {
    SOFT(2f, 0.80f, 520),
    BRIGHT(3f, 0.85f, 680),
}

/**
 * Full-screen, touch-transparent overlay on top of everything in Home. Draws the halo rings: clear from the button's
 * centre out to the inner radius, then a ring that grows with a decelerating curve while it fades out.
 */
class DotEffectsView(context: Context) : View(context) {
    private class Halo(val cx: Float, val cy: Float, val inner: Float, val strength: HaloStrength) {
        var p = 0f
        var picture: android.graphics.Bitmap? = null
    }

    private val halos = ArrayList<Halo>()
    private val running = ArrayList<android.animation.Animator>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val show = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val at = android.graphics.RectF()

    init {
        isClickable = false; isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** [cx], [cy] in this view's coordinates; [inner] is the inner radius in pixels (85% of the button's radius). */
    fun halo(cx: Float, cy: Float, inner: Float, strength: HaloStrength) {
        val h = Halo(cx, cy, inner, strength)
        halos.add(h)
        animate().cancel(); alpha = 1f
        ValueAnimator.ofFloat(0f, 1f).apply {
            running.add(this)
            duration = strength.durationMs
            interpolator = null // linear time; the curves are applied in onDraw
            addUpdateListener { h.p = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { halos.remove(h); running.remove(a); invalidate() }
            })
            start()
        }
    }

    /** Ends all running halos quickly (about 80 ms), e.g. when the action's screen opens. */
    fun fadeOutNow() {
        if (halos.isEmpty()) return
        animate().cancel()
        animate().alpha(0f).setDuration(80).withEndAction { clearHalos(); alpha = 1f }.start()
    }

    fun clearHalos() { for (a in running.toList()) a.cancel(); halos.clear(); invalidate() }

    override fun onDraw(c: Canvas) {
        for (h in halos) {
            // The bright halo reaches most of its size within about 120 ms, before the options menu rises over it (QA r14 part 2).
            val curve = if (h.strength == HaloStrength.BRIGHT) DECEL_FAST else DECEL
            val travel = TRAVEL_START + (1f - TRAVEL_START) * curve.getInterpolation(h.p)
            val outer = h.inner + (h.strength.outerFactor * h.inner - h.inner) * travel
            val alpha = h.strength.peakAlpha * (1f - h.p)
            val colour = ThemeManager.current.colors.dotHalo
            val f = (h.inner / outer).coerceIn(0f, 0.998f)
            // Round 13 (QA r9, 05 criterion 24): the ring keeps most of its opacity out to about 70 % of its width and only then
            // fades, so how far it has travelled can be seen: a soft and a bright halo at the same moment differ clearly in reach
            // (before, the linear fade made both look as if they ended close to the button's edge).
            val mid = f + (1f - f) * 0.7f
            val rise = minOf(f + INNER_SOFT_DP * resources.displayMetrics.density / outer, (f + mid) / 2f)
            val colors = intArrayOf(0, 0, (alpha * 255).toInt() shl 24, (alpha * 0.55f * 255).toInt() shl 24, 0)
            // Drawn into a small picture first: a gradient of more than two colors on a round shape that goes straight to the
            // screen crashes the Android emulator's software renderer in Glass (DECISIONS, "Glass and Aero"; QA r26 part 4).
            val side = 2 * kotlin.math.ceil(h.inner * h.strength.outerFactor * SCALE).toInt()
            val pic = h.picture ?: android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ALPHA_8).also { h.picture = it }
            pic.eraseColor(0)
            paint.shader = RadialGradient(side / 2f, side / 2f, outer * SCALE, colors, floatArrayOf(0f, f, rise, mid, 1f), Shader.TileMode.CLAMP)
            paint.color = 0xFF000000.toInt() // theme-ok: only the picture's opacity counts
            Canvas(pic).drawCircle(side / 2f, side / 2f, outer * SCALE, paint)
            val half = side / 2f / SCALE
            at.set(h.cx - half, h.cy - half, h.cx + half, h.cy + half)
            show.color = colour or (0xFF shl 24)
            c.drawBitmap(pic, null, at, show)
        }
    }

    companion object {
        /** The halo appears already a third of the way out (spec 05 §7). */
        const val TRAVEL_START = 1f / 3f
        /** Over how much the ring's inner edge comes in, so it is soft (05 §7). */
        const val INNER_SOFT_DP = 5f
        /** The picture's scale: a soft ring loses nothing at half size. */
        const val SCALE = 0.5f
        val DECEL = DecelerateInterpolator(2f)
        val DECEL_FAST = DecelerateInterpolator(5f)

        /** Outer radius reached by the halo at the end, for tests and notes. */
        fun endRadius(inner: Float, s: HaloStrength) = inner * s.outerFactor
    }
}
