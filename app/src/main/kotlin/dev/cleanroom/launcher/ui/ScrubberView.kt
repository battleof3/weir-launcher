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
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.markAccent
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.list.StripItem
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/**
 * The letter strip (spec 02). The view is wider than its touch area so the bulge and the letter bubble
 * can be drawn toward the screen center; touches outside the touch area fall through to the views below.
 */
@SuppressLint("ViewConstructor")
class ScrubberView(context: Context) : View(context) {

    interface Listener {
        fun onScrubStart(index: Int)
        fun onScrubSelect(index: Int)
        fun onScrubEnd(index: Int)
    }

    var listener: Listener? = null
    /** 017 A: this is Home's strip, whose panel moves with [Fx]; the action picker's doesn't. */
    var moves = false

    /** Task 018: told whenever the bulge, the finger or the items change, before the frame that shows it. Null: nobody asks. */
    var onBulge: (() -> Unit)? = null
    /** Task 018: what the companion beside the strip asks; all of it as drawn now. */
    val held get() = touching
    val grown get() = touchAnim
    val drawnLeft get() = drawLeft
    val touchX get() = fingerX
    val touchY get() = fingerY
    val selectedIndex get() = selected
    /** The letters' center line, from either edge. */
    val lineU get() = restOffset
    /** The lower end of the edge's touch area. */
    fun touchBottom(left: Boolean): Float {
        val clear = if (left == reserveLeft) maxOf(extraBottom, buttonBottom) else 0
        return minOf(bandBottom(left) + slot(left) / 2, height - insetBottom - clear.toFloat())
    }
    fun centerY(i: Int, left: Boolean): Float = bandTop(left) + (i + 0.5f) * slot(left)

    /** The drawn bounds of item [i] at rest on the edge [left], as (u0, y0, u1, y1) with u from that edge. */
    fun restBounds(i: Int, left: Boolean, out: android.graphics.RectF) {
        size(i, 1f, left)
        val half = paint.measureText(glyph(items[i])) / 2f
        val cy = centerY(i, left)
        out.set(restOffset - half, cy - paint.textSize * LETTER_HALF, restOffset + half, cy + paint.textSize * LETTER_HALF)
    }

    private fun size(i: Int, scale: Float, left: Boolean) {
        paint.textSize = letterSize(i, scale, left)
        paint.typeface = regular
    }

    /** How far the panel the strip lies on reaches past the drawn end of item [i], the first or the last, with its shadow or fringe; 0 without one. */
    fun panelBeyond(i: Int, left: Boolean): Float {
        if (platePainter == null || items.isEmpty()) return 0f
        size(i, 1f, left)
        val edge = if (i == 0) centerY(0, left) - (bandTop(left) - dp(6f)) else bandBottom(left) + dp(6f) - centerY(i, left)
        return edge - paint.textSize * LETTER_HALF + dp(2f)
    }

    /** How far from the edge the panel's side toward the screen's center is, with its lines and fringe; 0 without a panel (answer 018). */
    fun panelSide(): Float = if (platePainter == null || items.isEmpty()) 0f else restOffset + plateHalf + dp(2f)

    /**
     * Task 018: adds every letter drawn on the edge [left] and, in use, the separate indicator to [out]; [selectedOut] takes the
     * selected letter's center (u, y). Allocates nothing.
     */
    fun obstacles(left: Boolean, out: dev.cleanroom.launcher.companion.Placement.Obstacles, selectedOut: FloatArray? = null) {
        if (height == 0 || items.isEmpty()) return
        val ta = if (left == drawLeft) touchAnim else 0f
        val b = bulgeFor(left, fromEdge(fingerX, left), fingerY, ta)
        for (i in items.indices) {
            size(i, b.scale[i], left)
            paint.typeface = if (touching && i == selected) bold else regular
            val half = paint.measureText(glyph(items[i])) / 2f
            out.add(b.u[i] - half, b.y[i] - paint.textSize * LETTER_HALF, b.u[i] + half, b.y[i] + paint.textSize * LETTER_HALF)
            if (i == selected && selectedOut != null) { selectedOut[0] = b.u[i]; selectedOut[1] = b.y[i] }
        }
        if (ta > 0.01f) {
            placeIndicator(spot, fingerY, restOffset + b.p * ta, left)
            val r = dp(28f) * (0.85f + 0.15f * ta)
            out.add(spot.u - r, spot.y - r, spot.u + r, spot.y + r)
        }
    }

    /**
     * QA r13/r14 (rightward swipe from x 100-150 on a row opened the app list): a touch on the SECOND edge (not the strip's own
     * side) starts scrubbing only once it shows a vertical move, a hold of [SECOND_EDGE_HOLD_MS] or a release; a clearly
     * sideways move instead hands the touch to the view underneath through [forward] (it receives a DOWN at the original point,
     * then every later event), so a row's swipe works from there. Null: no hand-over (second-edge touches start at once).
     */
    var forward: ((MotionEvent) -> Unit)? = null
    private var pendingSecond = false
    private var forwarding = false
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private val slopPx = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private val startPending = Runnable { if (pendingSecond) { pendingSecond = false; beginScrub(downX, downY) } }

    var items: List<StripItem> = listOf(StripItem.Favorites, StripItem.More)
        set(v) {
            if (touching) { pendingItems = v; return } // applied after release (spec 02 §9)
            field = v; entriesKnown = false; invalidate(); onBulge?.invoke()
        }
    private var pendingItems: List<StripItem>? = null

    /** Task 004 B1: the strip can also be started from the edge opposite [leftSide] (set from the settings by every host). */
    var bothEdges = true
        set(v) { field = v; updateExclusion(); invalidate() }

