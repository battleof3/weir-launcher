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
 *   --es op quick [--es fails error|silent|no] [--ei late MS] [--ei fallback_late MS] [--ei older HOURS]      the ordinary way to the quick settings fails,
 *                                                   or it or the fallback is asked for late, until the process ends; the stored mark becomes older. What isn't given stays (answer 022)
 *   --es op quick_forget                            what is remembered about that way is forgotten
 *
 *   --es op weather                                 the weather's touch target in every clock layout, size, alignment, placement, with and without the
 *                                                   agenda, at the size step in use (025 M1): "WeirTouch" gets a line for each case that is small or wrong, and the counts
 *
 *   --es op arrow [--es layouts big,glance] [--es case TEXT]        the refresh arrow in every clock layout, size, alignment, placement, with and without the agenda (029 T1),
 *                                                   each with -23° and 5°, with and without the next alarm and the agenda's lines: see ArrowCheck
 *
 *   --es op swipes [--es part decide|curve|fingers|early|back|list]     the swipe that opens search (031 G), in the direction that is set: see SwipeCheck
 *
 *   --es op search                                  where the search field, its rows and the keyboard are, in dp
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
                val aids = dev.cleanroom.launcher.DebugAids
                intent.getStringExtra("fails")?.let { f -> aids.quickRouteFails = f.takeIf { it != "no" } }
                aids.quickLate = intent.getIntExtra("late", aids.quickLate.toInt()).toLong()
                aids.quickFallbackLate = intent.getIntExtra("fallback_late", aids.quickFallbackLate.toInt()).toLong()
                val memory = QuickMemory.of(context)
                intent.getIntExtra("older", 0).let { if (it != 0) memory.age(it) }
                Log.i(TAG, "quick settings: fails ${aids.quickRouteFails ?: "no"}, late ${aids.quickLate}, fallback late ${aids.quickFallbackLate}; $memory")
            }
            "quick_forget" -> { QuickMemory.of(context).forget(); Log.i(TAG, "quick settings: forgotten; ${QuickMemory.of(context)}") }
            "weather" -> WeatherTargets(context.applicationContext as dev.cleanroom.launcher.LauncherApp).run()
            "arrow" -> ArrowCheck(context.applicationContext as dev.cleanroom.launcher.LauncherApp, intent.getStringExtra("layouts"), intent.getStringExtra("case")).run()
            "search" -> searchPlaces(d)
            // 031 A1 and T21: the field's place changed while search is open, and a message during search.
            "place" -> (context.applicationContext as dev.cleanroom.launcher.LauncherApp).settings.update { it.copy(resultsFromBottom = intent.getStringExtra("at") == "bottom") }
            "message" -> ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.let { find(it.rootView, HomeSnack::class.java) }?.show(intent.getStringExtra("text") ?: "A message")
            "swipes" -> SwipeCheck(context.applicationContext as dev.cleanroom.launcher.LauncherApp, intent.getStringExtra("part")).run()
            "state" -> Log.i(TAG, finger?.let { "down ${it.at(d)}" } ?: "no finger")
        }
    }

    private fun <T : View> find(v: View, c: Class<T>): T? = if (c.isInstance(v)) c.cast(v) else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), c) } }

    /** Task 031 A: what is where, for scripts. */
    private fun searchPlaces(d: Float) {
        val root = ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.rootView ?: run { Log.i(TAG, "Home is not there"); return }
        val p = find(root, SearchPanel::class.java) ?: return
        fun at(v: View): String { val a = IntArray(2); v.getLocationInWindow(a); return listOf(a[0], a[1], a[0] + v.width, a[1] + v.height).joinToString(",") { "%.1f".format(java.util.Locale.US, it / d) } }
        val list = p.results; val n = list.adapter?.itemCount ?: 0; val lm = list.layoutManager!!
        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(root)
        val ime = insets?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())?.bottom ?: 0
        val focus = root.findFocus()?.let { f -> if (f === p.field) "field" else list.focusedChild?.let { "row${list.getChildAdapterPosition(it)}" } ?: f.contentDescription ?: f.javaClass.simpleName }
        val line = "search open=${p.visibility == View.VISIBLE} field=${at(p.field)} rows=$n first=${lm.findViewByPosition(0)?.let(::at)} last=${lm.findViewByPosition(n - 1)?.let(::at)} list=${at(list)} pad=${list.paddingTop / d},${list.paddingBottom / d}" +
            " ime=${ime / d} height=${root.height / d} s=${list.stretch.s / d} length=${p.field.text.length} inOrder=${"abcdefghijklmnopqrstuvwxyz".startsWith(p.field.text.toString())} alpha=${p.alpha} shift=${p.results.translationY / d} cursor=${p.field.selectionStart} atStart=${list.atStart} message=${find(root, HomeSnack::class.java)?.takeIf { it.visibility == View.VISIBLE }?.let(::at)} home=${root.let { find(it, TopArea::class.java) }?.let { (it.parent as View).translationY / d }} focus=$focus"
        Log.i(TAG, line)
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

    /** Walks through the cases of 025 T17a and measures the views that are there, whatever placed them. */
    private class WeatherTargets(val app: dev.cleanroom.launcher.LauncherApp) {
        private class Case(val s: dev.cleanroom.launcher.data.Settings, val name: String)
        private val d = app.resources.displayMetrics.density
        private var cases = 0; private var small = 0; private var wrong = 0

        fun run() {
            val before = app.settings.current()
            val all = ArrayList<Case>()
            for (layout in dev.cleanroom.launcher.data.ClockLayout.entries) for (block in listOf(false, true)) for (agenda in listOf(false, true))
                for (align in dev.cleanroom.launcher.theme.ClockAlign.entries) for (size in listOf(60, 100, 140)) {
                    if (layout == dev.cleanroom.launcher.data.ClockLayout.GLANCE && align != dev.cleanroom.launcher.theme.ClockAlign.OWN) continue
                    val top = if (agenda) dev.cleanroom.launcher.data.TopContent.CLOCK_AGENDA else dev.cleanroom.launcher.data.TopContent.CLOCK
                    all += Case(before.copy(clockLayout = layout, favoritesInBlock = block, topHeightDp = -1, topContent = top, clockLook = before.clockLook.copy(size = size, align = align)),
                        "$layout ${if (block) "block" else "low"}${if (agenda) " agenda" else ""} $align $size")
                }
            next(all, 0) { app.settings.update { before }; Log.i(TAG, "weather: $cases cases, $small smaller than 48 dp, $wrong wrong") }
        }

        private fun next(all: List<Case>, i: Int, done: () -> Unit) {
            val c = all.getOrNull(i) ?: return done()
            app.settings.update { c.s }
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ settled(c, 4) { next(all, i + 1, done) } }, 130)
        }

        /** A case that is wrong is measured again a little later: a change of the favorites' place moves the rows for a moment. */
        private fun settled(c: Case, tries: Int, done: () -> Unit) {
            val was = Triple(cases, small, wrong)
            val lines = measure(c)
            if (wrong > was.third && tries > 0) {
                cases = was.first; small = was.second; wrong = was.third
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ settled(c, tries - 1, done) }, 300)
            } else { lines.forEach { Log.i(TAG, it) }; done() }
        }

        private fun agendaLine(v: View) = generateSequence(v.parent) { it.parent }.any { it is dev.cleanroom.launcher.agenda.AgendaTopList }

        private fun measure(c: Case): List<String> {
            val out = ArrayList<String>()
            cases++
            val root = ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.rootView ?: run { wrong++; out += ("WRONG ${c.name}: Home is not there"); return out }
            val spoken = app.weather.display.value?.description
            val views = ArrayList<View>(); fun walk(v: View) { if (v.visibility != View.VISIBLE || v.width == 0 || v.height == 0) return; views += v; if (v is android.view.ViewGroup) for (n in 0 until v.childCount) walk(v.getChildAt(n)) }
            walk(root)
            val target = views.firstOrNull { it.isClickable && it.contentDescription == spoken && it !is android.view.ViewGroup }
            val badge = views.firstOrNull { it is dev.cleanroom.launcher.weather.WeatherBadge }
            if (target == null || badge == null) { wrong++; out += ("WRONG ${c.name}: no target"); return out }
            val t = TouchRoom.of(target, root)!!
            val drawn = TouchRoom.of(badge, root, (badge as dev.cleanroom.launcher.weather.WeatherBadge).drawn)!!
            fun inBadge(v: View) = generateSequence(v as Any?) { (it as? View)?.parent }.any { it === badge }
            // The items themselves, not the columns and lists that hold them.
            val items = views.filter { v -> v !== target && !inBadge(v) && (v is AppRowView || v is android.widget.TextView && !v.text.isNullOrEmpty() || v is dev.cleanroom.launcher.ui.clock.AnalogFace ||
                v is dev.cleanroom.launcher.ui.clock.Chip || v is dev.cleanroom.launcher.ui.clock.FlipClockView) && generateSequence(v.parent) { it.parent }.none { it is AppRowView } }.map { v ->
                // The clock's own texts keep what they draw, rows and agenda lines their whole target (M1).
                v to (if (v is HomeTextView && v.isClickable && !agendaLine(v)) TouchRoom.of(v, root, TouchRoom.letters(v)) else TouchRoom.of(v, root))!!
            }
            // In Glance the line with the day's high and low is the weather too.
            val met = items.filter { (v, b) -> b.copy(l = b.l + 1, t = b.t + 1, r = b.r - 1, b = b.b - 1).meets(t) && !(c.name.startsWith("GLANCE") && v is android.widget.TextView && v.text.contains("°")) }
            val holds = t.l <= drawn.l && t.t <= drawn.t && t.r >= drawn.r && t.b >= drawn.b
            val w = t.w / d; val h = t.h / d
            if (met.isNotEmpty() || !holds) { wrong++; out += ("WRONG ${c.name}: holds=$holds in ${met.map { (v, b) -> ((v as? android.widget.TextView)?.text ?: v.javaClass.simpleName).toString() + b }} target $t") }
            if (w >= 48f && h >= 48f) { out += ("ok ${c.name}: %.1f x %.1f, drawn %.1f x %.1f".format(java.util.Locale.US, w, h, drawn.w / d, drawn.h / d)); return out }
            small++
            val up = items.filter { (_, b) -> b.b <= drawn.t + 1 && b.l < t.r && b.r > t.l }.maxOfOrNull { it.second.b }
            val down = items.filter { (_, b) -> b.t >= drawn.b - 1 && b.l < t.r && b.r > t.l }.minOfOrNull { it.second.t }
            val left = items.filter { (_, b) -> b.r <= drawn.l + 1 && b.t < t.b && b.b > t.t }.maxOfOrNull { it.second.r }
            val right = items.filter { (_, b) -> b.l >= drawn.r - 1 && b.t < t.b && b.b > t.t }.minOfOrNull { it.second.l }
            fun name(v: View?) = v?.let { (it as? android.widget.TextView)?.text ?: it.javaClass.simpleName }
            val above = items.filter { (_, b) -> up != null && b.b == up }.firstOrNull()?.first; val below = items.filter { (_, b) -> down != null && b.t == down }.firstOrNull()?.first
            fun gap(a: Int?, b: Int?) = if (a == null || b == null) "free" else "%.1f".format(java.util.Locale.US, (b - a) / d)
            out += ("SMALL ${c.name}: " + "%.1f x %.1f dp".format(java.util.Locale.US, w, h) + ", room ${gap(left, right)} x ${gap(up, down)} between ${name(above)} and ${name(below)}, drawn " + "%.1f x %.1f".format(java.util.Locale.US, drawn.w / d, drawn.h / d))
            return out
        }
    }

    private companion object {
        const val TAG = "WeirTouch"
        var finger: Finger? = null
    }
}
