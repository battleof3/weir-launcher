package dev.cleanroom.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * Tasks 017 E and 018 I, debug builds only: a finger anywhere on Home or in the app list that can be held, moved and lifted. The
 * events go through the window's root view, as a finger's do. One broadcast each (tools/touch.sh sends them):
 *
 *   --es op down --es at 200,600                    puts the finger down (dp from the screen's top left)
 *   --es op move --es path "210,600 210,300 90,300" --ef speed 400     moves it along the points, dp a second (default: 800), and holds it
 *   --es op move --es by 0,-192 [--ef speed 400]    the same, by a distance
 *   --es op up   --es op cancel   --es op state
 *
 *   --es op quick --es fails error|silent|no        the way to the quick settings fails from now on, or works; what was remembered about it is forgotten (024 B2)
 *
 * One event a frame, with the time of the frame. "WeirTouch" in logcat tells when a movement has ended.
 */
class TouchDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val d = context.resources.displayMetrics.density
        fun points(s: String) = s.trim().split(' ').filter { it.isNotEmpty() }.map { p -> p.split(',').let { floatArrayOf(it[0].toFloat() * d, it[1].toFloat() * d) } }
        when (intent.getStringExtra("op")) {
            "down" -> {
                finger?.end(MotionEvent.ACTION_CANCEL)
                val root = ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.rootView ?: run { Log.i(TAG, "Home is not there"); return }
                val p = points(intent.getStringExtra("at") ?: return)[0]
                finger = Finger(root, p[0], p[1]).also { it.send(MotionEvent.ACTION_DOWN) }
                Log.i(TAG, "down ${finger?.at(d)}")
            }
            "move" -> {
                val f = finger ?: return
                val path = intent.getStringExtra("path")?.let { points(it) } ?: points(intent.getStringExtra("by") ?: return).map { floatArrayOf(f.x + it[0], f.y + it[1]) }
                f.go(path, intent.getFloatExtra("speed", 800f) * d) { Log.i(TAG, "moved ${f.at(d)}") }
            }
            "up" -> { finger?.end(MotionEvent.ACTION_UP); finger = null; Log.i(TAG, "up") }
            "cancel" -> { finger?.end(MotionEvent.ACTION_CANCEL); finger = null; Log.i(TAG, "canceled") }
            "quick" -> {
                dev.cleanroom.launcher.DebugAids.quickRouteFails = intent.getStringExtra("fails")?.takeIf { it != "no" }
                QuickRoute.of(context).worked()
                Log.i(TAG, "quick settings: ${dev.cleanroom.launcher.DebugAids.quickRouteFails ?: "as they are"}")
            }
            "state" -> Log.i(TAG, finger?.let { "down ${it.at(d)}" } ?: "no finger")
        }
    }

    private class Finger(val root: View, var x: Float, var y: Float) {
        private val downTime = SystemClock.uptimeMillis()
        private var run = 0
        fun at(d: Float) = "%.1f,%.1f".format(java.util.Locale.US, x / d, y / d)

        fun send(action: Int) {
            val e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
            e.source = InputDevice.SOURCE_TOUCHSCREEN
            root.dispatchTouchEvent(e)
            e.recycle()
        }

        fun end(action: Int) { run++; send(action) }

        fun go(path: List<FloatArray>, speed: Float, done: () -> Unit) {
            val mine = ++run
            var next = 0
            var last = System.nanoTime()
            Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
                override fun doFrame(now: Long) {
                    if (mine != run) return
                    var left = speed * ((now - last) / 1e9f).coerceIn(0f, 0.1f)
                    last = now
                    while (next < path.size && left > 0f) {
                        val dx = path[next][0] - x; val dy = path[next][1] - y; val way = hypot(dx, dy)
                        if (way <= left) { x = path[next][0]; y = path[next][1]; left -= way; next++ }
                        else { x += dx / way * left; y += dy / way * left; left = 0f }
                    }
                    send(MotionEvent.ACTION_MOVE)
                    if (next < path.size) Choreographer.getInstance().postFrameCallback(this) else done()
                }
            })
        }
    }

    private companion object {
        const val TAG = "WeirTouch"
        var finger: Finger? = null
    }
}
