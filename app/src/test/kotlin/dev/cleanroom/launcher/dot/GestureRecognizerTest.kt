package dev.cleanroom.launcher.dot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fake clock with timers, advanced explicitly. */
class FakeEnv : DotScheduler {
    var t = 0L
    private class Job(val at: Long, val task: Runnable, var live: Boolean = true)
    private val jobs = ArrayList<Job>()
    override fun now() = t
    override fun post(delayMs: Long, task: Runnable): Any = Job(t + delayMs, task).also { jobs.add(it) }
    override fun cancel(token: Any) { (token as Job).live = false }
    fun advance(ms: Long) {
        val end = t + ms
        while (true) {
            val j = jobs.filter { it.live && it.at <= end }.minByOrNull { it.at } ?: break
            j.live = false; t = j.at; j.task.run()
        }
        t = end
    }
}

class Rec : DotOutput {
    val log = ArrayList<String>()
    override fun run(gesture: Gesture) { log.add("run:${gesture.id}") }
    override fun openMenu() { log.add("menu") }
    override fun tick() { log.add("tick") }
    override fun halo(bright: Boolean) { log.add(if (bright) "halo:bright" else "halo:soft") }
    override fun shake() { log.add("shake") }
    override fun preview(gesture: Gesture?) { log.add("preview:${gesture?.id ?: "normal"}") }
    fun runs() = log.filter { it.startsWith("run:") }
}

class GestureRecognizerTest {
    private val slop = 10f
    private val cfg = DotConfig(slop, 100f, 400, 300)
    private val env = FakeEnv()
    private val out = Rec()
    private val assignedSet = HashSet<Gesture>()
    private val r = DotGestureRecognizer(cfg, env, { it in assignedSet }, out)

    private fun assign(vararg g: Gesture) { assignedSet.addAll(g) }
    private fun down(x: Float = 0f, y: Float = 0f) = r.onDown(x, y)

    // ---- direction (criterion 9)
    @Test fun directionByDominantAxisTieIsVertical() {
        assertEquals(Gesture.SWIPE_RIGHT, Gesture.swipeFor(11f, 10f))
        assertEquals(Gesture.SWIPE_LEFT, Gesture.swipeFor(-11f, 10f))
        assertEquals(Gesture.SWIPE_DOWN, Gesture.swipeFor(10f, 10f))
        assertEquals(Gesture.SWIPE_UP, Gesture.swipeFor(10f, -10f))
        assertEquals(Gesture.SWIPE_UP, Gesture.swipeFor(-3f, -4f))
    }

    @Test fun swipeDownEndingAlongBottomEdgeRunsSwipeDown() {
        assign(Gesture.SWIPE_DOWN, Gesture.SWIPE_RIGHT)
        down(0f, 0f)
        r.onMove(5f, 40f); r.onMove(30f, 60f)
        env.advance(30)
        r.onUp(40f, 60f, 5000f) // fast sideways at release, but more total downward movement
        assertEquals(listOf("run:swipe_down"), out.runs())
    }

    // ---- commit rules (criteria 10, 11, 12)
    @Test fun slowDragBeyondThreeSlopsRuns() {
        assign(Gesture.SWIPE_LEFT)
        down(100f, 100f)
        for (i in 1..8) { r.onMove(100f - i * 5f, 100f); env.advance(20) }
        env.advance(100)
        r.onUp(60f, 100f, 0f) // 40 px > 3 * 10
        assertEquals(listOf("run:swipe_left"), out.runs())
    }

    @Test fun twoSlopsSlowLiftDoesNothing() {
        assign(Gesture.TAP, Gesture.SWIPE_UP)
        down()
        r.onMove(0f, -10f); r.onMove(0f, -15f); r.onMove(0f, -20f)
        env.advance(50)
        r.onUp(0f, -20f, 10f)
        env.advance(2000)
        assertTrue(out.runs().isEmpty())
        assertTrue("menu" !in out.log)
    }

    @Test fun flingCommitsEvenWhenShort() {
        assign(Gesture.SWIPE_UP)
        down(); r.onMove(0f, -14f)
        r.onUp(0f, -14f, 500f)
        assertEquals(listOf("run:swipe_up"), out.runs())
    }

