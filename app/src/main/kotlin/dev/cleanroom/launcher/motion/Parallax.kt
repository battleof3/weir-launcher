package dev.cleanroom.launcher.motion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.theme.PlateKind
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.Wallpaper
import dev.cleanroom.launcher.ui.FrameLoop
import dev.cleanroom.launcher.ui.Fx
import dev.cleanroom.launcher.ui.HomeFront
import dev.cleanroom.launcher.ui.Motion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Task 017 A and C for Home and the app list: keeps p, k, the stretch and the tilt, turns them into the shifts of [Fx], the
 * art layer and a cover's dots, and draws again only what has moved. With both settings off it holds nothing and does
 * nothing. Main thread.
 */
class Parallax(private val context: Context, private val host: Host) : HomeFront.Listener {
    interface Host {
        val root: ViewGroup
        val front: HomeFront
        /** The front-most state is worked out again (a listener was just added). */
        fun updateFront()
        /** The app list: [offset scrolled, largest offset, visible height, can scroll up (1/0), can scroll down (1/0)]; null before it is laid out. */
        fun listPosition(): FloatArray?
        /** Rows, the strip, the dot button and the leather panel draw again. */
        fun redrawSurfaces()
        /** The theme's cover draws again. */
        fun redrawCover()
        /** How far, in px, the row panels may move up or down and still hold their text, icons and plates, those moved by [plate] the same way, with [spare] to spare (A4). */
        fun panelRoom(spare: Float, plate: Float): Float
        /** Glass's wallpaper is drawn here, at its real size, its pane behind the top area (or it goes, over [fadeMs]). */
        fun paneShown(on: Boolean, fadeMs: Long)
    }

    /** Held values (debug builds): p, the stretch in dp (positive: at the top), r and q; k counts as 1. */
    class Held(val p: Float, val s: Float, val r: Float, val q: Float)

    init { live = java.lang.ref.WeakReference(this) }
    /** Debug builds: Home's views, for the debug commands. */
    val debugRoot get() = host.root

    private var theme: Theme? = null
    private var plate = PlateKind.NONE
    private var scrollOn = false
    private var tiltOn = false
    private var full = false
    val active get() = scrollOn || tiltOn

    private val p = Eased()
    private val k = Eased()
    private var stretch = 0f
    private var scrubIndex = -1
    private var stripSize = 0
    private var listShown = false
    private var searching = false
    var held: Held? = null
        set(v) { field = v; apply() }
    /** P as last applied, and r and q as last applied (debug helpers). */
    var shownP = 0f
        private set
    var shownR = 0f
        private set
    var shownQ = 0f
        private set

    private var started = false
    private var firstFrame = false
    private val main = Handler(Looper.getMainLooper())
    private val loop = FrameLoop { dt -> step(dt) }
    val frames get() = loop.frames

    // ---- tilt
    private var targetR = 0f
    private var targetQ = 0f
    private val r = Smooth()
    private val q = Smooth()
    private var still = false
    private var could = false
    private var listening = false
    val sensor by lazy { TiltSensor(context) { a, b, isStill -> pose(a, b, isStill) } }
    private var sensorMade = false

