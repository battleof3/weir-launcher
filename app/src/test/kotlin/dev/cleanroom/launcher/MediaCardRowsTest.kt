package dev.cleanroom.launcher

import dev.cleanroom.launcher.media.MediaCard
import dev.cleanroom.launcher.ui.UiScale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** QA r28 p1: at large display sizes the media card's one row left the title and artist no room. */
class MediaCardRowsTest {
    @Test fun oneRowAtTheUsualWidthBelowTheLargeSteps() {
        for (step in 0..2) assertFalse(MediaCard.stacked(432, UiScale.forStep(step)))
        for (step in 3..4) assertTrue(MediaCard.stacked(432, UiScale.forStep(step)))
    }

    @Test fun twoRowsOnNarrowScreensAtEveryStep() {
        // 1080 px at 480, 500 and 540 dpi
        for (width in listOf(360, 345, 320)) for (step in 0..4) assertTrue(MediaCard.stacked(width, UiScale.forStep(step)))
    }
}
