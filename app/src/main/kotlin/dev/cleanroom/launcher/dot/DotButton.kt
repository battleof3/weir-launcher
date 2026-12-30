package dev.cleanroom.launcher.dot

import dev.cleanroom.launcher.theme.DotShapeKind
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.markAccent
import dev.cleanroom.launcher.theme.ThemeManager
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import kotlin.math.hypot

/** What the button face shows: a picture [dp] wide with the drawn shape in its middle ([DotPictures]), drawn in the button's icon color when [mono]. */
class DotIcon(val bitmap: Bitmap, val mono: Boolean, val dp: Float)

/** The button's connections to Home. */
interface DotHost {
    fun isAssigned(g: Gesture): Boolean
    /** Run [g] (for a tap with nothing assigned: open the picker). */
    fun run(g: Gesture)
    fun openMenu()
    /** The icon of [g]'s action, or null when none is assigned or it is not resolved yet. */
    fun iconFor(g: Gesture): DotIcon?
    /** The normal icon (tap action's, or the not-set-up symbol). */
    fun normalIcon(): DotIcon
    fun spokenName(g: Gesture): String?
    fun halo(button: DotButton, strength: HaloStrength)
}

/**
 * The dot button (spec 05 §1). The view is the touch target (56 dp); the drawn disc is 52 dp inside it. Touches are
 * handled entirely here: the gesture state machine sees raw coordinates, so shaking or nudging the drawn face never
 * disturbs the touch.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class DotButton(context: Context, private val host: DotHost) : FrameLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val env = object : DotScheduler {
        override fun now() = SystemClock.uptimeMillis()
        override fun post(delayMs: Long, task: Runnable): Any { handler.postDelayed(task, delayMs); return task }
        override fun cancel(token: Any) = handler.removeCallbacks(token as Runnable)
        override fun afterInput(task: Runnable) = android.view.Choreographer.getInstance().postFrameCallback { task.run() }
    }
    private val vc = ViewConfiguration.get(context)
    private val recognizer = DotGestureRecognizer(
        DotConfig(
            slop = vc.scaledTouchSlop.toFloat(),
            minFlingVelocity = vc.scaledMinimumFlingVelocity.toFloat(),
            longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong(),
            doubleTapTimeoutMs = ViewConfiguration.getDoubleTapTimeout().toLong(),
        ),
        env, host::isAssigned,
        object : DotOutput {
            override fun run(gesture: Gesture) = host.run(gesture)
            override fun openMenu() = host.openMenu()
            override fun tick() { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } // honors the system setting
            override fun halo(bright: Boolean) = host.halo(this@DotButton, if (bright) HaloStrength.BRIGHT else HaloStrength.SOFT)
            override fun shake() = this@DotButton.shake()
            override fun preview(gesture: Gesture?) = showPreview(gesture)
        },
    )

    private val face = Face(context)
    private var tracker: VelocityTracker? = null
    private val releaseSpeed = ReleaseSpeed()
    private var shaker: ObjectAnimator? = null

    /** Drawn diameter and touch size. */
    val faceSize get() = dpi(52f)
    /** 017 A: the face's fringes have moved. */
    fun redrawFace() = face.invalidate()
    val touchSize get() = dpi(56f)
    /** Inner radius of the halos: 85% of the button's radius (spec 05 §7). */
    val haloInnerRadius get() = 0.85f * (ThemeManager.current.look.materials?.button?.let { dp(it.aroundDp) } ?: (faceSize / 2f)) // 016 B1: of the smallest circle around the shape

    init {
        clipChildren = false; clipToPadding = false
        isClickable = true; isFocusable = true
        defaultFocusHighlightEnabled = false // the launcher's own focus mark
        foreground = dev.cleanroom.launcher.theme.FocusRing(dp(1f)) { box, w, h -> box.set(0f, 0f, w, h); minOf(w, h) / 2f }
        addView(face, LayoutParams(faceSize, faceSize, android.view.Gravity.CENTER))
        contentDescription = context.getString(R.string.dot_label_unset)
    }

    /** Display size or font scale changed: take the new density into account (sizes are read live). */
    fun onDensityChanged() {
        (face.layoutParams as LayoutParams).apply { width = faceSize; height = faceSize }
        face.elevation = dp(ThemeManager.current.effects.elevationDp / 2f)
        requestLayout(); face.requestLayout(); face.invalidate()
    }

    /**
     * A layer of the button's own size would cut off what a shape draws beyond it while it fades, the tips of Glass's diamond
     * (QA r26 p3), so the platform makes none here. Fading every shape of the face by itself is slow, though: they were all drawn again in
     * each frame, and the first fade waited for a GPU program of its own (011 A2). So the face fades as one picture of
     * its own, [ROOM_DP] larger on every side. Android 9 and earlier can't do that and fade the shapes.
     */
    override fun hasOverlappingRendering() = false

    private val whole = if (Build.VERSION.SDK_INT >= 29) android.graphics.RenderNode("dot button").apply { clipToBounds = false } else null

    override fun onSetAlpha(alpha: Int): Boolean { // called for animated alpha too
        if (Build.VERSION.SDK_INT >= 29) whole?.setUseCompositingLayer(alpha in 1..254, null)
        return false
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (Build.VERSION.SDK_INT < 29 || whole == null || !canvas.isHardwareAccelerated) { super.dispatchDraw(canvas); return }
        val o = dpi(ROOM_DP)
        whole.setPosition(-o, -o, width + o, height + o)
        val c = whole.beginRecording()
        try { c.translate(o.toFloat(), o.toFloat()); super.dispatchDraw(c) } finally { whole.endRecording() }
        canvas.drawRenderNode(whole)
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(touchSize, touchSize).also {
        face.measure(MeasureSpec.makeMeasureSpec(faceSize, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(faceSize, MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, r - l, b - t))
    }

    /** Task 007 B: disc, ring, symbol color, shape and elevation of the drawn face follow the theme (live). */
    fun applyTheme(t: Theme) = face.applyTheme(t)

    // ---- state shown

    /** Shows the normal icon (without a crossfade if [animate] is false). */
    fun refreshNormal(animate: Boolean = true) {
        if (!recogShowingPreview) face.setIcon(host.normalIcon(), animate)
    }

    private var recogShowingPreview = false

    private fun showPreview(g: Gesture?) {
        val icon = g?.let { host.iconFor(it) }
        recogShowingPreview = icon != null
        face.setIcon(icon ?: host.normalIcon(), true)
    }

    /** Test aids (task 027 C), called by debug builds only: a preview that stays on the pressed button (null: the icon at rest), and no icon at all. */
    fun hold(g: Gesture?): Boolean {
        face.pressed(g != null)
        val icon = if (g == null) host.normalIcon() else host.iconFor(g)
        recogShowingPreview = g != null
        if (icon != null) face.setIcon(icon, false)
        return icon != null
    }
    fun blank() = face.setIcon(DotIcon(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), false, 1f), false)

    fun setLabel(text: String) { contentDescription = text }

    // ---- touch

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (passive && e.actionMasked == MotionEvent.ACTION_DOWN) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                tracker?.recycle()
                tracker = VelocityTracker.obtain().also { it.addMovement(e) }
                releaseSpeed.clear(); addSamples(e)
                face.pressed(true)
                recognizer.onDown(e.rawX, e.rawY, e.eventTime)
            }
            MotionEvent.ACTION_MOVE -> { tracker?.addMovement(e); addSamples(e); recognizer.onMove(e.rawX, e.rawY, e.eventTime) }
            MotionEvent.ACTION_UP -> {
                tracker?.addMovement(e); addSamples(e)
                tracker?.computeCurrentVelocity(1000)
                val speed = maxOf(hypot(tracker?.xVelocity ?: 0f, tracker?.yVelocity ?: 0f), releaseSpeed.speed())
                face.pressed(false)
                recognizer.onUp(e.rawX, e.rawY, speed, e.eventTime)
                tracker?.recycle(); tracker = null
            }
            MotionEvent.ACTION_CANCEL -> {
                face.pressed(false)
                recognizer.onCancel()
                tracker?.recycle(); tracker = null
            }
        }
        return true
    }

    private fun addSamples(e: MotionEvent) {
        for (i in 0 until e.historySize) releaseSpeed.add(e.getHistoricalEventTime(i), e.getHistoricalX(i), e.getHistoricalY(i))
        releaseSpeed.add(e.eventTime, e.x, e.y)
    }

    /** Screen-reader activation (and any other synthesized click) runs the tap action. */
    override fun performClick(): Boolean {
        super.performClick()
        host.run(Gesture.TAP)
        return true
    }

    override fun onDetachedFromWindow() {
        recognizer.reset(); shaker?.cancel()
        super.onDetachedFromWindow()
    }

    /** Called when the button is hidden or Home goes away: forget any touch in progress. */
    /** It is fading out: a new touch goes to what is behind it. */
    var passive = false
    fun resetTouch() { recognizer.reset(); face.pressed(false) }

    // ---- shake (spec 05 §7): three swings of decreasing size, about 380 ms, only moves the drawing

    private fun shake() {
        shaker?.cancel()
        val d = faceSize.toFloat()
        val a = SHAKE_SWINGS.flatMap { listOf(d * it, -d * it) } + 0f
        shaker = ObjectAnimator.ofFloat(face, View.TRANSLATION_X, 0f, *a.toFloatArray()).apply {
            duration = SHAKE_MS
            interpolator = android.view.animation.LinearInterpolator()
            doOnEnd { face.translationX = 0f }
            start()
        }
    }

    private fun ObjectAnimator.doOnEnd(f: () -> Unit) = addListener(object : android.animation.AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: android.animation.Animator) = f()
        override fun onAnimationCancel(animation: android.animation.Animator) = f()
    })

    // ---- accessibility (spec 05 §11)

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Button"
        for ((g, id) in CUSTOM_ACTIONS) {
            val name = host.spokenName(g) ?: continue
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(id, context.getString(gestureLabel(g)) + ": " + name))
        }
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.dot_action_menu, context.getString(R.string.dot_a11y_menu)))
    }

    override fun performAccessibilityAction(action: Int, arguments: android.os.Bundle?): Boolean {
        if (action == R.id.dot_action_menu) { host.openMenu(); return true }
        val g = CUSTOM_ACTIONS.firstOrNull { it.second == action }?.first
        if (g != null) { host.run(g); return true }
        return super.performAccessibilityAction(action, arguments)
    }

    // ---- the drawn face

    private class Face(context: Context) : View(context) {
        override fun hasOverlappingRendering() = false // as the button

        private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = context.dp(1f) }
        private val bmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var tint = PorterDuffColorFilter(0, PorterDuff.Mode.SRC_IN)
        private var rounded = false
        private var corner = 0f // share of the face's size
        private var cur: DotIcon? = null
        private var prev: DotIcon? = null
        private var p = 1f
        private val fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = CROSSFADE_MS
            addUpdateListener { p = it.animatedValue as Float; invalidate() }
        }
        private val rect = RectF()

        /** Task 008: the mark in the accent (dot or glow), and Glass's plate. */
        private var mark = dev.cleanroom.launcher.theme.DotMark.NONE
        private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var platePainter: dev.cleanroom.launcher.theme.HomeKit.PlatePainter? = null
        /** Task 016 B: the button's own shape and material (diamond, orb, metal, hexagon, disc). */
        private var shape: dev.cleanroom.launcher.theme.ButtonPainter? = null

        init {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) =
                    if (rounded) o.setRoundRect(0, 0, v.width, v.height, v.width * corner) else o.setOval(0, 0, v.width, v.height) // theme-ok: the radius is the theme's dot corner share
            }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            applyTheme(ThemeManager.current)
        }

        fun applyTheme(t: Theme) {
            disc.color = t.colors.dotDisc; ring.color = t.colors.dotRing
            ring.strokeWidth = context.dp(if (t.look.edge != 0 && t.look.edgeDp >= 1f) t.look.edgeDp else 1f)
            mark = t.look.dotMark
            markPaint.color = t.markAccent
            markPaint.shader = null
            platePainter = t.look.plate?.let { dev.cleanroom.launcher.theme.HomeKit.PlatePainter(context, it) }
            shape = t.look.materials?.button?.let { dev.cleanroom.launcher.theme.PanelPainters.button(it) }
            tint = PorterDuffColorFilter(t.colors.dotSymbol, PorterDuff.Mode.SRC_IN)
            rounded = t.shapes.dot == DotShapeKind.ROUNDED_SQUARE; corner = t.shapes.dotCornerFraction
            elevation = context.dp(t.effects.elevationDp / 2f)
            invalidateOutline(); invalidate()
        }

        private val clip = android.graphics.Path()
        /** The button's outline in this theme. */
        private fun edge(): android.graphics.Path = clip.apply {
            rewind()
            val r = width / 2f
            when (val b = ThemeManager.current.look.materials?.button) {
                is dev.cleanroom.launcher.theme.DiamondLook -> {
                    val h = context.dp(b.sideDp) / 2f; val k = context.dp(b.pane.radiusDp)
                    addRoundRect(r - h, r - h, r + h, r + h, k, k, android.graphics.Path.Direction.CW)
                    transform(android.graphics.Matrix().apply { setRotate(45f, r, r) })
                }
                is dev.cleanroom.launcher.theme.HexagonLook -> addPath(dev.cleanroom.launcher.theme.PlatePainter.path(dev.cleanroom.launcher.theme.PlateShape.HEXAGON, r, r, context.dp(b.widthDp)))
                else -> if (rounded) addRoundRect(0f, 0f, 2 * r, 2 * r, 2 * r * corner, 2 * r * corner, android.graphics.Path.Direction.CW) else addCircle(r, r, r, android.graphics.Path.Direction.CW) // theme-ok: radius from the theme's dot shape
            }
        }

        fun pressed(down: Boolean) { animate().scaleX(if (down) 0.94f else 1f).scaleY(if (down) 0.94f else 1f).setDuration(90).start() }

        fun setIcon(i: DotIcon, animate: Boolean) {
            if (cur === i) return
            if (!animate || cur == null) { fade.cancel(); cur = i; prev = null; p = 1f; invalidate(); return }
            prev = if (fade.isRunning && p < 0.5f) prev else cur
            cur = i; p = 0f
            fade.cancel(); fade.start()
        }

        override fun onDraw(c: Canvas) {
            shape?.fringe(dev.cleanroom.launcher.ui.Fx.fringeX, dev.cleanroom.launcher.ui.Fx.fringeY) // 017 A2: in Glass only its fringes move
            val r = width / 2f
            if (shape != null) shape!!.draw(c, r, r, context.dp(1f))
            else if (rounded) {
                val k = width * corner; val h = ring.strokeWidth / 2f
                rect.set(0f, 0f, width.toFloat(), height.toFloat()); c.drawRoundRect(rect, k, k, disc) // theme-ok: radius from the theme's dot shape
                rect.set(h, h, width - h, height - h); c.drawRoundRect(rect, k - h, k - h, ring) // theme-ok: radius from the theme's dot shape
            } else if (platePainter != null) {
                rect.set(0f, 0f, width.toFloat(), height.toFloat()); platePainter!!.draw(c, rect, r)
            } else {
                c.drawCircle(r, r, r, disc)
                c.drawCircle(r, r, r - ring.strokeWidth / 2f, ring)
            }
            when (mark) {
                dev.cleanroom.launcher.theme.DotMark.ACCENT_DOT -> {
                    val off = r * 0.52f
                    c.drawCircle(if (layoutDirection == LAYOUT_DIRECTION_RTL) r - off else r + off, r - off, context.dp(3.5f), markPaint)
                }
                dev.cleanroom.launcher.theme.DotMark.GLOW -> {
                    if (markPaint.shader == null) markPaint.shader = android.graphics.RadialGradient(r, r, r * 0.8f,
                        intArrayOf(dev.cleanroom.launcher.theme.Contrast.withAlpha(markPaint.color, 0x4D), dev.cleanroom.launcher.theme.Contrast.withAlpha(markPaint.color, 0)), null,
                        android.graphics.Shader.TileMode.CLAMP)
                    c.drawCircle(r, r, r * 0.8f, markPaint)
                }
                dev.cleanroom.launcher.theme.DotMark.NONE, dev.cleanroom.launcher.theme.DotMark.SYMBOL -> Unit
            }
            prev?.let { if (p < 1f) draw(c, it, 1f - p) }
            cur?.let { draw(c, it, p) }
        }

        private fun draw(c: Canvas, i: DotIcon, a: Float) {
            val s = i.dp / DotPictures.BUTTON_DP * width.toFloat().let { if (kotlin.math.abs(it - context.dp(DotPictures.BUTTON_DP)) < 1f) context.dp(DotPictures.BUTTON_DP) else it } // at the normal size pixel for pixel
            val l = (width - s) / 2f
            rect.set(l, l, l + s, l + s)
            bmp.alpha = (255 * a).toInt()
            bmp.colorFilter = if (i.mono) tint else null
            if (i.dp <= DotPictures.MIDDLE_DP + 1f) { c.drawBitmap(i.bitmap, null, rect, bmp); return }
            // Something faint reaches further out than every button's inner square: it ends at the button's edge (027 A2).
            c.save(); c.clipPath(edge()); c.drawBitmap(i.bitmap, null, rect, bmp); c.restore()
        }
    }

    companion object {
        private const val ROOM_DP = 24f
        const val CROSSFADE_MS = 140L
        const val SHAKE_MS = 380L
        val SHAKE_SWINGS = listOf(0.12f, 0.09f, 0.045f)

        val CUSTOM_ACTIONS = listOf(
            Gesture.SWIPE_UP to R.id.dot_action_swipe_up,
            Gesture.SWIPE_DOWN to R.id.dot_action_swipe_down,
            Gesture.SWIPE_LEFT to R.id.dot_action_swipe_left,
            Gesture.SWIPE_RIGHT to R.id.dot_action_swipe_right,
            Gesture.DOUBLE_TAP to R.id.dot_action_double_tap,
            Gesture.LONG_PRESS to R.id.dot_action_long_press,
        )

        fun gestureLabel(g: Gesture) = when (g) {
            Gesture.TAP -> R.string.dot_g_tap
            Gesture.SWIPE_UP -> R.string.dot_g_up
            Gesture.SWIPE_DOWN -> R.string.dot_g_down
            Gesture.SWIPE_LEFT -> R.string.dot_g_left
            Gesture.SWIPE_RIGHT -> R.string.dot_g_right
            Gesture.DOUBLE_TAP -> R.string.dot_g_double
            Gesture.LONG_PRESS -> R.string.dot_g_long
        }

        fun gestureSymbol(g: Gesture) = when (g) {
            Gesture.TAP -> R.drawable.ic_g_tap
            Gesture.SWIPE_UP -> R.drawable.ic_g_up
            Gesture.SWIPE_DOWN -> R.drawable.ic_g_down
            Gesture.SWIPE_LEFT -> R.drawable.ic_g_left
            Gesture.SWIPE_RIGHT -> R.drawable.ic_g_right
            Gesture.DOUBLE_TAP -> R.drawable.ic_g_double
            Gesture.LONG_PRESS -> R.drawable.ic_g_long
        }
    }
}
