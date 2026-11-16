package dev.cleanroom.launcher

import org.junit.Assert.*
import org.junit.Test

class NormalizerTest {
    private fun letter(s: String) = normalizer.normalize(s).indexLetter

    @Test fun indexLettersFromSpec() {
        assertEquals('E', letter("Éclair"))
        assertEquals('O', letter("Ölmarkt"))
        assertEquals('Y', letter("Яндекс")) // fake transliteration gives "Yandeks"
        assertEquals('#', letter("1Password"))
        assertEquals('#', letter("+Plus"))
        assertEquals('Z', letter("Zoom"))
        assertEquals('#', letter("😀 Smile"))
        assertEquals('#', letter(""))
    }

    @Test fun whitespaceRunsCollapse() {
        val n = normalizer.normalize("  Foo \t\n  Bar\u000B Baz ")
        assertEquals("foo bar baz", n.sortKey)
        assertEquals("foobarbaz", n.matchKey)
        assertEquals("foobarbaz", n.rawKey)
        assertEquals("foobar", normalizer.normalizeQuery(" Foo   bar "))
        assertEquals(listOf(0, 3, 6), n.wordStarts.toList())
    }

    @Test fun trimsAndFolds() {
        assertEquals("cafe", normalizer.normalize("  Café ").matchKey)
        assertEquals("strasse", normalizer.normalize("Straße").matchKey)
        assertEquals("oslo", normalizer.normalize("Øslo").matchKey)
        assertEquals("aeon", normalizer.normalize("Æon").matchKey)
    }

    @Test fun turkishDotlessIAndLocaleIndependence() {
        val old = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr"))
        try {
            assertEquals("iris", normalizer.normalize("IRIS").matchKey)
            assertEquals('I', letter("IRIS"))
        } finally { java.util.Locale.setDefault(old) }
    }

    @Test fun whitespaceRemovedAndWordStartsKept() {
        val n = normalizer.normalize("Google Maps")
        assertEquals("googlemaps", n.matchKey)
        assertArrayEquals(intArrayOf(0, 6), n.wordStarts)
        assertEquals("google maps", n.sortKey)
    }

    @Test fun camelCaseWordStarts() {
        val n = normalizer.normalize("PhotoEditor")
        assertEquals("photoeditor", n.matchKey)
        assertArrayEquals(intArrayOf(0, 5), n.wordStarts)
    }

    @Test fun transliterationFailureFallsBack() {
        val bad = dev.cleanroom.launcher.text.LabelNormalizer { throw IllegalStateException() }
        val n = bad.normalize("Яндекс")
        assertEquals("яндекс", n.matchKey)
        assertEquals('#', n.indexLetter)
        assertEquals('E', bad.normalize("Éclair").indexLetter)
    }
}