    @Test fun unassignedSwipeDoesNothingAndNoTapFallback() {
        assign(Gesture.TAP)
        down(); r.onMove(-40f, 0f); env.advance(20)
        r.onUp(-40f, 0f, 900f)
        env.advance(1000)
        assertTrue(out.runs().isEmpty())
    }

    @Test fun smallWiggleWithinSlopIsATap() {
        assign(Gesture.TAP)
        down(); r.onMove(5f, 5f); env.advance(80); r.onUp(5f, 5f, 0f)
        assertEquals(listOf("run:tap"), out.runs())
    }

    // ---- taps and long press (criteria 14, 16, 22)
    @Test fun tapRunsAtOnceWithoutDoubleTapAssigned() {
        assign(Gesture.TAP)
        down(); env.advance(100); r.onUp(0f, 0f, 0f)
        assertEquals(listOf("run:tap"), out.runs())
    }

    @Test fun tapWithNothingAssignedStillReportsTapForThePicker() {
        down(); env.advance(100); r.onUp(0f, 0f, 0f)
        assertEquals(listOf("run:tap"), out.runs())
        assertTrue("preview:tap" !in out.log)
    }

    @Test fun plainLongPressOpensMenuWhileFingerDown() {
        down(); env.advance(399)
        assertTrue("menu" !in out.log)
        env.advance(2)
        assertEquals(listOf("tick", "shake", "halo:bright", "menu"), out.log) // 003 A05.7: same feedback as hold for menu
        r.onUp(0f, 0f, 0f); env.advance(1000)
        assertEquals(listOf("tick", "shake", "halo:bright", "menu"), out.log)
    }

    @Test fun releaseJustBeforeLongPressTimeoutIsATap() {
        assign(Gesture.TAP)
        down(); env.advance(390); r.onUp(0f, 0f, 0f)
        assertEquals(listOf("run:tap"), out.runs())
    }

    @Test fun slowSwipePastLongPressTimeoutNeverOpensMenu() { // criterion 15
        assign(Gesture.SWIPE_RIGHT)
        down()
        for (i in 1..30) { r.onMove(i * 3f, 0f); env.advance(30) }
        assertTrue("menu" !in out.log)
        r.onUp(90f, 0f, 0f)
        assertEquals(listOf("run:swipe_right"), out.runs())
        assertTrue("menu" !in out.log)
    }

    @Test fun slowShortDragPastTimeoutNothingRuns() { // criterion 15 (under the commit threshold)
        down(); r.onMove(15f, 0f); env.advance(1500); r.onUp(15f, 0f, 0f)
        assertTrue(out.runs().isEmpty()); assertTrue("menu" !in out.log)
    }

    @Test fun quickTapWithLongPressAssignedRunsTap() { // criterion 16
        assign(Gesture.TAP, Gesture.LONG_PRESS)
        down(); env.advance(120); r.onUp(0f, 0f, 0f)
        assertEquals(listOf("run:tap"), out.runs())
    }

    @Test fun earlyLongPressDecidedOnRelease() { // criterion 17
        assign(Gesture.TAP, Gesture.LONG_PRESS)
        down(); env.advance(220); r.onUp(0f, 0f, 0f)
        assertEquals(listOf("tick", "halo:soft", "preview:long_press"), out.log) // the flash is seen first
        env.advance(DotTiming.EARLY_RUN_DELAY_MS)
        assertEquals(listOf("tick", "halo:soft", "preview:long_press", "run:long_press"), out.log)
        env.advance(500)
        assertEquals("preview:normal", out.log.last())
    }

    @Test fun registeredAtThreeHundredThenReleasedRunsLongPress() { // criterion 18
        assign(Gesture.LONG_PRESS)
        down(); env.advance(299)
        assertTrue(out.log.isEmpty())
        env.advance(2)
        assertEquals(listOf("tick", "halo:soft", "preview:long_press"), out.log)
        env.advance(700); r.onUp(0f, 0f, 0f)
        assertEquals(listOf("run:long_press"), out.runs())
        env.advance(349); assertTrue("preview:normal" !in out.log)
        env.advance(2); assertEquals("preview:normal", out.log.last())
    }

    @Test fun holdForMenuAfterThirteenHundred() { // criterion 19
        assign(Gesture.LONG_PRESS)
        down(); env.advance(1299)
        assertTrue("menu" !in out.log)
        env.advance(2)
        assertEquals(listOf("tick", "halo:soft", "preview:long_press", "tick", "preview:normal", "shake", "halo:bright", "menu"), out.log)
        env.advance(200); r.onUp(0f, 0f, 0f)
        assertTrue(out.runs().isEmpty())
    }

