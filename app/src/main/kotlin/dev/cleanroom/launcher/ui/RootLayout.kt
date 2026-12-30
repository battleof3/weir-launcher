package dev.cleanroom.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Root of the home screen. Recognizes a vertical swipe anywhere on Home (except in the letter-strip touch area) that opens the notification shade or the
 * quick settings (the one that opens search: [HomeSwipe]):
 * a drag of more than 1/8 of the screen height or a fling faster than the platform minimum (spec 04 §1).
 */
class RootLayout(context: Context) : FrameLayout(context) {
    /** Whether swipes count right now (plain Home only). */
    var enabled: () -> Boolean = { false }
    var inStrip: (Float, Float) -> Boolean = { _, _ -> false }
    /** dir: +1 downward, -1 upward, and where the swipe began. Whether it counts here; the one that opens search is [swipe]'s. */
    var allowed: (Int, Float) -> Boolean = { _, _ -> false }
    /** The direction, and where the swipe began (task 024 B2). */
    var onSwipe: (dir: Int, fromX: Float) -> Unit = { _, _ -> }
    /** Task 018 C: asked when a finger goes down; true = the whole touch is the companion's, and goes to [claimed]. */
    var claim: ((MotionEvent) -> Boolean)? = null
    var claimed: ((MotionEvent) -> Unit)? = null
    private var owned = false
    /** Task 031: the swipe that opens search; all touches go through it. */
    var swipe: HomeSwipe? = null
    /** Whether a touch that begins like this can become a swipe on Home. */
    fun mayBegin(e: MotionEvent) = enabled() && !inStrip(e.x, e.y) && !onMessage(e)

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val s = swipe ?: return super.dispatchTouchEvent(ev)
        return s.dispatch(ev) { e -> super.dispatchTouchEvent(e).also { if (e.actionMasked == MotionEvent.ACTION_DOWN && owned) s.forget() } }
    }

    /** A view keeps this touch's movement for itself: a widget that scrolls, a row swiped sideways. The favorites' own scrolling is the swipe's business. */
    var listDrags: () -> Boolean = { false }
    /** The same, and while it still settles from the touch before: a finger that stops it is the list's too, and the list says so only after it has asked for the touch. */
    var listMoves: () -> Boolean = { false }
    override fun requestDisallowInterceptTouchEvent(disallow: Boolean) {
        if (disallow && !listMoves()) swipe?.forget()
        super.requestDisallowInterceptTouchEvent(disallow)
    }

    // ---- task 011 A1: the first frame

    private var firstPicture: android.graphics.Bitmap? = null
    private var pictureFirst = false

    /**
     * Home's first frame is drawn by the processor, as one picture of the views as they are at that moment; from the next frame on the
     * GPU draws them as always. For a process start at which the GPU programs Home needs would have to be made first (RenderWarmUp.hasPrograms).
     */
    fun drawFirstAsPicture() { pictureFirst = true }

    val picturing get() = pictureFirst
    /** Draws the picture now, before the window is there; [root] is laid out as it will be. */
    fun takePicture() {
        if (!pictureFirst || width == 0 || height == 0) return
        val b = try { android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888) } catch (e: OutOfMemoryError) { pictureFirst = false; return }
        firstPicture = b
        super.draw(android.graphics.Canvas(b))
    }
    /** The window turned out different: the picture is drawn again with the frame. */
    fun dropPicture() { firstPicture = null }

    /** The first frame is out. */
    fun firstFrameDone() {
        pictureFirst = false
        if (firstPicture != null) { firstPicture = null; invalidate() }
    }

    private fun picture(c: android.graphics.Canvas): Boolean {
        if (!pictureFirst || !c.isHardwareAccelerated) return false
        if (firstPicture.let { it == null || it.width != width || it.height != height }) takePicture()
        c.drawBitmap(firstPicture ?: return false, 0f, 0f, null)
        return true
    }

    override fun draw(c: android.graphics.Canvas) { if (!picture(c)) super.draw(c) }
    override fun dispatchDraw(c: android.graphics.Canvas) { if (!picture(c)) super.dispatchDraw(c) }

    private val cfg = ViewConfiguration.get(context)
    private var tracker: VelocityTracker? = null
    private var tracking = false
    private var downX = 0f
    private var downY = 0f

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            owned = !onMessage(e) && claim?.invoke(e) == true // a touch on a message is the message's (task 024 F2)
            if (owned) { tracking = false; return true }
        }
        return if (owned) true else track(e)
    }

    private fun onMessage(e: MotionEvent) = messageAt(e.x, e.y)

    /** Whether a message is shown at ([x], [y]). */
    fun messageAt(x: Float, y: Float): Boolean = (0 until childCount).any { i ->
        val v = getChildAt(i)
        v is MessageSurface && v.visibility == VISIBLE &&
            x >= v.left + v.translationX && x < v.right + v.translationX && y >= v.top + v.translationY && y < v.bottom + v.translationY
    }

    /** Ends the current gesture for swipe purposes (a long press already acted on it, spec 03 §6). */
    fun cancelGesture() { tracking = false; swipe?.forget() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (owned) { claimed?.invoke(e); return true }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { track(e); return enabled() }
        track(e)
        return true
    }

    private fun track(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracker?.recycle()
                tracker = VelocityTracker.obtain().also { it.addMovement(e) }
                downX = e.x; downY = e.y
                tracking = mayBegin(e)
            }
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(e)
                if (!tracking) return false
                val dy = e.y - downY
                val dx = e.x - downX
                if (abs(dy) < cfg.scaledTouchSlop * 2 || abs(dy) < abs(dx) * 1.2f) return false
                val dir = if (dy > 0) 1 else -1
                tracker?.computeCurrentVelocity(1000)
                val vy = (tracker?.yVelocity ?: 0f) * dir
                val far = abs(dy) > height / 8f
                val fling = vy > cfg.scaledMinimumFlingVelocity
                if ((far || fling) && allowed(dir, downX)) {
                    tracking = false
                    onSwipe(dir, downX)
                    return true // children get a cancel; the gesture is ours
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // A busy main thread can hand over DOWN and UP with no MOVE between: the travel decides (round 8).
                if (tracking && e.actionMasked == MotionEvent.ACTION_UP) {
                    val dy = e.y - downY; val dx = e.x - downX
                    val dir = if (dy > 0) 1 else -1
                    if (abs(dy) > height / 8f && abs(dy) >= abs(dx) * 1.2f && allowed(dir, downX)) {
                        tracking = false; tracker?.recycle(); tracker = null
                        onSwipe(dir, downX)
                        return true
                    }
                }
                tracking = false
                tracker?.recycle(); tracker = null
            }
        }
        return false
    }
}
