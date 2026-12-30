package dev.cleanroom.launcher.weather

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.clockFonts
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.sdp
import dev.cleanroom.launcher.ui.sdpi
import dev.cleanroom.launcher.ui.dpi

/**
 * Task 005 B1: temperature and condition symbol next to the clock. [bind] with null hides it.
 * Task 006 A: a quiet working sign ([setWorking]) and a short symbol animation ([playRefresh]). Both only move the symbol
 * (transform, alpha, canvas overlay inside its box), so the badge's measured size never changes, they consume no touches, and
 * the badge's own alpha (the faded look of an old value) is untouched.
 */
class WeatherBadge(context: Context, large: Boolean = false, small: Boolean = false, onDateLine: Boolean = false, private val card: Boolean = false) : LinearLayout(context) {
    private val icon = SymbolView(context)
    private val temp = DashText(context).apply {
        textSize = if (card) CARD_TEMP_SP else if (large) LARGE_TEMP_SP else if (onDateLine) LINE_TEMP_SP else (if (small) SMALL_TEMP_SP else 22f) * dev.cleanroom.launcher.ui.UiScale.factor
        includeFontPadding = false; maxLines = 1
        textDirection = View.TEXT_DIRECTION_LOCALE
    }
    private var th: Theme = ThemeManager.current
    private var shown: WeatherDisplay? = null
    private var workingAnim: ValueAnimator? = null
    private var workingSince = 0L
    private var playAnim: ValueAnimator? = null
    private val stopWorking = Runnable { endWorking() }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false; clipToPadding = false
        val s = if (card) sdpi(CARD_ICON_DP) else if (large) dpi(LARGE_ICON_DP) else if (onDateLine) dpi(LINE_ICON_DP) else sdpi(if (small) SMALL_ICON_DP else 28f)
        addView(icon, LayoutParams(s, s).apply { marginEnd = if (card) dpi(16f) else if (large) dpi(8f) else sdpi(if (small) 4f else 6f) })
        addView(temp, LayoutParams(-2, -2))
        if (large || onDateLine) { minimumHeight = dpi(48f); minimumWidth = dpi(48f) }
        visibility = GONE
        // Only shown: on Home its target lies over it (task 025 M1); in the weather card there is nothing to press, one stop for a screen reader.
        if (card) androidx.core.view.ViewCompat.setScreenReaderFocusable(this, true)
        applyTheme(th)
    }

    /** The symbol and the number, without the room around them (px, in this view). */
    val drawn: dev.cleanroom.launcher.ui.Box get() = listOf(icon, temp).let { l -> dev.cleanroom.launcher.ui.Box(l.minOf { it.left }, l.minOf { it.top }, l.maxOf { it.right }, l.maxOf { it.bottom }) }

    /**
     * Task 029 A2: what is really drawn of the two, for the arrow. The symbols are drawn of different sizes in their box; the room they take together
     * counts for each of them, so that the arrow stays where it is when the weather changes.
     */
    val seen: dev.cleanroom.launcher.ui.Box get() {
        val m = Math.round(icon.width * SYMBOL_MARGIN)
        val i = dev.cleanroom.launcher.ui.Box(icon.left + m, icon.top + m, icon.right - m, icon.bottom - m)
        val n = dev.cleanroom.launcher.ui.TouchRoom.letters(temp).let { dev.cleanroom.launcher.ui.Box(temp.left + it.l, temp.top + it.t, temp.left + it.r, temp.top + it.b) }
        return dev.cleanroom.launcher.ui.Box(minOf(i.l, n.l), minOf(i.t, n.t), maxOf(i.r, n.r), maxOf(i.b, n.b))
    }
    val symbolPx: Int get() = icon.height

    private val fullTempPx = temp.textSize
    /** Draws the number at no more than [px] (an item beside it on the clock's small line had to shrink that far). */
    fun capPx(px: Float) {
        val s = minOf(px, fullTempPx)
        if (temp.textSize != s) { temp.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s); temp.forceLayout(); forceLayout() }
    }

    /** How far in from its view's edge the symbol's drawing begins (px), on the right side or the left; 0 when the symbol isn't first in its line. */
    fun symbolMargin(right: Boolean): Float {
        val d = shown ?: return 0f
        if (orientation != HORIZONTAL || right != (layoutDirection == LAYOUT_DIRECTION_RTL)) return 0f
        val s = icon.layoutParams.width
        return s * WeatherSymbols.margins(context, WeatherSymbols.drawable(d.condition, d.isDay))[if (right) 1 else 0]
    }

    /** Task 008 B: the symbol above the number, for Glance's tile. */
    fun stack() {
        orientation = VERTICAL; gravity = Gravity.CENTER
        icon.layoutParams = (icon.layoutParams as LayoutParams).apply { marginEnd = 0; bottomMargin = sdpi(4f) }
    }

    /** Task 007 B: the number's color, shadow and font follow the theme (live); the symbol keeps its own artwork colors. */
    fun applyTheme(t: Theme) {
        th = t
        icon.colorFilter = if (shown == null) null else HomeKit.symbolFilter(t, shown?.faded == true)
        // The card is a surface: the theme's text colors, no shadow; an old value takes the secondary color instead of fading (11 §B7).
        if (card) temp.setTextColor(if (shown?.faded == true) t.colors.textSecondary else t.colors.textPrimary)
        else {
            temp.setTextColor(t.colors.homeText)
            temp.clockShade(sdp(6f), sdp(1f), t.colors.homeShadowClock, t.clockFonts.textShades)
        }
        temp.typeface = ThemeKit.typeface(context, if (shown?.faded == true) t.type.light else t.type.medium)
    }

    fun bind(d: WeatherDisplay?) {
        shown = d
        if (d == null) { cancelAnim(); visibility = GONE; return }
        visibility = VISIBLE
        temp.text = d.text; temp.dash = d.dash
        icon.setImageResource(if (d.dash) dev.cleanroom.launcher.R.drawable.ic_wx_none else WeatherSymbols.drawable(d.condition, d.isDay))
        if (card) { icon.imageAlpha = if (d.faded) (255 * FADED_ALPHA).toInt() else 255; temp.setTextColor(if (d.faded) th.colors.textSecondary else th.colors.textPrimary) }
        else alpha = if (d.faded) FADED_ALPHA else 1f
        // QA r14 part 4: an old value must not look like a fresh one at a glance: gray symbol and a light, thin number.
        icon.colorFilter = HomeKit.symbolFilter(th, d.faded)
        temp.typeface = ThemeKit.typeface(context, if (d.faded) th.type.light else th.type.medium)
        contentDescription = d.description
    }

    /** A manual request is under way (true) or it has answered (false; the sign stays up at least [WeatherAnim.WORKING_MIN_MS]). */
    fun setWorking(on: Boolean) {
        if (!isShown || !Motion.enabled(context)) { endWorking(); return }
        if (on) {
            if (workingAnim != null) return
            removeCallbacks(stopWorking)
            workingSince = System.currentTimeMillis()
            workingAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1100; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
                addUpdateListener { icon.alpha = WeatherAnim.workingAlpha(it.animatedFraction) }
                start()
            }
            postDelayed(stopWorking, WeatherAnim.WORKING_CAP_MS)
        } else {
            val left = WeatherAnim.workingRemainingMs(System.currentTimeMillis() - workingSince)
            removeCallbacks(stopWorking)
            if (left > 0 && workingAnim != null) postDelayed(stopWorking, left) else endWorking()
        }
    }

    private fun endWorking() {
        removeCallbacks(stopWorking)
        workingAnim?.cancel(); workingAnim = null
        icon.alpha = 1f
    }

    /** Plays the short animation for the shown condition (any outcome). With system animations off, or not visible: nothing. */
    fun playRefresh() {
        val d = shown
        if (d == null || !isShown || !Motion.enabled(context)) { cancelAnim(); return }
        // The working sign ends first when the answer came quickly; the animation follows it.
        val delay = if (workingAnim != null) WeatherAnim.workingRemainingMs(System.currentTimeMillis() - workingSince) else 0L
        removeCallbacks(stopWorking); endWorking()
        playAnim?.cancel()
        val g = WeatherAnim.group(d.condition, d.isDay)
        icon.group = g
        playAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = WeatherAnim.DURATION_MS; startDelay = delay
            addUpdateListener { icon.setProgress(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var canceled = false
                override fun onAnimationCancel(a: Animator) { canceled = true }
                override fun onAnimationEnd(a: Animator) { icon.reset(); if (playAnim === a) playAnim = null }
            })
            start()
        }
    }

    /** Home stopped or the badge left the screen: nothing keeps running. */
    fun cancelAnim() {
        endWorking()
        playAnim?.cancel(); playAnim = null
        icon.reset()
    }

    override fun onDetachedFromWindow() { cancelAnim(); super.onDetachedFromWindow() }

    /** The temperature, or a dash in its place that takes the same room (029 D3). */
    private class DashText(context: Context) : dev.cleanroom.launcher.ui.HomeTextView(context) {
        var dash = false
            set(v) { if (field != v) { field = v; invalidate() } }
        override fun onDraw(canvas: Canvas) {
            if (!dash) { super.onDraw(canvas); return }
            if (width <= 0 || height <= 0) return
            val b = dev.cleanroom.launcher.ui.TouchRoom.letters(this)
            val half = textSize * 0.24f; val x = (b.l + b.r) / 2f; val y = (b.t + b.b) / 2f
            paint.color = currentTextColor; paint.style = Paint.Style.STROKE; paint.strokeWidth = textSize * 0.085f; paint.strokeCap = Paint.Cap.ROUND
            repeat(shadeCount.coerceAtLeast(1)) { canvas.drawLine(x - half, y, x + half, y, paint) }
            paint.style = Paint.Style.FILL; paint.strokeWidth = 0f
        }
    }

    /** The symbol, with the animation's transform and overlay (drops, flakes, flash) drawn inside its own box. */
    private class SymbolView(context: Context) : ImageView(context) {
        var group = WeatherAnim.Group.UNKNOWN
        private var t = -1f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

        init { clipToOutline = false }

        fun setProgress(p: Float) {
            t = p
            val f = WeatherAnim.frame(group, p)
            translationX = f.dx * width; translationY = f.dy * height
            rotation = f.rotation; scaleX = f.scale; scaleY = f.scale
            invalidate()
        }

        fun reset() {
            t = -1f
            translationX = 0f; translationY = 0f; rotation = 0f; scaleX = 1f; scaleY = 1f
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (t < 0f) return
            val w = width.toFloat(); val h = height.toFloat()
            val fl = WeatherAnim.flash(group, t)
            if (fl > 0f) {
                // A soft glow (fades out to its edge) rather than a disc, so the flash stays subtle.
                val glow = android.graphics.Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(w / 2, h / 2, w * 0.6f, (((fl * 120).toInt()) shl 24) or 0xFFF3C4, 0x00FFF3C4, // theme-ok: the sun symbol's own glow, artwork color
                         android.graphics.Shader.TileMode.CLAMP)
                }
                canvas.drawCircle(w / 2, h / 2, w * 0.6f, glow)
            }
            // QA r15 part 1: the moving drops and flakes use the resting symbol's own color and stroke (blue drops, white
            // flakes) and its faded (gray) filter, so they never look lighter than the symbol they fall from.
            paint.color = if (group == WeatherAnim.Group.RAIN) WeatherSymbols.RAIN_DROP else WeatherSymbols.SNOW_FLAKE
            paint.colorFilter = colorFilter
            for (i in 0 until WeatherAnim.PARTICLES) {
                val p = WeatherAnim.particle(group, i, t) ?: continue
                paint.alpha = (p.alpha * 255).toInt()
                if (group == WeatherAnim.Group.RAIN) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = w * 1.8f / 24f
                    canvas.drawLine(p.x * w, p.y * h - h * 0.1f, p.x * w - w * 0.03f, p.y * h, paint)
                } else {
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(p.x * w, p.y * h, w * 1.2f / 24f, paint)
                }
            }
        }
    }

    companion object {
        const val FADED_ALPHA = 0.5f
        /** The part of a symbol's box, on each side, that no weather symbol draws in. */
        private const val SYMBOL_MARGIN = 1f / 24f
        /** Task 008 B: the weather on the small lines of the Big, One line and Analog clock layouts and in Glance's tile. */
        const val SMALL_TEMP_SP = 15f
        const val SMALL_ICON_DP = 20f
        /** Answer 009 §1: the weather level with the larger time (not scaled by the size step, like the time). */
        const val LARGE_ICON_DP = 40f
        const val LARGE_TEMP_SP = 30f
        /** Task 024 C3: beside the date of a centered Standard clock, whose size doesn't follow the size step either. */
        const val LINE_TEMP_SP = 19f
        const val LINE_ICON_DP = 24f
        /** Task 024 D2: the card's symbol and temperature. */
        const val CARD_ICON_DP = 72f
        const val CARD_TEMP_SP = 56f
    }
}
