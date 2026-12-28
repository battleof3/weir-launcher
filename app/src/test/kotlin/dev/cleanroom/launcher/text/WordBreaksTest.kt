package dev.cleanroom.launcher.text

import org.junit.Assert.assertEquals
import org.junit.Test

/** QA r32 O1: a title's line ends between words only. */
class WordBreaksTest {
    @Test fun aLineEndsAfterASpaceOrAHyphen() {
        assertEquals(false, WordBreaks.insideWord("Riverside Morning", 10))
        assertEquals(false, WordBreaks.insideWord("Half-light", 5))
        assertEquals(true, WordBreaks.insideWord("Riverside Morning", 4))
        assertEquals(true, WordBreaks.insideWord("Riverside Morning", 12))
    }

    @Test fun theEndsOfTheTextAreNoCuts() {
        assertEquals(false, WordBreaks.insideWord("Riverside", 9))
        assertEquals(false, WordBreaks.insideWord("Riverside", 0))
        assertEquals(false, WordBreaks.insideWord("", 0))
    }

    @Test fun aScriptWithoutSpacesBreaksBetweenItsCharacters() {
        assertEquals(false, WordBreaks.insideWord("\u6771\u4eac\u306e\u671d", 2))
    }
}
