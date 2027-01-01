package dev.cleanroom.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.EdgeEffect
import android.widget.ScrollView
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.motion.Pull
import kotlin.math.abs
import kotlin.math.sign

/**
 * Task 017 B: the springy ends of every list that scrolls up and down. The content is moved as one piece (drawn shifted, or its
 * one child translated); layout never changes. With the setting off the lists behave exactly as before; nothing is allocated or
 * scheduled until a list is pulled past an end.
 */
object Springy {
    /** The setting "Springy list ends" (set from the settings as they are read; on by default). */
    @Volatile var on = true
}

/**
 * One list's pull and spring. [s] is how far the content is drawn from its place, in px, positive downward. [dispatch] wraps the
 * list's own touch handling: finger movement that goes into the stretch is taken out of what the list sees, so the list scrolls
 * again exactly where the finger comes back to it.
 */
class Stretch(
    private val host: View,
    /** The list's own dispatchTouchEvent. */
    private val pass: (MotionEvent) -> Boolean,
    /** Shows [s]. */
    private val show: (Float) -> Unit,
    /** Whether hit testing needs the events moved by -[s] (content drawn shifted, not translated views). */
    private val shiftTouches: Boolean,
) {
    var s = 0f
        private set
    /** Task 028: a control inside the list has claimed the finger (the color wheel): nothing of its moves goes into the stretch. */
    var claimed = false
    /** Which ends stretch; a pull that already has a use of its own is turned off here (B1). */
    var top: () -> Boolean = { true }
    var bottom: () -> Boolean = { true }
    /** Told of every change of [s] (017 B4: the app list carries the layers along). */
    var onStretch: ((Float) -> Unit)? = null
    /** The pixels the list has scrolled by so far, growing downward in the content; used to hand a rest of a move on. */
    var scrolled = 0
    private val density = host.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(host.context).scaledTouchSlop

    private var finger = 0f // d of B2, px
    private var eaten = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var pointer = 0
    private var touching = false
    private var vertical = false
    private var sideways = false
    private var held = false
    /** The finger came down on a list still springing back, and the list has not been shown yet that it is being dragged. */
    private var caught = false

    private var loop: FrameLoop? = null
    private var from = 0f
    private var speed = 0f
    private var time = 0f

    fun dispatch(ev: MotionEvent): Boolean {
        val action = ev.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            claimed = false
            touching = true
            if (!Springy.on || !Motion.enabled(host.context)) { drop(); held = false; return pass(ev) }
        }
        if (!Springy.on) { if (s != 0f) drop(); return pass(ev) }
        val raw = ev.rawY - ev.getY(0)
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                held = false
                loop?.stop()
                pointer = ev.getPointerId(0)
                downX = ev.rawX; downY = ev.rawY; lastY = ev.rawY
                finger = Pull.finger(s / density) * density
                vertical = s != 0f; sideways = false
                caught = s != 0f
                eaten = if (shiftTouches) s else 0f
                return forward(ev)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val i = ev.actionIndex
                pointer = ev.getPointerId(i); lastY = raw + ev.getY(i)
                return forward(ev)
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val i = ev.actionIndex
                if (ev.getPointerId(i) == pointer) {
                    val n = if (i == 0) 1 else 0
                    pointer = ev.getPointerId(n); lastY = raw + ev.getY(n)
                }
                return forward(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                if (claimed) return forward(ev)
                val i = ev.findPointerIndex(pointer)
                if (i < 0) return forward(ev)
                val y = raw + ev.getY(i)
                val dy = y - lastY
                lastY = y
                var recognized = false
                if (!vertical && !sideways) {
                    val tx = abs(ev.rawX - downX); val ty = abs(y - downY)
                    if (ty > slop && ty >= tx) { vertical = true; recognized = true } else if (tx > slop) sideways = true
                }
                if (caught && abs(y - downY) > slop) {
                    // The stretch takes the whole move, so the list would see a still finger: a tap when it leaves, a long press when it
                    // stays. The list is shown a finger a little farther out, past its own slop, where it has nothing to scroll.
                    caught = false
                    if (finger != 0f) eaten -= sign(finger) * (slop + 1f)
                }
                if (finger != 0f) {
                    val next = finger + dy
                    if (next * finger <= 0f) { eaten -= finger; finger = 0f } else { finger = next; eaten += dy }
                    set(Pull.stretch(finger / density) * density)
                    return forward(ev)
                }
                if (!vertical || !Motion.enabled(host.context)) return forward(ev)
                // Whatever the list itself can't use of this move goes into the stretch.
                val move = if (recognized) y - downY else dy
                val dir = sign(move).toInt()
                if (dir == 0) return forward(ev)
                if (!canScroll(dir)) {
                    val result = forward(ev)
                    if (mayPull(dir)) { finger = move; set(Pull.stretch(finger / density) * density) }
                    return result
                }
                val before = scrolled
                val result = forward(ev)
                val used = before - scrolled // finger pixels the list moved by
                if (used != 0 && !canScroll(dir) && mayPull(dir)) {
                    val rest = dy - used
                    if (rest * dir > 0f) { finger = rest; set(Pull.stretch(finger / density) * density) }
                }
                return result
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touching = false
                val result = forward(ev)
                finger = 0f
                if (!held && s != 0f) release(0f)
                return result
            }
        }
        return forward(ev)
    }

    private fun forward(ev: MotionEvent): Boolean {
        if (eaten == 0f) return pass(ev)
        ev.offsetLocation(0f, -eaten)
        val r = pass(ev)
        ev.offsetLocation(0f, eaten)
        return r
    }

    /** Whether the list can still scroll for a finger moving in [dir] (+1 down). */
    private fun canScroll(dir: Int) = host.canScrollVertically(-dir)
    /** A list that fits without scrolling doesn't stretch. */
    private fun mayPull(dir: Int) = canScroll(-dir) && if (dir > 0) top() else bottom()

    private fun set(v: Float) {
        if (v == s) return
        s = v
        show(v)
        onStretch?.invoke(v)
    }

    private fun release(v0: Float) {
        from = s / density; speed = v0; time = 0f
        (loop ?: FrameLoop { dt ->
            time += dt
            val v = Pull.spring(from, speed, time)
            set(v * density)
            dev.cleanroom.launcher.DebugAids.log("WeirSpring") { "at=${android.os.SystemClock.uptimeMillis()} t=${(time * 1000).toInt()} s=$v" }
            v != 0f || (from == 0f && time < 0.02f)
        }.also { loop = it }).wake()
    }

    /** B3: a fling arrives at an end with [velocity] px per second ([dir] +1: at the top, the content goes on downward). */
    fun absorb(dir: Int, velocity: Float) {
        if (touching || s != 0f || !Springy.on || !Motion.enabled(host.context)) return
        if (!(if (dir > 0) top() else bottom()) || !canScroll(-dir)) return
        release(dir * abs(velocity) / density)
    }

    /** Pulls the end [px] out and lets it go: how it springs (task 025 F3). */
    fun show(px: Float) { set(px); release(0f) }

    /** Debug builds (017 E): the content held [px] from its end. */
    fun debugHold(px: Float) { loop?.stop(); set(px) }
    /** The list closes under the finger: it fades from where it is (B1). */
    fun hold() { held = true; loop?.stop() }
    /** At rest at once (the list is shown again, or the setting was switched off). */
    fun drop() { loop?.stop(); finger = 0f; eaten = 0f; held = false; set(0f) }
    val flinging get() = loop?.running == true
}

