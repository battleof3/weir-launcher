package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Answer 017: the stitch line of Skeuomorphic's light cards can be seen; the leather and the dark variant keep theirs. */
class StitchTest {
    private fun trim(t: Theme) = t.look.materials!!.trim as StitchTrim

    @Test fun lightCardsHaveTanStitches() {
        val t = FiveLooks.skeuomorphic(false, null)
        val s = trim(t).stitch
        for (card in listOf(t.colors.sheetSolid, t.colors.surface)) {
            val r = Contrast.ratio(Contrast.blend(card, s or (0xFF shl 24), (s ushr 24) / 255f), card)
            assertTrue("$r", r in 2.5..4.0)
        }
        assertEquals(0xFFF6E2, t.look.materials!!.leather!!.stitch and 0xFFFFFF)
    }

    @Test fun darkCardsKeepTheirs() {
        val t = FiveLooks.skeuomorphic(true, null)
        assertEquals(t.look.materials!!.leather!!.stitch, trim(t).stitch)
    }
}
