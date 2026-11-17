package dev.cleanroom.launcher.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.list.StripItem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max

/**
 * The letter strip (spec 02). The view is wider than its touch area so the bulge and the letter bubble
 * can be drawn toward the screen centre; touches outside the touch area fall through to the views below.
 */
@SuppressLint("ViewConstructor")
class ScrubberView(context: Context) : View(context) {

    interface Listener {
        fun onScrubStart(index: Int)
        fun onScrubSelect(index: Int)
        fun onScrubEnd(index: Int)
    }

    var listener: Listener? = null

    var items: List<StripItem> = listOf(StripItem.Favourites, StripItem.More)
        set(v) {
            if (touching) { pendingItems = v; return } // applied after release (spec 02 §9)
            field = v; invalidate()
        }
    private var pendingItems: List<StripItem>? = null

    /** Task 004 B1: the strip can also be started from the edge opposite [leftSide] (set from the settings by every host). Implemented by the home worker. */
    var bothEdges = false

    var leftSide = false
        set(v) { field = v; updateExclusion(); invalidate() }
    /** Strip drawn at rest (on Home: the user setting; in the app list: always). */
    var restVisible = true
        set(v) { field = v; invalidate() }
    /** Item emphasised while not touched (the section at the list's centre, or the favourites marker). */
    var highlightIndex = 0
        set(v) { if (field != v) { field = v; invalidate() } }
    var insetTop = 0
        set(v) { field = v; updateExclusion(); invalidate() }
    var insetBottom = 0
        set(v) { field = v; updateExclusion(); invalidate() }

    /** Space kept free at the bottom for the dot button (spec 05 §1): the band ends above its touch area. 0 when it is off. */
    var extraBottom = 0
        set(v) { field = v; updateExclusion(); invalidate() }
    /** Height of the gesture-exclusion allowance the dot button uses on this edge (the strip gives way, spec 02 §1 / 05 §13). */
    var exclusionReserve = 0
        set(v) { field = v; updateExclusion() }

    val touchWidth = dpi(72f) // about 1.5 x the 48dp minimum touch size
    // Quiet at rest (spec 02 §1): small and low-contrast, but still readable (feedback 001 asked to tell which letters exist).
    private val restSizePx = context.dp(11f)
    private val restOffset = context.dp(18f)
    private val gap = context.dp(4f)
    private val reach = 3.5f
    private val regular: Typeface = Typeface.DEFAULT
    private val bold: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    private var touching = false
    private var selected = 0
    private var fingerY = 0f
    private var touchAnim = 0f
    private var lastTick = 0L
    private val animator = ValueAnimator()

