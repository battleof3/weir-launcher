package dev.cleanroom.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** QA r36: "notifications" broke inside the word on a narrow screen with large text. */
class WholeWordsTest {
    @Test fun aTextThatFitsKeepsItsSize() = assertEquals(1f, WholeWords.fit(100f, 100f), 0f)
    @Test fun theLongestWordFitsAfterwards() = assertTrue(300f * WholeWords.fit(300f, 240f) < 240f)
    @Test fun neverBelowHalf() = assertEquals(0.5f, WholeWords.fit(1000f, 100f), 0f)
}
