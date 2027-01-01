package dev.cleanroom.launcher

import dev.cleanroom.launcher.wallpaper.PhotoCrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 025 H: a photo fills the screen, cropped at its center or where it was dragged. */
class PhotoCropTest {
    private val sw = 1080
    private val sh = 2400

    @Test fun itAlwaysCoversTheScreen() {
        for ((w, h) in listOf(12000 to 9000, 9000 to 1000, 1600 to 2400, 400 to 800, 1080 to 2400, 1 to 1)) {
            val s = PhotoCrop.scale(w, h, sw, sh)
            for (at in listOf(0f, 0.5f, 1f)) for ((size, screen) in listOf(w to sw, h to sh)) {
                val o = PhotoCrop.offset(size, s, screen, at)
                assertTrue("$w x $h at $at", o <= 0.01f && o + size * s >= screen - 0.5f)
            }
        }
    }

    @Test fun theMiddleByDefault() {
        val s = PhotoCrop.scale(4000, 3000, sw, sh)
        assertEquals((sw - 4000 * s) / 2f, PhotoCrop.offset(4000, s, sw, 0.5f), 0.5f)
    }

    @Test fun itGoesWithTheFingerAndStopsAtItsEdges() {
        val s = PhotoCrop.scale(4000, 3000, sw, sh)
        val at = PhotoCrop.dragged(0.5f, 100f, 4000, s, sw)
        assertEquals(100f, PhotoCrop.offset(4000, s, sw, at) - PhotoCrop.offset(4000, s, sw, 0.5f), 0.5f)
        assertEquals(0f, PhotoCrop.dragged(0.5f, 99999f, 4000, s, sw), 0f)
        assertEquals(1f, PhotoCrop.dragged(0.5f, -99999f, 4000, s, sw), 0f)
        assertEquals("nothing to choose", 0.5f, PhotoCrop.dragged(0.5f, 50f, sw, 1f, sw), 0f)
    }

    @Test fun readNoLargerThanNeeded() {
        assertEquals(3200 to 2400, PhotoCrop.target(12000, 9000, sw, sh))
        assertEquals("never enlarged", 400 to 800, PhotoCrop.target(400, 800, sw, sh))
        assertEquals("a very wide one has a limit", PhotoCrop.MAX_SIDE, PhotoCrop.target(40000, 2400, sw, sh).first)
    }

    @Test fun whetherThereIsAPartToChoose() {
        assertTrue(PhotoCrop.chooses(4000, 3000, sw, sh))
        assertFalse(PhotoCrop.chooses(1080, 2400, sw, sh)); assertFalse(PhotoCrop.chooses(1440, 3200, sw, sh))
    }
}
