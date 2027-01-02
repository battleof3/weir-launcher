package dev.cleanroom.launcher.preview

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.HomeActivity
import dev.cleanroom.launcher.settings.SettingsScroll
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.SurfaceKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import kotlin.math.ceil

/**
 * Task 025 F: a settings page that turns transparent while a control changes something on Home. The window holds three layers ([stage]): Home
 * as a picture ([HomeBehind]), the page [root], and what stays of the page. The page fades as a whole; the control in use is drawn once
 * more above it, from the page itself, at its own place. So nothing is rebuilt, and the control goes on taking its touches where it stands.
 */
class LivePreview(internal val a: ComponentActivity, private val root: View, private val scroll: SettingsScroll, private val theme: () -> Theme) {
    /** One change by one control. */
    internal class Use(
        /** What tells controls apart: the same one again keeps the page transparent (F2). */
        val key: String,
        val scene: HomeActivity.Scene,
        /** The control: it stays drawn and takes touches. Asked every time, because rows are built again when their value changes. */
        val control: () -> View?,
        /** Its row, when that stands right above and is drawn with it; else [caption] names the setting. */
        val head: () -> View? = { null },
        val caption: CharSequence? = null,
        /** What stays where it is on the screen while the page around it changes. */
        val anchor: () -> View?,
        /** Where that stood in the window before the change. */
        val at: Int,
        val slider: Boolean = false,
        /** Room beside a control that has none of its own. */
        val around: Int = 0,
        /** Task 032 D3: what closes Home instead of standing there for a while, asked for every time it plays; the page comes back after it. [hold] is then the wait before it. */
        val lock: (() -> Pair<dev.cleanroom.launcher.lock.LockStyle, Long>?)? = null,
        val hold: Long = if (slider) SLIDER_MS else CHOICE_MS,
        val notice: Samples.Notice? = null,
        /** A movement that shows itself once (F3). */
        val once: String? = null,
        /** Asked once Home has the new value: whether there is anything to see. */
        val worth: (HomeActivity) -> Boolean = { true },
        /** How long a change that can't be seen yet may still become one: icons are drawn off the main thread. */
        val give: Long = 0,
        /** Whether what the value needs has been loaded (an icon pack). */
        val ready: () -> Boolean = { true },
        /** Says that it takes longer, and later that it is done. */
        val slow: (Boolean) -> Unit = {},
        /** Runs while the page can't be seen, right before it comes back: a section that closes. Always runs, once. */
        val then: (() -> Unit)? = null,
    ) {
        internal var ran = false
        internal fun finish() { if (!ran) { ran = true; then?.invoke() } }
    }

    private val behind = HomeBehind(a)
    private val pieces = Pieces(a)
    val stage: FrameLayout = object : FrameLayout(a) {
        override fun onDescendantInvalidated(child: View, target: View) {
            super.onDescendantInvalidated(child, target)
            if (child === root && use != null && target !== root) pieces.invalidate()
        }
    }.apply {
        addView(behind.holder, FrameLayout.LayoutParams(-1, -1))
        addView(root, FrameLayout.LayoutParams(-1, -1))
        addView(pieces, FrameLayout.LayoutParams(-1, -1))
    }

    /** The control in use, from the first transparent frame until the page is back. */
    private var use: Use? = null
    /** A change that waits for Home to be able to show it. */
    private var waiting: Use? = null
    private var waitingSince = 0L
    private var saidSlow = false
    private var leaving = false
    private var fingerDown = false
    private var swallow = false
    private var anchorY = 0
    private var fade: ValueAnimator? = null
    private var pageGround: Int = 0
    /** Debug builds hold the transparent state for pictures (025 K). */
    var held = false
        set(v) { field = v; if (!v && use != null) arm() }
    /** The transparent state began or ended (the wallpaper confirmation and tests follow it). */
    var onChange: (Boolean) -> Unit = {}

    /** The page can't be seen, or is on its way there or back. */
    val showing get() = use != null
    val home: HomeActivity? get() = behind.home
    /** What is changing now is changed by a finger, not by a key or a screen reader's action. */
    val byFinger get() = fingerDown || SystemClock.uptimeMillis() - touchedAt < 100

    init {
        a.window.setFormat(PixelFormat.TRANSLUCENT) // from the start: a later change would make a new surface
        pieces.visibility = View.GONE
    }

    // ------------------------------------------------------------------ the window

