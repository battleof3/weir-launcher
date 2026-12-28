package dev.cleanroom.launcher.ui

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Round 32, 011 T5: a letter drawn at ever new angles filled the platform's store of letters for good. */
class StripLeanTest {
    private val p0 = 60f
    private val cap = 180f

    @Test fun lettersLeanByWholeDegrees() {
        val angles = HashSet<Float>()
        for (pull in 0..120) for (y in -700..700) {
            val slots = y / 100f; val p = p0 + pull
            val free = StripGeometry.lean(slots, p, p0, cap, StripGeometry.COMPACT, left = false, most = 12f); val drawn = StripGeometry.drawnLean(slots, p, p0, cap, StripGeometry.COMPACT, left = false, most = 12f, grown = 1f)
            assertTrue("$drawn for $free", abs(drawn - free) <= 0.5f)
            angles.add(drawn + 0f)
        }
        // From -12 to 12 degrees; free angles gave thousands.
        assertTrue("${angles.size} angles", angles.size in 13..(2 * StripGeometry.LEAN_DEFAULT + 1))
    }

    @Test fun uprightUntilTheStripHasGrown() = assertEquals(0f, StripGeometry.drawnLean(1f, 120f, p0, cap, StripGeometry.COMPACT, left = false, most = 12f, grown = 0f), 0f)
}
