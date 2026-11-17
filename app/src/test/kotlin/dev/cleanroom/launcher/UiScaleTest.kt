package dev.cleanroom.launcher

import dev.cleanroom.launcher.notif.RelativeTime
import dev.cleanroom.launcher.ui.UiScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiScaleTest {
    @Test fun defaultIsLargerThanFirstBuildAndHasSmallerStep() {
        assertTrue(UiScale.STEPS[UiScale.DEFAULT_STEP] > 1.0f)
        assertTrue(UiScale.STEPS[0] < 1.0f)
        assertEquals(1.0f, UiScale.STEPS[1], 0f)
        assertEquals(UiScale.STEPS.sorted(), UiScale.STEPS.toList())
    }

    @Test fun forStepClamps() {
        assertEquals(UiScale.STEPS.first(), UiScale.forStep(-3), 0f)
        assertEquals(UiScale.STEPS.last(), UiScale.forStep(99), 0f)
    }

    @Test fun nineFavoritesFitAtDefault() {
        val rowDp = 44f * UiScale.STEPS[UiScale.DEFAULT_STEP]
        assertTrue(9 * rowDp < 900f) // emulator: about 950 dp of usable height
        assertEquals(50.6f, rowDp, 0.01f)
    }

    @Test fun relativeTimeKinds() {
        val midnight = 1_000_000_000L
        val now = midnight + 10 * 3_600_000L
        assertEquals(RelativeTime.Kind.NOW, RelativeTime.kind(now, now - 30_000, midnight))
        assertEquals(RelativeTime.Kind.MINUTES, RelativeTime.kind(now, now - 5 * 60_000, midnight))
        assertEquals(RelativeTime.Kind.CLOCK, RelativeTime.kind(now, now - 3 * 3_600_000L, midnight))
        assertEquals(RelativeTime.Kind.DAYS, RelativeTime.kind(now, midnight - 1000, midnight))
    }
}
