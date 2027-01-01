package dev.cleanroom.launcher.lock

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Choreographer
import android.view.Display
import android.view.View
import android.view.ViewGroup
import android.view.Window
import dev.cleanroom.launcher.DebugAids
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Task 032 B and C: plays one closing over [window], whose own content is [content], then asks for the lock: once, right after the first black
 * frame, or from a thread of its own when that doesn't come in time. Made for one lock and gone after it. Main thread, except [ask].
 */
class LockPlayer(private val window: Window, private val content: View, private val style: LockStyle, private val length: Long, private val x: Float, private val y: Float) {
    private val c: Context = window.context
    private val main = Handler(Looper.getMainLooper())
    private val decor = window.decorView as ViewGroup
    private var curtain: LockCurtain? = null
    private var start = 0L
    private var first = true
    private var frames = 0
    /** It is on the screen, from its start until everything is whole again. */
    val playing get() = curtain != null

    /** The bars' icons go with the picture: once, when black has come to them. */
    var onDark: () -> Unit = {}
    /** Everything is whole again. */
    var onWhole: () -> Unit = {}

    private val tick = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            val v = curtain ?: return
            val t = ((SystemClock.uptimeMillis() - start).toFloat() / length).coerceIn(0f, 1f)
            if (first) { first = false; DebugAids.log(TAG) { "first frame after ${SystemClock.uptimeMillis() - start} ms" }; if (DebugAids.lockBlock > 0) main.post { Thread.sleep(DebugAids.lockBlock) } }
            frames++
            if (t >= 1f) { onceShown(); if (displays != null) window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER) }
            v.t = t
            if (t >= DARK_AT || length * (1 - t) < DARK_MS) { onDark(); onDark = {} }
            if (t < 1f) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** The black frame that is about to be drawn: [black] once it is on its way to the screen. */
    private fun onceShown() {
        val go = black ?: return
        black = null
        if (Build.VERSION.SDK_INT >= 29 && decor.isHardwareAccelerated) decor.viewTreeObserver.registerFrameCommitCallback { main.postAtFrontOfQueue(go) }
        else Choreographer.getInstance().postFrameCallback { main.post(go) }
    }
    private var black: (() -> Unit)? = null

    private fun raise(black: () -> Unit) {
        this.black = black
        start = SystemClock.uptimeMillis()
        val v = LockCurtain(c, content, style, x, y)
        curtain = v
        DebugAids.locking(this)
        DebugAids.log(TAG) { "style $style" }
        decor.addView(v, ViewGroup.LayoutParams(-1, -1))
        v.measure(View.MeasureSpec.makeMeasureSpec(decor.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(decor.height, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, decor.width, decor.height)
        Choreographer.getInstance().postFrameCallback(tick)
    }

    /** Takes the black away; everything is as it was. */
    fun whole() {
        val v = curtain ?: return
        curtain = null
        Choreographer.getInstance().removeFrameCallback(tick)
        black = null
        v.letGo(); decor.removeView(v)
        if (displays != null) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        main.removeCallbacksAndMessages(null)
        guard?.let { g -> Handler(g.looper).post { LockAnimation.done(app); g.quit() } }; guard = null
        displays?.let { it.unregisterDisplayListener(display); try { c.unregisterReceiver(screenOn) } catch (e: Exception) { } }
        displays = null
        onWhole()
        DebugAids.log(TAG) { "whole after ${SystemClock.uptimeMillis() - start} ms, $frames frames" }
    }

    // ------------------------------------------------------------------ a real lock

    private val asked = AtomicBoolean()
    private var request: () -> Boolean = { true }
    private var failed: () -> Unit = {}
    private var guard: HandlerThread? = null
    private var displays: DisplayManager? = null
    private val power by lazy { c.getSystemService(PowerManager::class.java) }
    /** The screen went off, or something came over Home, after the request: it worked. */
    private var went = false

    private val display = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) {
            if (id != Display.DEFAULT_DISPLAY) return
            if (!power.isInteractive) { went = true; now() }
            // Dark for the eye too, not only on its way there: nothing of Home flashes up before (B, T9).
            val s = displays?.getDisplay(id)?.state
            if (s != null && s != Display.STATE_ON && s != Display.STATE_UNKNOWN) whole()
        }
    }

    private val app = c.applicationContext
    private val screenOn = object : android.content.BroadcastReceiver() { override fun onReceive(x: Context, i: android.content.Intent) = returned() }

    /** Plays and locks. [request]: asks for the lock, from any thread, and says whether that was accepted; [failed]: it didn't work, Home is whole again. */
    fun lock(request: () -> Boolean, failed: () -> Unit) {
        this.request = request; this.failed = failed
        displays = c.getSystemService(DisplayManager::class.java).also { it.registerDisplayListener(display, main) }
        androidx.core.content.ContextCompat.registerReceiver(c, screenOn, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        raise(black = ::now)
        // B4: whatever happens on the main thread.
        guard = HandlerThread("lock-guard").also {
            it.start()
            val h = Handler(it.looper)
            h.postAtTime({ ask("the guard") }, start + length + LockMath.LATE - SLACK)
            h.post { LockAnimation.begun(app) }
        }
    }

    /** Something came over Home, or the screen goes off by itself: the lock is asked for at once (C). */
    fun interrupted() {
        if (!playing || still) return
        val before = asked.get()
        went = true
        now()
        if (!before && power.isInteractive) whole() // else the screen is on its way off: black until it is
    }
    /** Home has left the screen. */
    fun left() { if (!playing) return; went = true; now(); if (power.isInteractive) whole() }
    /** Home is in front again, or the screen is on again. */
    fun returned() { if (playing && went && power.isInteractive) whole() }

    private fun now() { ask("the picture") }

    private fun ask(by: String) {
        if (!asked.compareAndSet(false, true)) return
        val at = SystemClock.uptimeMillis()
        val ok = try { request() } catch (e: Exception) { false }
        DebugAids.log(TAG) { "asked by $by after ${at - start} ms, length $length, accepted $ok" }
        main.post { if (!ok) fail() else main.postDelayed(::look, WAIT_MS) }
    }

    /** B5: a second after the request. */
    private fun look() { if (playing && !went && power.isInteractive) fail() else if (playing && power.isInteractive) whole() }
    private fun fail() { whole(); failed() }

    // ------------------------------------------------------------------ the preview in settings (D3)

    /** Plays without locking anything; [done] after [BLACK_MS] of black. */
    fun show(done: () -> Unit) {
        asked.set(true)
        raise(black = { main.postDelayed({ whole(); done() }, BLACK_MS) })
    }

    /** Debug builds: stands still at [t]. */
    fun still(t: Float) { asked.set(true); still = true; raise {}; Choreographer.getInstance().removeFrameCallback(tick); curtain?.t = t; if (t >= DARK_AT) onDark() }
    private var still = false

    companion object {
        const val TAG = "WeirLock"
        /** C: the bars' icons as dark as the ground. They aren't hidden: that would move Home, and could bring up the system's hint about full screen. */
        fun darkBars(w: Window) = androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).run { isAppearanceLightStatusBars = true; isAppearanceLightNavigationBars = true }
        private const val WAIT_MS = 1000L
        private const val BLACK_MS = 400L
        /** The thread's own way to the request. */
        private const val SLACK = 20L
        /** The bars' icons turn dark from here on, or when this much time is left: the system fades them. */
        private const val DARK_AT = 0.3f
        private const val DARK_MS = 160
    }
}
