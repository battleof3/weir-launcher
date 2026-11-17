package dev.cleanroom.launcher.dot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec 05 §7 and criterion 24: the bright halo reaches about twice as far past the button's edge as the soft one; both scale with the button. */
class HaloSizeTest {
    private fun pastEdge(radius: Float, s: HaloStrength): Float = DotEffectsView.endRadius(0.85f * radius, s) - radius

    @Test fun brightReachesAboutTwiceAsFarPastTheEdge() {
        val r = 70f
        val ratio = pastEdge(r, HaloStrength.BRIGHT) / pastEdge(r, HaloStrength.SOFT)
        assertTrue("ratio $ratio", ratio in 1.8f..2.4f)
    }

    @Test fun bothScaleWithTheButton() {
        for (s in HaloStrength.values()) assertEquals(2f, pastEdge(140f, s) / pastEdge(70f, s), 0.001f)
    }
}
