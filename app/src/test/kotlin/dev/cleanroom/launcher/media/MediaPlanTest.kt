package dev.cleanroom.launcher.media

import dev.cleanroom.launcher.ui.UiScale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

/** Task 019 A2 to A4: the places in the media controls. */
class MediaPlanTest {
    private val density = 2.5f
    private fun px(dp: Float) = (dp * density).roundToInt()

    /** Home's rows on a screen [screen] dp wide: 40 dp stay free for the strip on the right, and [left] dp for a dot button on the left. */
    private fun plan(step: Int, screen: Int = 432, left: Int = 0): MediaPlan {
        val f = UiScale.STEPS[step]
        val k = f / UiScale.forStep(UiScale.DEFAULT_STEP)
        return MediaPlan.of(px((screen - 40 - left).toFloat()), px(16f + 18f * f), 0, 0, f, screen, density, px(17f * k * 1.15f), px(15.5f * k * 1.15f))
    }

    private fun all(check: (MediaPlan, Float, Int, String) -> Unit) {
        for (step in UiScale.STEPS.indices) for (screen in listOf(360, 432)) for (left in listOf(0, 48))
            check(plan(step, screen, left), UiScale.STEPS[step], screen, "step $step, $screen dp, $left dp on the left")
    }

    @Test fun theTouchTargetsNeverShrink() = all { p, _, _, at ->
        assertEquals(at, px(56f), p.playTarget)
        assertEquals(at, px(48f), p.sideTarget)
        assertTrue(at, p.gap in 0..px(16f))
    }

    @Test fun theSymbolsFollowTheSizeStep() = all { p, f, _, at ->
        assertEquals(at, 30f * f / 1.15f * density, p.playSymbol, 0.01f)
        assertEquals(at, 23f * f / 1.15f * density, p.sideSymbol, 0.01f)
    }

    @Test fun nothingReachesBeyondTheRow() = all { p, _, screen, at ->
        assertTrue(at, p.start >= 0)
        assertTrue(at, p.start + p.width <= px(screen - 40f))
        if (p.above) { assertTrue(at, p.boxH <= p.textH); assertTrue(at, p.boxW + p.textGap < p.width && p.rowW <= p.width) }
        else assertTrue(at, p.boxW + p.textGap + p.rowW <= p.width)
    }

    @Test fun theDefaultHasTheWholeBoxAndTheIconsEdge() {
        val p = plan(UiScale.DEFAULT_STEP)
        assertEquals(px(96f), p.boxW)
        assertEquals(px(72f), p.boxH)
        assertEquals(px(16f + 18f * 1.15f), p.start)
        assertTrue(p.height + px(8f) <= px(124f))
    }

    @Test fun aSquarePictureIsLargerThanBefore() = all { p, f, screen, at ->
        val (w, h) = p.picture(1000, 1000)
        assertEquals(at, w, h)
        assertTrue("$at: $w", w > px(MediaPlan.oldPicture(f, screen)) || p.start == 0)
    }

    /** Home as it is with the strip on the right: its touch areas (72 dp, 4 more beside its own rows) and the dot button's column of 48. */
    private fun home(step: Int, screen: Int, both: Boolean, dotLeft: Boolean, font: Float = 1f): MediaPlan {
        val f = UiScale.STEPS[step]; val k = f / UiScale.forStep(UiScale.DEFAULT_STEP)
        val sideL = maxOf(if (both) 24f else 0f, if (dotLeft) 48f else 0f); val sideR = if (dotLeft) 40f else 48f
        return MediaPlan.of(px(screen - sideL - sideR), px(28f), if (both) px(maxOf(0f, 72f - sideL)) else 0, px(76f - sideR), f, screen, density,
            px(16.4f * k * 1.15f * font), px(15.2f * k * 1.15f * font))
    }

    @Test fun aNarrowScreenKeepsAUsablePictureAndTheTargets() {
        for (screen in listOf(320, 340, 360, 432)) for (step in UiScale.STEPS.indices) for (both in listOf(false, true)) for (dotLeft in listOf(false, true)) for (font in listOf(1f, 1.3f, 2f)) {
            val p = home(step, screen, both, dotLeft, font); val at = "$screen dp, step $step, both $both, button left $dotLeft, font $font"
            val (w, h) = p.picture(1000, 1000)
            assertEquals(at, w, h)
            assertTrue("$at: ${w / density}", w >= px(MediaPlan.oldPicture(UiScale.STEPS[step], screen)))
            assertEquals(at, px(56f), p.playTarget); assertEquals(at, px(48f), p.sideTarget)
            assertTrue(at, p.gap in 0..px(16f))
            assertTrue(at, p.rowW <= p.width)
            assertTrue("$at: text ${(p.width - w - p.textGap) / density}", p.width - w - p.textGap >= px(72f))
            for ((aw, ah) in listOf(1600 to 900, 900 to 1600, 3000 to 1000)) {
                val (pw, ph) = p.picture(aw, ah)
                // Beside the buttons, or wholly above them.
                assertTrue(at, pw + p.textGap + p.rowW <= p.width || ph <= p.textH)
            }
        }
    }