/** The platform's edge effect replaced by one that only reports a fling arriving at an end; it draws nothing. */
private class FlingEdge(context: Context, private val arrive: (Int) -> Unit) : EdgeEffect(context) {
    override fun onAbsorb(velocity: Int) = arrive(velocity)
    override fun onPull(deltaDistance: Float) = Unit
    override fun onPull(deltaDistance: Float, displacement: Float) = Unit
    @androidx.annotation.RequiresApi(31) override fun onPullDistance(deltaDistance: Float, displacement: Float) = 0f
    override fun onRelease() = Unit
    override fun draw(canvas: Canvas) = false
    override fun isFinished() = true
}

/**
 * The platform's edge effect, for springy ends switched off. While a finger holds the pull still, the platform's asks for one frame after
 * another that all look the same (QA r27 p2: about 1000 in 30 s with a finger resting on Home). Every movement asks for its own frame.
 */
internal class RestingEdge(context: Context) : EdgeEffect(context) {
    private var held = false
    override fun onPull(deltaDistance: Float) { held = true; super.onPull(deltaDistance) }
    override fun onPull(deltaDistance: Float, displacement: Float) { held = true; super.onPull(deltaDistance, displacement) }
    @androidx.annotation.RequiresApi(31) override fun onPullDistance(deltaDistance: Float, displacement: Float): Float { held = true; return super.onPullDistance(deltaDistance, displacement) }
    override fun onRelease() { held = false; super.onRelease() }
    override fun onAbsorb(velocity: Int) { held = false; super.onAbsorb(velocity) }
    /** Before Android 12 the pulled glow fades by itself after a moment: it needs its frames. */
    override fun draw(canvas: Canvas) = super.draw(canvas) && !(held && android.os.Build.VERSION.SDK_INT >= 31)
}