    var leftSide = false
    /** The action picker's rows clear both strip areas, so its indicator always sits beside the finger (02 §5, 004 B1, QA r9 F2). */
    var indicatorBesideStrip = false
        set(v) { field = v; if (!touching) drawLeft = v; updateExclusion(); invalidate() }
    /** The edge the strip is drawn on while it is in use (the touched one); back on [leftSide] once the release has relaxed. */
    private var drawLeft = false
    /** Strip drawn at rest (on Home: the user setting; in the app list: always). */
    var restVisible = true
        set(v) { field = v; invalidate() }
    /** Item emphasized while not touched (the section at the list's center, or the favorites marker). */
    var highlightIndex = 0
        set(v) { if (field != v) { field = v; invalidate() } }
    var insetTop = 0
        set(v) { field = v; updateExclusion(); invalidate() }
    var insetBottom = 0
        set(v) { field = v; updateExclusion(); invalidate() }

    /**
     * Space kept free at the bottom for the dot button (spec 05 §1): the band ends above its touch area. Only while the strip's own edge is
     * the button's edge (003 A05.2): with the button on the other edge the band keeps its full length. 0 when there is no button.
     */
    var extraBottom = 0
        set(v) { field = v; updateExclusion(); invalidate() }
    /** Height of the gesture-exclusion allowance the dot button uses on this edge (the strip gives way, spec 02 §1 / 05 §13). */
    var exclusionReserve = 0
        set(v) { field = v; updateExclusion() }
    /**
     * Height of the dot button's touch area at the bottom of the edge [reserveLeft]: strip touches there belong to the button, also when
     * the strip's band itself is longer (second edge on the button's side, 003 T2). 0 when there is no button.
     */
    var buttonBottom = 0
    /** The edge on which [exclusionReserve] and [buttonBottom] apply (where the dot button sits). */
    var reserveLeft = false
        set(v) { field = v; updateExclusion() }

    val touchWidth = dpi(72f) // about 1.5 x the 48dp minimum touch size
    /** Touch width of the second edge: it reaches no icon or plate of a row (tasks 004 B1 and 020 A4). */
    val secondTouchWidth = dpi(44f)
    private fun widthOf(left: Boolean) = if (left == leftSide) touchWidth else secondTouchWidth
    /** Task 020 C1: the larger strip; false: the compact one, small and quiet at rest. */
    var larger = false
        set(v) { if (field != v) { field = v; applyTheme(th); updateExclusion(); invalidate(); onBulge?.invoke() } }
    private val shape get() = if (larger) StripGeometry.LARGER else StripGeometry.COMPACT
    private val restOffset get() = dp(shape.line)
    /** Task 026 C3: the settings of the bulge, in percent of the width, dp and degrees. */
    var travel = StripTuning.TRAVEL_DEFAULT
        set(v) { if (field != v) { field = v; invalidate(); onBulge?.invoke() } }
    var distance = StripTuning.DISTANCE_DEFAULT
        set(v) { if (field != v) { field = v; invalidate(); onBulge?.invoke() } }
    var tilt = StripTuning.TILT_DEFAULT
        set(v) { if (field != v) { field = v; invalidate() } }
    /** C3, larger strip: the lower edge of the top area's content (px) where it reaches into the column on each edge; 0 without. */
    var contentLeft = 0
        set(v) { if (field != v) { field = v; updateExclusion(); invalidate(); onBulge?.invoke() } }
    var contentRight = 0
        set(v) { if (field != v) { field = v; updateExclusion(); invalidate(); onBulge?.invoke() } }
    /** C3: a companion is on, which has its resting place above the band. */
    var companionRoom = false
        set(v) { if (field != v) { field = v; updateExclusion(); invalidate(); onBulge?.invoke() } }
    private val bands = arrayOf(StripGeometry.Band(), StripGeometry.Band())

    /** The band on the edge [left] as it is now: worked out at each use, a few sums. */
    private fun band(left: Boolean): StripGeometry.Band {
        val out = bands[if (left) 1 else 0]
        val bottom = bandBottom(left)
        if (larger) {
            val step = UiScale.factor / UiScale.STEPS[UiScale.DEFAULT_STEP]
            StripGeometry.band(out, items.size, bottom, height.toFloat(), dp(PITCH) * step, dp(LETTER) * step, dp(1f),
                insetTop.toFloat(), (if (left) contentLeft else contentRight).toFloat(), companionRoom)
        } else { out.top = compactTop(left); out.pitch = (bottom - out.top) / items.size; out.letter = dp(SMALL) }
        return out
    }
    private fun restSize(left: Boolean) = band(left).letter
    /** Task 013 B2: no lean with system animations off (read at each touch). */
    private var leaning = true
    private val spot = StripGeometry.Spot()
    private val bulge = StripBulge()
    private var entriesKnown = false

    /** The bulge on the edge [left] for a finger [fingerU] from that edge at the height [fingerY], grown in as far as [ta]. */
    private fun bulgeFor(left: Boolean, fingerU: Float, fingerY: Float, ta: Float): StripBulge {
        val b = bulge; val at = band(left)
        b.dp = dp(1f); b.shape = shape; b.width = width.toFloat(); b.left = left
        b.top = at.top; b.slot = at.pitch; b.letter = at.letter
        b.travel = travel; b.distance = distance; b.tilt = if (leaning) tilt else 0
        if (!entriesKnown) {
            entriesKnown = true
            b.count(items.size)
            paint.typeface = regular; paint.textSize = 100f
            for (i in items.indices) {
                val g = glyph(items[i])
                b.size[i] = share(items[i]); b.half[i] = paint.measureText(g) / 200f
            }
        }
        b.set(fingerU, fingerY, ta)
        return b
    }
    /** Task 026 C2: letters that the bulge has reached with the finger where it is now take a new share of the tilt. */
    private fun takeShares() {
        val b = bulgeFor(drawLeft, fromEdge(fingerX, drawLeft), fingerY, touchAnim)
        if (b.tilt > 0) b.passes(draw)
    }
    private val draw: (Int) -> Float = { i -> if (picture || fixedShares) StripTuning.fixed(glyph(items[i])) else StripTuning.own(kotlin.random.Random.nextFloat()) }