    /** The page's look changed ([ThemeKit.applyWindow] has just put its color on the window): the page carries its own ground. */
    fun ground(t: Theme) {
        pageGround = t.colors.background
        root.setBackgroundColor(pageGround)
        if (behind.home != null) clearWindow()
        if (use != null) { bars(home = true); pieces.look(theme()) }
    }

    private fun clearWindow() {
        a.window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        a.window.setBackgroundDrawable(ColorDrawable(0)) // the wallpaper; the page and Home draw everything else
    }

    private fun bars(home: Boolean) {
        val p = alone
        if (!home || p == null) { SurfaceKit.bars(a.window, if (home) dev.cleanroom.launcher.theme.ThemeManager.current else theme()); return }
        // A picture alone: the bars' symbols go by what is behind them, not by the theme (QA r42 part A).
        androidx.core.view.WindowCompat.getInsetsController(a.window, a.window.decorView).run { isAppearanceLightStatusBars = p.first; isAppearanceLightNavigationBars = p.second }
    }
    private var alone: Pair<Boolean, Boolean>? = null

    // ------------------------------------------------------------------ when

    /** F6: whether the page may turn transparent at all now. */
    fun may(): Boolean = !a.isFinishing && !a.isDestroyed && resumed && !reader() && !a.isInMultiWindowMode
    private var resumed = false
    private val am = a.getSystemService(AccessibilityManager::class.java)
    private fun reader() = am?.isTouchExplorationEnabled == true

    fun onResume() { resumed = true; DebugAids.livePage(this) }
    fun onPause() { resumed = false; drop(); if (use != null) opaque() }
    /** What F needs is let go when the user leaves (J), also for a page that has no use for it; it is made again with the next one. */
    fun leave() { drop(); opaque(); behind.close(); stage.removeCallbacks(prepare) }
    fun onStop() = leave()

    private val prepare = object : Runnable {
        override fun run() {
            if (!may() || behind.home != null) return
            if (fingerDown || SystemClock.uptimeMillis() - touchedAt < QUIET_MS) { stage.postDelayed(this, QUIET_MS); return }
            build()
        }
    }
    private var touchedAt = 0L

    /** A page that uses the preview was opened: Home is made ready once the page is there and the user pauses. */
    fun prepare() { stage.removeCallbacks(prepare); if (behind.home == null) stage.postDelayed(prepare, PREPARE_MS) }

    private fun build(): PreviewHome? {
        if (behind.home != null) return behind.home
        val t = SystemClock.uptimeMillis()
        val h = behind.build() ?: return null
        clearWindow()
        DebugAids.log("WeirPreview") { "built in ${SystemClock.uptimeMillis() - t} ms" }
        return h
    }

    /** The setting's control changed something. Returns whether the page turns transparent for it, or will as soon as Home can show it. */
    internal fun changed(u: Use): Boolean {
        if (!may()) { u.finish(); return false }
        val now = use
        if (now != null && !leaving && now.key == u.key) { // the same control again (F2)
            use = u
            place(); arm()
            stage.post { behind.home?.let { h -> if (!h.outdated) { if (now.scene != u.scene || u.notice != null) h.stand(u.scene, u.notice); u.once?.let(h::moveOnce) } else { waiting = u; waitingSince = SystemClock.uptimeMillis(); tryShow() } } }
            return true
        }
        if (now != null) opaque()
        val again = waiting?.key == u.key
        if (!again) drop()
        if (build() == null) { u.finish(); return false }
        waiting = u
        if (again) return true
        waitingSince = SystemClock.uptimeMillis(); saidSlow = false
        anchorY = u.at
        // Home follows the settings by itself, in messages that are on their way already.
        stage.post(tryShow)
        return true
    }

    /** The value has no place among the settings yet: a finger is choosing a color (028 C). */
    fun wear(t: Theme) { if (use != null) behind.home?.wear(t) }

    private val tryShow = Runnable { tryShow() }
    private fun tryShow() {
        val u = waiting ?: return
        if (!may()) { drop(); return }
        var h = behind.home
        if (h != null && h.outdated) { behind.close(); h = build() }
        if (h == null) { drop(); return }
        val late = SystemClock.uptimeMillis() - waitingSince
        if (!h.settled || !u.ready()) {
            if (late > PATIENCE_MS) { drop(); return }
            if (late > SLOW_MS && !saidSlow) { saidSlow = true; u.slow(true) }
            stage.postOnAnimation(tryShow)
            return
        }
        if (saidSlow) { saidSlow = false; u.slow(false) }
        h.coveredFrom = if (u.scene == HomeActivity.Scene.STRIP || u.scene == HomeActivity.Scene.STRIP_LINE) pieces.topOf(u) else 0
        h.stand(u.scene, u.notice)
        if (late < u.give && !u.worth(h)) { stage.postDelayed(tryShow, 30); return }
        if (!u.worth(h)) { DebugAids.log("WeirPreview") { "nothing to see ${u.key}" }; drop(); return }
        waiting = null
        if (use != null) { arm(); return } // a new Home for another size, below a page that is transparent already
        show(u, h)
    }