    private val accent = context.getColor(R.color.accent)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        setShadowLayer(context.dp(3f), 0f, context.dp(1f), 0xCC000000.toInt())
    }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; setShadowLayer(context.dp(6f), 0f, context.dp(2f), 0x66000000) }
    private val bubbleText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK; textAlign = Paint.Align.CENTER; textSize = context.dp(32f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setLayerType(LAYER_TYPE_NONE, null)
    }

    // ---- geometry
    private fun bandTop(): Float = insetTop + 0.25f * (height - insetTop - insetBottom)
    private fun bandBottom(): Float = height - insetBottom - extraBottom - dp(24f)
    private fun slot(): Float = (bandBottom() - bandTop()) / items.size
    private fun edgeX(): Float = if (leftSide) 0f else width.toFloat()
    private val towardCentre get() = if (leftSide) 1f else -1f

    fun hits(x: Float, y: Float): Boolean {
        val inX = if (leftSide) x <= touchWidth else x >= width - touchWidth
        return inX && y >= bandTop() - slot() / 2 && y <= minOf(bandBottom() + slot() / 2, height - insetBottom - extraBottom.toFloat())
    }

    /** Touch area in this view's coordinates, for hosts that need to ignore gestures there. */
    fun touchRect(): Rect {
        val l = if (leftSide) 0 else width - touchWidth
        return Rect(l, bandTop().toInt(), l + touchWidth, bandBottom().toInt())
    }

    private fun updateExclusion() {
        if (Build.VERSION.SDK_INT < 29 || width == 0) return
        val r = touchRect()
        // The platform only honours a limited height per edge: keep the lower part of the band.
        // With the dot button on, it takes its share first; the strip gives way from the part nearest the button.
        r.bottom -= exclusionReserve
        r.top = max(r.top, r.bottom - (dpi(200f) - exclusionReserve))
        systemGestureExclusionRects = listOf(r)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        updateExclusion()
    }

    // ---- selection with hysteresis (15% of a slot)
    private fun rawIndex(y: Float): Int = floor((y - bandTop()) / slot()).toInt().coerceIn(0, items.size - 1)

    private fun updateSelection(y: Float): Boolean {
        val raw = rawIndex(y)
        if (raw == selected) return false
        val s = slot()
        val ok = when {
            raw > selected + 1 || raw < selected - 1 -> true
            raw > selected -> y >= bandTop() + raw * s + 0.15f * s
            else -> y <= bandTop() + (raw + 1) * s - 0.15f * s
        }
        if (!ok) return false
        selected = raw
        return true
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        if (now - lastTick < 30) return
        lastTick = now
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun animateTo(target: Float, ms: Long) {
        animator.cancel()
        animator.setFloatValues(touchAnim, target)
        animator.duration = ms
        animator.interpolator = DecelerateInterpolator()
        animator.removeAllUpdateListeners()
        animator.addUpdateListener { touchAnim = it.animatedValue as Float; invalidate() }
        animator.start()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!hits(e.x, e.y)) return false
                dev.cleanroom.launcher.Perf.once("stripTouch")
                endWarm()
                touching = true
                fingerY = e.y
                selected = rawIndex(e.y)
                parent?.requestDisallowInterceptTouchEvent(true)
                // The bulge is already visible in the first frame after the touch (the animator's first frame would still be 0).
                if (touchAnim < 0.3f) touchAnim = 0.3f
                animateTo(1f, 100)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                lastTick = System.currentTimeMillis()
                listener?.onScrubStart(selected)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!touching) return false
                fingerY = e.y
                if (updateSelection(e.y)) {
                    tick()
                    listener?.onScrubSelect(selected)
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!touching) return false
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    // The lift-off point decides, also when the last MOVE was reported elsewhere (fast swipes): spec 02 §4.
                    fingerY = e.y
                    val raw = rawIndex(e.y)
                    if (raw != selected) { selected = raw; listener?.onScrubSelect(selected) }
                }
                touching = false
                animateTo(0f, 225)
                pendingItems?.let { items = it; pendingItems = null }
                listener?.onScrubEnd(selected.coerceAtMost(items.size - 1))
                invalidate()
                return true
            }
        }
        return touching
    }

    private var warm = false
    private var warmFrac = 0.5f

    /**
     * Draws the magnified strip once at an alpha that cannot be seen, so the first real touch does not pay for the first
     * rasterisation of the enlarged glyphs, their shadows and the bubble.
     */
    fun warmUp() {
        if (touching || warm || height == 0) return
        warm = true; alpha = 0.004f
        val steps = floatArrayOf(0.5f, 0.15f, 0.8f, 0.35f, 0.65f)
        steps.forEachIndexed { i, f -> postDelayed({ if (warm) { warmFrac = f; invalidate() } }, i * 60L) }
        postDelayed({ endWarm() }, steps.size * 60L + 30)
    }

    private fun endWarm() { if (warm) { warm = false; alpha = 1f; invalidate() } }

    private fun glyph(i: StripItem) = when (i) {
        StripItem.Favourites -> "★"
        StripItem.Actions -> "◆"
        StripItem.More -> "…"
        is StripItem.Letter -> i.letter
    }

    override fun onDraw(c: Canvas) {
        if (height == 0) return
        val ta = if (warm) 1f else touchAnim
        val fingerY = if (warm) bandTop() + warmFrac * (bandBottom() - bandTop()) else fingerY
        val vis = if (restVisible) 1f else ta
        if (vis <= 0.01f) return
        if (items.size > 2) dev.cleanroom.launcher.Perf.once("stripDrawn")
        if (touchAnim > 0f) dev.cleanroom.launcher.Perf.once("bulgeDrawn")
        val n = items.size
        val s = slot()
        val top = bandTop()
        val ex = edgeX()
        // Largest magnification at which neighbouring glyphs keep a gap (cap height about 0.72 em).
        val peak = ((s - gap) / (0.72f * restSizePx)).coerceIn(1.25f, 2.0f)
        for (i in 0 until n) {
            val cy = top + (i + 0.5f) * s
            val d = abs(cy - fingerY) / s
            val w = if (ta > 0f && d < reach) 0.5f * (1f + cos(PI.toFloat() * d / reach)) * ta else 0f
            val scale = 1f + (peak - 1f) * w
            val x = ex + towardCentre * (restOffset + 2.4f * restSizePx * w)
            val isSel = touching && i == selected
            val isHigh = !touching && i == highlightIndex
            paint.textSize = restSizePx * scale * (if (items[i] === StripItem.Favourites || items[i] === StripItem.Actions) 0.85f else 1f)
            paint.typeface = if (isSel || isHigh) bold else regular
            val base = when {
                isSel -> Color.WHITE
                isHigh -> accent
                else -> 0x99FFFFFF.toInt()
            }
            val a = (Color.alpha(base) * vis).toInt()
            paint.color = (base and 0x00FFFFFF) or (a shl 24)
            c.drawText(glyph(items[i]), x, cy + paint.textSize * 0.35f, paint)
        }
        if (ta > 0.01f) {
            // Letter indicator beside the finger, on the centre side so the thumb doesn't cover it.
            val r = dp(28f)
            val bx = ex + towardCentre * (touchWidth + dp(30f))
            val by = fingerY.coerceIn(insetTop + r, height - insetBottom - r)
            bubblePaint.alpha = (255 * ta).toInt()
            bubbleText.alpha = (255 * ta).toInt()
            c.drawCircle(bx, by, r * (0.85f + 0.15f * ta), bubblePaint)
            c.drawText(glyph(items[selected.coerceIn(0, n - 1)]), bx, by + bubbleText.textSize * 0.35f, bubbleText)
        }
    }

    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }

}
