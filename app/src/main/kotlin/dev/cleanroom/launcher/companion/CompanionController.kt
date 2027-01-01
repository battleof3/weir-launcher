package dev.cleanroom.launcher.companion

import android.content.Context
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.theme.CompanionColors
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.ui.FrameLoop
import dev.cleanroom.launcher.ui.HomeFront
import dev.cleanroom.launcher.ui.ScrubberView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Task 018: the strip companion on Home and in the app list. Created only while a companion is chosen. It moves by itself only
 * through [loop] (frames) and, for waiting and for the cat's steps, one pending message; at rest it causes neither.
 * Positions are its center in the root's coordinates (the strip's view covers the root exactly). Main thread only.
 */
class CompanionController(private val host: Host, private val root: FrameLayout, private val scrubber: ScrubberView, private val front: HomeFront) : HomeFront.Listener {

    interface Host {
        val context: Context
        val settings: Settings
        val theme: Theme
        /** Home or the app list is what is shown (not search or the reorder screen), with the strip there. */
        fun surface(): Boolean
        fun listShown(): Boolean
        /** The room kept for the bars and cutouts. */
        val insetLeft: Int
        val insetTop: Int
        val insetRight: Int
        val insetBottom: Int
        /** The dot button's touch area; false when there is none. */
        fun buttonRect(out: RectF): Boolean
        /** The lower end of what the top area shows between [x0] and [x1], or 0. */
        fun topAreaBottom(x0: Float, x1: Float): Float
        /** The width 03 §1 keeps free for the strip on the edge [left]. */
        fun stripColumn(left: Boolean): Float
        /** B1: nothing else takes a touch at this point. */
        fun emptySpot(x: Float, y: Float): Boolean
        fun updateFront()
    }

    /** Where it belongs: with the strip at rest (or on the way there), with a scrub, with a dragging finger, or detached. */
    enum class Mode { REST, SCRUB, DRAG, FREE }

