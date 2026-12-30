package dev.cleanroom.launcher.ui

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.dot.DotButton
import dev.cleanroom.launcher.motion.HomePull
import kotlin.math.abs

/**
 * Task 031 G, debug builds only: the swipe that opens search, by touches that carry their own times, sent through the window as a finger's are. It goes by
 * the views on the screen. "WeirTouch" gets a line for each check, then the counts. [part]: decide, curve, list, fingers, early or back; all without it.
 */
internal class SwipeCheck(private val app: LauncherApp, private val part: String?) {
    private val d = app.resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())
    private lateinit var root: View
    private lateinit var body: View
    private lateinit var layer: View
    private lateinit var search: SearchPanel
    private lateinit var strip: ScrubberView
    private lateinit var button: View
    private lateinit var list: RowRecyclerView
    private lateinit var activity: ComponentActivity
    private var wrong = 0; private var right = 0
    private val steps = ArrayDeque<(() -> Unit) -> Unit>()
    /** The search swipe's direction, and where one can begin and go farthest. */
    private var dir = 1

    fun run() {
        val s = ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow } ?: return tell("Home is not there")
        strip = s; root = s.rootView
        body = find(root, TopArea::class.java)!!.parent as View; layer = body.parent as View
        search = find(root, SearchPanel::class.java)!!; list = find(body, RowRecyclerView::class.java)!!
        button = find(root, DotButton::class.java)!!
        var c = strip.context; while (c is android.content.ContextWrapper && c !is ComponentActivity) c = c.baseContext
        activity = c as ComponentActivity
        dir = if (app.settings.current().swipeDown == dev.cleanroom.launcher.data.SwipeDown.SHADE) -1 else 1
        if (part == null || part == "curve") curve()
        if (part == null || part == "decide") decide()
        if (part == null || part == "fingers") fingers()
        if (part == null || part == "early") early()
        if (part == "list") list()
        if (part == null || part == "back") back()
        next()
    }

    private fun next() { val s = steps.removeFirstOrNull() ?: return after(1500) { ends() }; s { next() } }
    private fun ends() {
        val ime = androidx.core.view.ViewCompat.getRootWindowInsets(root)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
        check("no keyboard is left on Home", !ime)
        tell("swipes ${if (dir > 0) "down" else "up"}: right $right, wrong $wrong")
    }
    private fun tell(s: String) { Log.i("WeirTouch", s) }
    private fun check(what: String, ok: Boolean, more: () -> String = { "" }) { if (ok) right++ else { wrong++; val line = "WRONG $what ${more()}"; tell(line) } }
    private fun after(ms: Long, then: () -> Unit) { main.postDelayed(then, ms) }

    // ---- a touch
    private inner class Touch(val x: Float, val y: Float) {
        val began = SystemClock.uptimeMillis() - 5000
        var t = 0L; var at = y
        private fun send(action: Int, vararg points: Pair<Int, FloatArray>) {
            val p = points.map { MotionEvent.PointerProperties().apply { id = it.first; toolType = MotionEvent.TOOL_TYPE_FINGER } }.toTypedArray()
            val c = points.map { q -> MotionEvent.PointerCoords().apply { x = q.second[0]; y = q.second[1]; pressure = 1f; size = 1f } }.toTypedArray()
            val e = MotionEvent.obtain(began, began + t, action, points.size, p, c, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
            root.dispatchTouchEvent(e); e.recycle()
        }
        fun down() = apply { send(MotionEvent.ACTION_DOWN, 0 to floatArrayOf(x, y)) }
        /** [way]: dp from where it began, in the swipe's direction. */
        fun move(way: Float, ms: Long, sideways: Float = 0f) = apply { t += ms; at = y + dir * way * d; send(MotionEvent.ACTION_MOVE, 0 to floatArrayOf(x + sideways * d, at)) }
        fun go(from: Float, to: Float, speed: Float, step: Long = 8) = apply {
            val n = Math.max(1, Math.round(abs(to - from) / speed * 1000 / step)); for (i in 1..n) move(from + (to - from) * i / n, step)
        }
        fun up(ms: Long = 8) = apply { t += ms; send(MotionEvent.ACTION_UP, 0 to floatArrayOf(x, at)) }
        fun up(way: Float, ms: Long) = apply { t += ms; at = y + dir * way * d; send(MotionEvent.ACTION_UP, 0 to floatArrayOf(x, at)) }
        fun cancel() = apply { t += 8; send(MotionEvent.ACTION_CANCEL, 0 to floatArrayOf(x, at)) }
        fun second(action: Int, x2: Float, y2: Float, index: Int = 1) = apply { t += 8; send(action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 0 to floatArrayOf(x, at), 1 to floatArrayOf(x2, y2)) }
        fun secondOnly(action: Int, x2: Float, y2: Float) = apply { t += 8; send(action, 1 to floatArrayOf(x2, y2)) }
        fun both(way: Float, x2: Float, y2: Float) = apply { t += 8; at = y + dir * way * d; send(MotionEvent.ACTION_MOVE, 0 to floatArrayOf(x, at), 1 to floatArrayOf(x2, y2)) }
    }
    /** In the empty middle of Home, where nothing is touched; [room]: dp to go. */
    private fun touch(room: Float = 420f) = Touch(root.width * 0.45f, if (dir > 0) (root.height - room * d).coerceIn(90 * d, root.height * 0.5f) else (room * d + 60 * d).coerceIn(root.height * 0.5f, root.height - 60 * d))

    private val shift get() = body.translationY / d
    private val open get() = search.visibility == View.VISIBLE
    private fun home(done: () -> Unit, tries: Int = 60) {
        if (!open && shift == 0f && layer.alpha == 1f && layer.visibility == View.VISIBLE) return after(20, done)
        if (tries == 0) { check("Home comes back", false) { "shift $shift alpha ${layer.alpha} search $open" }; return done() }
        if (open && tries % 10 == 0) activity.onBackPressedDispatcher.onBackPressed()
        after(25) { home(done, tries - 1) }
    }
    /** One touch that is over at once, and whether search opens. */
    private fun one(what: String, want: Boolean, t: () -> Unit) {
        steps += { done ->
            t()
            val got = open
            check(what, got == want) { "opened: $got, Home in front: ${root.hasWindowFocus()}" }
            home(done)
        }
    }

    // ---- T1
    private fun curve() {
        steps += { done ->
            val stripAt = strip.top + strip.translationY; val buttonAt = button.top + button.translationY
            val slop = android.view.ViewConfiguration.get(root.context).scaledTouchSlop * 2 / d
            val t = touch(root.height / d - 160).down().go(0f, slop, 100f)
            val longest = if (dir > 0) (root.height - t.y) / d - 8 else t.y / d - 8
            val rows = ArrayList<String>()
            for (way in listOf(24f, 48f, 100f, 200f, 400f)) {
                if (way + slop > longest) { rows += "$way: no room"; continue }
                t.move(slop + way - 4, 8).go(slop + way - 4, slop + way, 100f)
                val s = shift * dir
                rows += "$way: ${"%.1f".format(java.util.Locale.US, s)}"
                check("curve at $way", abs(s - HomePull.shift(way)) <= HomePull.shift(way) * 0.15f) { "$s" }
                check("strip and button stay at $way", strip.top + strip.translationY == stripAt && button.top + button.translationY == buttonAt && strip.alpha == 1f && button.alpha == 1f)
                check("no search at $way", !open && !search.field.isFocused)
            }
            t.go(slop + 100, slop, 400f).go(slop, 0f, 100f)
            check("back at the start", shift == 0f) { "$shift" }
            t.up(200)
            val line = "curve: $rows"; tell(line)
            home(done)
        }
    }

    // ---- T2, ten times each
    private fun decide() {
        val far = root.height / 8f / d
        for (k in 1..10) {
            one("12 dp, fast", false) { touch().down().go(0f, 12f, 1500f, 4).up() }
            one("20 dp, fast", true) { touch().down().go(0f, 20f, 1500f, 4).up() }
            one("60 dp at 250", false) { touch().down().go(0f, 60f, HomePull.FLICK - 50).up() }
            one("60 dp at 350", true) { touch().down().go(0f, 60f, HomePull.FLICK + 50).up() }
            // Past an eighth, a little back: a fifth of the farthest way.
            val top = far * 1.6f
            one("back at 350", false) { touch().down().go(0f, top, 600f).go(top, top * 0.8f, HomePull.FLICK + 50, 4).up(4) }
            one("back at 250", true) { touch().down().go(0f, top, 600f).go(top, top * 0.8f, HomePull.FLICK - 50, 4).up(4) }
            val much = far * 1.8f; val share = much * (1 - HomePull.BACK_SHARE)
            one("a quarter back and 4 dp", false) { touch().down().go(0f, much, 600f).go(much, share - 4, 80f).up() }
            one("a quarter back less 4 dp", true) { touch().down().go(0f, much, 600f).go(much, share + 4, 80f).up() }
            one("an eighth less 4 dp", false) { touch().down().go(0f, far - 4, 90f).up() }
            one("an eighth and 4 dp", true) { touch().down().go(0f, far + 4, 90f).up() }
            one("a flick with two moves", true) { touch().down().move(30f, 25).move(70f, 25).up(80f, 10) }
            one("down and up only, fast", true) { touch().down().up(90f, 80) }
            one("down and up only, slow", false) { touch().down().up(40f, 400) }
            one("a finger that stops first", false) { touch().down().go(0f, minOf(80f, far - 8), 900f).up(300) }
        }
        for (k in 1..10) steps += { done -> // the second swipe comes while the list still settles from the first
            touch().down().go(0f, 12f, 1500f, 4).up(); touch().down().go(0f, 40f, 1500f, 4).up()
            check("two flicks, one right after the other", open); home(done)
        }
        steps += { done -> // the main thread stands still for 200 ms in the middle of a flick
            val t = touch().down(); Thread.sleep(200); t.move(20f, 20).move(50f, 20).up(80f, 20)
            check("a flick while the thread was busy", open); home(done)
        }
    }

    // ---- T10
    private fun fingers() {
        val sx = strip.touchRect().let { r -> strip.left + r.exactCenterX() }; val sy = strip.top + strip.touchRect().exactCenterY()
        val row = list.getChildAt(0)
        val places = listOf("the strip" to floatArrayOf(sx, sy), "the button" to floatArrayOf(button.x + button.width / 2f, button.y + button.height / 2f)) +
            if (row == null) emptyList() else listOf("a row" to floatArrayOf(row.width / 2f, list.top + row.top + row.height / 2f))
        for ((name, p) in places) {
            steps += { done ->
                val t = touch().down().go(0f, 60f, 200f); val s = shift
                t.second(MotionEvent.ACTION_POINTER_DOWN, p[0], p[1]).both(60f, p[0], p[1] - 60 * d)
                check("a second finger on $name moves nothing", shift == s && list.scrollState == 0) { "$s to $shift" }
                t.second(MotionEvent.ACTION_POINTER_UP, p[0], p[1], 0); check("the first lifts first, $name", !open)
                t.secondOnly(MotionEvent.ACTION_MOVE, p[0], p[1] + dir * 300 * d).secondOnly(MotionEvent.ACTION_UP, p[0], p[1] + dir * 300 * d)
                check("the second does nothing after it, $name", !open); home(done)
            }
            steps += { done ->
                val t = touch().down().go(0f, 60f, 200f)
                t.second(MotionEvent.ACTION_POINTER_DOWN, p[0], p[1]).second(MotionEvent.ACTION_POINTER_UP, p[0], p[1])
                t.go(60f, root.height / 8f / d + 20, 200f).up()
                check("the first lifts last, $name", open); home(done)
            }
        }
    }

    // ---- T11
    private fun early() {
        val short = minOf(90f, root.height / 8f / d - 10)
        for (k in 1..10) {
            steps += { done -> // a new swipe 50 ms into the spring
                val t = touch().down().go(0f, short, 250f).up(100); val s0 = shift
                after(50) {
                    val s = shift
                    check("springing back after 50 ms", s * dir > 0 && s * dir < s0 * dir) { "$s0 to $s" }
                    val n = touch().down(); check("held under a finger", shift == s)
                    n.go(0f, 17f, 100f)
                    check("taken over without a jump", (shift - s) * dir in 0f..3f) { "$s to $shift" }
                    n.up(300); after(450) { check("whole again", shift == 0f && !open) { "$shift" }; home(done) }
                }
            }
            steps += { done -> // back 50 ms into the opening
                touch().down().go(0f, 90f, 800f).up(); val t0 = SystemClock.uptimeMillis()
                after(50) {
                    if (SystemClock.uptimeMillis() - t0 < 90) check("on its way in", open && search.alpha < 1f && layer.alpha < 1f) { "search ${search.alpha} Home ${layer.alpha}" }
                    if (k % 2 == 0) activity.onBackPressedDispatcher.onBackPressed() else { val n = Touch(root.width / 2f, root.height * 0.6f).down(); check("touches are search's", !strip.isPressed && shift * dir >= 0f); n.cancel() }
                    after(400) { if (k % 2 == 0) check("closed, and Home whole", !open && layer.alpha == 1f && shift == 0f && strip.alpha == 1f) { "search $open Home ${layer.alpha} $shift" }
                        else check("open and in place", open && search.alpha == 1f && search.results.translationY == 0f && layer.visibility != View.VISIBLE) { "${search.alpha} ${search.results.translationY}" }
                        home(done) }
                }
            }
        }
    }

    // ---- T3, F
    private fun back() {
        for (k in 1..20) steps += { done ->
            touch().down().go(0f, 100f, 400f).go(100f, 30f, 200f).up()
            check("taken back", !open && !search.field.isFocused && search.visibility != View.VISIBLE)
            after(400) { check("in its place within 400 ms", shift == 0f && layer.alpha == 1f) { "$shift" }; home(done) }
        }
        steps += { done -> val t = touch().down().go(0f, 100f, 400f).cancel(); check("canceled", !open); after(400) { check("whole after a cancel", shift == 0f); home(done) }; t.at }
        steps += { done ->
            val t = touch().down().go(0f, 100f, 400f); activity.onBackPressedDispatcher.onBackPressed()
            t.go(100f, 300f, 900f).up(); check("Back ends the pull", !open)
            after(400) { check("whole after Back", shift == 0f) { "$shift" }; home(done) }
        }
        steps += { done -> // sideways first, then along
            val t = touch().down(); for (i in 1..12) t.move(0.5f * i, 8, 8f * i); t.go(6f, 200f, 900f).up(); home(done)
        }
    }

    // ---- T5: with favorites that scroll
    private fun list() {
        val scrolls = list.canScrollVertically(1) || list.canScrollVertically(-1)
        check("the favorites scroll", scrolls)
        if (!scrolls) return
        for (k in 1..5) steps += { done ->
            list.scrollBy(0, if (dir < 0) -100_000 else 100_000) // the far end
            list.scrollBy(0, -dir * 200)
            after(60) {
                val row = list.height * 0.6f
                val t = Touch(root.width * 0.45f, row).down(); var way = 0f; var last = 0f; var jump = 0f
                val from = list.computeVerticalScrollOffset()
                while (shift == 0f && way < 420f) { way += 3f; t.move(way, 8) }
                val end = way
                check("it scrolled first", abs(list.computeVerticalScrollOffset() - from) > 100 && shift != 0f) { "${list.computeVerticalScrollOffset() - from} px, pull at $way dp" }
                while (way < end + 60) { last = shift; way += 3f; t.move(way, 8); jump = maxOf(jump, abs(shift - last)) }
                check("the pull follows", shift * dir > 15f && jump < 2.5f) { "$shift, largest step $jump" }
                val held = list.computeVerticalScrollOffset()
                while (way > end - 60) {
                    last = shift; val o = list.computeVerticalScrollOffset(); way -= 3f; t.move(way, 8)
                    jump = maxOf(jump, abs(shift - last), abs(list.computeVerticalScrollOffset() - o) / d)
                }
                check("back through the pull, then the list scrolls", shift == 0f && abs(list.computeVerticalScrollOffset() - held) > 80 && jump <= 4.5f) { "$shift, ${list.computeVerticalScrollOffset() - held} px, largest step $jump" }
                t.up(300); check("nothing opened", !open)
                list.scrollToPosition(0)
                after(60) { home(done) }
            }
        }
        steps += { done -> // a flick from the middle only scrolls, also when it coasts to the end
            list.scrollBy(0, if (dir < 0) -100_000 else 100_000)
            after(60) { Touch(root.width * 0.45f, list.height * 0.6f).down().go(0f, 90f, 2500f).up(); after(900) { check("a flick from the middle only scrolls", !open && shift == 0f); list.scrollToPosition(0); after(60) { home(done) } } }
        }
        steps += { done -> // from the end on, past an eighth from there
            list.scrollBy(0, if (dir < 0) 100_000 else -100_000); list.scrollBy(0, dir * -100)
            after(60) {
                val t = Touch(root.width * 0.45f, if (dir < 0) list.height * 0.85f else list.height * 0.3f).down(); var way = 0f
                while (shift == 0f && way < 300f) { way += 2f; t.move(way, 16) }
                val far = root.height / 8f / d; t.go(way, way + far + 6, 100f).up()
                check("an eighth from the list's end opens", open) { "from $way dp" }
                list.scrollToPosition(0); after(60) { home(done) }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> find(v: View, c: Class<T>): T? = if (c.isInstance(v)) v as T else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), c) } }
}
