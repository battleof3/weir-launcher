package dev.cleanroom.launcher.companion

import android.graphics.RectF
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.list.StripItem
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.ui.HomeFront
import dev.cleanroom.launcher.ui.ScrubberView
import java.time.Duration
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * QA r29 F1 (018 T5): the real controller with a finger that carries the Cat to the strip and then rests. The Cat has to reach its
 * place beside the letters by itself, above the finger or, near the strip's top, below it. One px is one dp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35], qualifiers = "w432dp-h960dp-mdpi")
class CatDragTest {
    private val looper get() = shadowOf(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var strip: ScrubberView
    private lateinit var c: CompanionController
    private var downAt = 0L

    private fun setUp(leftSide: Boolean) {
        val ctx = RuntimeEnvironment.getApplication()
        looper.idleFor(Duration.ofSeconds(3))
        root = FrameLayout(ctx)
        strip = ScrubberView(ctx).apply { this.leftSide = leftSide; items = listOf(StripItem.Favorites) + ('A'..'Z').map { StripItem.Letter(it.toString()) } + StripItem.More }
        root.addView(strip, FrameLayout.LayoutParams(-1, -1))
        root.measure(View.MeasureSpec.makeMeasureSpec(432, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(960, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 432, 960)
        val front = HomeFront(ctx).apply { front = true }
        val host = object : CompanionController.Host {
            override val context get() = ctx
            override val settings = Settings(companion = "cat", companionAnimate = true, companionFollow = true, stripLeft = leftSide)
            override val theme: Theme = Themes.defaultResolved
            override fun surface() = true
            override fun listShown() = false
            override val insetLeft = 0
            override val insetTop = 40
            override val insetRight = 0
            override val insetBottom = 24
            override fun buttonRect(out: RectF) = false
            override fun topAreaBottom(x0: Float, x1: Float) = 0f
            override fun stripColumn(left: Boolean) = 40f
            override fun emptySpot(x: Float, y: Float) = true
            override fun updateFront() { }
        }
        c = CompanionController(host, root, strip, front).apply { randomActs = false }
        idle(1500)
    }

    private fun idle(ms: Long) = looper.idleFor(Duration.ofMillis(ms))
    private fun x(u: Float) = if (strip.leftSide) u else 432f - u
    private val center get() = c.debugCenter()

    private fun event(action: Int, u: Float, y: Float) = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x(u), y, 0).also {
        if (action == MotionEvent.ACTION_DOWN) c.claim(it)
        c.claimed(it); it.recycle()
    }

    /** From (u0, y0) to (u1, y1) at [speed] dp/s, one event every 16 ms. */
    private fun move(u0: Float, y0: Float, u1: Float, y1: Float, speed: Float) {
        val n = (hypot(u1 - u0, y1 - y0) / speed / 0.016f).toInt().coerceAtLeast(1)
        for (i in 1..n) { idle(16); event(MotionEvent.ACTION_MOVE, u0 + (u1 - u0) * i / n, y0 + (y1 - y0) * i / n) }
    }

    /** Puts the Cat at rest at (u, y), away from the strip, and takes hold of it there. */
    private fun pickUpAt(u: Float, y: Float) {
        c.debugDetach(x(u), y)
        idle(1500)
        downAt = SystemClock.uptimeMillis()
        event(MotionEvent.ACTION_DOWN, u, y)
    }

    /** The Cat's drawn bounds around its center, sitting at full size. */
    private val extent: Placement.Ext get() {
        val hull = Art.hull(CompanionKind.CAT); val unit = CompanionKind.CAT.fullDp / CompanionKind.CAT.units; val mid = CompanionKind.CAT.units / 2f
        val us = hull.filterIndexed { i, _ -> i % 2 == 0 }.map { (it - mid) * unit }; val ys = hull.filterIndexed { i, _ -> i % 2 == 1 }.map { (it - mid) * unit }
        val mirrored = CompanionKind.CAT.mirrors && strip.leftSide
        val l = if (mirrored) -us.max() else us.min(); val r = if (mirrored) -us.min() else us.max()
        return if (strip.leftSide) Placement.Ext(-l, r, -ys.min(), ys.max()) else Placement.Ext(r, -l, -ys.min(), ys.max())
    }

    /** Its place: 8 dp from the letters, and 28 dp from the finger above or below. */
    private fun assertAtItsPlace(fu: Float, fy: Float, above: Boolean) {
        val o = Placement.Obstacles(); strip.obstacles(strip.leftSide, o)
        val letters = (0 until o.n).maxOf { o.v[it * 4 + 2] }
        val e = extent
        val want = Placement.Spot(letters + 8f + e.edge, if (above) fy - 28f - e.bottom else fy + 28f + e.top)
        val (cx, cy) = center
        val u = if (strip.leftSide) cx else 432f - cx
        assertTrue("finger $fu,$fy: at $u,$cy instead of ${want.u},${want.y}", hypot(u - want.u, cy - want.y) < 1f)
    }

    private fun eachSide(body: () -> Unit) { for (l in listOf(false, true)) { setUp(l); body(); event(MotionEvent.ACTION_CANCEL, 60f, 500f); c.remove(forget = true) } }

    private val top get() = strip.centerY(0, strip.leftSide)

    /** (b) Picked up on Home and carried level to the strip, where the finger stops. */
    @Test fun carriedLevelToTheStrip() = eachSide {
        for (from in listOf(232f to 650f, 232f to 500f, 312f to 650f)) {
            pickUpAt(from.first, from.second)
            move(from.first, from.second, 62f, from.second, 200f)
            idle(7000)
            assertAtItsPlace(62f, from.second, above = true)
            event(MotionEvent.ACTION_UP, 62f, from.second); idle(4000)
        }
    }

    /** (a) At the strip the finger moves up past the first item: the Cat's place is then below the finger. */
    @Test fun upToTheStripsTop() = eachSide {
        pickUpAt(232f, 450f)
        move(232f, 450f, 62f, 560f, 300f); idle(5000)
        assertAtItsPlace(62f, 560f, above = true)
        val end = top - 46f
        move(62f, 560f, 62f, end, 60f); idle(7000)
        assertAtItsPlace(62f, end, above = false)
        move(62f, end, 62f, 560f, 60f); idle(7000) // and back above it
        assertAtItsPlace(62f, 560f, above = true)
    }

    /** The same in steps, the finger resting after each. */
    @Test fun upInSteps() = eachSide {
        pickUpAt(232f, 450f)
        move(232f, 450f, 62f, 560f, 300f); idle(3000)
        var y = 560f
        while (y > top - 40f) { move(62f, y, 62f, y - 20f, 60f); y -= 20f; idle(2000); assertAtItsPlace(62f, y, y - 28f - extent.bottom >= top) }
    }

    /** From its resting place: out of the letters' column, and to its place as before. */
    @Test fun fromItsRestingPlace() = eachSide {
        idle(3000)
        val (cx, cy) = center; val u = if (strip.leftSide) cx else 432f - cx
        downAt = SystemClock.uptimeMillis(); event(MotionEvent.ACTION_DOWN, u, cy)
        move(u, cy, 62f, 600f, 300f); idle(7000)
        assertAtItsPlace(62f, 600f, above = true)
    }

    @Before fun animationsOn() { android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
}
