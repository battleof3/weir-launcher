package dev.cleanroom.launcher.ui

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.agenda.AgendaEvent
import dev.cleanroom.launcher.data.ClockLayout
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.theme.ClockAlign
import dev.cleanroom.launcher.weather.ArrowPlace
import dev.cleanroom.launcher.weather.RefreshArrow
import dev.cleanroom.launcher.weather.WeatherBadge
import dev.cleanroom.launcher.weather.WeatherCondition
import dev.cleanroom.launcher.weather.WeatherDisplay

/**
 * Task 029 T1, debug builds only: goes through the clock's layouts at the size step in use and looks at the views on Home. For each case: where the arrow
 * stands is the same with a long and a short temperature, with and without the next alarm and the agenda's lines; it touches nothing drawn; both targets
 * are at least 48 dp each way, don't overlap and leave the others alone; or it isn't there, and no corner has the room every time.
 * Answers under "WeirTouch": a line for each case, then the counts.
 */
internal class ArrowCheck(private val app: LauncherApp, private val only: String?, private val part: String? = null) {
    private class Case(val s: Settings, val what: String)
    private val d = app.resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())
    private var wrong = 0; private var with = 0; private var without = 0
    private val layouts = only?.split(',')

    fun run() {
        val before = app.settings.current()
        val all = ArrayList<Case>()
        for (l in ClockLayout.entries) if (layouts == null || l.id in layouts) for (block in listOf(false, true)) for (agenda in listOf(false, true)) for (a in ClockAlign.entries) for (z in listOf(60, 100, 140)) {
            if (l == ClockLayout.GLANCE && a != ClockAlign.OWN) continue
            all += Case(before.copy(clockLayout = l, favoritesInBlock = block, topHeightDp = -1, topContent = if (agenda) TopContent.CLOCK_AGENDA else TopContent.CLOCK, clockLook = before.clockLook.copy(size = z, align = a)),
                "${l.id} ${if (block) "block" else "low"}${if (agenda) " agenda" else ""} ${a.id} $z")
        }
        if (part != null) all.removeAll { !it.what.contains(part) }
        next(all, 0) { app.settings.update { before }; Log.i("WeirTouch", "arrow: ${all.size} cases, with $with, without $without, wrong $wrong") }
    }

    private fun next(all: List<Case>, i: Int, done: () -> Unit) {
        val c = all.getOrNull(i) ?: return done()
        app.saveTopHeight("") // what Home keeps while it is in view would come from the case before
        app.settings.update { c.s }
        still(4, 6) {
            val root = ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.rootView
            val area = root?.let { find(it, TopArea::class.java) }
            if (area == null) { Log.i("WeirTouch", "Home is not there"); return@still done() }
            val spots = ArrayList<ArrowPlace.Spot?>(); val could = ArrayList<Set<ArrowPlace.Spot>>(); val bad = ArrayList<String>()
            val states = ArrayList<Triple<Double, Boolean, Boolean>>()
            for (t in listOf(-23.0, 5.0)) for (alarm in listOf(true, false)) for (lines in if (c.s.topContent == TopContent.CLOCK_AGENDA) listOf(true, false) else listOf(false)) states += Triple(t, alarm, lines)
            fun state(k: Int) {
                val s = states.getOrNull(k)
                if (s == null) { say(c, spots, could, bad); return next(all, i + 1, done) }
                app.saveTopHeight("")
                area.pretendNow(WeatherDisplay("\u2066${if (s.first < 0) "-23" else "5"}°\u2069", WeatherCondition.RAIN, true, false, "weather", "High 23° · Low -23°"), s.second,
                    if (s.third) List(3) { n -> AgendaEvent(-1L - n, System.currentTimeMillis() + 3_600_000L * (n + 1), System.currentTimeMillis() + 3_600_000L * (n + 2), false, "M".repeat(60), 0, 0) } else emptyList())
                still(2, 2) { look(root, area, s, spots, could, bad); state(k + 1) }
            }
            state(0)
        }
    }

    /** Runs [then] once the clock, the weather and the arrow stand still and have faded in ([times] looks alike, at least [least] looks), or after 3 s. */
    private fun still(times: Int, least: Int, then: () -> Unit) {
        var last = ""; var same = 0; var n = 0
        fun area() = ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.rootView?.let { find(it, TopArea::class.java) }
        fun where(): String {
            val root = ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.rootView ?: return "none"
            return listOf(TopArea::class.java, WeatherBadge::class.java, RefreshArrow::class.java).joinToString { c -> find(root, c)?.let { "${it.visibility} ${it.alpha} ${TouchRoom.of(it, root)}" } ?: "-" }
        }
        fun poll() {
            val now = where(); if (now == last) same++ else same = 0
            last = now
            if (same >= times && n >= least && area()?.alpha == 1f || n >= 100) then() else { n++; main.postDelayed({ poll() }, 30) }
        }
        poll()
    }

    private fun say(c: Case, spots: List<ArrowPlace.Spot?>, could: List<Set<ArrowPlace.Spot>>, bad: MutableList<String>) {
        if (spots.distinct().size > 1) bad += "moves: ${spots.distinct()}"
        if (spots.all { it == null }) { without++; could.reduce { a, b -> a intersect b }.let { if (it.isNotEmpty()) bad += "not shown, but there is room at $it" } } else with++
        // What answer 025 changed: the first corner with room in the order before it.
        val room = could.reduce { a, b -> a intersect b }
        val before = listOf("UPPER_END", "UPPER_END_OUT", "LOWER_END", "LOWER_END_OUT", "UPPER_START", "UPPER_START_OUT", "LOWER_START", "LOWER_START_OUT").firstOrNull { n -> room.any { it.name == n } } ?: "none"
        spots.firstOrNull()?.let { s -> if (room.minByOrNull { it.ordinal } != s) bad += "the first corner with room is ${room.minByOrNull { it.ordinal }}" }
        if (bad.isNotEmpty()) wrong++
        val line = "${if (bad.isEmpty()) "ok" else "WRONG"} ${c.what}: ${spots.firstOrNull() ?: "none"} was $before${bad.distinct().take(4).joinToString("; ", " ").trimEnd()}"
        Log.i("WeirTouch", line)
    }

    private fun look(root: View, area: TopArea, s: Any, spots: MutableList<ArrowPlace.Spot?>, could: MutableList<Set<ArrowPlace.Spot>>, bad: MutableList<String>) {
        val arrow = find(root, RefreshArrow::class.java)!!
        val target = arrow.beside!!
        val badge = find(area, WeatherBadge::class.java)
        if (badge == null || !badge.isShown) { bad += "$s: no weather"; spots += null; could += emptySet<ArrowPlace.Spot>(); return }
        val views = ArrayList<View>()
        fun walk(v: View) { if (v.visibility != View.VISIBLE || v.width == 0 || v.height == 0 || v === badge) return; views += v; if (v is ViewGroup) for (n in 0 until v.childCount) walk(v.getChildAt(n)) }
        walk(root)
        val outside = views.filter { it is AppRowView || it is ScrubberView && !it.warmTwin }.flatMap { v ->
            val now = app.settings.current()
            if (v is ScrubberView) listOf(true, false).filter { it == now.stripLeft || now.stripBothEdges }.map { left -> v.touchRect(left).let { r -> TouchRoom.of(v, root, Box(r.left, r.top, r.right, r.bottom))!! } } else listOf(TouchRoom.of(v, root)!!) }
        // Where the system bars are, or would be, a touch is the system's.
        val bars = androidx.core.view.ViewCompat.getRootWindowInsets(root)!!.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
        val scene = area.arrowScene(root, outside, Box(bars.left, bars.top, root.width - bars.right, root.height - bars.bottom))
        if (part != null && scene != null) told("seen", scene)
        val size = RefreshArrow.size(area.symbolPx(root), d); val gap = Math.round(4 * d); val least = Math.ceil(48.0 * d).toInt()
        could += if (scene == null) emptySet() else ArrowPlace.Spot.entries.filter { ArrowPlace.fit(scene, it, size, gap, least) != null }.toSet()
        if (arrow.visibility != View.VISIBLE) { spots += null; return }
        val a = TouchRoom.of(arrow, root, arrow.drawn)!!; val t = TouchRoom.of(arrow, root)!!; val w = TouchRoom.of(target, root)!!
        val seen = TouchRoom.of(badge, root, badge.seen)!!
        val rtl = area.layoutDirection == View.LAYOUT_DIRECTION_RTL
        spots += ArrowPlace.Spot.entries.firstOrNull { p -> ArrowPlace.arrow(seen, p, size, gap, rtl).let { Math.abs(it.l - a.l) <= 1 && Math.abs(it.t - a.t) <= 1 } }.also { if (it == null) bad += "$s: at none of the corners $a of $seen" }
        if (t.w < least || t.h < least) bad += "$s: arrow's target ${t.w / d} x ${t.h / d}"
        if (w.w < least || w.h < least) bad += "$s: weather's target ${w.w / d} x ${w.h / d}"
        if (t.meets(w)) bad += "$s: targets overlap"
        fun less(b: Box) = Box(b.l + 1, b.t + 1, b.r - 1, b.b - 1)
        for (v in views) {
            if (v === arrow || v === target) continue
            val text = v is android.widget.TextView && !v.text.isNullOrEmpty() && v.background == null
            val leaf = v !is ViewGroup && v !is HomeScrim && v !is android.widget.TextView && v.isClickable && v !is ScrubberView
            if (text || v is dev.cleanroom.launcher.ui.clock.AnalogFace || v is android.widget.ImageView && v.parent is dev.cleanroom.launcher.ui.clock.Chip || leaf) {
                val b = TouchRoom.of(v, root, if (text) TouchRoom.letters(v as android.widget.TextView) else Box(0, 0, v.width, v.height)) ?: continue
                if (less(b).meets(a)) bad += "$s: the arrow touches ${v.javaClass.simpleName}"
                if (v.isClickable && less(b).meets(t)) bad += "$s: the arrow's target is over ${v.javaClass.simpleName}"
            }
        }
        if (outside.any { less(it).meets(t) }) bad += "$s: the arrow's target is over a row or the strip"
    }

    /** For one [part] only: what is around the weather, px. */
    private fun told(what: String, s: ArrowPlace.Scene) { val line = "$what ${s.seen} item ${s.item} near ${s.neighbors} tight ${s.tight} drawn ${s.drawn} room ${s.room}"; Log.i("WeirTouch", line) }

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> find(v: View, c: Class<T>): T? = if (c.isInstance(v)) v as T else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), c) } }
}
