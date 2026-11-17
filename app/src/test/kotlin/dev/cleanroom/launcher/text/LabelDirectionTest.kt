package dev.cleanroom.launcher.text

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Test

class LabelDirectionTest {
    @Test fun leftToRightLayoutDefaultsLeftToRight() =
        assertEquals(View.TEXT_DIRECTION_FIRST_STRONG_LTR, LabelDirection.textDirection(false))

    /** Never the locale direction, which put the "#" of "#Tags" at the wrong end in Hebrew. */
    @Test fun rightToLeftLayoutFollowsTheFirstStrongLetter() {
        val d = LabelDirection.textDirection(true)
        assertEquals(View.TEXT_DIRECTION_FIRST_STRONG_RTL, d)
        assert(d != View.TEXT_DIRECTION_LOCALE)
    }
}
