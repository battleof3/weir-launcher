package dev.cleanroom.launcher.theme

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.WindowManager
import java.util.WeakHashMap

/**
 * QA r25 p1 (014 T2): while a dialog's window dims what is behind it, the system draws the navigation bar's icons white, whatever the
 * windows ask for. In a light variant the dim is therefore drawn by the screen below the dialog: the bars' icons stay dark.
 */
internal object DialogScrim {
    private class Shade(val host: View, val color: ColorDrawable, val gone: View.OnAttachStateChangeListener) { var anim: ValueAnimator? = null }
    private val shades = WeakHashMap<Dialog, Shade>()

    /** [d] is shown over [a] (or restyled while it is): [color] with its alpha is laid over the whole screen. */
    fun show(d: Dialog, a: Activity, color: Int) {
        val w = d.window ?: return
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        shades[d]?.let { it.color.color = color; return }
        val host = a.window.decorView
        val shade = Shade(host, ColorDrawable(color), object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) = drop(d)
        })
        shades[d] = shade
        shade.color.setBounds(0, 0, host.width, host.height)
        host.overlay.add(shade.color)
        w.decorView.addOnAttachStateChangeListener(shade.gone)
        fade(shade, 0f, 1f) {}
    }

    fun drop(d: Dialog) {
        val s = shades.remove(d) ?: return
        d.window?.decorView?.removeOnAttachStateChangeListener(s.gone)
        fade(s, 1f, 0f) { s.host.overlay.remove(s.color) }
    }

    /** With system animations off it is there, or gone, at once. */
    private fun fade(s: Shade, from: Float, to: Float, end: () -> Unit) {
        val full = s.color.color ushr 24
        s.anim?.cancel()
        s.anim = ValueAnimator.ofFloat(from, to).apply {
            duration = MS
            addUpdateListener { s.color.alpha = Math.round(255 * (it.animatedValue as Float)); s.host.invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) = end() })
            start()
        }
        if (full == 0) s.color.alpha = 0
    }

    private const val MS = 150L
}
