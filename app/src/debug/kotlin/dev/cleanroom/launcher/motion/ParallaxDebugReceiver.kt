package dev.cleanroom.launcher.motion

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.Wallpapers
import dev.cleanroom.launcher.ui.AppRowView
import dev.cleanroom.launcher.ui.Fx
import dev.cleanroom.launcher.ui.RowRecyclerView
import dev.cleanroom.launcher.ui.SpringyRecyclerView
import dev.cleanroom.launcher.wallpaper.WallpaperSetter
import dev.cleanroom.launcher.wallpaper.WallpaperTarget
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Task 017 E, debug builds only. One broadcast, the answers go to logcat under "WeirParallax" (tools/parallax.sh sends it and
 * prints them). Drags past an end with a finger are tools/touch.sh's.
 *
 *   --es op set [--ez scroll b] [--ez tilt b] [--ez full b] [--ez springy b]   the settings (scroll: for the chosen theme)
 *   --es op hold [--ef p x] [--ef s dp] [--es end top|bottom] [--ef r x] [--ef q x] [--ez art true]   holds values (art: the layer alone)
 *   --es op release
 *   --es op list                              p, P, s, r, q, every layer's amount and shift, the other shifts
 *   --es op record [--ei ms 6000]             logs s and the time of every frame, for that long
 *   --es op fling --es end top|bottom [--ef speed dp/s]   flings the app list (or the favorites) into that end
 *   --es op scroll --ef to 0.5                puts the app list at that share of its way
 *   --es op frames [--ez reset true]          frames Home's window has drawn since the reset
 *   --es op wallpaper                         the stored id, the platform's, and whether the art layer exists
 *   --es op matching --es id night-ember      sets that matching wallpaper behind Home, as the wallpaper screen does
 *   --es op magenta [--es id night-ember]     sets plain magenta and stores its id as that wallpaper's
 *   --es op tilt --es mode sine|fixed|off [--es neutral upright|flat] [--ef roll deg] [--ef pitch deg] [--ef yaw deg]
 *   --es op contrast [--ef p x] [--ef s dp] [--ef r x] [--ef q x] [--es test low] [--es ground white|black|<file in files/>]
 */
