package dev.cleanroom.launcher

import dev.cleanroom.launcher.ui.SwipeRule
import org.junit.Assert.assertEquals
import org.junit.Test

/** Round 12: the sideways-swipe judgment as pure functions (the gesture is judged from where the finger ended). */
class SwipeRuleTest {
    private val w = 850f
    private val fling = 200f

    @Test fun farEnoughCommitsWithoutSpeed() {
        assertEquals(true, SwipeRule.commits(300f, 0f, w, fling))
        assertEquals(true, SwipeRule.commits(-650f, 0f, w, fling))
        assertEquals(false, SwipeRule.commits(280f, 0f, w, fling)) // a third of 850 is 283.3
    }

    @Test fun shortButFastCommitsInTheDirectionOfTheMovement() {
        assertEquals(true, SwipeRule.commits(120f, 900f, w, fling))
        assertEquals(true, SwipeRule.commits(-120f, -900f, w, fling))
        assertEquals(false, SwipeRule.commits(120f, -900f, w, fling)) // flung back
        assertEquals(false, SwipeRule.commits(120f, 100f, w, fling))  // slow
    }

    @Test fun downThenUpFarAwayIsASwipe() {
        assertEquals(true, SwipeRule.isSwipe(650f, 0f, 20f))
        assertEquals(true, SwipeRule.isSwipe(-650f, 20f, 20f))
        assertEquals(false, SwipeRule.isSwipe(10f, 0f, 20f))     // a tap
        assertEquals(false, SwipeRule.isSwipe(300f, 300f, 20f))  // diagonal: not clearly horizontal
        assertEquals(false, SwipeRule.isSwipe(0f, 500f, 20f))    // a vertical scroll
    }

    @Test fun speedAtTheEnd() {
        assertEquals(1200f, SwipeRule.speed(0f, 1200f)) // the last events came late
        assertEquals(1200f, SwipeRule.speed(300f, 1200f))
        assertEquals(2000f, SwipeRule.speed(2000f, 900f))
        assertEquals(-800f, SwipeRule.speed(-800f, 400f)) // on its way back: no fling
    }
}