    /** A change that still waits isn't shown any more. */
    private fun drop() {
        stage.removeCallbacks(tryShow)
        val u = waiting ?: return
        waiting = null
        if (saidSlow) { saidSlow = false; u.slow(false) }
        if (u !== use) u.finish()
    }

    // ------------------------------------------------------------------ out and back

    private fun show(u: Use, h: PreviewHome) {
        use = u; leaving = false; seenAt.setEmpty()
        behind.holder.visibility = View.VISIBLE
        h.seen = true
        pieces.look(theme()); pieces.old = null; pieces.visibility = if (u.control() == null) View.GONE else View.VISIBLE
        stage.viewTreeObserver.addOnPreDrawListener(hold)
        a.window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener(focus)
        scroll.locked = true
        bars(home = true)
        onChange(true)
        DebugAids.log("WeirPreview") { "transparent ${u.key} ${u.scene} after ${SystemClock.uptimeMillis() - waitingSince} ms" }
        fadeTo(GONE, OUT_MS) { out = true; place() }
        u.once?.let(h::moveOnce)
        arm()
    }

    private val timer = Runnable { back() }
    private var closing: dev.cleanroom.launcher.lock.LockPlayer? = null
    private val close = object : Runnable {
        override fun run() {
            val u = use ?: return
            if (!out) { stage.postOnAnimation(this); return } // it starts once the page is gone
            val (style, ms) = u.lock?.invoke() ?: run { back(); return }
            closing = behind.home?.lockPicture(style, ms)?.also { p ->
                p.onDark = { dev.cleanroom.launcher.lock.LockPlayer.darkBars(a.window) }
                p.show { closing = null; back() }
            }
            DebugAids.log("WeirPreview") { "plays $style, $ms ms" }
        }
    }
    private fun disarm() {
        stage.removeCallbacks(timer); stage.removeCallbacks(close)
        closing?.let { closing = null; it.whole(); if (use != null) bars(home = true) }
    }
    /** The time until the page comes back, from now; a finger that is down holds it. */
    private fun arm() {
        disarm()
        val u = use ?: return
        if (fingerDown || held || leaving) return
        if (u.lock != null) { stage.postDelayed(close, u.hold); return }
        stage.postDelayed(timer, wait(u.hold))
    }

    /** F2: a longer time to take action, set in the system, counts. */
    private fun wait(ms: Long): Long = if (Build.VERSION.SDK_INT < 29 || ms == STAYS) ms.coerceAtMost(STAYS)
        else maxOf(ms, am?.getRecommendedTimeoutMillis(ms.toInt(), AccessibilityManager.FLAG_CONTENT_CONTROLS)?.toLong() ?: ms)

    /** The page comes back. Returns whether it was away. */
    fun back(): Boolean {
        val u = use ?: return false
        if (leaving) return true
        disarm()
        leaving = true; whole()
        drop()
        if (u.then != null) { pieces.keepPicture(); u.finish() }
        bars(home = false)
        fadeTo(1f, BACK_MS) { opaque() }
        return true
    }

    /** At once, whatever was under way. */
    private fun opaque() {
        disarm()
        fade?.cancel(); fade = null
        root.alpha = 1f; whole()
        val u = use ?: return
        use = null; leaving = false; swallow = fingerDown
        u.finish()
        behind.home?.let { it.seen = false; }
        behind.holder.visibility = View.INVISIBLE
        pieces.visibility = View.GONE; pieces.old = null
        stage.viewTreeObserver.removeOnPreDrawListener(hold)
        a.window.decorView.viewTreeObserver.removeOnGlobalFocusChangeListener(focus)
        scroll.locked = false
        bars(home = false)
        onChange(false)
        DebugAids.log("WeirPreview") { "opaque ${u.key}" }
    }

    /** The page has faded out: only the control's part of it is still there for services that look for views (not for the eye, see [GONE]). */
    private var out = false
    private fun whole() { out = false; root.clipBounds = null }

