package dev.cleanroom.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration

/**
 * Task 013 C, debug builds only: a touch on the letter strip that stays where it is put (docs/BUILDING.md). The events go
 * through the window's root view, as a finger's do, so the strip's own touch handling runs.
 *
 *   adb shell am broadcast -n dev.cleanroom.launcher/.ui.StripDebugReceiver --es op down --es side right --ef d 120 --es letter M
 *   ... --es op move --ef d 40 [--es letter P | --ef y 600]      # what is left out stays
 *   ... --es op up      (or cancel, or state: only logs)
 *   ... --es op shares --es draws fixed     # the letters' own shares of the tilt are the previews'; random: drawn again (026 T9b)
 *
 * side: right or left; d: dp from the letters' center line toward the screen's center (negative: toward the edge);
 * letter: a strip item (a letter, #, or first/last); y: dp from the top of the screen. Numbers go to `logcat -s WeirStrip`.
 */
class StripDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val op = intent.getStringExtra("op") ?: return
        if (op == "shares") {
            ScrubberView.fixedShares = intent.getStringExtra("draws") == "fixed"
            Log.i(TAG, "shares ${if (ScrubberView.fixedShares) "fixed" else "random"}")
            return
        }
        // The picker's strip lies over Home's; take it when it is on screen.
        val shown = ScrubberView.live.filter { !it.warmTwin && it.isShown && it.width > 0 }
        if (held?.view?.isAttachedToWindow == false) held = null
        val strip = held?.view ?: shown.firstOrNull { it.indicatorBesideStrip } ?: shown.firstOrNull()
        if (strip == null) { Log.i(TAG, "no strip on screen"); return }
        when (op) {
            "down", "move" -> {
                if (op == "down") finish(MotionEvent.ACTION_CANCEL)
                val t = held ?: Touch(strip, SystemClock.uptimeMillis())
                if (intent.hasExtra("side")) t.left = intent.getStringExtra("side") == "left"
                if (intent.hasExtra("d")) t.d = intent.getFloatExtra("d", 0f) * strip.resources.displayMetrics.density
                val point = strip.debugPoint(t.left, t.d, index(strip, intent.getStringExtra("letter")) ?: t.item)
                index(strip, intent.getStringExtra("letter"))?.let { t.item = it; t.y = point.y }
                if (intent.hasExtra("y")) {
                    val at = IntArray(2).also { strip.getLocationOnScreen(it) }
                    t.y = intent.getFloatExtra("y", 0f) * strip.resources.displayMetrics.density - at[1]
                }
                if (t.y < 0f) t.y = point.y
                val x = point.x.coerceIn(1f, strip.width - 1f)
                if (held == null) {
                    held = t
                    // Down on the line, where every touch area is. On the second edge a small vertical move comes first: a
                    // sideways one would hand the touch to the rows (see ScrubberView.forward).
                    val line = strip.debugPoint(t.left, 0f, t.item).x
                    val slop = ViewConfiguration.get(context).scaledTouchSlop + 2f
                    t.send(MotionEvent.ACTION_DOWN, line, t.y - slop)
                    t.send(MotionEvent.ACTION_MOVE, line, t.y)
                }
                t.x = x
                t.send(MotionEvent.ACTION_MOVE, x, t.y)
            }
            "up" -> finish(MotionEvent.ACTION_UP)
            "cancel" -> finish(MotionEvent.ACTION_CANCEL)
        }
        // After the animations of the touch have had time to run.
        strip.postDelayed({ Log.i(TAG, "$op ${strip.debugState()}") }, 400)
    }

    private fun index(v: ScrubberView, name: String?): Int? {
        if (name == null) return null
        val i = when (name) {
            "first" -> 0
            "last" -> v.items.size - 1
            else -> v.items.indexOfFirst { it is dev.cleanroom.launcher.list.StripItem.Letter && it.letter == name }
        }
        return i.takeIf { it >= 0 }
    }

    private fun finish(action: Int) {
        val t = held ?: return
        t.send(action, t.x, t.y)
        held = null
    }

    private class Touch(val view: ScrubberView, val downTime: Long) {
        var left = false
        var d = 0f
        var item = view.items.size / 2
        var x = 0f
        var y = -1f

        /** [atX], [atY] in the strip's coordinates. */
        fun send(action: Int, atX: Float, atY: Float) {
            val root = view.rootView
            val at = IntArray(2).also { view.getLocationInWindow(it) }
            val e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, atX + at[0], atY + at[1], 0)
            e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            root.dispatchTouchEvent(e)
            e.recycle()
        }
    }

    private companion object {
        const val TAG = "WeirStrip"
        var held: Touch? = null
    }
}
