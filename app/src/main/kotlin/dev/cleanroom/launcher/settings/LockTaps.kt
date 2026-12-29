package dev.cleanroom.launcher.settings

import android.content.Context
import android.os.Build
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.dot.LockService

/**
 * Task 024 B3: the row "Double tap to lock" with its three switches. A switch is on when it was chosen and the access of 05 §2a is there; so
 * it comes on by itself with the access, and comes back with it.
 */
object LockTaps {
    private enum class Place(val title: Int, val note: Int, val get: (Settings) -> Boolean, val with: (Settings, Boolean) -> Settings) {
        EMPTY(R.string.lock_tap_empty, R.string.lock_tap_empty_note, { it.tapEmpty }, { s, on -> s.copy(tapEmpty = on) }),
        STRIP(R.string.lock_tap_strip, R.string.lock_tap_strip_note, { it.tapStrip }, { s, on -> s.copy(tapStrip = on) }),
        EDGE(R.string.lock_tap_edge, R.string.lock_tap_edge_note, { it.tapEdge }, { s, on -> s.copy(tapEdge = on) }),
    }

    fun build(b: SectionBuilder, ctx: SettingsContext) = with(b) {
        val a = ctx.activity
        val on = Place.entries.filter { it.get(ctx.settings) }
        val access = LockService.enabled(a)
        val note = when {
            !LockService.supported -> R.string.lock_tap_unsupported
            a.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled -> R.string.lock_tap_reader
            on.isNotEmpty() && !access -> R.string.lock_tap_no_access
            else -> R.string.lock_tap_note
        }
        val value = if (!LockService.supported) null else if (on.isEmpty() || !access) ctx.str(R.string.setting_off)
            else on.joinToString(", ") { ctx.str(it.title) }
        panel("lock_taps", ctx.str(R.string.lock_tap), value, ctx.str(note), enabled = LockService.supported,
            keywords = listOf("screen", "gesture", "sleep") + Place.entries.map { ctx.str(it.title) }) { p -> Body(ctx, p) }
    }

    private fun edgeReached(a: android.app.Activity): Boolean {
        val top = ViewCompat.getRootWindowInsets(a.window.decorView)?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())?.top ?: return true
        return top > 0 && !(Build.VERSION.SDK_INT >= 24 && a.isInMultiWindowMode)
    }

    private class Body(val ctx: SettingsContext, val p: PanelScope) : LinearLayout(ctx.activity) {
        private var asking: Place? = null
        private var access = false

        init { orientation = VERTICAL; fill() }

        /** Back from the system's screen, or with the service just connected. */
        override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            if (hasWindowFocus && LockService.enabled(ctx.activity) != access) { asking = null; fill() }
        }

        private fun fill() {
            removeAllViews()
            access = LockService.enabled(ctx.activity)
            for (place in Place.entries) {
                val reached = place != Place.EDGE || edgeReached(ctx.activity)
                val chosen = place.get(ctx.store.current())
                val note = if (!reached) R.string.lock_tap_edge_never else if (chosen && !access) R.string.lock_tap_off_no_access else place.note
                val item = SettingItem.Toggle("lock_" + place.name.lowercase(java.util.Locale.ROOT), ctx.str(place.title), ctx.str(note), chosen && access && reached, reached) { want ->
                    ctx.store.update { place.with(it, want) }
                    asking = place.takeIf { want && !access }
                    post { fill(); getChildAt(place.ordinal)?.let { if (!it.isInTouchMode) it.requestFocus() } }
                    !want || access
                }
                addView(p.views.itemRow(item, { item }, { false }, {}))
            }
            asking?.let { place ->
                val q = Panels.lockAccess(ctx, p) { ctx.store.update { place.with(it, false) }; asking = null; fill() }
                addView(q)
                q.postDelayed({ if (q.isAttachedToWindow) q.requestRectangleOnScreen(android.graphics.Rect(0, 0, q.width, q.height)) }, 60) // its buttons too, once it is laid out
            }
        }
    }
}
