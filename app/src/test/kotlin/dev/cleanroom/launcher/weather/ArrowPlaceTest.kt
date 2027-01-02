package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.ui.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 029 A2 on a screen of 360 x 800 with one px to the dp. */
class ArrowPlaceTest {
    private val room = Box(0, 24, 360, 776)
    private val weather = Box(150, 100, 210, 128)
    private fun scene(w: Box = weather, others: List<Box> = emptyList(), rtl: Boolean = false, surface: Box? = null, item: Box = w) = ArrowPlace.Scene(w, item, others, others, others, room, surface, rtl)
    private fun fit(s: ArrowPlace.Scene, p: ArrowPlace.Spot) = ArrowPlace.fit(s, p, 14, 4, 48)
    private fun choose(vararg s: ArrowPlace.Scene) = ArrowPlace.choose(s.toList(), 14, 4, 48)

    @Test fun withRoomItStandsBesideTheLowerEnd() {
        assertEquals(ArrowPlace.Spot.LOWER_END, choose(scene()))
        assertEquals("lower end, upper end, lower start, upper start (answer 025)", listOf("LOWER_END", "UPPER_END", "LOWER_START", "UPPER_START"), ArrowPlace.Spot.entries.filter { it.beside }.map { it.name })
        assertEquals(Box(214, 100, 228, 114), fit(scene(), ArrowPlace.Spot.UPPER_END)!!.arrow)
        assertEquals("mirrored", Box(132, 100, 146, 114), fit(scene(rtl = true), ArrowPlace.Spot.UPPER_END)!!.arrow)
        assertEquals("level with the lower edge", Box(214, 114, 228, 128), fit(scene(), ArrowPlace.Spot.LOWER_END)!!.arrow)
        assertEquals("above, level with the end", Box(196, 82, 210, 96), fit(scene(), ArrowPlace.Spot.UPPER_END_OUT)!!.arrow)
    }

    @Test fun bothTargetsAreLargeAndNeverOverlap() {
        for (rtl in listOf(false, true)) for (p in ArrowPlace.Spot.entries) {
            val f = fit(scene(rtl = rtl), p)!!
            for (b in listOf(f.weatherTarget, f.arrowTarget)) assertTrue("$p $b", b.w >= 48 && b.h >= 48)
            assertFalse("$p", f.weatherTarget.meets(f.arrowTarget))
            assertFalse("$p", f.arrow.meets(weather))
            assertTrue("$p holds its arrow", f.arrowTarget.l <= f.arrow.l && f.arrowTarget.r >= f.arrow.r && f.arrowTarget.t <= f.arrow.t && f.arrowTarget.b >= f.arrow.b)
        }
    }

    @Test fun aNeighborSendsItToTheNextCorner() {
        val right = Box(225, 90, 360, 140)
        assertEquals("beside is taken; below there is room", ArrowPlace.Spot.LOWER_END_OUT, choose(scene(others = listOf(right))))
        val above = Box(0, 24, 360, 90)
        assertEquals("the end side has room above only", ArrowPlace.Spot.UPPER_END_OUT, choose(scene(others = listOf(right, Box(0, 145, 360, 776), Box(0, 90, 140, 140)))))
        val left = Box(0, 90, 140, 140); val below = Box(0, 140, 360, 776)
        assertNull("the clock never gives way", choose(scene(others = listOf(right, above, left, below))))
    }

    @Test fun oneCornerHasToDoForEverythingThatCanShow() {
        val wide = scene(Box(150, 100, 300, 128)); val narrow = scene(others = listOf(Box(100, 133, 300, 220)))
        assertEquals(ArrowPlace.Spot.LOWER_END, choose(narrow))
        assertEquals("beside its end the long one leaves enough", ArrowPlace.Spot.LOWER_END, choose(wide))
        val atEdge = scene(Box(200, 100, 335, 128))
        assertEquals(ArrowPlace.Spot.LOWER_END_OUT, choose(atEdge))
        assertEquals("one has no room beside its end, the other none below: the next that does for both", ArrowPlace.Spot.LOWER_START, choose(narrow, atEdge))
    }

    @Test fun theWeathersOwnTargetComesFirst() {
        // Its neighbors leave the weather less than 48 by themselves: no arrow, whatever room there is elsewhere.
        assertNull(choose(scene(others = listOf(Box(0, 60, 360, 95), Box(0, 131, 360, 160)))))
    }

    @Test fun onATileItStaysOnTheTile() {
        val tile = Box(28, 90, 130, 150); val w = Box(64, 100, 94, 140)
        assertEquals(ArrowPlace.Spot.LOWER_END, choose(scene(w, item = tile, surface = tile)))
        val next = Box(136, 90, 238, 150)
        val f = fit(scene(w, listOf(next), item = tile, surface = tile), ArrowPlace.Spot.UPPER_END)
        assertNull("the next tile leaves too little", f)
        assertEquals(ArrowPlace.Spot.LOWER_START, choose(scene(w, listOf(next), item = tile, surface = tile)))
        assertNull("not beside a narrow tile", choose(scene(w, item = Box(60, 95, 98, 145), surface = Box(60, 95, 98, 145))))
    }

    @Test fun rowsOnTheMoveDoNotTakeItAway() {
        val s = scene(others = listOf(Box(212, 100, 360, 120)))
        assertNull(fit(s, ArrowPlace.Spot.UPPER_END))
        val f = ArrowPlace.fit(s, ArrowPlace.Spot.UPPER_END, 14, 4, 48, anyway = true)!!
        assertFalse(f.weatherTarget.meets(f.arrowTarget))
    }
}