    private fun fadeTo(to: Float, ms: Long, end: () -> Unit) {
        fade?.cancel(); fade = null
        if (!Motion.enabled(a)) { root.alpha = to; pieces.fade(1f - to, leaving); end(); return }
        fade = ValueAnimator.ofFloat(root.alpha, to).apply {
            duration = ms
            addUpdateListener { root.alpha = it.animatedValue as Float; pieces.fade(1f - root.alpha, leaving) }
            addListener(object : AnimatorListenerAdapter() {
                private var off = false
                override fun onAnimationCancel(x: Animator) { off = true }
                override fun onAnimationEnd(x: Animator) { if (!off) { fade = null; end() } }
            })
            start()
        }
    }

    // ------------------------------------------------------------------ touches and keys

    /** First look at every touch of the window. True: it is used up here and reaches nothing. */
    fun onTouch(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fingerDown = true; touchedAt = ev.eventTime; swallow = false
                val u = use
                if (u == null) { if (waiting?.control?.invoke()?.let { inside(it, ev) } == false) drop() } // the same control goes on
                else if (!leaving && hits(u, ev)) disarm()
                else if (u.hold == STAYS && !leaving) { swallow = true; outside(ev) }
                else { swallow = true; back() }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                fingerDown = false; touchedAt = ev.eventTime
                if (swallow) { if (use?.hold == STAYS) outside(ev); swallow = false; return true }
                arm()
            }
            MotionEvent.ACTION_MOVE -> if (swallow && use?.hold == STAYS) outside(ev)
        }
        return swallow
    }
    /** For a state that stays (025 G4): gets the touches beside the control, which do nothing else. */
    var outside: (MotionEvent) -> Unit = {}
    /** For a state that stays: [v] in place of the system's wallpaper, below Home or [alone]. */
    fun under(v: View?, alone: Boolean = false) {
        behind.under(v, alone)
        this.alone = (v as? dev.cleanroom.launcher.wallpaper.BackdropView)?.takeIf { alone }?.lightEnds()
        if (use != null && !leaving) bars(home = true)
    }

    private val at = IntArray(2)
    private fun inside(v: View, ev: MotionEvent): Boolean {
        if (!v.isAttachedToWindow) return false
        v.getLocationInWindow(at)
        return ev.x >= at[0] && ev.x < at[0] + v.width && ev.y >= at[1] && ev.y < at[1] + v.height
    }
    /** Where the control was seen last, in the window: a row that is just being built again has no place of its own yet. */
    private val seenAt = Rect()
    private fun hits(u: Use, ev: MotionEvent): Boolean {
        val v = u.control()
        return if (v != null && v.isLaidOut && v.height > 0 && !v.isLayoutRequested) inside(v, ev) else seenAt.contains(ev.x.toInt(), ev.y.toInt())
    }
    private fun top(v: View): Int { v.getLocationInWindow(at); return at[1] }

    /** The keyboard's focus went to another control (F6). Looked at once rows that were built again have it back. */
    private val focus = ViewTreeObserver.OnGlobalFocusChangeListener { _, _ -> stage.removeCallbacks(focusLook); stage.postDelayed(focusLook, 60) }
    private val focusLook = Runnable {
        val u = use ?: return@Runnable
        val f = a.currentFocus ?: return@Runnable
        if (leaving || f.isInTouchMode || f === scroll) return@Runnable
        val c = u.control() ?: return@Runnable
        var v: View? = f
        while (v != null && v !== c) v = v.parent as? View
        if (v == null) back()
    }

    // ------------------------------------------------------------------ the control's place

    private val hold = ViewTreeObserver.OnPreDrawListener {
        val u = use
        val v = u?.anchor?.invoke()
        if (v != null && v.isAttachedToWindow && v.height > 0) (top(v) - anchorY).let { if (it != 0) scroll.scrollBy(0, it) }
        place()
        true
    }

    private fun place() {
        val u = use ?: return
        if (leaving && u.ran) return
        val v = u.control()?.takeIf { it.isAttachedToWindow && it.height > 0 } ?: return
        val r = Rect()
        v.getLocationInWindow(at); r.set(at[0], at[1], at[0] + v.width, at[1] + v.height); seenAt.set(r)
        val h = u.head()?.takeIf { it.isAttachedToWindow && it.height > 0 }
        if (h != null) { h.getLocationInWindow(at); r.union(at[0], at[1], at[0] + h.width, at[1] + h.height) }
        stage.getLocationInWindow(at)
        r.offset(-at[0], -at[1])
        if (u.around > 0) r.inset(-u.around, 0)
        pieces.put(r, if (h == null) u.caption else null)
        if (out && root.clipBounds != r) root.clipBounds = r
    }

    /** What stays of the page: the control on the card's own color, with the setting's name joined to it where its row is elsewhere. */
    private inner class Pieces(c: Context) : View(c) {
        private val box = Rect()
        private val shape = RectF()
        private val path = Path()
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = c.dp(1f) }
        private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG)
        private var caption: CharSequence? = null
        private var words: CharSequence = ""
        private var strip = 0
        private var radius = 0f
        private var edge = 0
        private var out = 0f
        /** The control as it was, while its section is gone already and the page fades in. */
        var old: Bitmap? = null
            set(v) { field = v; invalidate() }

        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

        fun look(t: Theme) {
            fill.color = HomeKit.cardColor(t); line.color = HomeKit.cardEdge(t) ?: t.colors.divider; edge = line.alpha
            ink.color = t.colors.textPrimary; ink.typeface = ThemeKit.typeface(context, t.type.medium)
            ink.textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, t.type.secondarySp, resources.displayMetrics)
            radius = ThemeKit.dp(context, t.shapes.cardDp).coerceAtMost(dp(20f))
            invalidate()
        }

        private fun strip() = ceil(ink.descent() - ink.ascent()).toInt() + dpi(16f)
        /** Where what stays of the page for [u] will begin in the window; 0: nothing stays. */
        fun topOf(u: Use): Int {
            look(theme())
            val v = u.head()?.takeIf { it.isLaidOut } ?: u.control()?.takeIf { it.isLaidOut && it.height > 0 } ?: return 0
            return (top(v) - if (u.head() == null && u.caption != null) strip() else 0).coerceAtLeast(1)
        }

        fun put(r: Rect, name: CharSequence?) {
            if (r == box && name == caption) return
            box.set(r); caption = name
            strip = if (name == null) 0 else strip()
            words = if (name == null) "" else TextUtils.ellipsize(name, ink, (r.width() - dp(32f)).coerceAtLeast(1f), TextUtils.TruncateAt.END)
            shape.set(r.left.toFloat(), (r.top - strip).toFloat(), r.right.toFloat(), r.bottom.toFloat())
            invalidate()
        }

        fun fade(o: Float, back: Boolean) { out = o; alpha = if (back && old != null) o else 1f; invalidate() }

        fun keepPicture() {
            old = try {
                Bitmap.createBitmap(box.width().coerceAtLeast(1), box.height().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { b ->
                    val c = Canvas(b); c.translate(-box.left.toFloat(), -box.top.toFloat()); root.draw(c)
                }
            } catch (_: Exception) { null } // a picture that only the GPU can draw: the control goes at once
        }

        override fun onDraw(c: Canvas) {
            if (box.isEmpty || use == null) return
            if (leaving && use?.ran == true && old == null) return
            path.rewind(); path.addRoundRect(shape, radius, radius, Path.Direction.CW) // theme-ok: the theme's own radius
            c.save()
            c.clipPath(path)
            if (strip > 0) {
                // The name comes with the fade: what it covers is a row of the page until then.
                val a = (255 * out).toInt()
                fill.alpha = a; ink.alpha = a
                c.drawRect(shape.left, shape.top, shape.right, shape.top + strip, fill)
                val w = ink.measureText(words, 0, words.length)
                val x = if (root.layoutDirection == LAYOUT_DIRECTION_RTL) shape.right - dp(16f) - w else shape.left + dp(16f)
                c.drawText(words, 0, words.length, x, shape.top + dp(10f) - ink.ascent(), ink)
                fill.alpha = 255
            }
            c.clipRect(box)
            c.drawRect(box, fill)
            val o = old
            if (o != null) c.drawBitmap(o, box.left.toFloat(), box.top.toFloat(), null) else root.draw(c)
            c.restore()
            line.alpha = (edge * out).toInt()
            c.drawPath(path, line)
        }
    }

    companion object {
        const val SLIDER_MS = 600L
        const val CHOICE_MS = 1500L
        const val TILT_MS = 3000L
        /** Until the user answers (025 G4). */
        const val STAYS = 86_400_000L
        const val OUT_MS = 150L
        const val BACK_MS = 200L
        /** Too little to be seen; at 0 the system would count the control in use as invisible too. */
        private const val GONE = 0.001f
        /** After a page was opened: it is drawn and its opening motion is over. */
        private const val PREPARE_MS = 350L
        private const val QUIET_MS = 250L
        /** From here on the row says that it is being prepared. */
        private const val SLOW_MS = 200L
        private const val PATIENCE_MS = 20_000L
    }
}
