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
 * Task 024 B3: the row "Double tap to lock" with its three switches; in Simple one switch for all three (task 025 B4). A switch is on when it was chosen and the access of 05 §2a is there; so
 * it comes on by itself with the access, and comes back with it.
 */
object LockTaps {
    private enum class Place(val id: String, val title: Int, val note: Int, val get: (Settings) -> Boolean, val with: (Settings, Boolean) -> Settings) {
        EMPTY("lock_empty", R.string.lock_tap_empty, R.string.lock_tap_empty_note, { it.tapEmpty }, { s, on -> s.copy(tapEmpty = on) }),
        STRIP("lock_strip", R.string.lock_tap_strip, R.string.lock_tap_strip_note, { it.tapStrip }, { s, on -> s.copy(tapStrip = on) }),
        EDGE("lock_edge", R.string.lock_tap_edge, R.string.lock_tap_edge_note, { it.tapEdge }, { s, on -> s.copy(tapEdge = on) }),
    }

    fun build(b: SectionBuilder, ctx: SettingsContext) = with(b) {
        val a = ctx.activity
        val s = ctx.settings
        val on = Place.entries.filter { it.get(s) }
        val access = LockService.enabled(a)
        val lost = LockService.supported && on.isNotEmpty() && !access
        val reader = a.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled
        val note = ctx.str(if (reader) R.string.lock_tap_reader else if (lost) R.string.lock_tap_no_access else R.string.lock_tap_note)
        val words = listOf("screen", "gesture", "sleep")
        val needs = if (LockService.supported) null else ctx.str(R.string.lock_tap_unsupported)
        val names = on.joinToString(", ") { ctx.str(it.title) }
        rows(needs, attention = lost, parts = Place.entries.map { RowPart(it.id, ctx.str(it.title), ctx.str(if (it.get(s) && access) R.string.setting_on else R.string.setting_off), listOf(ctx.str(it.note)), needs = needs) }) {
            if (ctx.full("lock_taps")) {
                panel("lock_taps", ctx.str(R.string.lock_tap), if (needs != null) null else if (on.isEmpty() || !access) ctx.str(R.string.setting_off) else names, note, keywords = words) { p -> Body(ctx, p) }
                return@rows
            }
            // Where the top edge can't be reached, the switch stands for the other two and the row says so.
            val edge = edgeReached(a)
            val possible = Place.entries.filter { it != Place.EDGE || edge }
            val set = possible.count { it.get(s) }
            if (set == 0 || set == possible.size) {
                val all = if (edge) note else "$note ${ctx.str(R.string.lock_tap_two)}"
                toggle("lock_taps", ctx.str(R.string.lock_tap), all, set > 0 && access, keywords = words, panel = { p -> Panels.lockAccess(ctx, p) { put(ctx, possible, false); p.close() } }) { want ->
                    put(ctx, possible, want)
                    if (want && !LockService.enabled(ctx.activity)) { ctx.expand("lock_taps"); false } else true
                }
            } else panel("lock_taps", ctx.str(R.string.lock_tap), ctx.str(R.string.custom_value, possible.filter { it.get(s) }.joinToString(", ") { ctx.str(it.title).lowercaseFirst() }), note, keywords = words) { p ->
                p.views.question(null, ctx.str(if (edge) R.string.lock_tap_custom else R.string.lock_tap_custom_two, names),
                    p.views.panelButton(ctx.str(if (edge) R.string.lock_tap_all else R.string.lock_tap_both)) {
                        p.close(); put(ctx, possible, true)
                        if (!LockService.enabled(ctx.activity)) ctx.activity.window.decorView.postDelayed({ ctx.expand("lock_taps") }, 300)
                    },
                    p.views.panelButton(ctx.str(R.string.setting_off)) { p.close(); put(ctx, possible, false) },
                    p.views.panelButton(ctx.str(android.R.string.cancel)) { p.close() })
            }
        }
    }

    private fun put(ctx: SettingsContext, places: List<Place>, on: Boolean) = ctx.store.update { places.fold(it) { s, p -> p.with(s, on) } }

    private fun edgeReached(a: android.app.Activity): Boolean {
        val top = ViewCompat.getRootWindowInsets(a.window.decorView)?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())?.top ?: return true
        return top > 0 && !(Build.VERSION.SDK_INT >= 24 && a.isInMultiWindowMode)
    }

    private class Body(val ctx: SettingsContext, val p: PanelScope) : LinearLayout(ctx.activity) {
        private var asking: Place? = null
        private var access = false

        init { orientation = VERTICAL; p.changed = { if (LockService.enabled(ctx.activity) != access) { asking = null; fill() } }; fill() }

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
                val item = SettingItem.Toggle(place.id, ctx.str(place.title), ctx.str(note), chosen && access && reached, reached) { want ->
                    ctx.store.update { place.with(it, want) }
                    asking = place.takeIf { want && !access }
                    post { fill(); getChildAt(place.ordinal)?.let { if (!it.isInTouchMode) it.requestFocus() } }
                    !want || access
                }
                addView(p.views.itemRow(item, { item }, { false }) {})
            }
            asking?.let { place ->
                val q = Panels.lockAccess(ctx, p) { ctx.store.update { place.with(it, false) }; asking = null; fill() }
                addView(q)
                q.postDelayed({ if (q.isAttachedToWindow) q.requestRectangleOnScreen(android.graphics.Rect(0, 0, q.width, q.height)) }, 60) // its buttons too, once it is laid out
            }
        }
    }
}

/** A name of a value inside a sentence ("Custom: empty space"). */
internal fun String.lowercaseFirst() = replaceFirstChar { it.lowercase() }