    /** The markers' size against a letter's. */
    private fun share(i: StripItem) = if (i === StripItem.Favorites || i === StripItem.Actions) 0.85f else 1f
    private var regular: Typeface = ThemeKit.typeface(context, ThemeManager.current.type.body)
    private var bold: Typeface = ThemeKit.typeface(context, ThemeManager.current.type.bold)

    private var touching = false
    private var selected = 0
    private var fingerX = 0f
    private var fingerY = 0f
    private var touchAnim = 0f
    /** What [touchAnim] was when the finger lifted, and the edge that the last touch was on. */
    private var lifted = 1f
    private var bulgeLeft = false
    private var lastTick = 0L
    private val animator = ValueAnimator()

    private var th: Theme = ThemeManager.current
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    /**
     * While the strip is in use, each letter's shadow comes from a picture made once, with the letter in it. The platform would otherwise blur a shadow
     * anew for every size and angle a letter passes through, which cost a third of a frame with the larger letters (020 T25).
     */
    private val pictures = LetterPictures(paint) { context.dp(13f).toInt() }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /**
     * The size of item [i] at [scale]. While letters grow and shrink it goes in whole pixels: the platform cuts and keeps every
     * letter anew for each size it is drawn in, and a size of its own for every frame filled 20 MB and more (task 011 B1, T5).
     */
    private fun letterSize(i: Int, scale: Float, left: Boolean): Float {
        val rest = restSize(left) * share(items[i])
        if (scale == 1f) return rest
        // The larger letters pass through twice as many sizes: every other one, a step that can't be seen on them.
        return if (larger) Math.round(rest * scale / 2f) * 2f else Math.round(rest * scale).toFloat()
    }
    private val bubbleText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = context.dp(32f) }

    /** Task 008 A7: Glass's plate behind the strip, at rest and in use (it fades with the letters). */
    private var platePainter: dev.cleanroom.launcher.theme.PanelPainter? = null
    /** Task 016 B3: the groove stays as it is while the letters bulge; its width; the letters' shadow where they lie on it. */
    private var plateFollows = true
    private var plateHalf = 0f
    private val plateRect = android.graphics.RectF()
    /** Letters drawn twice over the bare wallpaper, as row labels are, so their shadow is dense enough on light patches (008 A1; not in Default). */
    private var dense = false
    /** The letters' color at rest; and whether the current one, whose color is too much like it, gets a dot beside it (020 C2). */
    private var restColor = 0
    private var dotted = false
    /** Default's see-through letters over a light wallpaper: opaque, with the denser shadow, for 4.5:1 on the veil (QA r27 p1 V5). */
    var overLight = false
        set(v) { if (field != v) { field = v; invalidate() } }
    /** Task 013 B: in use, Glass's plate becomes a ribbon under the letters, so they stay on it however far the bulge reaches. */
    private val ribbon = android.graphics.Path()

    /** Task 007 B: letters, shadow, bubble and fonts from [t] (live). */
    fun applyTheme(t: Theme) {
        th = t; entriesKnown = false
        regular = ThemeKit.typeface(context, if (larger) t.type.medium else t.type.body); bold = ThemeKit.typeface(context, t.type.bold)
        val strip = t.look.materials?.strip
        val bare = t.look.plate == null && strip == null
        // 020 C2, T18, 026 C4: the letters have the label's color and, over the bare wallpaper, its shadow, a little wider and once more, because they are smaller.
        restColor = dev.cleanroom.launcher.theme.HomeKit.stripLetters(t)
        dotted = Contrast.ratio(t.look.stripAtRest ?: t.markAccent, restColor or (0xFF shl 24)) < DOT_BELOW // theme-ok: a mask that makes the color opaque
        paint.setShadowLayer(context.dp(if (t.look.haloDp > 0f) t.look.haloDp else if (bare) 5.8f else 3f), 0f, context.dp(1f), if (bare) t.colors.homeShadowLabel else t.colors.homeShadow)
        dense = strip?.follows != false
        platePainter = dev.cleanroom.launcher.theme.HomeKit.stripPanel(context, t)
        plateFollows = strip?.follows ?: true
        pictures.clear()
        plateHalf = if (strip is dev.cleanroom.launcher.theme.GrooveLook) context.dp(strip.widthDp / 2f * if (larger) 28f / 22f else 1f) else if (larger) dp(16f) else dp(SMALL) * 1.25f
        if (strip != null && plateFollows) t.look.materials.text?.let { dev.cleanroom.launcher.theme.HomeKit.shade(paint, context, it) }
        bubblePaint.color = t.markAccent; bubblePaint.setShadowLayer(context.dp(6f), 0f, context.dp(2f), t.colors.bubbleShadow)
        bubbleText.color = t.colors.bubbleText; bubbleText.typeface = bold
        invalidate()
    }

    init {
        applyTheme(th)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setLayerType(LAYER_TYPE_NONE, null)
    }

    // ---- geometry
    // Task 004 B2: the band keeps its bottom (above the navigation area and the dot button) and its top moves down:
    // the band is 75% of the earlier one (which started at a quarter of the usable height), so items sit closer together.
    private fun oldBandTop(): Float = insetTop + 0.25f * (height - insetTop - insetBottom)
    /** Round 16 (QA r11 F1): the band is shortened above the button only on the edge the button is on ([reserveLeft]). */
    private fun extraFor(left: Boolean) = if (left == reserveLeft) extraBottom else 0
    private fun bandBottom(left: Boolean = drawLeft): Float = height - insetBottom - extraFor(left) - dp(24f)
    private fun bandTop(left: Boolean = drawLeft): Float = band(left).top
    private fun compactTop(left: Boolean): Float {
        val o = oldBandTop(); val bottom = bandBottom(left)
        // On a very short screen the band reaches as high as its letters need not to touch each other (QA r26 p3).
        val needed = items.size * (StripGeometry.CAP_HEIGHT * dp(SMALL) + dp(1.5f))
        return minOf(o + (1f - BAND_SHARE) * (bottom - o), maxOf(insetTop + dp(12f), bottom - needed))
    }
    private fun slot(left: Boolean = drawLeft): Float = band(left).pitch
    private fun edgeX(left: Boolean): Float = if (left) 0f else width.toFloat()

    /** The edge whose touch area contains [x], or null: the strip's own edge, and the other one while [bothEdges] is on. */
    private fun edgeAt(x: Float): Boolean? = when {
        x <= widthOf(true) && (leftSide || bothEdges) -> true
        x >= width - widthOf(false) && (!leftSide || bothEdges) -> false
        else -> null
    }

    /** A copy used only to warm the glyph caches (see [warmUp]): never touchable, no exclusion rects. */
    var warmTwin = false

    /** The [warmTwin] of this strip: at the same places, and never seen, from its first frame to its last (QA r30 p3, finding 1). */
    fun warmCopy(): ScrubberView = ScrubberView(context).also { t ->
        t.warmTwin = true; t.alpha = UNSEEN
        t.isClickable = false; t.isFocusable = false
        t.leftSide = leftSide; t.bothEdges = bothEdges
        t.insetTop = insetTop; t.insetBottom = insetBottom; t.extraBottom = extraBottom
        t.reserveLeft = reserveLeft; t.buttonBottom = buttonBottom
        t.larger = larger; t.travel = travel; t.distance = distance; t.tilt = tilt; t.contentLeft = contentLeft; t.contentRight = contentRight; t.companionRoom = companionRoom
        t.items = items
        t.highlightIndex = -1
    }

    /**
     * Whether a touch half a slot above the first entry's place still starts the strip, as one below the last does. Not on Home: such a
     * touch selects the favorites there, which are shown already, and a swipe down from there opens the quick settings (024 B2).
     */
    var startsAbove: () -> Boolean = { true }

    /** It is on its way out: touches belong to what comes (task 031 F). */
    var passive = false

    fun hits(x: Float, y: Float): Boolean {
        if (warmTwin || passive) return false
        val left = edgeAt(x) ?: return false
        val clear = if (left == reserveLeft) maxOf(extraBottom, buttonBottom) else 0
        return y >= bandTop(left) - (if (startsAbove()) slot(left) / 2 else 0f) && y <= minOf(bandBottom(left) + slot(left) / 2, height - insetBottom - clear.toFloat())
    }

    /** Touch area of one edge in this view's coordinates, for hosts that need to ignore gestures there. */
    fun touchRect(left: Boolean = leftSide): Rect {
        val w = widthOf(left)
        val l = if (left) 0 else width - w
        return Rect(l, bandTop(left).toInt(), l + w, bandBottom(left).toInt())
    }

    private fun updateExclusion() {
        if (Build.VERSION.SDK_INT < 29 || width == 0 || warmTwin) return
        // Each edge declares its own region; the platform honors a limited height per edge: keep the lower part of the band.
        // The dot button takes its share first on its own edge; the strip gives way from the part nearest the button.
        fun rect(left: Boolean): Rect {
            val r = touchRect(left)
            val reserve = if (left == reserveLeft) exclusionReserve else 0
            r.bottom -= reserve
            r.top = max(r.top, r.bottom - (dpi(200f) - reserve))
            if (left != leftSide) r.top = max(r.top, compactTop(left).toInt()) // no taller than before the larger strip (task 020 A4)
            return r
        }
        systemGestureExclusionRects = if (bothEdges) listOf(rect(leftSide), rect(!leftSide)) else listOf(rect(leftSide))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        updateExclusion()
        if (changed) onBulge?.invoke()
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
        // 026 C2: with the finger down the letters turn from the angles they had to their new ones; after it they turn upright.
        val start = touchAnim
        if (target == 0f) lifted = max(start, 0.01f)
        animator.addUpdateListener {
            touchAnim = it.animatedValue as Float
            if (target == 0f) bulge.kept = (touchAnim / lifted).coerceIn(0f, 1f) else bulge.turned = it.animatedFraction
            invalidate(); onBulge?.invoke()
        }
        animator.removeAllListeners()
        if (target == 0f) animator.addListener(object : android.animation.AnimatorListenerAdapter() {
            private var canceled = false
            override fun onAnimationCancel(a: android.animation.Animator) { canceled = true }
            override fun onAnimationEnd(a: android.animation.Animator) { if (!canceled && !touching) { drawLeft = leftSide; invalidate(); onBulge?.invoke() } }
        })
        animator.start()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                forwarding = false; pendingSecond = false; removeCallbacks(startPending)
                if (!hits(e.x, e.y)) return false
                drawLeft = edgeAt(e.x) ?: leftSide
                downX = e.x; downY = e.y; downTime = e.downTime
                // Every move as it comes, not batched per frame: batching resamples, and at very fast slides its prediction put
                // the last position letters beyond the finger, where the selection then stayed while the finger rested (QA r14
                // part 1 observation, "very fast slide").
                requestUnbufferedDispatch(e)
                if (forward != null && drawLeft != leftSide) {
                    pendingSecond = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    postDelayed(startPending, SECOND_EDGE_HOLD_MS)
                    return true
                }
                beginScrub(e.x, e.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (forwarding) { forward?.invoke(e); return true }
                if (pendingSecond) {
                    val dx = abs(e.x - downX); val dy = abs(e.y - downY)
                    if (maxOf(dx, dy) <= slopPx) return true
                    pendingSecond = false; removeCallbacks(startPending)
                    if (dx > dy * 1.2f) { handOver(e); return true }
                    beginScrub(e.x, e.y)
                }
                if (!touching) return false
                fingerX = e.x
                fingerY = e.y
                liftIndicator()
                takeShares()
                if (updateSelection(e.y)) {
                    tick()
                    listener?.onScrubSelect(selected)
                }
                invalidate()
                onBulge?.invoke()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (forwarding) { forward?.invoke(e); forwarding = false; return true }
                if (pendingSecond) {
                    pendingSecond = false; removeCallbacks(startPending)
                    if (e.actionMasked == MotionEvent.ACTION_CANCEL) return true
                    beginScrub(downX, downY) // a tap on the second edge: as on the strip, the list opens at that letter
                }
                if (!touching) return false
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    // The lift-off point decides, also when the last MOVE was reported elsewhere (fast swipes): spec 02 §4.
                    fingerX = e.x
                    fingerY = e.y
                    val raw = rawIndex(e.y)
                    if (raw != selected) { selected = raw; listener?.onScrubSelect(selected) }
                }
                touching = false
                animateTo(0f, 225)
                pendingItems?.let { items = it; pendingItems = null }
                listener?.onScrubEnd(selected.coerceAtMost(items.size - 1))
                invalidate()
                onBulge?.invoke()
                return true
            }
        }
        return touching
    }

    private fun beginScrub(x: Float, y: Float) {
        dev.cleanroom.launcher.Perf.once("stripTouch")
        endWarm()
        touching = true
        // The angles drawn last, where the letters are still relaxing on the same edge.
        val again = touchAnim > 0f && bulgeLeft == drawLeft
        if (again) bulgeFor(drawLeft, fromEdge(fingerX, drawLeft), fingerY, touchAnim)
        bulge.begin(again); bulgeLeft = drawLeft
        leaning = ValueAnimator.areAnimatorsEnabled()
        fingerX = x
        fingerY = y
        selected = rawIndex(y)
        lift = 0f; liftTo = 0f; liftAnim.cancel()
        liftIndicator(atOnce = true)
        parent?.requestDisallowInterceptTouchEvent(true)
        // The bulge is already visible in the first frame after the touch (the animator's first frame would still be 0).
        if (!again && touchAnim < 0.3f) touchAnim = 0.3f
        takeShares()
        animateTo(1f, 100)
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        lastTick = System.currentTimeMillis()
        listener?.onScrubStart(selected)
        invalidate()
        onBulge?.invoke()
    }

    private fun handOver(e: MotionEvent) {
        val f = forward ?: return
        forwarding = true
        drawLeft = leftSide
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, downX, downY, 0)
        f(down); down.recycle()
        f(e)
    }

    private var warm = false
    private var warmFrac = 0.5f

    /**
     * Draws the magnified strip once at an alpha that cannot be seen, so the first real touch does not pay for the first
     * rasterization of the enlarged glyphs, their shadows and the bubble. Only ever called on a [warmTwin] (a hidden copy):
     * the visible strip must never be dimmed for this (QA round 9: the strip vanished for 0.15-0.66 s after every cold start).
     */
    fun warmUp() {
        if (touching || warm || height == 0) return
        warm = true; alpha = UNSEEN
        val steps = floatArrayOf(0.5f, 0.15f, 0.8f, 0.35f, 0.65f)
        steps.forEachIndexed { i, f -> postDelayed({ if (warm) { warmFrac = f; invalidate() } }, i * 60L) }
        postDelayed({ endWarm() }, steps.size * 60L + 30)
    }

    private fun endWarm() { if (warm) { warm = false; invalidate() } }

    private fun glyph(i: StripItem) = when (i) {
        StripItem.Favorites -> "★"
        StripItem.Actions -> "◆"
        StripItem.More -> "…"
        is StripItem.Letter -> i.letter
    }

    /** The finger's place measured from the edge [left] toward the center. */
    private fun fromEdge(x: Float, left: Boolean) = if (left) x else width - x

    override fun onDraw(c: Canvas) {
        if (height == 0) return
        val ta = if (warm) 1f else touchAnim
        val fingerY = if (warm) bandTop() + warmFrac * (bandBottom() - bandTop()) else fingerY
        val fingerU = if (warm) restOffset else fromEdge(fingerX, drawLeft)
        if (drawLeft == leftSide) {
            drawStrip(c, leftSide, ta, fingerU, fingerY, if (restVisible) 1f else ta)
        } else {
            // In use from the other edge: the strip is drawn there; the one at rest fades out while it is in use and back after.
            drawStrip(c, drawLeft, ta, fingerU, fingerY, ta)
            if (restVisible && ta < 1f) drawStrip(c, leftSide, 0f, fingerU, fingerY, 1f - ta)
        }
        if (marked) { markPaint.color = dev.cleanroom.launcher.theme.Contrast.withAlpha(th.markAccent, 0x60); c.drawCircle(fingerX, fingerY, dp(FINGER_DP), markPaint) }
    }

    /**
     * Draws the strip on one edge. [ta]: how far the magnification has grown; [fingerU]: the finger's distance from this edge,
     * which sizes the bulge (task 013 B1; after the release it keeps the size it had); [vis]: opacity of the glyphs.
     */
    private fun drawStrip(c: Canvas, left: Boolean, ta: Float, fingerU: Float, fingerY: Float, vis: Float) {
        if (vis <= 0.01f) return
        val n = items.size
        val s = slot(left)
        val ex = edgeX(left)
        val towardCenter = if (left) 1f else -1f
        val b = bulgeFor(left, fingerU, fingerY, ta)
        platePainter?.let { pp ->
            // 017 A: the panel alone moves; the letters on it stay.
            val px = if (moves) Fx.panelX else 0f
            // The panel reaches 6 dp past the end letters' places; it keeps 2 units of that to spare (a stretch moves it furthest).
            val room = dp(6f) + (s - dp(8f)) / 2f - dp(2.3f)
            val py = if (moves) Fx.panelY.coerceIn(-room, room) else 0f
            pp.fringe(if (moves) Fx.fringeX else 0f, if (moves) Fx.fringeY else 0f)
            val shifted = c.save()
            c.translate(px, py)
            val half = plateHalf
            val a = (vis * (if (plateFollows) 1f - ta else 1f) * 255).toInt()
            if (a > 2) {
                val x0 = ex + towardCenter * (restOffset - half)
                val x1 = ex + towardCenter * (restOffset + half)
                plateRect.set(minOf(x0, x1), bandTop(left) - dp(6f), maxOf(x0, x1), bandBottom(left) + dp(6f))
                pp.draw(c, plateRect, minOf(pp.radius, half), a)
            }
            if (ta > 0f && plateFollows) {
                // Under the letters from the first to the last, one point every few dp (QA r21 p1).
                val spare = s / 2f + dp(6f) - half
                val from = b.y[0] - spare
                val to = maxOf(from, b.y[n - 1] + spare)
                var at = b.slotsAt(from); val last = b.slotsAt(to)
                ribbon.rewind(); ribbon.moveTo(ex + towardCenter * b.uAt(at), from)
                while (at < last) {
                    val y = b.yAt(at)
                    if (y > from && y < to) ribbon.lineTo(ex + towardCenter * b.uAt(at), y)
                    at += dp(4f) / s
                }
                ribbon.lineTo(ex + towardCenter * b.uAt(last), to)
                pp.ribbon(c, ribbon, 2f * half, (255 * vis * ta).toInt())
            }
            c.restoreToCount(shifted)
        }
        if (items.size > 2) dev.cleanroom.launcher.Perf.once("stripDrawn")
        if (ta > 0f) dev.cleanroom.launcher.Perf.once("bulgeDrawn")
        val passes = if (!dense && !overLight) 1 else 4
        val inUse = ta > 0f && !picture
        pictures.nextFrame()
        // In use the shadows come first and the enlarged letters after them, so that no letter lies under its neighbor's shadow.
        for (sharp in 0..(if (inUse) 1 else 0)) for (i in 0 until n) {
            val restLetter = letterSize(i, 1f, left)
            val cy = b.y[i]; val scale = b.scale[i]; val x = ex + towardCenter * b.u[i]
            val isSel = touching && ta > 0f && i == selected
            val isHigh = !touching && i == highlightIndex
            paint.textSize = letterSize(i, scale, left)
            if (sharp == 1 && paint.textSize == restLetter) continue
            paint.typeface = if (isSel || isHigh) bold else regular
            val base = when {
                isSel -> th.colors.stripTextActive
                items[i] === StripItem.Favorites && (th.look.star != null || !isHigh) -> th.look.star ?: th.colors.stripText // 016 A2: a color of its own, or the accent
                isHigh && overLight -> androidx.core.graphics.ColorUtils.blendARGB(th.markAccent, th.colors.stripText or 0xFF000000.toInt(), 0.5f) // theme-ok: opaque; a mark needs 3:1 on the veil
                isHigh -> th.look.stripAtRest ?: th.markAccent
                else -> restColor
            }
            val a = ((if (overLight) 255 else Color.alpha(base)) * vis).toInt()
            paint.color = (base and 0x00FFFFFF) or (a shl 24) // theme-ok: bit mask that sets the alpha byte of a theme color
            val lean = b.angle[i]
            if (lean != 0f) { c.save(); c.rotate(lean, x, cy) }
            if (sharp == 1) pictures.sharp(c, glyph(items[i]), x, cy, letterSize(i, StripGeometry.PEAK, left), isSel)
            else if (warm) Unit // the shadows in use come from pictures, which are made at the first touch: preparing them here kept 2 MB
            else if (inUse && pictures.draw(c, glyph(items[i]), x, cy, passes, restLetter, isSel)) Unit
            else repeat(passes) { c.drawText(glyph(items[i]), x, cy + paint.textSize * 0.35f, paint) }
            if (lean != 0f) c.restore()
            if (sharp == 0 && isHigh && dotted && items[i] !== StripItem.Favorites) { // the star stands out by its shape
                val half = paint.measureText(glyph(items[i])) / 2f
                c.drawCircle(x + towardCenter * (half + dp(6f)), cy, dp(2f), paint) // 4 dp wide, 4 dp from the letter
            }
        }
        if (ta > 0.01f && !picture) {
            // Letter indicator beside the selected letter on the center side, so the thumb doesn't cover it.
            val r = dp(28f)
            placeIndicator(spot, fingerY, restOffset + b.p * ta, left)
            val bx = ex + towardCenter * spot.u
            bubblePaint.alpha = (255 * ta).toInt()
            bubbleText.alpha = (255 * ta).toInt()
            c.drawCircle(bx, spot.y, r * (0.85f + 0.15f * ta), bubblePaint)
            c.drawText(glyph(items[selected.coerceIn(0, n - 1)]), bx, spot.y + bubbleText.textSize * 0.35f, bubbleText)
        }
    }

    /** Task 020 C4: where the indicator is on its way out of the finger's way (px, up is negative), and where it goes. */
    private var lift = 0f
    private var liftTo = 0f
    private val liftAnim = ValueAnimator().apply {
        duration = LIFT_MS; interpolator = DecelerateInterpolator()
        addUpdateListener { lift = it.animatedValue as Float; invalidate(); onBulge?.invoke() }
    }

    private fun indicatorU(peakU: Float, left: Boolean) =
        StripGeometry.indicatorU(peakU, restSize(left) * StripGeometry.PEAK / 2f + dp(1f), dp(6f), dp(28f))

    private fun liftIndicator(atOnce: Boolean = false) {
        val fingerU = fromEdge(fingerX, drawLeft)
        val peak = restOffset + bulgeFor(drawLeft, fingerU, fingerY, touchAnim).p
        val to = StripGeometry.indicatorLift(liftTo, indicatorU(peak, drawLeft), fingerU, fingerY, dp(28f), dp(24f), insetTop.toFloat())
        if (to == liftTo) return
        liftTo = to
        liftAnim.cancel()
        if (atOnce || !leaning) { lift = to; return }
        liftAnim.setFloatValues(lift, to); liftAnim.start()
    }

    private fun placeIndicator(out: StripGeometry.Spot, fingerY: Float, peakU: Float, left: Boolean) {
        val r = dp(28f)
        out.u = indicatorU(peakU, left)
        out.y = (fingerY + lift).coerceIn(insetTop + r, max(insetTop + r, height - insetBottom - r))
    }

    /** 020 C7, 026 C3: a still picture of the bulge with [item] selected, for the settings' previews: at its limit, or with the finger on the resting line. The indicator is left out. */
    fun showStill(item: Int, onLine: Boolean, mark: Boolean = false) {
        animator.cancel(); marked = mark
        picture = true; touching = true; leaning = ValueAnimator.areAnimatorsEnabled(); touchAnim = 1f; drawLeft = leftSide
        selected = item
        val b = bulgeFor(leftSide, 0f, 0f, 1f)
        val u = if (onLine) restOffset else restOffset + b.fullAt() + 1f
        fingerX = if (leftSide) u else width - u
        fingerY = centerY(item, leftSide)
        b.begin(false); b.turned = 1f; takeShares()
        invalidate()
    }
    /** Where the bulge of [showStill] ends below [item] (px): the letter itself and the next ones, which stand out with it. */
    fun stillFoot(item: Int): Float {
        val b = bulgeFor(leftSide, restOffset + width, centerY(item, leftSide), 1f)
        val last = (item + STILL_BELOW).coerceAtMost(items.size - 1)
        return b.y[last] + b.scale[last] * b.letter / 2f
    }
    private var picture = false
    /** Where the finger is, drawn as a mark (026 C3). */
    private var marked = false
    private val markPaint by lazy { Paint(Paint.ANTI_ALIAS_FLAG) }
    /** After [showStill]: as nobody touches it. */
    fun letGo() {
        if (!picture) return
        picture = false; marked = false; touching = false; touchAnim = 0f; drawLeft = leftSide
        bulge.kept = 0f
        invalidate()
    }
    /** How far above the selected letter the bulge of [showStill] ends at most (px), whatever the settings. */
    fun flank(item: Int): Float {
        val t = travel; val w = distance; travel = StripTuning.TRAVEL_TO; distance = StripTuning.DISTANCE_FROM
        val b = bulgeFor(leftSide, restOffset + width, centerY(item, leftSide), 1f)
        travel = t; distance = w
        return centerY(item, leftSide) - b.yAt(-b.reach)
    }

    /** Debug aid (the debug build's strip command): where a finger at [d] beyond the line on the edge [left] and item [item] is. */
    fun debugPoint(left: Boolean, d: Float, item: Int): android.graphics.PointF =
        android.graphics.PointF(edgeX(left) + (if (left) 1f else -1f) * (restOffset + d), bandTop(left) + (item + 0.5f) * slot(left))

    /** Debug aid: the numbers of the bulge as drawn now, in dp. */
    fun debugState(): String {
        val d = resources.displayMetrics.density
        val b = bulgeFor(drawLeft, fromEdge(fingerX, drawLeft), fingerY, touchAnim)
        val at = StripGeometry.Spot()
        placeIndicator(at, fingerY, restOffset + b.p, drawLeft)
        return "touching=$touching left=$drawLeft grown=$touchAnim lean=$leaning d=${b.d / d} P=${b.p / d} cap=${b.capNow() / d} " +
            "reach=${b.reach} larger=$larger travel=$travel distance=$distance tilt=$tilt band=${bandTop() / d}..${bandBottom() / d} letter=${restSize(drawLeft) / d} slot=${slot() / d} line=${restOffset / d} width=${width / d} highlight=${items.getOrNull(highlightIndex)?.let(::glyph)} selected=${items.getOrNull(selected)?.let { glyph(it) }} " +
            "peak=${b.spread.peak} " +
            "indicator=${at.u / d},${at.y / d} finger=${fromEdge(fingerX, drawLeft) / d},${fingerY / d} letters=" +
            items.indices.joinToString(";") { "${glyph(items[it])}:%.1f,%.1f,%.2f,%.0f".format(java.util.Locale.ROOT, b.u[it] / d, b.y[it] / d, b.scale[it], b.angle[it]) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (dev.cleanroom.launcher.BuildConfig.DEBUG) live.add(this)
    }

    override fun onDetachedFromWindow() {
        animator.cancel(); liftAnim.cancel()
        if (dev.cleanroom.launcher.BuildConfig.DEBUG) live.remove(this)
        super.onDetachedFromWindow()
    }

    companion object {
        /** The letters below the finger's that a still picture keeps clear with it. */
        private const val STILL_BELOW = 2
        /** Task 020 C2, larger strip: the letters' size and their pitch at the default size step (dp). */
        const val LETTER = 16f
        const val PITCH = 18f
        /** The compact strip's letters, at every size step. */
        private const val SMALL = 11f
        /** A current letter with less contrast than this against the others gets a dot. */
        private const val DOT_BELOW = 1.5
        /** The indicator's glide out of the finger's way and back. */
        private const val LIFT_MS = 120L
        /** Half a letter's drawn height in text sizes, with a little to spare. */
        const val LETTER_HALF = 0.42f
        /** About 1/255: drawn, but not to be seen. */
        private const val UNSEEN = 0.004f
        /** The mark of a finger: about a fingertip. */
        private const val FINGER_DP = 16f
        /** Set by the debug build's strip command only: the previews' shares of the tilt in place of drawn ones. */
        var fixedShares = false
        /** Debug builds only: the strips now in a window, for the debug strip command. */
        val live = ArrayList<ScrubberView>()
        /** Share of the earlier band's height that the band keeps (task 004 B2); its bottom stays where it was. */
        const val BAND_SHARE = 0.75f
        /** A still touch on the second edge starts scrubbing after this long (see [forward]). */
        const val SECOND_EDGE_HOLD_MS = 120L
    }
}