    @Test fun movingBeforeRegistrationCancelsLongPress() { // criterion 20
        assign(Gesture.LONG_PRESS, Gesture.SWIPE_UP)
        down(); env.advance(100); r.onMove(0f, -12f)
        env.advance(2000)
        assertTrue(out.log.none { it == "menu" || it == "tick" })
        r.onUp(0f, -12f, 0f)
        assertTrue(out.runs().isEmpty()) // 12 px: not past 3 slops, slow
    }

    @Test fun movingBeforeRegistrationThenFarSwipes() {
        assign(Gesture.LONG_PRESS, Gesture.SWIPE_UP)
        down(); env.advance(100); r.onMove(0f, -12f); env.advance(30); r.onMove(0f, -50f); env.advance(2000)
        r.onUp(0f, -50f, 0f)
        assertEquals(listOf("run:swipe_up"), out.runs())
    }

    @Test fun movingAfterRegistrationWithinFarDistanceStaysALongPress() { // criterion 21 as amended (T18)
        assign(Gesture.LONG_PRESS, Gesture.SWIPE_RIGHT)
        down(); env.advance(400)
        r.onMove(40f, 0f); env.advance(300) // far distance is 5 slops = 50
        r.onUp(40f, 0f, 3000f)
        assertEquals(listOf("run:long_press"), out.runs())
    }

    @Test fun movingAfterRegistrationWithinFarDistanceStillOpensMenuAtThreshold() {
        assign(Gesture.LONG_PRESS)
        down(); env.advance(400); r.onMove(30f, 30f); env.advance(1000)
        assertTrue("menu" in out.log)
    }

    @Test fun farDistanceIsNotSmallerThanTheCommitDistance() {
        assertTrue(DotTiming.FAR_SLOPS >= DotTiming.COMMIT_SLOPS)
    }

    @Test fun slidingBeyondFarAfterLongPressRunsTheSwipeInstead() { // T19
        assign(Gesture.LONG_PRESS, Gesture.SWIPE_UP)
        down(); env.advance(400)
        r.onMove(0f, -60f); env.advance(200)
        r.onUp(0f, -60f, 0f)
        assertEquals(listOf("run:swipe_up"), out.runs())
        assertTrue("menu" !in out.log)
    }

    @Test fun slidingBeyondFarInAnUnassignedDirectionCancelsEverything() { // T20
        assign(Gesture.LONG_PRESS, Gesture.TAP)
        down(); env.advance(400)
        r.onMove(-80f, 0f); env.advance(200)
        r.onUp(-80f, 0f, 0f)
        env.advance(2000)
        assertTrue(out.runs().isEmpty())
        assertTrue("menu" !in out.log)
    }

    @Test fun beyondFarThresholdHoldDoesNotOpenMenuAndTouchStaysASlide() {
        assign(Gesture.LONG_PRESS, Gesture.SWIPE_UP)
        down(); env.advance(400); r.onMove(0f, -70f); env.advance(1500)
        assertTrue("menu" !in out.log)
        r.onUp(0f, -70f, 0f)
        assertEquals(listOf("run:swipe_up"), out.runs())
    }

    @Test fun previewFollowsFarDistanceAfterLongPress() { // A05.8 icon preview
        assign(Gesture.LONG_PRESS, Gesture.SWIPE_UP)
        down(); env.advance(400)
        assertEquals("preview:long_press", out.log.last())
        r.onMove(0f, -60f)
        assertEquals("preview:swipe_up", out.log.last())
        r.onMove(-80f, 0f) // unassigned direction: normal icon
        assertEquals("preview:normal", out.log.last())
        r.onMove(5f, 0f) // back within the far distance
        assertEquals("preview:long_press", out.log.last())
    }

    // ---- late timers and late events (QA r5 criterion 16): decisions use event times
    @Test fun quickTapIsATapEvenIfTheMainThreadStalledPastRegistration() {
        assign(Gesture.TAP, Gesture.LONG_PRESS)
        down()
        env.advance(450) // the UP event sat in the queue; the 300 ms timer already ran
        r.onUp(0f, 0f, 0f, time = 60)
        assertEquals(listOf("run:tap"), out.runs())
        assertTrue("preview:normal" in out.log) // the premature long-press icon was taken back
    }

