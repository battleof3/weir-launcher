package dev.cleanroom.launcher.theme

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.Window
import dev.cleanroom.launcher.ui.Motion

/**
 * Task 014 D3: the short cross-fade after the wallpaper changed. The new look is applied at once, below a picture of what was on
 * the screen that dissolves over [MS]. The picture comes from the window's own surface, so a change during a fade goes on from
 * the colors then shown. Nothing is recreated and nothing waits for the fade; with system animations off there is none.
 */
class LookFade(private val window: Window, private val root: View, private val seeThrough: Boolean) {
    private var anim: ValueAnimator? = null
    private var old: Old? = null

    /** The old picture. Over a see-through window it is added to the new look, which is faded in by the same share, so the sum never gets darker or lighter. */
    private class Old(val picture: Bitmap, add: Boolean) : Drawable() {
        private val paint = Paint().apply { if (add) xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
        override fun draw(c: Canvas) { c.drawBitmap(picture, 0f, 0f, paint) }
        override fun setAlpha(a: Int) { paint.alpha = a; invalidateSelf() }
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    fun register() { if (this !in hosts) hosts += this }
    fun unregister() { hosts -= this; end() }

    private fun picture(done: (Bitmap?) -> Unit) {
        val v = window.decorView
        if (!v.isAttachedToWindow || !v.isShown || v.width <= 0 || v.height <= 0 || !Motion.enabled(v.context)) { done(null); return }
        try {
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(window, b, { r -> done(if (r == PixelCopy.SUCCESS) b else null) }, main)
        } catch (_: Exception) { done(null) } // no surface yet
    }

    private fun start(b: Bitmap?) {
        end()
        if (b == null) return
        val d = Old(b, seeThrough).also { it.setBounds(0, 0, b.width, b.height) }
        old = d
        window.decorView.overlay.add(d)
        if (seeThrough) root.alpha = 0f
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = MS
            addUpdateListener { val p = it.animatedValue as Float; d.alpha = Math.round(255 * (1 - p)); if (seeThrough) root.alpha = p }
            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { if (old === d) this@LookFade.end() } }) // ValueAnimator has an end() of its own, which would recurse
            start()
        }
    }

    private fun end() {
        val a = anim; anim = null; a?.cancel()
        old?.let { window.decorView.overlay.remove(it); if (seeThrough) root.alpha = 1f }
        old = null
    }

    companion object {
        const val MS = 250L
        /** Longest wait for the pictures; after it the change applies without a fade. */
        private const val WAIT_MS = 120L
        private val hosts = ArrayList<LookFade>()
        private val main = Handler(Looper.getMainLooper())

        /** Runs [change] with a cross-fade in every screen and sheet now open. */
        fun around(change: Runnable) {
            val open = hosts.toList()
            val pictures = HashMap<LookFade, Bitmap?>()
            var ran = false
            fun run() {
                if (ran) return
                ran = true
                change.run()
                for (h in open) if (h in hosts) h.start(pictures[h])
            }
            if (open.isEmpty()) { run(); return }
            for (h in open) h.picture { b -> pictures[h] = b; if (pictures.size == open.size) run() }
            if (!ran) main.postDelayed({ run() }, WAIT_MS)
        }
    }
}