/** One picture for each letter in the size at rest; another size, color or shadow starts anew. */
private class LetterPictures(private val paint: Paint, private val room: () -> Int) {
    private class Look(val size: Float, val color: Int, val face: android.graphics.Typeface?, val passes: Int, val picture: android.graphics.Bitmap)
    private val kept = HashMap<String, Look>()
    /** The selected letter has a color of its own: only the latest one is kept. */
    private val chosen = HashMap<String, Look>(2)
    private val plain = Paint(Paint.FILTER_BITMAP_FLAG)
    private val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val place = android.graphics.RectF()

    private var made = 0
    fun nextFrame() { made = 0; cut = 0 }
    fun clear() { kept.clear(); chosen.clear(); masks.clear(); boldMasks.clear() }

    /** Draws [s] centered on [x], [cy] in [paint]'s size, as its picture; one that is larger than at [rest] needs [sharp] after it.
     * False: it has no picture yet and this frame has made enough of them, so that the first touch isn't late. */
    fun draw(c: Canvas, s: String, x: Float, cy: Float, passes: Int, rest: Float, selected: Boolean): Boolean {
        val solid = paint.color or (0xFF shl 24) // theme-ok: a mask that makes the color opaque
        val from = if (selected) chosen else kept
        val now = from[s]?.takeIf { it.size == rest && it.color == solid && it.face === paint.typeface && it.passes == passes }
            ?: if (made >= A_FRAME) return false else make(s, solid, passes, rest).also { made++; if (selected) chosen.clear(); from[s] = it }
        val grown = paint.textSize / rest
        val w = now.picture.width / 2f * grown; val h = now.picture.height / 2f * grown
        place.set(x - w, cy - h, x + w, cy + h)
        plain.alpha = paint.alpha
        c.drawBitmap(now.picture, null, place, plain)
        return true
    }