    // ---- art layer
    internal var art: ArtView? = null
        private set
    private var artAsk = 0
    /** Another wallpaper lies over the system's (025 G4): the one behind Home isn't drawn here. */
    var covered = false
        set(v) { if (field != v) { field = v; checkArt() } }
    private var rendering: String? = null
    private val renderer by lazy { java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "parallax-art").apply { priority = Thread.NORM_PRIORITY - 1 } } }
    private var receiver: BroadcastReceiver? = null

    private val animations get() = if (listening) host.front.animations else Motion.enabled(context)
    /** A frame unit of the wallpapers on this screen, px (A4: amounts are scaled as 012 A2 scales). */
    private val unit: Float get() {
        val m = context.resources.displayMetrics
        val w = max(host.root.width, m.widthPixels); val h = max(host.root.height, m.heightPixels)
        return dev.cleanroom.launcher.theme.Cover(w, h).scale
    }

    // ------------------------------------------------------------------ what is set

    fun configure(s: Settings, themeKey: String, t: Theme, plateKind: PlateKind) {
        val scroll = themeKey in s.parallaxThemes
        val tilt = s.parallaxTilt
        val themeChanged = theme !== t || plate != plateKind
        val was = active
        theme = t; plate = plateKind
        val changed = scroll != scrollOn || tilt != tiltOn || full != s.tiltFull
        scrollOn = scroll; tiltOn = tilt; full = s.tiltFull
        if (!was && !active) return
        if (active && !listening) {
            listening = true
            host.front.add(this)
            host.updateFront()
        } else if (!active && listening) {
            listening = false
            host.front.remove(this)
        }
        watchWallpaper(active)
        if (!was && active) { jumpToTargets() }
        if (changed || themeChanged) {
            checkArt()
            could = false
            look("settings")
            apply()
            // The plate may be another: rows draw again with it where the shifts have not changed.
            host.redrawSurfaces()
        }
        if (!active) { loop.stop(); p.jump(0f); k.jump(0f); r.jump(0f); q.jump(0f); targetR = 0f; targetQ = 0f }
    }

    override fun onFrontChanged() {
        if (tiltOn) dev.cleanroom.launcher.DebugAids.log(TiltSensor.TAG) { "conditions at ${android.os.SystemClock.uptimeMillis()}: front=${host.front.front} saver=${host.front.saver} animations=${host.front.animations} started=${host.front.started}" }
        if (!animations) jumpToTargets()
        look("conditions")
        apply()
    }

    // ------------------------------------------------------------------ Home's state

    fun onList(shown: Boolean, search: Boolean) {
        listShown = shown; searching = search
        aim(false)
    }

    /** The list scrolled; [byHand]: under the finger or in its fling, which the layers follow without lag. */
    fun onListScroll(byHand: Boolean) { if (scrollOn) aim(byHand && listShown && scrubIndex < 0) }

    /** The list's length or layout changed. */
    fun onListChanged() { if (scrollOn) aim(false) }

    /** The strip is touched at item [index] of [size]; -1: released. */
    fun onScrub(index: Int, size: Int) { scrubIndex = index; stripSize = size; aim(false) }

    /** The app list is drawn [dp] from its end, positive downward. */
    fun onStretch(dp: Float) { stretch = dp; if (scrollOn) apply() }

    /** A touch on Home or the app list: a sensor stopped because the phone lay still starts again (C4). */
    fun touched() { if (still && tiltOn) { still = false; look("touch") } }

    private fun target(position: FloatArray?): Float = when {
        scrubIndex >= 0 -> Position.strip(scrubIndex, stripSize)
        searching || !listShown || position == null -> 0f
        else -> Position.list(position[0], position[1], position[3] > 0f, position[4] > 0f)
    }

    private fun aim(byHand: Boolean) {
        if (!scrollOn) return
        val at = host.listPosition()
        val t = target(at)
        if (byHand) p.follow(t) else p.aim(t)
        if (at != null) k.aim(Position.k(at[1], at[2]))
        if (!animations || !started) { p.jump(p.target); k.jump(k.target) }
        apply()
        if (p.rest != 0f || k.rest != 0f) loop.wake()
    }

    private fun jumpToTargets() {
        if (scrollOn) {
            val at = host.listPosition()
            p.jump(target(at)); k.jump(if (at != null) Position.k(at[1], at[2]) else 0f)
        }
    }

    private fun step(dt: Float): Boolean {
        // A quarter of a pixel of the largest amount there is (100 units).
        val enough = 0.25f / (100f * unit)
        var more = p.step(dt, enough)
        more = k.step(dt, enough) || more
        val omega = if (sensorMade && sensor.registered) OMEGA_FOLLOW else OMEGA_HOME
        r.step(targetR, omega, dt); q.step(targetQ, omega, dt)
        val fine = 0.25f / (40f * unit)
        if (r.settled(targetR, fine) && q.settled(targetQ, fine)) { r.jump(targetR); q.jump(targetQ) } else more = true
        apply()
        return more
    }

    // ------------------------------------------------------------------ tilt

    private fun pose(a: Float, b: Float, isStill: Boolean) {
        if (isStill) { still = true; look("lying still"); return }
        if (a == targetR && b == targetQ) return
        targetR = a; targetQ = b
        loop.wake()
    }

    /** C4: registers or unregisters the sensor by the six conditions. */
    private fun look(why: String) {
        val f = host.front
        // C4: nothing is asked and no sensor read on the way to the first frame.
        val on = firstFrame && tiltOn && listening && f.front && f.started && !f.saver && f.animations &&
            context.getSystemService(PowerManager::class.java).isInteractive
        // "Something could move" asks the platform; only while everything else holds, and once per time they start to.
        if (!on) could = false else if (!could) could = theme?.let { Movable.any(context, it, plate) || art != null } == true
        // A new start of conditions 1 to 5 starts the reading again, also after it lay still.
        if (!on) still = false
        if (on && could && !still) {
            sensorMade = true
            if (!sensor.registered) sensor.register(why)
        } else if (sensorMade && sensor.registered) {
            sensor.unregister(if (still) "lying still" else why)
            targetR = 0f; targetQ = 0f
            if (f.started && animations) loop.wake() else { r.jump(0f); q.jump(0f) }
        }
    }

    // ------------------------------------------------------------------ applying

    private fun quarter(v: Float) = (v * 4f).roundToInt() / 4f
    private fun tenth(v: Float) = (v * 10f).roundToInt() / 10f

    fun apply() {
        val t = theme ?: return
        val anim = animations
        val h = held
        val scroll = scrollOn && anim
        val s = h?.s ?: (stretch)
        val bigP = if (scroll) Position.stretched(h?.p ?: p.value, s) else 0f
        val kk = if (h != null) 1f else k.value
        val pk = kk * bigP
        val fk = kk * bigP.coerceIn(0f, 1f)
        val strength = if (!tiltOn || !anim) 0f else if (full) 1f else Amounts.SUBTLE
        val tr = (h?.r ?: r.value) * strength
        val tq = (h?.q ?: q.value) * strength
        shownP = bigP; shownR = tr; shownQ = tq

        val u = unit
        val plateX = Amounts.PLATE_TILT * tr * u
        val plateY = Amounts.PLATE * pk * u
        val keep = Amounts.plateKeep(plateX / u, plateY / u, plate == PlateKind.EARED) // contrast (017 D)
        val qx = quarter(plateX * keep)
        val qy = quarter(plateY * keep)
        val panel = Amounts.panel(t.id)
        var panelY = panel * pk * u
        if (panelY != 0f && Movable.panels(t)) {
            val room = host.panelRoom(2f * u, abs(qy))
            panelY = panelY.coerceIn(-room, room)
        }
        val px = quarter(Amounts.PANEL_TILT * tr * u)
        val py = (panelY * 4f).toInt() / 4f // toward 0: never past the room
        val fx = tenth(Amounts.FRINGE_TILT * tr)
        val fy = tenth(Amounts.FRINGE * fk)
        if (px != Fx.panelX || py != Fx.panelY || qx != Fx.plateX || qy != Fx.plateY || fx != Fx.fringeX || fy != Fx.fringeY) {
            Fx.panelX = px; Fx.panelY = py; Fx.plateX = qx; Fx.plateY = qy; Fx.fringeX = fx; Fx.fringeY = fy
            host.redrawSurfaces()
        }
        var dx = 0f; var dy = 0f
        if (Movable.dots(t)) {
            dx = quarter(0.37f * abs(DOTS_AMOUNT) * tr * u)
            dy = quarter((DOTS_AMOUNT * pk + 0.11f * DOTS_AMOUNT * tq) * u)
        }
        if (dx != Fx.dotsX || dy != Fx.dotsY) { Fx.dotsX = dx; Fx.dotsY = dy; host.redrawCover() }
        art?.set(pk, fk, tr, tq)
    }

    // ------------------------------------------------------------------ the art layer

    fun firstFrame() {
        // A moment later: drawing the layers must not compete with the first frame on its way to the screen (T22).
        main.postDelayed({ if (!firstFrame && !destroyed) { firstFrame = true; checkArt(); could = false; look("first frame") } }, AFTER_FIRST_MS)
    }
    private var destroyed = false

    fun start() {
        started = true
        if (!active) return
        jumpToTargets()
        apply()
        checkArt()
    }

    /** Home is hidden: everything goes to rest with no animation; the layers stay. */
    fun stop() {
        started = false
        if (!active) return
        loop.stop()
        scrubIndex = -1; stretch = 0f; still = false
        look("hidden")
        p.jump(0f); r.jump(0f); q.jump(0f); targetR = 0f; targetQ = 0f
        apply()
    }

    /** The platform asks for memory while Home is hidden: the pictures go and are drawn again on return. */
    fun trim() {
        if (started) return
        removeArt(false)
        dev.cleanroom.launcher.theme.HomeKit.freeDots()
    }

    fun destroy() {
        loop.stop()
        if (sensorMade) sensor.unregister("destroyed")
        destroyed = true
        if (live?.get() === this) live = null
        watchWallpaper(false)
        if (listening) { listening = false; host.front.remove(this) }
        removeArt(false)
        dev.cleanroom.launcher.theme.HomeKit.freeDots()
        // What is left moved would show in the next Home of this process.
        Fx.panelX = 0f; Fx.panelY = 0f; Fx.plateX = 0f; Fx.plateY = 0f; Fx.fringeX = 0f; Fx.fringeY = 0f; Fx.dotsX = 0f; Fx.dotsY = 0f
    }

    private fun watchWallpaper(on: Boolean) {
        if (on && receiver == null) {
            receiver = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = checkArt() }
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, IntentFilter(Intent.ACTION_WALLPAPER_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        } else if (!on && receiver != null) {
            context.unregisterReceiver(receiver)
            receiver = null
        }
    }

    /** A3: whether there should be an art layer, and which; asked off the main thread. The layer stays as it is meanwhile. */
    fun checkArt() {
        val t = theme ?: return
        val ask = ++artAsk
        if (!active || covered || t.look.cover != null) { removeArt(started && !covered); return }
        if (!firstFrame) return
        val app = context.applicationContext
        val w = max(host.root.width, 0); val h = max(host.root.height, 0)
        renderer.execute {
            val own = WallpaperOwn.current(app)?.takeIf { Amounts.moves(it) }
            val size = dev.cleanroom.launcher.wallpaper.WallpaperSetter.screenSize(app)
            main.post { if (ask == artAsk) wantArt(own, size.x, size.y, w, h) }
        }
    }

    private fun wantArt(w: Wallpaper?, width: Int, height: Int, rootW: Int, rootH: Int) {
        // A window that isn't the whole screen (split screen) keeps the system's copy.
        val whole = rootW == 0 || (rootW == width && rootH == height)
        if (w == null || !whole) { removeArt(started); return }
        val key = "${w.themeId}-${w.id}-${width}x$height"
        if (art?.tag == key || rendering == key) return
        rendering = key
        renderer.execute {
            val drawn = try { ArtRender.render(w, width, height) } catch (e: Throwable) { Log.w("Parallax", "art not drawn: ${e.javaClass.simpleName}"); null }
            main.post { rendering = null; if (drawn != null) show(drawn, key) }
        }
    }

    private fun show(drawn: ArtRender.Art, key: String) {
        val t = theme
        if (t == null || !active || covered || t.look.cover != null) { drawn.free(); return }
        val old = art
        val view = ArtView(context, drawn).apply { tag = key }
        art = view
        val root = host.root
        root.addView(view, if (old != null) root.indexOfChild(old) + 1 else 0, FrameLayout.LayoutParams(-1, -1))
        apply()
        host.paneShown(drawn.pane != null, if (animations && started) FADE_MS else 0L)
        could = false; look("art layer")
        if (!animations || !started) { old?.let { drop(it) }; return }
        view.alpha = 0f
        view.animate().alpha(1f).setDuration(FADE_MS).withEndAction { old?.let { drop(it) } }.start()
    }

    private fun removeArt(fade: Boolean) {
        val v = art ?: return
        art = null
        host.paneShown(false, if (fade && animations) FADE_MS else 0L)
        if (!fade || !animations) { drop(v); return }
        v.animate().cancel()
        v.animate().alpha(0f).setDuration(FADE_MS).withEndAction { drop(v) }.start()
    }

    private fun drop(v: ArtView) {
        v.animate().cancel()
        host.root.removeView(v)
        v.art.free()
    }

    /** For the debug scroll command: [Host.listPosition]. */
    internal fun position() = host.listPosition()

    /** For the debug list command. */
    fun describe(): String = "active=$active scroll=$scrollOn tilt=$tiltOn full=$full anim=$animations p=${p.value} k=${if (held != null) 1f else k.value} " +
        "P=$shownP s=$stretch r=$shownR q=$shownQ unit=$unit sensor=${sensorMade && sensor.registered} still=$still art=${art?.tag ?: "none"}"

    companion object {
        private const val AFTER_FIRST_MS = 500L
        /** The controller of the Home now alive. */
        var live: java.lang.ref.WeakReference<Parallax>? = null
        const val FADE_MS = 200L
        private const val OMEGA_FOLLOW = 18f
        private const val OMEGA_HOME = 12f
        /** Paper's dot pattern (A4). */
        const val DOTS_AMOUNT = -14f
    }
}
