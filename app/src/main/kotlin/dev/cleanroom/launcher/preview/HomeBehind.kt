package dev.cleanroom.launcher.preview

import android.app.LocalActivityManager
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import androidx.activity.ComponentActivity

/**
 * Task 025 F4: this launcher's own Home inside the window of [host], as a picture: it takes no touch, no focus and no screen reader, and
 * [PreviewHome] itself starts, counts and asks for nothing. The platform's old way of an activity inside another one serves here because
 * Home is an activity with everything it shows; it still works on every version, and where it should fail the page simply stays opaque.
 */
@Suppress("DEPRECATION")
class HomeBehind(private val host: ComponentActivity) {
    /** Passes the insets on to Home and leaves them whole for the page beside it. */
    val holder = object : FrameLayout(host) {
        override fun dispatchApplyWindowInsets(i: WindowInsets): WindowInsets { super.dispatchApplyWindowInsets(withoutKeyboard(i)); return i }
        /** The keyboard is the page's. Home laid itself out at every step of its way in, and letters typed meanwhile changed places (QA r42 part B, F1). */
        override fun dispatchWindowInsetsAnimationPrepare(a: android.view.WindowInsetsAnimation) {}
        override fun dispatchWindowInsetsAnimationStart(a: android.view.WindowInsetsAnimation, b: android.view.WindowInsetsAnimation.Bounds) = b
        override fun dispatchWindowInsetsAnimationProgress(i: WindowInsets, running: MutableList<android.view.WindowInsetsAnimation>) = i
        override fun dispatchWindowInsetsAnimationEnd(a: android.view.WindowInsetsAnimation) {}
        /** Not even for services that ask for unimportant views: Home's own window root below the page's made a loop in their tree. */
        override fun addChildrenForAccessibility(out: java.util.ArrayList<View>) {}
        override fun dispatchTouchEvent(ev: MotionEvent) = false
        override fun dispatchGenericMotionEvent(ev: MotionEvent) = false
    }.apply {
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        visibility = View.INVISIBLE
    }
    private fun withoutKeyboard(i: WindowInsets): WindowInsets {
        if (android.os.Build.VERSION.SDK_INT < 30) return WindowInsets(i)
        val none = android.graphics.Insets.NONE
        return WindowInsets.Builder(i).setInsets(WindowInsets.Type.ime(), none).setVisible(WindowInsets.Type.ime(), false).build()
    }

    /** Task 025 G4: [v] stands in place of the system's wallpaper, below Home or [alone]; null: as it was. */
    fun under(v: View?, alone: Boolean = false) {
        under?.let { if (it !== v) holder.removeView(it) }
        under = v
        if (v != null && v.parent == null) holder.addView(v, 0, FrameLayout.LayoutParams(-1, -1))
        home?.window?.decorView?.visibility = if (v != null && alone) View.INVISIBLE else View.VISIBLE
    }
    private var under: View? = null
    private var manager: LocalActivityManager? = null
    private var failed = false
    var home: PreviewHome? = null
        private set

    /** Home as the settings have it now; null: this device doesn't let it. */
    fun build(): PreviewHome? {
        home?.let { return it }
        if (failed || host.isFinishing || host.isDestroyed) return null
        val m = LocalActivityManager(host, false)
        try {
            m.dispatchCreate(null)
            m.dispatchResume()
            val w = m.startActivity(ID, Intent(host, PreviewHome::class.java)) ?: throw IllegalStateException("no window")
            holder.addView(w.decorView, FrameLayout.LayoutParams(-1, -1))
            manager = m
            home = m.getActivity(ID) as PreviewHome
            holder.requestApplyInsets()
        } catch (e: Throwable) { // never the reason for settings to stop
            android.util.Log.w("Weir", "No Home behind the settings: ${e.javaClass.simpleName}")
            failed = true; holder.removeAllViews(); home = null; manager = null
            try { m.dispatchDestroy(true) } catch (_: Throwable) { }
        }
        return home
    }

    fun close() {
        val m = manager ?: return
        manager = null; home = null; under = null
        // One by its name: only that empties the record, which the system may hold on to for long, and with it this Home and the page.
        try { m.dispatchPause(true); m.dispatchStop(); m.destroyActivity(ID, true); m.dispatchDestroy(true) } catch (e: Throwable) { android.util.Log.w("Weir", "Home behind the settings: ${e.javaClass.simpleName}") }
        holder.removeAllViews()
    }

    private companion object { const val ID = "home" }
}