    /**
     * The enlarged letter itself, over its picture. It is a mask made once at the largest size and drawn smaller and turned: as text, the platform
     * cuts and keeps every letter anew for each size and angle, and with an angle of its own for every letter there are many (023 D, F).
     */
    fun sharp(c: Canvas, s: String, x: Float, cy: Float, largest: Float, selected: Boolean) {
        val from = if (selected) boldMasks else masks
        val m = from[s]?.takeIf { it.size == largest && it.face === paint.typeface } ?: if (cut >= A_FRAME) null else mask(s, largest).also { cut++; if (selected) boldMasks.clear(); from[s] = it }
        letter.typeface = paint.typeface; letter.color = paint.color
        if (m == null) { letter.textSize = paint.textSize; c.drawText(s, x, cy + paint.textSize * 0.35f, letter); return }
        val k = paint.textSize / largest; val w = m.picture.width / 2f * k; val h = m.picture.height / 2f * k
        place.set(x - w, cy - h, x + w, cy + h)
        stamp.color = paint.color
        c.drawBitmap(m.picture, null, place, stamp)
    }

    private class Mask(val size: Float, val face: android.graphics.Typeface?, val picture: android.graphics.Bitmap)
    private val masks = HashMap<String, Mask>()
    private val boldMasks = HashMap<String, Mask>(2)
    private val stamp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var cut = 0