class ParallaxDebugReceiver : BroadcastReceiver() {
    private fun say(s: String) { Log.i(TAG, s) }

    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as LauncherApp
        val op = i.getStringExtra("op") ?: return
        val home = Parallax.live?.get()
        fun f(name: String, d: Float = 0f) = i.getFloatExtra(name, d)
        when (op) {
            "set" -> {
                val key = app.themes.shown().spec.modeKey
                app.settings.update { s ->
                    var n = s
                    if (i.hasExtra("scroll")) n = n.copy(parallaxThemes = if (i.getBooleanExtra("scroll", false)) n.parallaxThemes + key else n.parallaxThemes - key)
                    if (i.hasExtra("tilt")) n = n.copy(parallaxTilt = i.getBooleanExtra("tilt", false))
                    if (i.hasExtra("full")) n = n.copy(tiltFull = i.getBooleanExtra("full", false))
                    if (i.hasExtra("springy")) n = n.copy(springyEnds = i.getBooleanExtra("springy", true))
                    if (i.hasExtra("only")) n = n.copy(scrubOnlySection = i.getBooleanExtra("only", true))
                    n
                }
                say("set for $key")
            }
            "hold" -> {
                val h = home ?: return say("no Home")
                val top = i.getStringExtra("end") == "top"
                val s = f("s") * if (top) 1f else -1f
                h.held = Parallax.Held(f("p"), s, f("r"), f("q"))
                rows(h).forEach { it.debugHold(s * c.resources.displayMetrics.density) }
                if (i.getBooleanExtra("art", false)) artAlone(h, true)
                say("held p=${f("p")} s=$s r=${f("r")} q=${f("q")} P=${h.shownP}")
            }
            "release" -> {
                val h = home ?: return say("no Home")
                artAlone(h, false); h.held = null; rows(h).forEach { it.debugHold(0f) }
                say("released")
            }
            "list" -> {
                val h = home ?: return say("no Home")
                say(h.describe())
                say(String.format(Locale.US, "panel %.2f,%.2f px  plate %.2f,%.2f px  fringe +%.1f,%.1f units  dots %.2f,%.2f px",
                    Fx.panelX, Fx.panelY, Fx.plateX, Fx.plateY, Fx.fringeX, Fx.fringeY, Fx.dotsX, Fx.dotsY))
                h.art?.let { v ->
                    for ((n, p) in v.art.pictures.withIndex()) say("layer ${p.group.name}: amount ${p.group.amount} tilt ${p.group.tiltX},${p.group.tiltY} " +
                        "shift ${v.shifts[2 * n]},${v.shifts[2 * n + 1]} px  ${p.bitmap.width}x${p.bitmap.height} ${p.bitmap.config} at ${p.at.toShortString()}")
                    say("layers ${v.art.bytes / 1024} KB")
                }
            }
            "record" -> record(home ?: return say("no Home"), i.getIntExtra("ms", 6000))
            "fling" -> {
                val h = home ?: return say("no Home")
                val list = shownRows(h) ?: return say("no list")
                val top = i.getStringExtra("end") == "top"
                val d = c.resources.displayMetrics.density
                val v = (f("speed", 5000f) * d).toInt()
                // From 60 dp before the end, so that the fling is still at speed when it arrives.
                val away = (60 * d).toInt()
                list.scrollBy(0, if (top) -1_000_000 else 1_000_000)
                list.scrollBy(0, if (top) away else -away)
                list.post { record(h, 900); say("fling " + list.fling(0, if (top) -v else v)) }
            }
            "scroll" -> {
                val list = shownRows(home ?: return say("no Home")) ?: return say("no list")
                list.stopScroll(); list.scrollBy(0, -1_000_000)
                // The list's own estimate of its length is off with rows of several heights: for the app list the launcher's exact place counts.
                val at = home.position()
                if (f("to") >= 1f) list.scrollBy(0, 1_000_000)
                else if (at != null && at[1] > 0f && list !== rows(home).firstOrNull()) list.scrollBy(0, (at[1] * f("to")).toInt())
                else list.scrollBy(0, ((list.computeVerticalScrollRange() - list.computeVerticalScrollExtent()) * f("to")).toInt())
                say("scrolled ${f("to")}")
            }
            "frames" -> {
                val h = home ?: return say("no Home")
                if (counter == null) { counter = ViewTreeObserver.OnDrawListener { frames++ }; h.debugRoot.viewTreeObserver.addOnDrawListener(counter) }
                if (i.getBooleanExtra("reset", false)) { frames = 0; loopAtReset = h.frames }
                say("frames $frames (parallax loop ${h.frames - loopAtReset})")
            }
            "wallpaper" -> {
                val pending = goAsync()
                Thread {
                    say("stored ${WallpaperOwn.stored(app)}")
                    say("current id ${WallpaperOwn.currentId(app)}; art layer ${home?.art?.tag ?: "none"}")
                    pending.finish()
                }.start()
            }
            "matching", "magenta" -> {
                val id = i.getStringExtra("id")
                val theme = app.themes.shown().spec.id
                val w = if (id == null) Wallpapers.of(theme).let { l -> l.firstOrNull { it.dark == dev.cleanroom.launcher.theme.ThemeManager.current.dark } ?: l.firstOrNull() } else
                    dev.cleanroom.launcher.theme.Themes.run { allWallpapers().firstOrNull { "${it.themeId}-${it.id}" == id || "${it.id}" == id } }
                if (w == null) return say("no such wallpaper")
                if (op == "matching") { WallpaperSetter.set(app, w, WallpaperTarget.HOME); return say("setting ${w.themeId}-${w.id}") }
                val pending = goAsync()
                Thread {
                    val size = WallpaperSetter.screenSize(app)
                    val b = Bitmap.createBitmap(size.x, size.y, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
                    val n = WallpaperManager.getInstance(app).setBitmap(b, Rect(0, 0, size.x, size.y), true, WallpaperManager.FLAG_SYSTEM)
                    WallpaperOwn.save(app, w, n, size)
                    say("magenta set, id $n stored as ${w.themeId}-${w.id}")
                    android.os.Handler(app.mainLooper).post { Parallax.live?.get()?.checkArt(); pending.finish() }
                }.start()
            }
            "tilt" -> tilt(home ?: return say("no Home"), i)
            "contrast" -> {
                val h = home ?: return say("no Home")
                h.held = Parallax.Held(f("p"), f("s"), f("r"), f("q"))
                rows(h).forEach { it.debugHold(f("s") * c.resources.displayMetrics.density) }
                // A frame later the rows have drawn with the held values.
                val brief = i.getBooleanExtra("brief", false)
                h.debugRoot.postDelayed({
                    val ground = i.getStringExtra("ground")?.let { g ->
                        if (g == "white" || g == "black") android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(if (g == "white") -1 else 0xFF shl 24) }
                        else android.graphics.BitmapFactory.decodeFile(java.io.File(app.filesDir, g).path) ?: return@postDelayed say("no picture $g")
                    }
                    ContrastInPicture(app, h, ground).run(i.getStringExtra("test") == "low").distinct()
                        .filter { !brief || !it.startsWith("ok") }.forEach { say(it) }
                    h.held = null; rows(h).forEach { it.debugHold(0f) }
                }, 150)
            }
            else -> say("unknown op $op")
        }
    }

    private fun allWallpapers() = dev.cleanroom.launcher.theme.ThemeManager.let {
        listOf("daylight", "pure_black", "wallpaper_tint", "paper", "glass", "clear_glass", "aero", "skeuomorphic", "hive", "cat_cafe").flatMap { Wallpapers.of(it) }
    }

    private fun all(v: View, into: MutableList<View>) { into += v; if (v is ViewGroup) for (n in 0 until v.childCount) all(v.getChildAt(n), into) }
    private fun rows(h: Parallax): List<SpringyRecyclerView> = ArrayList<View>().also { all(h.debugRoot, it) }.filterIsInstance<RowRecyclerView>()
    /** The app list while it shows, else the favorites. */
    private fun shownRows(h: Parallax) = rows(h).lastOrNull { it.isShown && (it.parent as View).alpha > 0.5f } ?: rows(h).firstOrNull()

    /** Everything but the art layer is hidden, or shown again. */
    private fun artAlone(h: Parallax, on: Boolean) {
        val root = h.debugRoot
        if (on) {
            hidden = (0 until root.childCount).map { root.getChildAt(it) }.filter { it !== h.art && it.visibility == View.VISIBLE }
            hidden.forEach { it.visibility = View.INVISIBLE }
        } else { hidden.forEach { it.visibility = View.VISIBLE }; hidden = emptyList() }
    }

    private fun record(h: Parallax, ms: Int) {
        val lists = ArrayList<View>().also { all(h.debugRoot, it) }.filterIsInstance<SpringyRecyclerView>()
        val d = h.debugRoot.resources.displayMetrics.density
        val start = SystemClock.uptimeMillis()
        var last = 0f
        val frame = object : Choreographer.FrameCallback {
            override fun doFrame(now: Long) {
                val s = lists.map { it.stretch.s }.firstOrNull { it != 0f } ?: 0f
                val t = now / 1_000_000 - start
                if (s != last || s != 0f) say(String.format(Locale.US, "frame t=%d s=%.2f P=%.3f", t, s / d, h.shownP))
                last = s
                if (SystemClock.uptimeMillis() - start < ms) Choreographer.getInstance().postFrameCallback(this) else say("record done")
            }
        }
        Choreographer.getInstance().postFrameCallback(frame)
    }

    /** A pose [roll] degrees right edge away, [pitch] top away, [yaw] like a steering wheel, from the neutral pose. */
    private fun pose(neutral: FloatArray, roll: Float, pitch: Float, yaw: Float): FloatArray {
        fun turn(x: Float, y: Float, z: Float, degrees: Float): FloatArray {
            val half = degrees * PI.toFloat() / 360f
            return Tilt.matrix(x * sin(half), y * sin(half), z * sin(half), cos(half))
        }
        // Right edge away: about the up axis, positive. Top away: about the x axis, negative.
        return Tilt.multiply(Tilt.multiply(Tilt.multiply(neutral, turn(0f, 1f, 0f, roll)), turn(1f, 0f, 0f, -pitch)), turn(0f, 0f, 1f, yaw))
    }

    private fun tilt(h: Parallax, i: Intent) {
        val mode = i.getStringExtra("mode")
        if (mode == "off") { h.sensor.script(null, null); return say("tilt: real readings") }
        // Upright: the screen faces the user, its top up; flat: the screen faces up.
        val neutral = if (i.getStringExtra("neutral") == "flat") floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f) else floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
        if (mode == "sine") h.sensor.script(neutral) { t -> pose(neutral, 0.8f * Tilt.FULL_DEGREES * sin(2f * PI.toFloat() * t / 5.7f), 0f, 0f) }
        else {
            val p = pose(neutral, i.getFloatExtra("roll", 0f), i.getFloatExtra("pitch", 0f), i.getFloatExtra("yaw", 0f))
            h.sensor.script(neutral) { p }
        }
        say("tilt: $mode, registered=${h.sensor.registered}")
    }

    companion object {
        const val TAG = "WeirParallax"
        private var frames = 0L
        private var loopAtReset = 0L
        private var counter: ViewTreeObserver.OnDrawListener? = null
        private var hidden: List<View> = emptyList()
    }
}
