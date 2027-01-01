package dev.cleanroom.launcher.ui

import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import dev.cleanroom.launcher.net.DebugKnobs
import kotlin.math.max

/**
 * Task 021 C: how much of [root]'s lower end the navigation bar and the keyboard take, also while the keyboard moves. Three things tell
 * it: the bar, the keyboard's reported height, and the window's visible area, which ends above a suggestions bar that a keyboard shows
 * in a strip of its own (the height doesn't count it).
 */
class KeyboardEdge(private val root: View, private val changed: () -> Unit) {
    /** px from the root's lower edge. */
    var edge = 0
        private set
    /** Whether anything of a keyboard is above the navigation bar. */
    val up get() = edge > bar
    /** Search is open: only then the visible area is watched. */
    var watching = false
        set(v) { if (field != v) { field = v; settle() } }

    private var bar = 0
    private var ime = 0
    private var strip = 0
    private var moving = false
    private val visible = Rect()
    private val at = IntArray(2)

    init {
        // On Android 11 and later this asks nobody outside the process; before, it does, so only after a layout.
        // Only while the root is in a window: the Home behind the settings (025 F) shares theirs, which outlives it.
        val draw = ViewTreeObserver.OnPreDrawListener { !(watching && !moving && settle()) }
        val layout = ViewTreeObserver.OnGlobalLayoutListener { if (watching) settle() }
        val comes = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { if (Build.VERSION.SDK_INT >= 30) v.viewTreeObserver.addOnPreDrawListener(draw) else v.viewTreeObserver.addOnGlobalLayoutListener(layout) }
            override fun onViewDetachedFromWindow(v: View) { v.viewTreeObserver.removeOnPreDrawListener(draw); v.viewTreeObserver.removeOnGlobalLayoutListener(layout) }
        }
        root.addOnAttachStateChangeListener(comes); if (root.isAttachedToWindow) comes.onViewAttachedToWindow(root)
        if (Build.VERSION.SDK_INT >= 30) ViewCompat.setWindowInsetsAnimationCallback(root, object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {
            private fun mine(a: WindowInsetsAnimationCompat) = a.typeMask and WindowInsetsCompat.Type.ime() != 0
            override fun onPrepare(animation: WindowInsetsAnimationCompat) { if (mine(animation) && !DebugKnobs.oldKeyboardPath()) moving = true }
            override fun onStart(animation: WindowInsetsAnimationCompat, bounds: WindowInsetsAnimationCompat.BoundsCompat): WindowInsetsAnimationCompat.BoundsCompat {
                // Opening, the visible area already has its last place, the strip with it. Closing, it no longer has the strip: that one still counts.
                if (moving && mine(animation)) strip = max(strip, above())
                return bounds
            }
            override fun onProgress(insets: WindowInsetsCompat, running: MutableList<WindowInsetsAnimationCompat>): WindowInsetsCompat {
                if (moving && running.any(::mine)) set(KeyboardRoom.moving(bar, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom, strip))
                return insets
            }
            override fun onEnd(animation: WindowInsetsAnimationCompat) { if (moving && mine(animation)) { moving = false; settle() } }
        })
    }

    /** New insets: they already hold the places at the end of a movement that is about to begin. */
    fun insets(bar: Int, ime: Int) { this.bar = bar; this.ime = ime; if (!moving) settle() }

    /** The lower end of the root that the visible area leaves out. */
    private fun hidden(): Int {
        if (!watching || root.height == 0) return 0
        root.getWindowVisibleDisplayFrame(visible); root.getLocationOnScreen(at)
        return if (visible.isEmpty) 0 else (at[1] + root.height - visible.bottom).coerceIn(0, root.height)
    }
    private fun above() = KeyboardRoom.strip(bar, ime, hidden())

    private fun settle(): Boolean { strip = above(); return set(KeyboardRoom.settled(bar, ime, strip)) }
    private fun set(e: Int): Boolean { if (e == edge) return false; edge = e; changed(); return true }
}

/** The sums of [KeyboardEdge], px from the window's lower edge. */
object KeyboardRoom {
    /** The height of a suggestions bar above the keys, or alone above the navigation bar. */
    fun strip(bar: Int, ime: Int, hidden: Int): Int = (hidden - max(bar, ime)).coerceAtLeast(0)
    fun settled(bar: Int, ime: Int, strip: Int): Int = max(bar, ime) + strip
    /** The bar keeps its place on the keys. */
    fun moving(bar: Int, imeNow: Int, strip: Int): Int = max(bar, imeNow + strip)
}
