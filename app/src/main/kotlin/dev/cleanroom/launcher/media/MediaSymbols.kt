package dev.cleanroom.launcher.media

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.Shade
import kotlin.math.ceil
import kotlin.math.max

/** Task 019 A3, 022 A2: the symbols, drawn by the launcher with slightly rounded corners. The jumps are an arrow bent into an arc, with no number: nobody tells how far a player jumps. */
internal enum class Symbol { PREV, PLAY, PAUSE, NEXT, JUMP_BACK, JUMP_FORWARD;
    /** The shape with the longer side [size], centered on 0,0. */
    fun path(size: Float): Path {
        val p = Path()
        fun box(l: Float, t: Float, r: Float, b: Float) = p.addRect(l, t, r, b, Path.Direction.CW)
        fun triangle(x0: Float, x1: Float, half: Float) { p.moveTo(x0, -half); p.lineTo(x1, 0f); p.lineTo(x0, half); p.close() }
        when (this) {
            PLAY -> triangle(0f, 88f, 50f)
            PAUSE -> { box(0f, -50f, 27f, 50f); box(49f, -50f, 76f, 50f) }
            NEXT -> { triangle(0f, 74f, 50f); box(80f, -50f, 100f, 50f) }
            PREV -> { triangle(100f, 26f, 50f); box(0f, -50f, 20f, 50f) }
            JUMP_BACK, JUMP_FORWARD -> {
                // Clockwise from the upper right almost all around; the head points along the arc at its end. Back is the mirror image.
                val arc = Path().apply { addArc(-40f, -40f, 40f, 40f, 0f, 290f) }
                Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 15f; strokeCap = Paint.Cap.ROUND }.getFillPath(arc, p)
                val head = Path().apply { moveTo(-6f, -27f); lineTo(30f, 0f); lineTo(-6f, 27f); close() }
                val place = Matrix().apply { postRotate(18f); postTranslate(40f * kotlin.math.cos(Math.toRadians(290.0)).toFloat(), 40f * kotlin.math.sin(Math.toRadians(290.0)).toFloat()) }
                head.transform(place)
                p.op(head, Path.Op.UNION)
                if (this == JUMP_BACK) p.transform(Matrix().apply { setScale(-1f, 1f) })
            }
        }
        // Rounding takes a little off the tips, so the size counts afterward.
        val round = Path()
        Paint(Paint.ANTI_ALIAS_FLAG).apply { pathEffect = CornerPathEffect(if (this@Symbol == JUMP_BACK || this@Symbol == JUMP_FORWARD) 5f else 12f) }.getFillPath(p, round)
        val b = RectF(); round.computeBounds(b, true)
        val m = Matrix(); val s = size / max(b.width(), b.height())
        m.postTranslate(-b.centerX(), -b.centerY()); m.postScale(s, s)
        // A triangle looks centered a little to its flat side's other way.
        if (this == PLAY) m.postTranslate(size * 0.04f, 0f)
        round.transform(m)
        return round
    }
}

/**
 * One control: nothing but the symbol and the theme's shadow under it. The shadow is a picture made once for each symbol and theme,
 * because the platform draws shadows of shapes only from Android 9 on, and only with a program of its own.
 *
 * Task 022: a dimmed one does nothing and is reported as disabled; a change waits while a finger holds the button, and the tap that
 * began before it does what was shown then.
 */
internal class SymbolButton(context: Context, private val size: Float) : View(context) {
    /** What the button shows and does. [act] null: dimmed. */
    class Face(val symbol: Symbol, val name: CharSequence?, val act: (() -> Unit)?)

    private inner class Drawn(val symbol: Symbol) {
        val path = symbol.path(size)
        var under: Bitmap? = null
    }

    /** Its color tells the contrast helper (task 019 C) which piece this is. */
    val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oldInk = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint()
    private var shades: List<Shade> = emptyList()
    private var color = 0
    var face = Face(Symbol.PLAY, null, null); private set
    val dim get() = face.act == null
    private var now: Drawn? = null
    private var old: Drawn? = null
    private var strength = 1f
    private var oldStrength = 1f
    private var fade: ValueAnimator? = null
    private var grown = 1f

    private var held = false
    private var waiting: Pair<Face, Boolean>? = null
    /** What the finger that is down, or was a moment ago, pressed. */
    private var touched: Face? = null

    init { isClickable = true; isFocusable = true; defaultFocusHighlightEnabled = false }

