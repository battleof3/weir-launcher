package dev.cleanroom.launcher.media

import dev.cleanroom.launcher.media.Sound.BUSY
import dev.cleanroom.launcher.media.Sound.PLAYING
import dev.cleanroom.launcher.media.Sound.STILL
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 026 D3: when swiped-away media controls come back. */
class SwipedAwayTest {
    private val a = SwipedAway<String>()
    private fun swipe(active: Boolean, asked: Boolean, paused: Map<String, String> = emptyMap()) = a.swipe("A", "one", active, asked, paused)

    @Test fun pausedByTheSwipeThenPlayedAgain() {
        swipe(active = true, asked = true)
        assertFalse(a.state("A", PLAYING, 10)) // a late report of the old state
        assertFalse(a.state("A", STILL, 50))
        assertFalse(a.state("A", STILL, 60))
        assertTrue(a.state("A", PLAYING, 400)) // however short the pause was: it was asked for
        assertFalse(a.has("A"))
    }

    @Test fun goingOnIsNoNewStart() {
        swipe(active = true, asked = false)
        for ((t, s) in listOf(100L to PLAYING, 200L to BUSY, 3200L to PLAYING, 4000L to STILL, 4999L to PLAYING, 6000L to STILL, 6300L to BUSY, 9000L to PLAYING))
            assertFalse("$t $s", a.state("A", s, t))
        assertFalse(a.state("A", STILL, 10_000))
        assertTrue(a.state("A", PLAYING, 11_000))
    }

    @Test fun pausesDontAddUp() {
        swipe(active = true, asked = false)
        for (i in 0L..9L) { assertFalse(a.state("A", STILL, i * 2000)); assertFalse(a.state("A", PLAYING, i * 2000 + 900)) }
    }

    @Test fun pausedThenBufferingThenPlaying() {
        swipe(active = false, asked = false)
        assertFalse(a.state("A", STILL, 0))
        assertFalse(a.state("A", BUSY, 100))
        assertTrue(a.state("A", PLAYING, 2100))
    }

    @Test fun busyAtTheSwipeCountsAsPlaying() {
        swipe(active = true, asked = false)
        assertFalse(a.state("A", PLAYING, 500))
        assertTrue(a.has("A"))
    }

    @Test fun ignoringThePauseIsGoingOn() {
        swipe(active = true, asked = true)
        a.wentOn("A")
        assertFalse(a.state("A", STILL, 6000)); assertFalse(a.state("A", PLAYING, 6500))
        assertFalse(a.state("A", STILL, 7000)); assertTrue(a.state("A", PLAYING, 9000))
    }

    /** Read on return to Home: nobody saw when the pause began, so it isn't a brief one. */
    @Test fun foundOnReturn() {
        swipe(active = true, asked = false)
        assertFalse(a.state("A", PLAYING, 1000, found = true)) // played before and still plays
        assertFalse(a.state("A", STILL, 2000, found = true))
        assertTrue(a.state("A", PLAYING, 2100))
    }

    @Test fun othersThatArePausedWaitToo() {
        swipe(active = true, asked = true, paused = mapOf("B" to "two"))
        assertTrue(a.has("B") && !a.has("C"))
        assertFalse(a.state("B", BUSY, 100))
        assertTrue(a.state("B", PLAYING, 200))
        assertTrue(a.has("A"))
    }

    @Test fun aNewSessionOfTheSameAppShowsOnceItPlays() {
        swipe(active = true, asked = true)
        a.seen("A2", "one", STILL); assertTrue(a.has("A2"))
        a.seen("B", "two", STILL); assertFalse(a.has("B"))
        assertTrue(a.state("A2", PLAYING, 100))
        a.seen("A3", "one", STILL); assertFalse(a.has("A3")) // it has started anew
    }

    @Test fun clearForgetsAll() {
        swipe(active = true, asked = true, paused = mapOf("B" to "two"))
        a.clear()
        a.seen("A2", "one", STILL)
        assertTrue(a.keys.isEmpty())
    }
}