    private val ctx = host.context
    private val dp = ctx.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())
    private val view = CompanionView(ctx)
    private var trails: Trails? = null
    private val loop = FrameLoop(step = ::step)

    private var kind = CompanionKind.SPARK
    private var animate = false
    private var follow = false

    var mode = Mode.REST
        private set
    /** The edge it is on. */
    private var left = false
    private var x = 0f
    private var y = 0f
    private var tx = 0f
    private var ty = 0f
    /** The frame's size as a share of its full size. */
    private var size = 1f
    private var tsize = 1f
    private var placed = false
    /** No place fits (B2, B3): not drawn. */
    private var noRoom = false
    /** B2's way out was used: not level with the finger. */
    private var escaped = false
    private var angle = 0f
    private var vx = 0f
    private var vy = 0f
    private var bob = 0f
    private var clockT = 0f
    private var tail = 0f
    private var sunTurns = 0f
    private var lastLetter = -1
    private var pressFor = 0f

    private var act: Acts.Act? = null
    private var actT = 0f
    private var doodle = 0
    private var doodleGap = true
    private val look = Acts.Look()

    private var falling = false
    private val fall = Fall(dp)
    private var fallX = 0f
    private var bobbing = -1f

    private val idle = IdleSchedule({ random.nextFloat() })
    private var random = kotlin.random.Random(SystemClock.uptimeMillis())
    private val cat = CatBrain(dp) { random.nextFloat() }
    private var slept = false

    // The edge change (B6): out on one side, in on the other.
    private var fade = 1f
    private var fadingOut = false
    private var shownFade = 0f

    // ---- the finger
    private var fingerDown = false
    private var gesture = false
    private var dragging = false
    private var observing = false
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var pointer = 0
    private var fx = 0f
    private var fy = 0f
    private var dragAttached = false
    /** Which side of the finger a snapped companion is on: 0 below it, 1 above, between them on its way round the finger. */
    private var side = 0f
    /** The place of the last [retarget] was one at the strip in this drag, so what it has moved since is the finger's doing. */
    private var riding = false
    /** What [ride] has moved it since the last frame. */
    private var rodeX = 0f
    private var rodeY = 0f
    private var attachedAt = 0L
    private var fromBackEdge = false
    private var originMode = Mode.REST
    private var originX = 0f
    private var originY = 0f

    private val obstacles = Placement.Obstacles()
    private val ext = Placement.Ext()
    private val spot = Placement.Spot()
    private val bounds = Placement.Bounds()
    private val rect = RectF()
    private val button = RectF()
    private val selected = FloatArray(2)

    // ---- debug
    var trace = false
    var frames = 0L
        private set
    private var holdAt = -1f
    private var moved = 0f
    var randomActs = true
        set(v) { field = v; arm() }

    init {
        view.visibility = View.INVISIBLE
        root.addView(view, root.indexOfChild(scrubber), FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT))
        idle.touched(SystemClock.uptimeMillis())
        cat.sit(SystemClock.uptimeMillis())
        configure(initial = true)
        scrubber.onBulge = ::onBulge
        front.add(this)
        if (front.front) onFrontChanged() else host.updateFront()
        if (BuildConfig.DEBUG) live = this
    }

    /** Taken off Home for good: nothing may set it going again. */
    private var gone = false

    /** [forget]: the companion was turned off, so it starts attached when turned on again (B5). */
    fun remove(forget: Boolean = false) {
        halt()
        gone = true
        if (forget) Memory.detached = false
        handler.removeCallbacks(due)
        front.remove(this)
        scrubber.onBulge = null
        root.removeView(view)
        trails?.let { root.removeView(it) }; trails = null
        if (live === this) live = null
    }

    // ------------------------------------------------------------------ what it is

    /** Reads the settings and the theme again; a change of the companion or of Follow starts it attached, at rest. */
    fun configure(initial: Boolean = false) {
        val s = host.settings
        val now = CompanionKind.of(s.companion, host.theme.id) ?: return
        val a = s.companionAnimate && front.animations && dev.cleanroom.launcher.ui.Motion.enabled(ctx)
        val f = s.companionFollow && front.animations && dev.cleanroom.launcher.ui.Motion.enabled(ctx)
        val changed = now != kind || f != follow && !f || view.pictures == null
        val newLook = view.pictures == null || now != kind || themeShown !== host.theme
        kind = now; animate = a; follow = f
        if (newLook) {
            themeShown = host.theme
            view.pictures = Pictures(kind, CompanionColors.of(kind, host.theme), dp, kind.fullDp * dp)
            trails?.clear()
        }
        if (changed) {
            val m = Memory
            endDrag()
            act = null; falling = false; angle = 0f; sunTurns = 0f; cat.sit(SystemClock.uptimeMillis())
            if (initial && m.detached && m.kind == kind.id && follow) {
                mode = Mode.FREE; left = scrubber.leftSide
                x = m.x * dp; y = m.y * dp; tx = x; ty = y; size = 1f; tsize = 1f; placed = true
                cat.x = x; cat.y = y
            } else { mode = Mode.REST; placed = false; m.detached = false }
        }
        if (!animate) { act = null; falling = false; angle = 0f; trails?.clear(); cat.sit(SystemClock.uptimeMillis()); vx = 0f; vy = 0f }
        refresh()
        arm()
    }
    private var themeShown: Theme? = null

    private val isCat get() = kind == CompanionKind.CAT
    /** The cat walks in steps; still, it is placed as the others are. */
    private val walks get() = isCat && animate

    // ------------------------------------------------------------------ geometry

    private fun u(px: Float) = if (left) px else root.width - px
    private fun px(u: Float) = if (left) u else root.width - u

    private fun mirrored() = kind.mirrors && left

    /** The drawn bounds around the center at frame size [share] turned by [degrees], into [ext]. */
    private fun extent(share: Float, degrees: Float): Placement.Ext {
        val hull = Art.hull(kind)
        val unit = kind.fullDp * dp * share / kind.units
        val mid = kind.units / 2f
        val rad = degrees * PI.toFloat() / 180f
        val cs = cos(rad); val sn = sin(rad)
        var x0 = 0f; var x1 = 0f; var y0 = 0f; var y1 = 0f
        var i = 0
        while (i < hull.size) {
            val hx = (hull[i] - mid) * unit * if (mirrored()) -1f else 1f
            val hy = (hull[i + 1] - mid) * unit
            val rx = hx * cs - hy * sn; val ry = hx * sn + hy * cs
            x0 = min(x0, rx); x1 = max(x1, rx); y0 = min(y0, ry); y1 = max(y1, ry)
            i += 2
        }
        if (left) ext.set(-x0, x1, -y0, y1) else ext.set(x1, -x0, -y0, y1)
        return ext
    }

    private fun screen(): Placement.Bounds {
        bounds.set((root.width - if (left) host.insetRight else host.insetLeft).toFloat(), host.insetTop.toFloat(), (root.height - host.insetBottom).toFloat())
        return bounds
    }

    private fun letters() { obstacles.clear(); scrubber.obstacles(left, obstacles, selected) }

    /** The dot button's touch area in (u0, y0, u1, y1). */
    private fun buttonU(): Boolean {
        if (!host.buttonRect(button)) return false
        val a = u(button.left); val b = u(button.right)
        button.set(min(a, b), button.top, max(a, b), button.bottom)
        return true
    }

    private fun clearOfButton(s: Placement.Spot, e: Placement.Ext) {
        if (buttonU()) Placement.clearOfButton(s, e, screen(), button.left, button.top, button.right, button.bottom)
    }

    /** B3 and D3: the resting place at the strip, into [spot]; the size it has there is returned (0: not drawn). */
    private fun restPlace(): Float {
        val share = kind.restDp / kind.fullDp
        if (kind == CompanionKind.PENCIL && animate && pencilPlace()) return pencilShare
        scrubber.restBounds(0, left, rect)
        val beyond = scrubber.panelBeyond(0, left)
        var gap = max(REST_GAP * dp, beyond + PANEL_GAP * dp)
        val top = max(host.insetTop.toFloat(), host.topAreaBottom(min(px(0f), px(host.stripColumn(left))), max(px(0f), px(host.stripColumn(left))))) + 2 * dp
        val e = extent(share, 0f)
        var s = Placement.restScale(e, rect.top - gap - top, SMALLEST / kind.restDp)
        // Little room below an agenda: closer to the strip's panel, still clear of it, rather than not at all.
        if (s == 0f && beyond > 0f) { gap = max(REST_GAP * dp, beyond + 0.5f * dp); s = Placement.restScale(e, rect.top - gap - top, SMALLEST / kind.restDp) }
        if (s == 0f) { spot.set(scrubber.lineU, rect.top - gap); return 0f }
        extent(share * s, 0f)
        spot.set(Placement.onLine(ext, scrubber.lineU), rect.top - gap - ext.bottom)
        return share * s
    }

    private var pencilShare = 0f
    /** D3: below the last item, else beside it, where a part of it can still be picked up. */
    private fun pencilPlace(): Boolean {
        val last = scrubber.items.size - 1
        if (last < 0) return false
        scrubber.restBounds(last, left, rect)
        val touch = scrubber.touchBottom(left)
        val limit = (root.height - host.insetBottom).toFloat()
        val has = buttonU()
        fun free(u: Float, at: Float, e: Placement.Ext) = !has || !Placement.overlaps(Placement.Spot(u, at), e, button.left, button.top, button.right, button.bottom)
        fun reach(at: Float, e: Placement.Ext) = !follow || at + e.bottom - max(touch, at - e.top) >= REACH_HIGH * dp && e.width >= 24 * dp
        var frame = kind.restDp
        while (frame >= SMALLEST) {
            val e = extent(frame / kind.fullDp, 0f)
            val u = Placement.onLine(e, scrubber.lineU)
            // Clear of the strip's panel where it has one.
            val least = max(4f, scrubber.panelBeyond(last, left) / dp + PANEL_GAP)
            var gap = if (least > 4f) min(max(8f, least), least + PANEL_GAP) else 8f // 1 to 5 dp from a panel, 4 to 8 from the item alone
            while (gap >= least) {
                val at = rect.bottom + gap * dp + e.top
                if (at + e.bottom <= limit && free(u, at, e) && reach(at, e)) { pencilShare = frame / kind.fullDp; spot.set(u, at); return true }
                gap -= 2f
            }
            frame -= 2f
        }
        val e = extent(kind.restDp / kind.fullDp, 0f)
        // Answer 018: 6 to 12 dp from the item and at least 1 dp clear of the panel's side; where both can't be had, the place doesn't fit.
        val aside = max(REST_GAP * dp, scrubber.panelSide() + 1.5f * dp - rect.right)
        if (aside > 12 * dp) return false
        val u = rect.right + aside + e.edge
        if (u + e.center > host.stripColumn(left)) return false
        val at = min(limit - e.bottom, max(scrubber.centerY(last, left), touch + REACH_HIGH * dp - e.bottom))
        if (!free(u, at, e) || !reach(at, e)) return false
        pencilShare = kind.restDp / kind.fullDp; spot.set(u, at)
        return true
    }

    /** B2: beside the selected letter, into [spot]. */
    private fun scrubPlace() {
        letters()
        val fu = u(scrubber.touchX); val finger = scrubber.touchY
        val e = extent(1f, restAngle())
        val first = scrubber.centerY(0, left); val last = scrubber.centerY(scrubber.items.size - 1, left)
        val want = finger.coerceIn(first, max(first, last))
        noRoom = !Placement.beside(spot, obstacles, want, e, screen(), GAP * dp, scrubber.lineU + GAP * dp + e.edge, fu, finger, CLEAR * dp, 4 * dp)
        escaped = abs(spot.y - want) > 2 * dp
    }

    /** B4: where a drag holds it, and whether that is at the strip. */
    private fun dragPlace() {
        val fu = u(fx)
        val d = max(0f, fu - scrubber.lineU)
        val was = dragAttached
        dragAttached = Placement.attached(was, d, SNAP * dp, LEAVE * dp)
        if (was != dragAttached) { attachedAt = SystemClock.uptimeMillis(); side = if ((if (walks) cat.y else y) < fy) 1f else 0f; riding = false }
        noRoom = false
        val e = extent(1f, 0f)
        if (dragAttached) {
            letters()
            var right = scrubber.lineU
            for (i in 0 until obstacles.n) right = max(right, obstacles.v[i * 4 + 2])
            snapU = right + GAP * dp + e.edge
            val first = scrubber.centerY(0, left)
            above = Placement.above(above, fy, e, first, LIFT * dp, TURN_BACK * dp)
            // The cat takes no smooth turn: its place changes sides at once, and [catWay] leads it there.
            if (!animate || walks || !riding && originAtRest) side = if (above) 1f else 0f
            originAtRest = false
            // Halfway round it passes the finger on the side toward the screen's center, clear of it at any angle it may have there.
            Placement.snapped(spot, snapU, max(snapU, fu + (CLEAR + 2f) * dp + reach()), fy, e, screen(), LIFT * dp, side)
        } else Placement.dragged(spot, fu, fy, e, screen(), DRAG_SIDE * dp, DRAG_UP * dp)
    }

    private var snapU = 0f
    private var above = true
    private var originAtRest = false

    /** How far the drawing reaches from its center, however it is turned. */
    private fun reach(): Float {
        val hull = Art.hull(kind); val mid = kind.units / 2f; var most = 0f
        for (i in hull.indices step 2) most = max(most, hypot(hull[i] - mid, hull[i + 1] - mid))
        return most * kind.fullDp * dp / kind.units
    }

    /** B4: at the strip it slides along with the finger in the same frame; only the rest of the way to its place is eased. */
    private fun ride(wasX: Float, wasY: Float) {
        if (dragAttached && riding && !walks) { x += tx - wasX; y += ty - wasY; rodeX += tx - wasX; rodeY += ty - wasY }
        riding = dragAttached
    }

    /**
     * The cat goes round the finger in its own steps: out of the letters' column, beside the finger, past it, and to its place. The
     * next point of that way, into [spot], with [onWay] telling that it isn't the place itself; true while it is still in the column,
     * where it keeps its resting size.
     */
    private fun catWay(): Boolean {
        val e = extent(size, 0f)
        val fu = u(fx); val cu = u(cat.x); val y0 = cat.y
        val goal = Placement.Spot(spot.u, spot.y)
        val beside = max(snapU, fu + (CLEAR + 2f) * dp + e.edge)
        onWay = true
        // Out of the letters' column first: letters below or above it would push it aside in one move.
        val out = max(snapU, if (abs(fy - y0) < e.bottom + e.top + CLEAR * dp) min(beside, screen().maxU - e.center) else snapU)
        if (cu < snapU - CatBrain.PLACE_NEAR * dp) { spot.set(out + CatBrain.PLACE_NEAR * dp, y0); return true }
        val clear = if (above) y0 + e.bottom <= fy - (CLEAR - 1f) * dp else y0 - e.top >= fy + (CLEAR - 1f) * dp
        if (clear) { onWay = false; return false }
        if (cu - e.edge < fu + CLEAR * dp) spot.set(beside + CatBrain.PLACE_NEAR * dp, y0) // aside
        else spot.set(beside, goal.y + (if (above) -1f else 1f) * CatBrain.PLACE_NEAR * dp) // past it
        return false
    }
    private var onWay = false

    /**
     * On to (tx, ty). Reaching a point of its way it would sit down, and with the finger at rest nothing would call it again (QA r29 F1):
     * it goes on to the next one instead, until it runs or is at its place.
     */
    private fun leadCat(now: Long) {
        cat.chase(CatBrain.Target.PLACE, tx, ty, now)
        var points = 0
        while (mode == Mode.DRAG && dragAttached && onWay && cat.state == CatBrain.State.SITTING && points++ < 4) {
            x = cat.x; y = cat.y
            retarget()
            cat.chase(CatBrain.Target.PLACE, tx, ty, now)
        }
    }

    private fun restAngle(): Float =
        if (kind == CompanionKind.PENCIL && mode == Mode.FREE && animate) (if (left) -45f else 45f) else 0f

    /** Sets the target (tx, ty, tsize) for the present mode. */
    private fun retarget() {
        when (mode) {
            Mode.REST -> {
                val s = restPlace()
                noRoom = s == 0f
                if (s > 0f) { tsize = s; val e = extent(s, 0f); if (kind != CompanionKind.PENCIL) clearOfButton(spot, e) }
                tx = px(spot.u); ty = spot.y
            }
            Mode.SCRUB -> { scrubPlace(); tsize = 1f; if (!noRoom) { tx = px(spot.u); ty = spot.y } }
            Mode.DRAG -> {
                val wasX = tx; val wasY = ty
                dragPlace(); tsize = 1f
                if (dragAttached && walks && catWay()) tsize = size
                tx = px(spot.u); ty = spot.y
                ride(wasX, wasY)
            }
            Mode.FREE -> {
                tsize = 1f; noRoom = false
                val e = extent(1f, restAngle())
                spot.set(u(tx), ty)
                if (animate && kind == CompanionKind.PENCIL) spot.y = pencilFloor(e, spot.u)
                if (animate && kind == CompanionKind.BUBBLE) spot.y = min(spot.y, max(BUBBLE_TOP * dp, host.insetTop + e.top))
                Placement.clamp(spot, e, screen())
                clearOfButton(spot, e)
                tx = px(spot.u); ty = spot.y
            }
        }
    }

    /** D3: 44 dp above the bottom edge, or higher to clear the navigation bar and the button. */
    private fun pencilFloor(e: Placement.Ext, u: Float): Float {
        var floor = min(root.height - PENCIL_UP * dp, root.height - host.insetBottom - e.bottom)
        if (buttonU() && u + e.center > button.left && u - e.edge < button.right) floor = min(floor, button.top - e.bottom)
        return floor
    }

    /** Whether it has gravity now and somewhere to go with it. */
    private fun startGravity() {
        falling = false; bobbing = -1f
        if (!animate) return
        if (kind == CompanionKind.PENCIL && ty > y + dp || kind == CompanionKind.BUBBLE && ty < y - dp) {
            falling = true; fall.reset(); fallX = x
        }
    }

    // ------------------------------------------------------------------ events

    /** Everything on the screen may have changed: sizes, insets, the view shown. */
    fun refresh() {
        if (view.pictures == null || root.width == 0 || scrubber.height == 0 || scrubber.width == 0) return
        if (mode == Mode.DRAG && !host.surface()) release(false)
        if (mode != Mode.SCRUB && !scrubber.held && !fadingOut) left = scrubber.leftSide
        if (mode == Mode.FREE && !follow) mode = Mode.REST
        val wasY = ty
        retarget()
        if (falling && ty != wasY && kind == CompanionKind.PENCIL && ty <= y) falling = false
        if (!placed && !noRoom) {
            x = tx; y = ty; size = tsize; placed = true
            cat.x = x; cat.y = y
        }
        if (!animate || !front.front) snap()
        else if (walks) {
            if (mode == Mode.REST && (hypot(tx - cat.x, ty - cat.y) > CatBrain.PLACE_NEAR * dp)) lead(CatBrain.Target.PLACE, tx, ty)
            else { if (cat.state == CatBrain.State.SITTING) size = tsize; if (mode == Mode.FREE) { cat.x = tx; cat.y = ty; x = tx; y = ty } }
        }
        apply()
        if (animate && front.front && !walks) loop.wake()
    }

    /** To the target at once. */
    private fun snap() {
        x = tx; y = ty; size = tsize; falling = false; vx = 0f; vy = 0f; bob = 0f
        fade = 1f; fadingOut = false
        cat.x = x; cat.y = y
    }

    private fun lead(t: CatBrain.Target, x1: Float, y1: Float) {
        if (t == CatBrain.Target.PLACE && mode == Mode.DRAG) leadCat(SystemClock.uptimeMillis()) else cat.chase(t, x1, y1, SystemClock.uptimeMillis())
        x = cat.x; y = cat.y
        if (cat.state == CatBrain.State.SITTING) size = tsize
        arm()
    }

    /** The strip's bulge, finger or items changed: taken over in the same frame. */
    private fun onBulge() {
        if (view.pictures == null) return
        val now = SystemClock.uptimeMillis()
        if (scrubber.held) {
            val side = scrubber.drawnLeft
            if (mode != Mode.SCRUB) {
                endDrag()
                mode = Mode.SCRUB; falling = false; act = null; attachedAt = now; Memory.detached = false
                lastLetter = scrubber.selectedIndex
                if (!placed) left = side
            }
            if (side != left) crossTo(side)
            if (!fadingOut) {
                retarget()
                if (!placed && !noRoom) { x = tx; y = ty; size = 1f; placed = true; cat.x = x; cat.y = y }
                if (!noRoom) {
                    if (!animate) snap() else if (walks) lead(CatBrain.Target.PLACE, tx, ty)
                }
            }
            val letter = scrubber.selectedIndex
            if (letter != lastLetter) { lastLetter = letter; newLetter() }
        } else if (mode == Mode.SCRUB) {
            mode = Mode.REST
            if (left != scrubber.leftSide) crossTo(scrubber.leftSide) else toRest()
        } else if (mode == Mode.REST && !dragging) {
            retarget()
            if (!placed && !noRoom) { x = tx; y = ty; size = tsize; placed = true; cat.x = x; cat.y = y }
            if (!animate) snap()
        }
        constrain()
        apply()
        if (animate && front.front && !walks) loop.wake()
        else if (walks && (fadingOut || fade < 1f || trails != null)) loop.wake()
    }

    /** Where the letters are from a companion on its way out of their column: -1 below it, 1 above it, 0 once it is out. */
    private var leaving = 0

    private fun toRest() {
        retarget()
        if (!animate) { snap(); return }
        if (walks) { if (!noRoom) lead(CatBrain.Target.PLACE, tx, ty) } else startGravity()
    }

    private fun crossTo(side: Boolean) {
        if (!animate || !placed) { left = side; if (mode == Mode.REST) { toRest(); snap() } else if (placed) { retarget(); snap() }; return }
        if (!fadingOut) { fadingOut = true }
        crossSide = side
        loop.wake()
    }
    private var crossSide = false

    private fun newLetter() {
        if (!animate) return
        when (kind) {
            CompanionKind.PAW -> {
                pressFor = 0.1f
                val p = view.pictures ?: return
                if (!noRoom) trails().print(x, y, SystemClock.uptimeMillis(), p.get(0, 0), size)
            }
            CompanionKind.SUN -> { sunTurns += 10f; trails().brighten(SystemClock.uptimeMillis()) }
            else -> Unit
        }
    }

    /** B2: never over a letter or the indicator, and never under the finger: pushed aside in the same frame. */
    private fun constrain() {
        val drag = mode == Mode.DRAG && dragAttached
        val strip = mode == Mode.SCRUB || mode == Mode.REST && (scrubber.grown > 0f || animate)
        if (!placed || noRoom || fadingOut || !(drag || strip)) return
        // The pencil at rest below the strip is where the place says.
        letters()
        val e = extent(size, angle)
        var cu = u(x)
        var cy = y
        // Picked up at its resting place it leaves the letters' column before it goes along them.
        if (drag && leaving != 0) {
            val v = obstacles.v; val n = obstacles.n
            if (n == 0 || Placement.clearU(obstacles, (v[1] + v[n * 4 - 1]) / 2f, e, PUSH_GAP * dp, Float.NEGATIVE_INFINITY) <= cu) leaving = 0
            else if (leaving < 0) cy = min(cy, v[1] - PUSH_GAP * dp - e.bottom)
            else cy = max(cy, v[(n - 1) * 4 + 3] + PUSH_GAP * dp + e.top)
        }
        cu = max(cu, Placement.clearU(obstacles, cy, e, PUSH_GAP * dp, Float.NEGATIVE_INFINITY))
        if ((mode == Mode.SCRUB || drag) && SystemClock.uptimeMillis() - attachedAt >= EASE_OUT_MS) {
            val finger = if (drag) fy else scrubber.touchY
            val fu = u(if (drag) fx else scrubber.touchX)
            if (Placement.distance(cu, cy, e, fu, finger) < CLEAR * dp) {
                // On its side of the finger already, the little that is missing is made up straight up or down; else it is pushed aside.
                val up = fy - CLEAR * dp - e.bottom; val down = fy + CLEAR * dp + e.top
                if (drag && !walks && side == 1f && cy - up < NUDGE * dp) cy = up
                else if (drag && !walks && side == 0f && down - cy < NUDGE * dp) cy = down
                else cu = max(cu, Placement.beyondFinger(cy, e, fu, finger, CLEAR * dp))
            }
        }
        if (cu + e.center > screen().maxU + 0.5f) { x = tx; y = ty; size = tsize } else { x = px(cu); y = cy }
        if (walks) { cat.x = x; cat.y = y }
    }

    // ------------------------------------------------------------------ frames

    private fun step(dt0: Float): Boolean {
        if (gone) return false
        var dt = dt0
        if (holdAt >= 0f) { if (moved >= holdAt) return false; dt = min(dt, holdAt - moved) }
        moved += dt
        frames++
        if (view.pictures == null) return false
        val now = SystemClock.uptimeMillis()
        var alive = false

        if (fadingOut) {
            fade -= dt / FADE_HALF
            if (fade <= 0f) {
                fade = 0f; fadingOut = false; left = crossSide
                if (mode == Mode.REST) { retarget(); x = tx; y = ty; size = tsize; cat.sit(now); cat.x = x; cat.y = y }
                else { retarget(); snap(); fade = 0f }
            }
            alive = true
        } else if (fade < 1f) { fade = min(1f, fade + dt / FADE_HALF); alive = true }

        if (walks) {
            apply()
            return trails?.let { stepTrails(it, now, dt) } == true || alive
        }

        val oldX = x - rodeX; val oldY = y - rodeY
        rodeX = 0f; rodeY = 0f
        if (mode == Mode.DRAG && dragAttached) {
            val to = if (above) 1f else 0f
            // A slow frame doesn't make a long step of it: at most [ROUND_STEP] of the way each.
            if (side != to) { val by = min(dt / ROUND_S, ROUND_STEP); side = if (to > side) min(1f, side + by) else max(0f, side - by); alive = true }
            retarget()
            rodeX = 0f; rodeY = 0f // the frame's own movement, seen in x and y
        }
        if (!fadingOut && !noRoom) {
            if (falling) {
                if (kind == CompanionKind.PENCIL) {
                    val (ny, still) = fall.drop(y, ty, dt); y = ny
                    x += (tx - x) * Follow.share(dt)
                    if (still) { falling = false; x = tx }
                } else {
                    val (ny, there) = fall.rise(y, ty, dt); y = ny
                    fallX += (tx - fallX) * Follow.share(dt)
                    x = fallX + if (mode == Mode.FREE) SWAY * dp * sin(2f * PI.toFloat() * fall.time / SWAY_S) else 0f
                    if (there) { falling = false; bobbing = 0f; tx = x }
                }
                alive = true
            } else {
                val drag = mode == Mode.DRAG && dragAttached
                // Out of the letters' column it goes quicker, so that it is clear of the finger in time; and a slow frame makes no jump of it.
                val k = Follow.share(dt, if (drag && leaving != 0) LEAVING_TAU else Follow.TAU)
                val most = if (drag) MOST * dp else Float.MAX_VALUE
                x += ((tx - x) * k).coerceIn(-most, most); y += ((ty - y) * k).coerceIn(-most, most)
                if (abs(tx - x) < 0.4f && abs(ty - y) < 0.4f) { x = tx; y = ty }
            }
            size += (tsize - size) * Follow.share(dt)
            if (abs(tsize - size) < 0.004f) size = tsize
        }
        constrain()
        if (dt > 0f) {
            val k = Follow.share(dt, 0.05f)
            vx += ((x - oldX) / dt - vx) * k; vy += ((y - oldY) / dt - vy) * k
        }
        if (bobbing >= 0f) { bobbing += dt; if (bobbing >= BOB_S) bobbing = -1f else alive = true }

        val a = act
        if (a != null) {
            actT += dt
            if (actT >= Acts.duration(kind, a)) act = null
            alive = true
        }
        if (pressFor > 0f) { pressFor -= dt; alive = true }

        val speed = hypot(vx, vy)
        // F: how it leans or turns while it moves; back to rest within about 0.3 s.
        var want = restAngle()
        val going = speed > 25 * dp
        when (kind) {
            CompanionKind.BEE -> want = 18f * (vx / (250 * dp)).coerceIn(-1f, 1f)
            CompanionKind.PENCIL, CompanionKind.NEEDLE -> if (speed > 60 * dp && mode != Mode.REST || falling && speed > 60 * dp) {
                val point = if (mirrored()) 45f else 135f
                val tip = if (kind == CompanionKind.PENCIL) point else if (mirrored()) 49f else 131f
                want = wrap((atan2(vy, vx) * 180f / PI.toFloat()) - tip)
            }
            CompanionKind.PAW -> if (going) want = if (left) -14f else 14f
            CompanionKind.SUN -> want = sunTurns
            CompanionKind.MOON -> want = 20f * (vy / (300 * dp)).coerceIn(-1f, 1f)
            CompanionKind.KITE -> want = 15f * (vx / (300 * dp)).coerceIn(-1f, 1f)
            else -> Unit
        }
        if (!animate) want = 0f
        val diff = wrap(want - angle)
        angle += diff * Follow.share(dt, 0.08f)
        if (abs(diff) < 0.5f) angle = want
        if (mode == Mode.DRAG) constrain() // turned, it reaches farther
        if (kind == CompanionKind.KITE) { val t = angle * 1.4f; tail += (t - tail) * Follow.share(dt, 0.15f); if (abs(tail) > 0.4f) alive = true else tail = 0f }
        if (kind == CompanionKind.BEE && animate) {
            val on = if (going) 1f else 0f
            bob += (on - bob) * Follow.share(dt, 0.08f)
            if (bob < 0.03f && on == 0f) bob = 0f
            if (bob > 0f) { clockT += dt; alive = true }
        }
        if (animate && !fadingOut && !noRoom) feedTrails(now)
        trails?.let { if (stepTrails(it, now, dt)) alive = true }

        if (abs(tx - x) > 0.4f && !falling || abs(ty - y) > 0.4f && !falling || size != tsize || angle != want || speed > 6 * dp) alive = true
        // A target that the letters keep it from is reached as far as it will be.
        if (alive && a == null && !falling && bobbing < 0f && size == tsize && abs(x - oldX) + abs(y - oldY) < 0.05f && angle == want && bob == 0f && tail == 0f &&
            fade == 1f && trails == null && pressFor <= 0f) alive = false
        apply()
        if (!alive) settled()
        return alive
    }

    private fun wrap(d: Float): Float { var a = d % 360f; if (a > 180f) a -= 360f; if (a < -180f) a += 360f; return a }

    /** A point of the frame (units) as it is on the screen, into [rect].left and .top. */
    private fun point(hx: Float, hy: Float, ax: Float, ay: Float) {
        val unit = kind.fullDp * dp * size / kind.units
        val dx = (hx - kind.units / 2f) * unit * if (mirrored()) -1f else 1f
        val dy = (hy - kind.units / 2f) * unit
        val r = angle * PI.toFloat() / 180f
        rect.left = ax + dx * cos(r) - dy * sin(r); rect.top = ay + dx * sin(r) + dy * cos(r)
    }

    private fun trails(): Trails = trails ?: Trails(ctx).also {
        trails = it
        root.addView(it, root.indexOfChild(view), FrameLayout.LayoutParams(-1, -1))
    }

    private fun stepTrails(t: Trails, now: Long, dt: Float): Boolean {
        val alive = t.step(now, dt)
        if (!alive && t.empty) { root.removeView(t); trails = null }
        return alive
    }

    private fun feedTrails(now: Long) {
        val speed = hypot(vx, vy)
        when (kind) {
            CompanionKind.PENCIL -> {
                point(10f, 38f, x + look.dx * dp, y + look.dy * dp)
                if (act == Acts.Act.IDLE) { trails().scribbleTo(rect.left, rect.top, now, ink().line, doodleGap); doodleGap = false }
                else if (speed > 120 * dp) { trails().scribbleTo(rect.left, rect.top, now, ink().line, doodleGap); doodleGap = false }
                else doodleGap = true
            }
            CompanionKind.NEEDLE -> if (speed > 40 * dp) { point(36f, 10.5f, x, y); trails().threadTo(rect.left, rect.top, now, ink().extra) }
            CompanionKind.BUBBLE -> if (speed > 90 * dp) {
                val d = 17 * dp * size
                trails().bubble(x - vx / speed * d, y - vy / speed * d, now, ink().line)
            }
            CompanionKind.SUN -> {
                val strength = if ((mode == Mode.SCRUB || mode == Mode.REST) && !escaped) scrubber.grown else 0f
                if (strength > 0.01f || trails != null) {
                    val t = if (strength > 0.01f) trails() else trails!!
                    t.flare(strength, x, y, px(selected[0]), selected[1], CompanionColors.flare(host.theme.dark), now)
                }
            }
            else -> Unit
        }
    }

    private fun ink() = view.pictures!!.ink

    /** Puts the view where it belongs and draws it as it looks now. */
    private fun apply() {
        val p = view.pictures ?: return
        look.reset()
        act?.let { Acts.sample(kind, it, actT, look) }
        if (act == Acts.Act.IDLE && kind == CompanionKind.PENCIL) doodleAt(actT / Acts.duration(kind, Acts.Act.IDLE))
        val hidden = !host.surface() || !placed || noRoom
        var alpha = if (hidden) 0f else fade * look.alpha * shownFade
        // B3: with the strip hidden on Home it shows only with a scrub, appearing and fading with the strip.
        if (!host.listShown() && !host.settings.stripShownOnHome) alpha *= scrubber.grown.coerceIn(0f, 1f)
        view.visibility = if (alpha > 0.005f) View.VISIBLE else View.INVISIBLE
        view.alpha = alpha
        val half = p.size / 2f
        var ox = look.dx * dp; var oy = look.dy * dp
        if (kind == CompanionKind.BEE && bob > 0f) oy += 2f * dp * bob * sin(2f * PI.toFloat() * 2f * clockT)
        if (bobbing >= 0f) oy += 3f * dp * sin(PI.toFloat() * bobbing / BOB_S)
        view.translationX = (if (walks) cat.x else x) + ox - half
        view.translationY = (if (walks) cat.y else y) + oy - half
        view.size = size
        view.mirrored = if (walks) cat.mirrored else mirrored()
        view.angle = if (walks) cat.turn else angle + look.angle
        view.scaleX1 = look.scaleX; view.scaleY1 = look.scaleY
        if (pressFor > 0f) { view.scaleX1 *= 0.92f; view.scaleY1 *= 0.92f }
        val speed = hypot(vx, vy)
        view.stretch = if (kind == CompanionKind.BUBBLE && animate) 1f + 0.08f * min(1f, speed / (400 * dp)) else 1f
        view.along = if (view.stretch > 1.002f) atan2(vy, vx) * 180f / PI.toFloat() else 0f
        if (view.stretch <= 1.002f) view.stretch = 1f
        view.rays = look.rays
        view.tail = tail + look.tail
        view.picture = when {
            walks -> cat.pose.ordinal * 4 + cat.picture
            isCat -> 0
            kind == CompanionKind.BEE && (bob > 0.2f || look.wings) -> (clockT * 1000f / 60f).toInt() % 2
            // The needle's own short thread turns with it; while the long one trails behind, that is its thread (QA r27 p3 V1).
            kind == CompanionKind.NEEDLE && trails?.threading == true -> 1
            else -> 0
        }
        view.changed()
        if (trace && mode == Mode.DRAG) dev.cleanroom.launcher.DebugAids.log("WeirCompanion") { // each place it is drawn at, for tools/companion_path.py
            val e = extent(size, if (walks) 0f else angle); val cx = if (walks) cat.x else x; val cy = if (walks) cat.y else y
            "path t=${SystemClock.uptimeMillis()} at=${fmt(cx / dp)},${fmt(cy / dp)} finger=${fmt(fx / dp)},${fmt(fy / dp)} since=${SystemClock.uptimeMillis() - attachedAt} " +
                "clear=${fmt(Placement.distance(u(cx), cy, e, u(fx), fy) / dp)} attached=$dragAttached side=$side angle=${fmt(angle)}"
        }
    }

    private fun doodleAt(p: Float) {
        val r = 13f
        val t = p.coerceIn(0f, 1f)
        when (doodle) {
            0 -> { val a = t * 4f * PI.toFloat(); val rr = r * t; look.dx += rr * cos(a); look.dy += rr * sin(a) } // a spiral
            1 -> { look.dx += -r + 2f * r * t; val z = (t * 5f) % 2f; look.dy += 7f * (if (z < 1f) z else 2f - z) - 3.5f } // a zigzag
            else -> { val a = t * 2f * PI.toFloat(); look.dx += r * sin(a) * 0.9f + 4f * t; look.dy += -r * 0.8f * (1f - cos(a)) * 0.5f } // a loop
        }
    }

    // ------------------------------------------------------------------ rest and idle acts

    /** Nothing moves any more. */
    private fun settled() {
        if (mode == Mode.FREE) Memory.keep(kind.id, x / dp, y / dp)
        if (!fingerDown && idle.next == IdleSchedule.NEVER) idle.settled(SystemClock.uptimeMillis())
        arm()
    }

    private val due = Runnable { onDue() }
    private var armedFor = IdleSchedule.NEVER

    private val acting get() = front.front && animate && placed && host.surface() && !stripGone
    /** B3: with the strip hidden on Home there is nothing to see of it at rest, so nothing is due either. */
    private val stripGone get() = !host.listShown() && !host.settings.stripShownOnHome && scrubber.grown <= 0f

    private fun sleepAt() = if (walks && !slept && !front.saver && cat.state == CatBrain.State.SITTING && !dragging && mode != Mode.SCRUB) idle.end else IdleSchedule.NEVER

    private fun idleAt() = if (randomActs && !front.saver && !fingerDown && !loop.running && act == null && (!walks || cat.state == CatBrain.State.SITTING) &&
        (mode == Mode.REST || mode == Mode.FREE)) idle.due() else IdleSchedule.NEVER

    /** At most one message is pending: the cat's next step or picture, the next idle act, or the cat's bedtime. */
    private fun arm() {
        if (gone) return
        val at = if (!acting) IdleSchedule.NEVER else minOf(if (walks) cat.nextAt else IdleSchedule.NEVER, idleAt(), sleepAt())
        if (at == armedFor && at != IdleSchedule.NEVER && handler.hasCallbacks28()) return
        handler.removeCallbacks(due)
        armedFor = at
        if (at != IdleSchedule.NEVER) handler.postAtTime(due, at)
    }
    private fun Handler.hasCallbacks28() = android.os.Build.VERSION.SDK_INT >= 29 && hasCallbacks(due)

    private fun onDue() {
        armedFor = IdleSchedule.NEVER
        if (!acting) return
        val now = SystemClock.uptimeMillis()
        if (walks && now >= cat.nextAt) {
            if (holdAt >= 0f && moved >= holdAt) return
            val snapped = mode == Mode.DRAG && dragAttached
            if (snapped) { retarget(); leadCat(now) } // the next point of its way round the finger
            moved += CatBrain.STEP_MS / 1000f
            val was = cat.state
            if (cat.tick(now)) {
                frames++
                x = cat.x; y = cat.y
                if (snapped && cat.state == CatBrain.State.SITTING) { retarget(); leadCat(now); x = cat.x; y = cat.y }
                size += (tsize - size) * 0.45f
                if (cat.state == CatBrain.State.SITTING) { size = tsize; if (was != CatBrain.State.SITTING) catSat(now) }
                keepCatOnScreen()
                constrain()
                apply()
            }
        } else if (now >= sleepAt()) { slept = true; cat.yawn(now); apply(); frames++ }
        else if (now >= idleAt()) { idle.acted(now + 1500); idleAct(now) }
        arm()
    }

    private fun catSat(now: Long) {
        if (mode == Mode.FREE) { tx = cat.x; ty = cat.y; Memory.keep(kind.id, cat.x / dp, cat.y / dp) }
        if (!fingerDown && idle.next == IdleSchedule.NEVER) idle.settled(now)
    }

    private fun keepCatOnScreen() {
        val e = extent(size, 0f)
        spot.set(u(cat.x), cat.y)
        Placement.clamp(spot, e, screen())
        cat.x = px(spot.u); cat.y = spot.y; x = cat.x; y = cat.y
    }

    private fun idleAct(now: Long) {
        if (walks) {
            val choices = if (edgeTarget() != null) 3 else 2
            when ((random.nextFloat() * choices).toInt()) {
                0 -> { slept = true; cat.yawn(now) }
                1 -> cat.scratch(now)
                else -> runToEdge(now)
            }
            frames++
            apply()
        } else startAct(Acts.Act.IDLE)
    }

    /** G2: the nearest edge within reach, other than the strip's, and where the cat stands to scratch it. */
    private fun edgeTarget(): Pair<CatBrain.Edge, Placement.Spot>? {
        if (mode != Mode.FREE) return null
        val e = extent(size, 0f)
        val top = host.insetTop.toFloat(); val bottom = (root.height - host.insetBottom).toFloat()
        val w = root.width.toFloat()
        val near = EDGE_NEAR * dp
        val strip = scrubber.leftSide
        val out = 4 * dp * 0.75f
        val found = listOfNotNull(
            Triple(CatBrain.Edge.TOP, cat.y - top, Placement.Spot(cat.x, top + e.top + out)),
            Triple(CatBrain.Edge.BOTTOM, bottom - cat.y, Placement.Spot(cat.x, bottom - e.bottom - out)),
            // Turned to face a side, the drawing's height lies across.
            if (strip) Triple(CatBrain.Edge.RIGHT, w - host.insetRight - cat.x, Placement.Spot(w - host.insetRight - e.top - out, cat.y))
            else Triple(CatBrain.Edge.LEFT, cat.x - host.insetLeft, Placement.Spot(host.insetLeft + e.top + out, cat.y)),
        ).filter { it.second <= near }.minByOrNull { it.second } ?: return null
        val at = found.third
        // Not where the dot button's touch area is in the way.
        if (host.buttonRect(button) && RectF(min(cat.x, at.u) - e.edge, min(cat.y, at.y) - e.top, max(cat.x, at.u) + e.edge, max(cat.y, at.y) + e.bottom).let { RectF.intersects(it, button) }) return null
        return found.first to at
    }

    private fun runToEdge(now: Long) {
        val (edge, at) = edgeTarget() ?: return
        cat.toEdge(edge, at.u, at.y, now)
        x = cat.x; y = cat.y
        apply()
    }

    private fun startAct(a: Acts.Act) {
        if (!animate || isCat) return
        act = a; actT = 0f
        if (a == Acts.Act.IDLE && kind == CompanionKind.PENCIL) { doodle = (random.nextFloat() * 3).toInt(); doodleGap = true }
        loop.wake()
    }

    // ------------------------------------------------------------------ in front

    override fun onFrontChanged() {
        if (!front.front) { halt(); handler.removeCallbacks(due); armedFor = IdleSchedule.NEVER }
        else {
            configure()
            if (shownFade < 1f && view.pictures != null) appear()
            if (idle.next == IdleSchedule.NEVER) idle.settled(SystemClock.uptimeMillis())
        }
        if (front.animations != animationsSeen) { animationsSeen = front.animations; configure() }
        arm()
    }
    private var animationsSeen = true

    /** The first appearance fades in, after Home's first frame. */
    private fun appear() {
        if (!animate) { shownFade = 1f; apply(); return }
        shownFade = 1f
        fade = 0f
        apply()
        loop.wake()
    }

    /** Every movement ends where it was going. */
    private fun halt() {
        if (dragging) release(false)
        gesture = false; observing = false; fingerDown = false
        loop.stop()
        act = null; bobbing = -1f; bob = 0f; pressFor = 0f
        if (fadingOut) { left = crossSide; retarget() }
        fade = 1f; fadingOut = false
        if (walks) {
            val now = SystemClock.uptimeMillis()
            if (cat.target == CatBrain.Target.PLACE) { cat.x = tx; cat.y = ty; size = tsize }
            if (cat.state != CatBrain.State.SLEEPING) cat.sit(now) else cat.still()
            x = cat.x; y = cat.y
        } else if (placed) {
            if (falling && mode == Mode.FREE && kind == CompanionKind.BUBBLE) tx = x
            x = tx; y = ty; size = tsize; falling = false
        }
        angle = restAngle(); tail = 0f; vx = 0f; vy = 0f
        trails?.let { it.clear(); root.removeView(it) }; trails = null
        if (mode == Mode.FREE && placed) Memory.keep(kind.id, x / dp, y / dp)
        apply()
    }

    // ------------------------------------------------------------------ touches (B4, C)

    /** Whether the point is on the companion (its drawn bounds, at least 48 dp each way) at an empty spot. */
    fun covers(px: Float, py: Float) = on(px, py)
    private fun on(px: Float, py: Float): Boolean {
        if (view.visibility != View.VISIBLE || view.alpha < 0.5f || !host.surface()) return false
        val e = extent(size, angle)
        val cx = if (walks) cat.x else x; val cy = if (walks) cat.y else y
        val pu = u(px) - u(cx)
        val halfW = max(e.width / 2f, 24 * dp); val halfH = max(e.height / 2f, 24 * dp)
        val du = pu - (e.center - e.edge) / 2f
        val dy = py - cy - (e.bottom - e.top) / 2f
        return abs(du) <= halfW && abs(dy) <= halfH && host.emptySpot(px, py)
    }

    private fun touchExploring() = ctx.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled

    /** A finger goes down: true when the whole touch is the companion's (Follow on). */
    fun claim(e: MotionEvent): Boolean {
        gesture = false
        if (!follow || touchExploring() || !on(e.x, e.y)) return false
        gesture = true; dragging = false
        pointer = e.getPointerId(0); downX = e.x; downY = e.y; downAt = e.eventTime
        fromBackEdge = false
        if (android.os.Build.VERSION.SDK_INT >= 29) root.rootWindowInsets?.systemGestureInsets?.let { g ->
            fromBackEdge = g.left > 0 && e.x < g.left || g.right > 0 && e.x > root.width - g.right
        }
        return true
    }

    /** The events of a touch [claim] took. */
    fun claimed(e: MotionEvent) {
        if (!gesture) return
        val i = e.findPointerIndex(pointer)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> Unit
            MotionEvent.ACTION_MOVE -> if (i >= 0) {
                if (!dragging && hypot(e.getX(i) - downX, e.getY(i) - downY) > slop) pickup()
                if (dragging) { fx = e.getX(i); fy = e.getY(i); dragTo() }
            }
            MotionEvent.ACTION_POINTER_UP -> if (e.getPointerId(e.actionIndex) == pointer) finish(e)
            MotionEvent.ACTION_UP -> finish(e)
            MotionEvent.ACTION_CANCEL -> { if (dragging) release(fromBackEdge); gesture = false }
        }
    }

    private fun finish(e: MotionEvent) {
        if (dragging) release(false)
        else if (hypot(e.x - downX, e.y - downY) <= slop && e.eventTime - downAt < ViewConfiguration.getLongPressTimeout()) tap()
        gesture = false
    }

    private fun tap() {
        if (!animate) return
        if (walks) { cat.tap(SystemClock.uptimeMillis()); frames++; apply(); arm() } else startAct(Acts.Act.REACT)
    }

    private fun pickup() {
        dragging = true
        originMode = mode; originX = tx; originY = ty
        dragAttached = mode == Mode.REST
        riding = false; originAtRest = dragAttached; above = true
        leaving = 0
        if (dragAttached && scrubber.items.isNotEmpty()) {
            if (y < scrubber.centerY(0, left)) leaving = -1 else if (y > scrubber.centerY(scrubber.items.size - 1, left)) leaving = 1
        }
        mode = Mode.DRAG; falling = false; act = null; bobbing = -1f; attachedAt = SystemClock.uptimeMillis()
        Memory.detached = false
        if (walks) { cat.x = x; cat.y = y; cat.pickup(SystemClock.uptimeMillis()); slept = false; apply(); arm() }
    }

    private fun dragTo() {
        retarget()
        if (!animate) snap()
        else if (walks) {
            if (dragAttached) lead(CatBrain.Target.PLACE, tx, ty) else lead(CatBrain.Target.FINGER, fx, fy)
        }
        constrain()
        apply()
        if (animate && front.front && !walks) loop.wake()
    }

    /** B5; [back]: the system's Back gesture took the touch, so it goes back to where it was picked up. */
    private fun release(back: Boolean) {
        if (!dragging) return
        dragging = false
        val now = SystemClock.uptimeMillis()
        if (back) {
            mode = originMode; tx = originX; ty = originY
            retarget()
            if (!animate) snap() else if (walks) { cat.x = x; cat.y = y; cat.sit(now); x = originX; y = originY; cat.x = x; cat.y = y } else startGravity()
        } else if (dragAttached) {
            mode = Mode.REST
            toRest()
        } else {
            mode = Mode.FREE
            if (walks) {
                cat.release(now); keepCatOnScreen()
                val e = extent(1f, 0f); spot.set(u(cat.x), cat.y); clearOfButton(spot, e)
                cat.x = px(spot.u); cat.y = spot.y; x = cat.x; y = cat.y; tx = x; ty = y; size = 1f
                Memory.keep(kind.id, x / dp, y / dp)
            } else {
                retarget()
                if (!animate) snap() else startGravity()
                Memory.keep(kind.id, tx / dp, ty / dp)
            }
        }
        apply()
        if (animate && front.front && !walks) loop.wake()
        arm()
    }

    private fun endDrag() { if (dragging) { dragging = false; gesture = false } }

    /** Every touch on Home or in the app list, its own or not: idle times, and a tap with Follow off. */
    fun anyTouch(e: MotionEvent) {
        val now = SystemClock.uptimeMillis()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fingerDown = true; idle.touched(now); slept = false
                observing = !follow && animate && on(e.x, e.y)
                if (observing) { downX = e.x; downY = e.y; downAt = e.eventTime }
            }
            MotionEvent.ACTION_MOVE -> if (observing && hypot(e.x - downX, e.y - downY) > slop) observing = false
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (observing && e.actionMasked == MotionEvent.ACTION_UP && e.eventTime - downAt < ViewConfiguration.getLongPressTimeout()) tap()
                observing = false; fingerDown = false
                idle.settled(now)
                arm()
            }
        }
    }

    // ------------------------------------------------------------------ debug (task 018 I)

    fun debugState(): String {
        val e = extent(size, angle)
        val pending = armedFor != IdleSchedule.NEVER
        val cx = if (walks) cat.x else x; val cy = if (walks) cat.y else y
        return "animate=$animate follow=$follow kind=${kind.id} ${if (mode == Mode.FREE || mode == Mode.DRAG && !dragAttached) "detached" else "attached"} mode=$mode " +
            "${if (loop.running) "moving" else "resting"} at=${fmt(cx / dp)},${fmt(cy / dp)} target=${fmt(tx / dp)},${fmt(ty / dp)} " +
            "bounds=${fmt((cx - if (left) e.edge else e.center) / dp)},${fmt((cy - e.top) / dp)},${fmt(e.width / dp)}x${fmt(e.height / dp)} " +
            "size=${fmt(size * kind.fullDp)} angle=${fmt(if (walks) cat.turn else angle)} side=${if (left) "left" else "right"} " +
            "visible=${view.visibility == View.VISIBLE} alpha=${fmt(view.alpha)} " +
            (if (walks) "cat=${cat.state}/${cat.pose}${cat.picture}${if (cat.mirrored) " mirrored" else ""} steps=${cat.steps} " else "") +
            "act=${act ?: "-"} strip=${stripState()} timer=${if (pending) "${armedFor - SystemClock.uptimeMillis()}ms" else "none"} frames=$frames painted=${view.pictures?.painted}"
    }

    /** For the measurements of 018 T6 and T10, in dp: first item top, last item bottom and side, the panel's upper and lower end and side (0 0 0: no panel). */
    private fun stripState(): String {
        val last = scrubber.items.size - 1
        if (last < 0) return "none"
        scrubber.restBounds(0, left, rect); val first = rect.top
        scrubber.restBounds(last, left, rect)
        val over = scrubber.panelBeyond(0, left); val under = scrubber.panelBeyond(last, left)
        return listOf(first, rect.bottom, rect.right, if (over > 0f) first - over else 0f, if (under > 0f) rect.bottom + under else 0f, scrubber.panelSide()).joinToString(",") { fmt(it / dp) }
    }

    private fun fmt(v: Float) = String.format(java.util.Locale.US, "%.1f", v)

    fun debugDetach(xDp: Float, yDp: Float) {
        endDrag()
        mode = Mode.FREE; left = scrubber.leftSide
        x = xDp * dp; y = yDp * dp; tx = x; ty = y; size = 1f; placed = true
        cat.x = x; cat.y = y; cat.sit(SystemClock.uptimeMillis())
        refresh(); startGravity()
        if (animate && !walks) loop.wake()
        Memory.keep(kind.id, tx / dp, ty / dp)
        arm()
    }

    fun debugEmpty(px: Float, py: Float) = host.emptySpot(px, py)

    /** The center, in dp, for a test finger to start a drag on. */
    fun debugCenter(): Pair<Float, Float> = (if (walks) cat.x else x) / dp to (if (walks) cat.y else y) / dp

    /** Task 025 F3: one act, to show that it moves. */
    fun playOnce() { idleAct(SystemClock.uptimeMillis()); apply(); arm() }

    fun debugAct(name: String) {
        val now = SystemClock.uptimeMillis()
        moved = 0f
        when (name) {
            "react" -> tap()
            "idle" -> idleAct(now)
            "yawn" -> { cat.yawn(now); slept = true }
            "scratch" -> cat.scratch(now)
            "edge" -> runToEdge(now)
            "sit" -> cat.sit(now)
        }
        apply(); arm()
    }

    /** Holds any movement once [ms] of it have passed (negative: lets it run again). */
    fun debugHold(ms: Int) {
        holdAt = if (ms < 0) -1f else ms / 1000f
        moved = 0f
        if (ms < 0 && front.front) { if (!walks) loop.wake(); arm() }
    }

    fun debugRandom(seed: Long?, quiet: Long?) {
        if (seed != null) { random = kotlin.random.Random(seed); idle.settled(SystemClock.uptimeMillis()) }
        if (quiet != null) idle.quiet = quiet
        arm()
    }

    /** What is kept for the life of the process (B5). */
    private object Memory {
        var detached = false
        var kind = ""
        var x = 0f
        var y = 0f
        fun keep(id: String, atX: Float, atY: Float) { detached = true; kind = id; x = atX; y = atY }
    }

    companion object {
        const val GAP = 8f
        const val PUSH_GAP = 6f
        const val CLEAR = 24f
        const val EASE_OUT_MS = 200L
        const val SNAP = 72f
        const val LEAVE = 88f
        const val LIFT = 28f
        /** Below the finger, it goes above again once its place there is this far below the strip's first item. */
        const val TURN_BACK = 6f
        /** The way round the finger: seconds, and the largest share of it in one frame. */
        const val ROUND_S = 0.36f
        const val ROUND_STEP = 0.08f
        const val LEAVING_TAU = 0.045f
        /** The longest eased step in one frame of a drag at the strip. */
        const val MOST = 24f
        /** What a snapped companion may be moved up or down at once to keep [CLEAR]. */
        const val NUDGE = 14f
        const val DRAG_SIDE = 34f
        const val DRAG_UP = 38f
        const val REST_GAP = 7f
        /** Where the strip lies on a panel: this far from the panel's edge, although that is more than [REST_GAP] from the letters. */
        const val PANEL_GAP = 2f
        const val SMALLEST = 24f
        const val REACH_HIGH = 12f
        const val BUBBLE_TOP = 70f
        const val PENCIL_UP = 44f
        const val SWAY = 16f
        const val SWAY_S = 4.4f
        const val BOB_S = 0.6f
        const val FADE_HALF = 0.075f
        const val EDGE_NEAR = 120f
        /** Debug builds: the one in the window, for the test helper. */
        var live: CompanionController? = null
    }
}