    /** Task 020 T10, dot button on the right: the rows as 020 lays them, and the pictures of 0.7.0, strip on both edges / on one. */
    @Test fun aSquarePictureIsAtMostTwoDpSmallerThanInTheReleaseBefore() {
        val table = mapOf(320 to listOf(43f to 40f, 55f to 50f, 72f to 52f), 340 to listOf(43f to 54f, 55f to 51f, 72f to 52f),
            360 to listOf(49f to 56f, 48f to 70f, 71f to 66f), 432 to listOf(56f to 56f, 72f to 72f, 94f to 94f))
        for ((screen, steps) in table) for ((i, was) in steps.withIndex()) for (both in listOf(true, false)) {
            val step = listOf(0, UiScale.DEFAULT_STEP, UiScale.STEPS.lastIndex)[i]
            val f = UiScale.STEPS[step]; val k = f / UiScale.forStep(UiScale.DEFAULT_STEP)
            val p = MediaPlan.of(px(screen - 48f), px(48f), if (both) px(44f) else 0, px(28f), f, screen, density, px(16.4f * k * 1.15f), px(15.2f * k * 1.15f))
            val w = p.picture(1000, 1000).first / density
            assertTrue("$screen dp, step $step, both $both: $w", w >= (if (both) was.first else was.second) - 2f)
        }
    }

    /** Task 026 A3 and T6: beside the smaller icons every part keeps its size, the texts' width too, and the buttons their place. */
    @Test fun withSmallerIconsThePartsKeepTheirSizes() {
        for (screen in listOf(320, 360, 432)) for (step in UiScale.STEPS.indices) for (left in listOf(0, 48)) for (font in listOf(1f, 1.3f, 2f)) for (later in listOf(0.5f, 4.5f)) {
            val f = UiScale.STEPS[step]; val k = f / UiScale.forStep(UiScale.DEFAULT_STEP)
            val row = px(screen - 40f - left); val wide = px(48f - left / 6f); val inset = wide + px(later * k)
            val t = px(16.4f * k * 1.15f * font); val a = px(15.2f * k * 1.15f * font)
            val was = MediaPlan.of(row, wide, 0, 0, f, screen, density, t, a); val p = MediaPlan.near(row, inset, wide, 0, 0, f, screen, density, t, a)
            val at = "$screen dp, step $step, left $left, font $font, $later"
            assertEquals(at, listOf(was.boxW, was.boxH, was.textH, was.gap, was.height, was.above, was.start + was.width), listOf(p.boxW, p.boxH, p.textH, p.gap, p.height, p.above, p.start + p.width))
            fun texts(m: MediaPlan) = m.width - m.picture(1000, 1000).first - m.textGap
            assertTrue("$at: ${texts(p)} for ${texts(was)}", texts(was) - texts(p) in 0..px(1f))
        }
    }

    @Test fun picturesKeepTheirShapeUpToTwoToOne() = all { p, _, _, at ->
        for ((w, h) in listOf(1000 to 1000, 1600 to 900, 900 to 1600, 1000 to 500, 1200 to 400, 400 to 1200)) {
            val (pw, ph) = p.picture(w, h)
            assertTrue(at, pw <= p.boxW && ph <= p.boxH && (pw == p.boxW || ph == p.boxH))
            val shape = (w.toFloat() / h).coerceIn(0.5f, 2f)
            assertTrue("$at $w x $h: $pw x $ph", abs(pw - ph * shape) <= shape.coerceAtLeast(1f))
        }
    }

    @Test fun theGapsShrinkBeforeThePictureAndThePictureBeforeTheStartMoves() {
        fun of(row: Float) = MediaPlan.of(px(row), px(40f), 0, 0, 1.15f, 432, density, px(17f), px(16f))
        val seen = (420 downTo 240 step 4).map { of(it.toFloat()) }
        for (p in seen) {
            if (p.boxW < px(96f)) assertTrue(p.gap <= 1)
            if (p.start < px(40f)) assertTrue(p.boxW < px(96f))
        }
        assertTrue(seen.any { it.start < px(40f) })
    }

    @Test fun aLongTitleGetsItsSecondLineOnlyWhereTheHeightAllowsIt() {
        fun h(line: Int) = MediaPlan.of(px(392f), px(37f), 0, 0, 1.15f, 432, density, px(line.toFloat()), px(16f))
        assertEquals(px(17f) * 2 + px(16f), h(17).textH)
        assertEquals(px(30f) + px(16f), h(30).textH) // the largest system font: one line of each, and the controls grow
    }

    @Test fun croppingTakesTheMiddle() {
        assertArrayEquals(intArrayOf(300, 0, 600, 300), MediaArt.crop(1200, 300, 200, 100))
        assertArrayEquals(intArrayOf(0, 300, 300, 600), MediaArt.crop(300, 1200, 100, 200))
        assertArrayEquals(intArrayOf(0, 0, 500, 500), MediaArt.crop(500, 500, 180, 180))
    }
}