    private fun mask(s: String, largest: Float): Mask {
        letter.textSize = largest; letter.typeface = paint.typeface; letter.color = 0xFF shl 24 // theme-ok: a mask has no color
        val w = kotlin.math.ceil(letter.measureText(s) / 2f).toInt() + 3; val h = kotlin.math.ceil(largest * 0.62f).toInt() + 3
        val b = android.graphics.Bitmap.createBitmap(2 * w, 2 * h, android.graphics.Bitmap.Config.ALPHA_8)
        Canvas(b).drawText(s, w.toFloat(), h + largest * 0.35f, letter)
        return Mask(largest, paint.typeface, b)
    }

    private fun make(s: String, solid: Int, passes: Int, rest: Float): Look {
        val size = paint.textSize; val a = paint.alpha
        paint.textSize = rest; paint.alpha = 255
        val w = kotlin.math.ceil(paint.measureText(s) / 2f).toInt() + room(); val h = kotlin.math.ceil(rest * 0.6f).toInt() + room()
        val b = android.graphics.Bitmap.createBitmap(2 * w, 2 * h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        repeat(passes) { c.drawText(s, w.toFloat(), h + rest * 0.35f, paint) }
        paint.textSize = size; paint.alpha = a
        return Look(rest, solid, paint.typeface, passes, b)
    }

    private companion object { const val A_FRAME = 4 }
}
