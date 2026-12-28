package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 019 T1: Skeuomorphic's panel lets no shadow fall into the area of the media controls above it (QA r31 p2, F1). */
class LeatherShadowTest {
    private fun top(top: Float, bottom: Float, clear: Float, reach: Int) = WarmPainters.Leather.shadowTop(top, bottom, clear, reach)

    @Test fun theShadowStartsBelowTheControls() {
        // 2.5 px per dp: the controls end at 1419, the panel starts 5 px lower, its shadow 20 px below that and fades over 68.
        val t = top(1424f + 20f, 2000f, 1419f, 68)
        assertTrue("$t", t - 68 >= 1419f)
        assertTrue("$t", t < 2000f)
    }

    @Test fun aPanelFarBelowKeepsItsShadow() = assertEquals(1544f, top(1544f, 2000f, 1419f, 68), 0f)

    @Test fun aLowPanelKeepsAShadow() = assertEquals(1499f, top(1444f, 1500f, 1440f, 68), 0f)
}
