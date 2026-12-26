package dev.cleanroom.launcher.ui

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** QA r28 p4b: the veil under the favorites showed a lower edge. Its end has no corner. */
class VeilRampTest {
    @Test fun leavesAndArrivesGently() {
        val r = veilRamp(0x60, 0, 8)
        assertEquals(0x60, r.first()); assertEquals(0, r.last())
        val steps = r.toList().zipWithNext { a, b -> abs(b - a) }
        assertTrue(r.toList().zipWithNext().all { (a, b) -> b <= a })
        assertTrue(steps.first() < steps.max() / 2 && steps.last() < steps.max() / 2)
    }

    @Test fun staysEvenWhereNothingChanges() = assertTrue(veilRamp(80, 80, 8).all { it == 80 })
}
