package dev.cleanroom.launcher.ui

import android.content.Context
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import android.view.animation.OvershootInterpolator

/**
 * Task 004 D2: shared motion values. Short, fast slides and fades with a slight springiness (a small overshoot that
 * settles). All durations are scaled by the system animation scale by the platform (ValueAnimator and
 * ViewPropertyAnimator both honor it: scale 0 means instant); [enabled] is for code that must also skip its own
 * delays or helper views.
 */
object Motion {
    /** Fades and small in-place changes. */
    const val FAST = 140L
    /** Slides and pops of panels, sheets, menus and the picker. */
    const val ENTER = 220L
    /** Leaving is quicker than arriving. */
    const val EXIT = 150L
    /** Row-level changes (preview swap, favorite added or removed, reorder). */
    const val ROW = 200L

    /** Overshoot about 4 % of the travel: visible as a settle, not a bounce. */
    val spring: Interpolator = OvershootInterpolator(1.1f)
    val decel: Interpolator = DecelerateInterpolator(1.6f)

    /** Whether the user has system animations on (Developer options / "Remove animations"). */
    fun enabled(c: Context): Boolean = (c as? Still)?.still != true &&
        Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

    /** Appears with a fade and a rise from [dy] px below (negative: from above), settling with a little overshoot. */
    fun slideFadeIn(v: View, dy: Float, after: (() -> Unit)? = null) {
        v.animate().cancel()
        if (!enabled(v.context)) { v.alpha = 1f; v.translationY = 0f; after?.invoke(); return }
        v.alpha = 0f; v.translationY = dy
        v.animate().alpha(1f).translationY(0f).setDuration(ENTER).setInterpolator(spring).withEndAction { after?.invoke() }.start()
    }

    /** Leaves with a fade and a short slide by [dy] px; [end] runs when it has gone (at once when animations are off). */
    fun slideFadeOut(v: View, dy: Float, end: () -> Unit) {
        v.animate().cancel()
        if (!enabled(v.context)) { end(); return }
        v.animate().alpha(0f).translationY(dy).setDuration(EXIT).setInterpolator(decel).withEndAction { end() }.start()
    }

    /** Pops up: fade in and scale from [from] about ([px], [py]) with a small overshoot. */
    fun popIn(v: View, px: Float, py: Float, from: Float = 0.88f, after: (() -> Unit)? = null) {
        v.animate().cancel()
        if (!enabled(v.context)) { v.alpha = 1f; v.scaleX = 1f; v.scaleY = 1f; after?.invoke(); return }
        v.pivotX = px; v.pivotY = py
        v.alpha = 0f; v.scaleX = from; v.scaleY = from
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(ENTER).setInterpolator(spring).withEndAction { after?.invoke() }.start()
    }

    /** Reverse of [popIn]. */
    fun popOut(v: View, to: Float = 0.92f, end: () -> Unit) {
        v.animate().cancel()
        if (!enabled(v.context)) { end(); return }
        v.animate().alpha(0f).scaleX(to).scaleY(to).setDuration(EXIT).setInterpolator(decel).withEndAction { end() }.start()
    }
}

/** A screen whose own changes come at once: the picture of Home behind the settings (task 025 F2: the new value is there from the first frame). */
interface Still { val still: Boolean }
