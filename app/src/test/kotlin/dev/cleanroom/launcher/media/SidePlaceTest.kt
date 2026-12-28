package dev.cleanroom.launcher.media

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Task 022 A1 and A5: what the places beside play/pause show, and when that changes. */
class SidePlaceTest {
    private val prev = PlaybackState.ACTION_SKIP_TO_PREVIOUS
    private val next = PlaybackState.ACTION_SKIP_TO_NEXT
    private val rew = PlaybackState.ACTION_REWIND
    private val ffwd = PlaybackState.ACTION_FAST_FORWARD

    @Test fun eachPlaceShowsTheFirstThatFits() {
        val table = listOf(
            (prev or next) to (Offer.SKIP to Offer.SKIP),
            (rew or ffwd) to (Offer.JUMP to Offer.JUMP),
            (prev or next or rew or ffwd) to (Offer.SKIP to Offer.SKIP),
            next to (Offer.NONE to Offer.SKIP),
            prev to (Offer.SKIP to Offer.NONE),
            (next or rew) to (Offer.JUMP to Offer.SKIP),
            0L to (Offer.NONE to Offer.NONE),
            PlaybackState.ACTION_SEEK_TO to (Offer.NONE to Offer.NONE),
        )
        for ((actions, want) in table) assertEquals("$actions", want, Offer.back(actions) to Offer.forward(actions))
    }

    private fun place(first: Offer) = SidePlace().apply { update(first, false, 0) }

    @Test fun aSessionStartsWithWhatItOffers() {
        assertEquals(Offer.NONE, place(Offer.NONE).shown)
        assertEquals(Offer.JUMP, place(Offer.JUMP).shown)
    }

    @Test fun aBetterOfferShowsAtOnceAWorseOneAfterASecond() {
        val p = place(Offer.JUMP)
        p.update(Offer.SKIP, false, 10); assertEquals(Offer.SKIP, p.shown)
        assertEquals(1020L, p.update(Offer.NONE, false, 20)); assertEquals(Offer.SKIP, p.shown)
        assertEquals(1020L, p.tick(1019)); assertEquals(Offer.SKIP, p.shown)
        assertEquals(SidePlace.NEVER, p.tick(1020)); assertEquals(Offer.NONE, p.shown)
        p.update(Offer.SKIP, false, 1030); assertEquals(Offer.SKIP, p.shown)
    }

    @Test fun anOfferThatComesBackInTimeChangesNothing() {
        val p = place(Offer.SKIP)
        p.update(Offer.NONE, false, 0); p.update(Offer.SKIP, false, 500)
        assertEquals(SidePlace.NEVER, p.tick(3000)); assertEquals(Offer.SKIP, p.shown)
        assertEquals(5000L, p.update(Offer.NONE, false, 4000)) // counted anew
    }

    @Test fun theSecondStartsWhenBufferingEnds() {
        val p = place(Offer.SKIP)
        assertEquals(5000L, p.update(Offer.NONE, true, 0))
        p.tick(2999); assertEquals(Offer.SKIP, p.shown)
        assertEquals(4000L, p.update(Offer.NONE, false, 3000))
        p.tick(4000); assertEquals(Offer.NONE, p.shown)
    }

    @Test fun bufferingThatDoesNotEndCountsFiveSeconds() {
        val p = place(Offer.SKIP)
        p.update(Offer.NONE, true, 0); p.update(Offer.NONE, false, 4800)
        assertEquals(5000L, p.tick(4900)); assertEquals(Offer.SKIP, p.shown)
        p.tick(5000); assertEquals(Offer.NONE, p.shown)
    }

    @Test fun fromSkipsToJumpsThePlaceChangesOnce() {
        val p = place(Offer.SKIP); val seen = ArrayList<Offer?>()
        p.update(Offer.NONE, false, 0); seen += p.shown
        p.update(Offer.JUMP, false, 300); seen += p.shown // offered, but not before what is shown
        p.tick(1000); seen += p.shown
        assertEquals(listOf(Offer.SKIP, Offer.SKIP, Offer.JUMP), seen)
    }
}
