package dev.cleanroom.launcher.weather

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import android.view.animation.LinearInterpolator
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.clockFonts
import dev.cleanroom.launcher.ui.Box
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.TouchTarget
import dev.cleanroom.launcher.ui.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Task 029: the refresh symbol, an open circle with one arrowhead, at the weather on Home and in the weather card. The view is its touch target; [place]
 * says where in it the symbol is drawn. While [turning] it turns, or, with system animations off, is drawn in the primary text color.
 */
class RefreshArrow(context: Context, private val card: Boolean = false) : TouchTarget(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.BUTT }
    private val ring = Path(); private val head = Path(); private val turned = Path(); private val turn = Matrix()
    private var cx = 0f; private var cy = 0f; private var size = 0f
    private var quiet = 0; private var strong = 0
    private var shades = 0; private var shade = 0
    private var angle = 0f
    private var lit = false
    private var since = 0L
    private var anim: ValueAnimator? = null
    private val end = Runnable { finish() }

    init {
        contentDescription = context.getString(R.string.weather_refresh)
        if (android.os.Build.VERSION.SDK_INT < 28) setLayerType(LAYER_TYPE_SOFTWARE, null) // no shadow under paths there otherwise
    }

    override fun getAccessibilityClassName(): CharSequence = android.widget.Button::class.java.name

    /** [t]: on Home as the clock is drawn in it. */
    fun applyTheme(t: Theme, onTile: Boolean = false) {
        if (card) { quiet = t.colors.textPrimary; strong = quiet; shades = 0; background = dev.cleanroom.launcher.theme.ThemeKit.ripple(t.colors.rippleSubtle) }
        else { quiet = HomeKit.quietMark(t, onTile); strong = t.colors.homeText; shades = t.clockFonts.textShades; shade = t.colors.homeShadowClock }
        invalidate()
    }

    /** The symbol's square, in this view. */
    fun place(b: Box) {
        val s = b.w.toFloat(); val x = (b.l + b.r) / 2f; val y = (b.t + b.b) / 2f
        if (s == size && x == cx && y == cy) return
        if (s != size) shape(s)
        size = s; cx = x; cy = y
        invalidate()
    }
    /** Where the symbol is drawn, in this view. */
    val drawn: Box get() = Box((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt())

    private fun shape(s: Float) {
        val r = s * RADIUS
        ring.reset(); ring.addArc(-r, -r, r, r, FROM, SWEEP)
        val a = Math.toRadians((FROM + SWEEP).toDouble())
        val ex = r * cos(a).toFloat(); val ey = r * sin(a).toFloat()
        val tx = -sin(a).toFloat(); val ty = cos(a).toFloat() // the way the circle goes on
        val nx = cos(a).toFloat(); val ny = sin(a).toFloat()
        head.reset()
        head.moveTo(ex + tx * s * HEAD_LONG, ey + ty * s * HEAD_LONG)
        head.lineTo(ex + nx * s * HEAD_WIDE, ey + ny * s * HEAD_WIDE); head.lineTo(ex - nx * s * HEAD_WIDE, ey - ny * s * HEAD_WIDE); head.close()
    }

    override fun onDraw(c: Canvas) {
        if (size <= 0f) return
        turn.setRotate(angle); turn.postTranslate(cx, cy)
        paint.color = if (lit) strong else quiet
        fun once() {
            ring.transform(turn, turned); paint.style = Paint.Style.STROKE; paint.strokeWidth = size * STROKE; c.drawPath(turned, paint)
            head.transform(turn, turned); paint.style = Paint.Style.FILL; c.drawPath(turned, paint)
        }
        // The shadow goes by the light, not by the arrow's angle, and under the whole symbol: its two parts don't shade each other.
        if (shades > 0) {
            paint.setShadowLayer(context.dp(6f), 0f, context.dp(1f), shade)
            repeat(shades) { once() }
            paint.clearShadowLayer()
        }
        once()
    }

    /** A refresh the user asked for is under way. It shows for [WeatherAnim.WORKING_MIN_MS] at least and ends upright. */
    var turning = false
        set(on) {
            if (field == on) return
            field = on
            if (on) start() else removeCallbacks(end).also { postDelayed(end, (WeatherAnim.WORKING_MIN_MS - (SystemClock.uptimeMillis() - since)).coerceAtLeast(0)) }
        }

    private fun start() {
        removeCallbacks(end)
        since = SystemClock.uptimeMillis()
        if (!isShown) return
        if (!Motion.enabled(context)) { lit = true; invalidate(); return }
        lit = false
        run(angle, angle + 360f, forever = true)
    }

    private fun finish() {
        if (lit) { lit = false; invalidate() }
        if (anim == null) return
        run(angle, 360f, forever = false)
    }

    private fun run(from: Float, to: Float, forever: Boolean) {
        anim?.let { it.removeAllListeners(); it.cancel() }
        anim = ValueAnimator.ofFloat(from, to).apply {
            duration = (TURN_MS * (to - from) / 360f).toLong().coerceAtLeast(1); interpolator = LinearInterpolator()
            if (forever) repeatCount = ValueAnimator.INFINITE
            addUpdateListener { angle = (it.animatedValue as Float) % 360f; invalidate() }
            if (!forever) addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { rest() } })
            start()
        }
    }

    private fun rest() {
        removeCallbacks(end)
        anim?.let { it.removeAllListeners(); it.cancel() }; anim = null
        lit = false
        if (angle != 0f) { angle = 0f; invalidate() }
    }

    /** Nothing turns while it can't be seen; it goes on when it can. */
    override fun onVisibilityAggregated(shown: Boolean) {
        super.onVisibilityAggregated(shown)
        if (!shown) rest() else if (turning) { val s = since; start(); since = s }
    }

    companion object {
        const val TURN_MS = 900L
        const val CARD_DP = 24f
        private const val RADIUS = 0.385f
        private const val STROKE = 0.115f
        private const val FROM = 22f
        private const val SWEEP = 283f
        private const val HEAD_LONG = 0.27f
        private const val HEAD_WIDE = 0.2f

        /** How large the arrow is beside a weather symbol of [symbolPx], px: 70 % of it within limits. */
        fun size(symbolPx: Int, density: Float): Int = Math.round((symbolPx * 0.7f).coerceIn(8f * density, 14f * density))
        const val GAP_DP = 4f
    }
}