    /** [animate]: cross-fades to another symbol or strength. The same look stays as it is, without a blink. */
    fun show(f: Face, animate: Boolean) {
        if (held) { waiting = f to animate; return }
        val was = face; val drawn = now
        face = f
        if (contentDescription != f.name) contentDescription = f.name
        if (drawn != null && was.symbol == f.symbol && (was.act == null) == (f.act == null)) return
        if (isAttachedToWindow && (was.act == null) != (f.act == null)) parent?.notifySubtreeAccessibilityStateChanged(this, this, android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_UNDEFINED)
        endFade()
        val to = if (f.act == null) DIMMED else 1f
        if (drawn == null || drawn.symbol != f.symbol) { if (animate && drawn != null) { old = drawn; oldStrength = strength }; now = Drawn(f.symbol); strength = to; if (animate && drawn != null) run(0f) { grown = it } }
        else if (animate) { val from = strength; run(0f) { strength = from + (to - from) * it } } else strength = to
        invalidate()
    }

    private fun run(from: Float, step: (Float) -> Unit) {
        step(from)
        fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.FAST
            addUpdateListener { step(it.animatedValue as Float); invalidate() }
            addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { if (fade === a) endFade() } })
            start()
        }
    }
    private fun endFade() {
        val f = fade ?: return
        fade = null; f.cancel()
        old = null; grown = 1f; strength = if (dim) DIMMED else 1f
        invalidate()
    }

    fun style(color: Int, shades: List<Shade>) { this.color = color; ink.color = color; this.shades = shades; now?.under = null; old?.under = null; invalidate() }

    private fun shadow(d: Drawn): Bitmap? {
        d.under?.let { return it }
        val reach = shades.maxOfOrNull { it.reach } ?: return null
        val side = 2 * ceil(size * 0.55f + reach).toInt()
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.translate(side / 2f, side / 2f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Only the shadows: the shape itself is drawn far outside, its shadow falls here.
        val far = Path(d.path); far.offset(FAR, 0f)
        for (s in shades) { p.setShadowLayer(s.radius, -FAR, s.down, s.color); c.drawPath(far, p) }
        d.under = b
        return b
    }

    private fun paint(c: Canvas, d: Drawn, p: Paint, share: Float, strength: Float) {
        shadowPaint.alpha = (255 * share).toInt()
        shadow(d)?.let { c.drawBitmap(it, (width - it.width) / 2f, (height - it.height) / 2f, shadowPaint) }
        p.color = color; p.alpha = (android.graphics.Color.alpha(color) * strength * share).toInt()
        c.save(); c.translate(width / 2f, height / 2f); c.drawPath(d.path, p); c.restore()
    }

    override fun onDraw(c: Canvas) {
        old?.let { paint(c, it, oldInk, 1f - grown, oldStrength) }
        now?.let { paint(c, it, ink, if (old == null) 1f else grown, strength) }
    }

    // ------------------------------------------------------------------ use

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { touched = face; held = true }
        val r = if (touched?.act == null) true else super.onTouchEvent(e) // nothing at all happens on a dimmed one, not even a mark
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) post(lifted) // after the click, which is posted too
        return r
    }
    private val lifted = Runnable { release() }
    private fun release() {
        touched = null; held = false
        waiting?.let { (f, a) -> waiting = null; show(f, a) }
    }
    override fun onDetachedFromWindow() { removeCallbacks(lifted); release(); endFade(); super.onDetachedFromWindow() }

    override fun performClick(): Boolean {
        val f = touched ?: face
        if (f.act == null) return false
        super.performClick()
        f.act.invoke()
        return true
    }

    /** The keyboard passes over a dimmed button; one that is dimmed while it has the focus keeps it. */
    override fun addFocusables(views: ArrayList<View>, direction: Int, mode: Int) { if (!dim || isFocused) super.addFocusables(views, direction, mode) }
    override fun requestFocus(direction: Int, rect: android.graphics.Rect?): Boolean = (!dim || isFocused) && super.requestFocus(direction, rect)
    override fun onKeyDown(code: Int, e: KeyEvent): Boolean = dim && confirms(code) || super.onKeyDown(code, e)
    override fun onKeyUp(code: Int, e: KeyEvent): Boolean = dim && confirms(code) || super.onKeyUp(code, e)
    private fun confirms(code: Int) = code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_SPACE

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info); info.className = "android.widget.ImageButton"
        if (!dim) return
        info.isEnabled = false; info.isClickable = false
        info.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
    }

    companion object {
        private const val FAR = 4000f
        /** Task 022 A4: how much of a dimmed symbol's color is there; its shadow stays whole. */
        const val DIMMED = 0.5f
    }
}