    @Test fun earlyLongPressUsesEventTimeNotProcessingTime() {
        assign(Gesture.TAP, Gesture.LONG_PRESS)
        down(); env.advance(200); r.onUp(0f, 0f, 0f, time = 90)
        assertEquals(listOf("run:tap"), out.runs())
    }

    @Test fun lateRegistrationTimerStillTreatsReleaseAfterThreeHundredAsLongPress() {
        assign(Gesture.LONG_PRESS)
        down(); env.advance(100)
        r.onUp(0f, 0f, 0f, time = 700) // events carry times; the register timer had not run
        assertEquals(listOf("run:long_press"), out.runs())
    }

    @Test fun moveEventFromBeforeRegistrationStillCancelsLongPress() {
        assign(Gesture.LONG_PRESS, Gesture.SWIPE_UP)
        down(); env.advance(450) // registered by the timer; a queued move happened at 100 ms
        r.onMove(0f, -50f, time = 100); r.onUp(0f, -50f, 0f, time = 130)
        assertEquals(listOf("run:swipe_up"), out.runs())
    }

    // ---- double tap (criteria 22, 23)
    @Test fun doubleTapRunsOnlyDoubleTap() {
        assign(Gesture.TAP, Gesture.DOUBLE_TAP)
        down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(100); down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(1000)
        assertEquals(listOf("run:double_tap"), out.runs())
    }

    @Test fun singleTapWaitsForDoubleTapTimeout() {
        assign(Gesture.TAP, Gesture.DOUBLE_TAP)
        down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(299); assertTrue(out.runs().isEmpty())
        env.advance(2); assertEquals(listOf("run:tap"), out.runs())
    }

    @Test fun secondTouchBecomingSwipeDropsPendingTap() {
        assign(Gesture.TAP, Gesture.DOUBLE_TAP, Gesture.SWIPE_UP)
        down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(100); down(); r.onMove(0f, -20f); r.onMove(0f, -60f); env.advance(30); r.onUp(0f, -60f, 0f)
        env.advance(1000)
        assertEquals(listOf("run:swipe_up"), out.runs())
    }

    @Test fun secondTouchBecomingLongPressDropsPendingTap() {
        assign(Gesture.TAP, Gesture.DOUBLE_TAP, Gesture.LONG_PRESS)
        down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(50); down(); env.advance(200); r.onUp(0f, 0f, 0f)
        env.advance(1000)
        assertEquals(listOf("run:long_press"), out.runs())
    }

    @Test fun doubleTapRemovedInBetweenRunsTapOnce() {
        assign(Gesture.TAP, Gesture.DOUBLE_TAP)
        down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(100); assignedSet.remove(Gesture.DOUBLE_TAP)
        down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(1000)
        assertEquals(listOf("run:tap"), out.runs())
    }

    @Test fun secondTapAfterTimeoutIsAFreshTap() {
        assign(Gesture.TAP, Gesture.DOUBLE_TAP)
        down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(400)
        down(); env.advance(60); r.onUp(0f, 0f, 0f)
        env.advance(400)
        assertEquals(listOf("run:tap", "run:tap"), out.runs())
    }

    // ---- cancel
    @Test fun systemCancelRunsNothingAndResetsIcon() {
        assign(Gesture.LONG_PRESS, Gesture.TAP)
        down(); env.advance(500)
        out.log.clear()
        r.onCancel(); env.advance(3000)
        assertEquals(listOf("preview:normal"), out.log)
    }

    @Test fun systemCancelWhileDraggingCancelsTimersAndPreview() {
        assign(Gesture.SWIPE_UP)
        down(); r.onMove(0f, -30f)
        assertEquals("preview:swipe_up", out.log.last())
        r.onCancel(); env.advance(3000)
        assertEquals("preview:normal", out.log.last())
        assertTrue(out.runs().isEmpty())
    }

    @Test fun oneGesturePerTouchAfterMenu() {
        down(); env.advance(500); r.onUp(0f, 0f, 0f); env.advance(500)
        assertEquals(listOf("tick", "shake", "halo:bright", "menu"), out.log)
    }

