package dev.cleanroom.launcher

import dev.cleanroom.launcher.media.HomeMedia
import org.junit.Assert.assertEquals
import org.junit.Test

/** QA r28 p4a: a paused session's time counted again from each time Home was shown. */
class MediaPauseTest {
    private val now = 1_000_000L

    @Test fun pauseSeenAsItHappensIsNow() {
        assertEquals(now, HomeMedia.pausedSince(false, 500L, null, now))
        assertEquals(now, HomeMedia.pausedSince(false, 0L, 500L, now))
    }

    @Test fun sessionFoundPausedCountsFromItsLastUpdate() {
        assertEquals(400_000L, HomeMedia.pausedSince(true, 400_000L, null, now))
        assertEquals(400_000L, HomeMedia.pausedSince(true, 400_000L, 900_000L, now))
    }

    @Test fun unusableReportsKeepTheRememberedTimeOrStartNow() {
        for (reported in listOf(0L, -5L, now + 1)) {
            assertEquals(300_000L, HomeMedia.pausedSince(true, reported, 300_000L, now))
            assertEquals(now, HomeMedia.pausedSince(true, reported, null, now))
        }
    }
}