/**
 * Lets every cell go at once, those kept for reuse too. For a list whose surface has closed: a list that isn't laid out any more keeps
 * the cells it showed last, with their pictures, even when its adapter is empty.
 */
fun RecyclerView.dropCells() { val a = adapter; adapter = null; recycledViewPool.clear(); adapter = a }

/** A RecyclerView with springy ends; with the setting off it is a plain one. */
open class SpringyRecyclerView(context: Context) : RecyclerView(context) {
    val stretch = Stretch(this, { super.dispatchTouchEvent(it) }, { invalidate() }, shiftTouches = true)
    fun debugHold(px: Float) = stretch.debugHold(px)
    private var platformMode = -1
    private var replaced = false
    private val plain = object : EdgeEffectFactory() { override fun createEdgeEffect(view: RecyclerView, direction: Int): EdgeEffect = RestingEdge(view.context) }

    init {
        edgeEffectFactory = plain
        follow()
        addOnScrollListener(object : OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) { stretch.scrolled += dy }
        })
    }

    /** Puts the edge behavior the setting asks for in place. */
    private fun follow() {
        val on = Springy.on
        val still = on && !Motion.enabled(context)
        if (on && !replaced) {
            platformMode = overScrollMode
            edgeEffectFactory = object : EdgeEffectFactory() {
                override fun createEdgeEffect(view: RecyclerView, direction: Int): EdgeEffect = FlingEdge(view.context) { v ->
                    if (direction == DIRECTION_TOP) stretch.absorb(1, v.toFloat()) else if (direction == DIRECTION_BOTTOM) stretch.absorb(-1, v.toFloat())
                }
            }
            replaced = true
        } else if (!on && replaced) {
            edgeEffectFactory = plain
            overScrollMode = platformMode
            replaced = false
        }
        if (replaced) {
            val want = if (still) OVER_SCROLL_NEVER else OVER_SCROLL_IF_CONTENT_SCROLLS
            if (overScrollMode != want) overScrollMode = want
        }
    }

    /** Lists that asked for no platform effect still stretch: their own mode is kept for when the setting is off. */
    fun platformOverScroll(mode: Int) {
        if (replaced) platformMode = mode else overScrollMode = mode
    }

    override fun onAttachedToWindow() { follow(); super.onAttachedToWindow() }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) follow()
        return stretch.dispatch(ev)
    }

    override fun dispatchDraw(c: Canvas) {
        val s = stretch.s
        if (s == 0f) { super.dispatchDraw(c); return }
        val save = c.save()
        c.translate(0f, s)
        super.dispatchDraw(c)
        c.restoreToCount(save)
    }
}

/** A ScrollView with springy ends: its one child is translated. */
open class SpringyScrollView(context: Context) : ScrollView(context) {
    val stretch = Stretch(this, { super.dispatchTouchEvent(it) }, { getChildAt(0)?.translationY = it }, shiftTouches = false)
    private var platformMode = -1
    private var replaced = false

    private fun follow() {
        if (Springy.on) {
            if (!replaced) { platformMode = overScrollMode; replaced = true }
            overScrollMode = OVER_SCROLL_NEVER
        } else if (replaced) { overScrollMode = platformMode; replaced = false; stretch.drop() }
    }
    fun platformOverScroll(mode: Int) { if (replaced) platformMode = mode else overScrollMode = mode }

    override fun onAttachedToWindow() { follow(); super.onAttachedToWindow() }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) follow()
        return stretch.dispatch(ev)
    }

    override fun requestDisallowInterceptTouchEvent(disallow: Boolean) {
        if (disallow) stretch.claimed = true
        super.requestDisallowInterceptTouchEvent(disallow)
    }

    // A fling's speed at the end, from the last two places it went through.
    private var flungAt = 0L
    private var atTime = 0L
    private var speedNow = 0f
    override fun fling(velocityY: Int) { flungAt = android.os.SystemClock.uptimeMillis(); atTime = 0L; super.fling(velocityY) }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        stretch.scrolled += t - oldt
        if (flungAt == 0L) return
        val now = android.os.SystemClock.uptimeMillis()
        if (now - flungAt > 4000) { flungAt = 0L; return }
        val since = now - if (atTime == 0L) flungAt else atTime
        if (since > 0) speedNow = (t - oldt) * 1000f / since
        atTime = now
        val down = t > oldt
        if (!canScrollVertically(if (down) 1 else -1)) { flungAt = 0L; stretch.absorb(if (down) -1 else 1, speedNow) }
    }
}