    // ---- preview thresholds (criterion 25, 27)
    @Test fun previewHysteresis() {
        assign(Gesture.SWIPE_UP, Gesture.SWIPE_DOWN)
        down()
        r.onMove(0f, -12f) // dragging, 1.2 slops: no preview yet
        assertTrue(out.log.none { it.startsWith("preview") })
        r.onMove(0f, -16f) // 1.6 slops
        assertEquals("preview:swipe_up", out.log.last())
        r.onMove(0f, 16f)  // heading down now
        assertEquals("preview:swipe_down", out.log.last())
        val n = out.log.size
        r.onMove(0f, 12f)  // 1.2 slops: stays
        assertEquals(n, out.log.size)
        r.onMove(0f, 9f)   // back within 1 slop
        assertEquals("preview:normal", out.log.last())
    }

    @Test fun unassignedDirectionShowsNoPreview() {
        assign(Gesture.SWIPE_UP)
        down(); r.onMove(30f, 0f)
        assertTrue(out.log.none { it.startsWith("preview") })
        r.onMove(0f, -30f)
        assertEquals("preview:swipe_up", out.log.last())
        r.onMove(30f, 0f) // changes to an unassigned direction: normal icon back
        assertEquals("preview:normal", out.log.last())
    }

    @Test fun previewStaysThreeFiftyAfterReleaseThenNormal() {
        assign(Gesture.SWIPE_UP)
        down(); r.onMove(0f, -20f); r.onMove(0f, -50f); r.onUp(0f, -50f, 0f)
        env.advance(349); assertEquals("run:swipe_up", out.log.last())
        env.advance(2); assertEquals("preview:normal", out.log.last())
    }

    @Test fun tapFlashesIconForFourFifty() {
        assign(Gesture.TAP)
        down(); env.advance(50); r.onUp(0f, 0f, 0f)
        assertEquals(listOf("preview:tap", "run:tap"), out.log)
        env.advance(449); assertEquals("run:tap", out.log.last())
        env.advance(2); assertEquals("preview:normal", out.log.last())
    }

    @Test fun newTouchCancelsPendingPreviewReset() {
        assign(Gesture.SWIPE_UP)
        down(); r.onMove(0f, -20f); r.onMove(0f, -50f); r.onUp(0f, -50f, 0f)
        env.advance(100)
        down() // new touch: preview back to normal at once, fresh start
        assertEquals("preview:normal", out.log.last())
    }

    @Test fun swipeSuppressesPlatformTapFor400ms() {
        assign(Gesture.SWIPE_UP)
        down(); r.onMove(0f, -50f); r.onUp(0f, -50f, 900f)
        assertTrue(r.shouldIgnorePlatformTap())
        env.advance(401)
        assertTrue(!r.shouldIgnorePlatformTap())
    }

    @Test fun reachedThresholdsAreTheSpecValues() {
        assertEquals(150L, DotTiming.TAP_CUTOFF_MS)
        assertEquals(300L, DotTiming.LONG_PRESS_REGISTERED_MS)
        assertEquals(1300L, DotTiming.HOLD_FOR_MENU_MS)
        assertEquals(3f, DotTiming.COMMIT_SLOPS)
    }

    @Test fun releaseSpeedIgnoresEarlierSlowPart() {
        val v = ReleaseSpeed()
        v.add(0, 0f, 0f); v.add(500, 0f, -5f); v.add(1000, 0f, -10f)   // slow start: 10 px/s
        v.add(1060, 0f, -30f); v.add(1100, 0f, -50f)                    // last 100 ms: 40 px in 100 ms
        assertEquals(400f, v.speed(), 1f)
    }

    @Test fun releaseSpeedOfShortFlickIsAboveMinimum() {
        val v = ReleaseSpeed()
        for (i in 0..5) v.add(i * 20L, 0f, -i * 10f)  // 50 px in 100 ms = 500 px/s
        assertTrue(v.speed() > 125f)
        assertEquals(0f, ReleaseSpeed().speed(), 0f)
    }

    @Test fun shortFlickAboveMinimumCommits() {
        assign(Gesture.TAP, Gesture.SWIPE_UP)
        down(); r.onMove(0f, -10f); r.onMove(0f, -25f); r.onMove(0f, -50f)
        env.advance(80)
        r.onUp(0f, -50f, 160f) // 2.5 slops, above the 100 px/s minimum of this test config
        assertEquals(listOf("run:swipe_up"), out.runs())
    }
}
