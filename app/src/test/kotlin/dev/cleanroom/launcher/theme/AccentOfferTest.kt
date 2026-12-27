package dev.cleanroom.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Answer 020 §1: swatches that look alike are offered once. */
class AccentOfferTest {
    private val groups = listOf(Accents.PALETTE, Accents.EARTH, Accents.MONO)

    private fun shown(spec: ThemeSpec, dark: Boolean, c: Accents.Choice): Int = when (spec.accentRule) {
        AccentRule.FOLLOWS -> spec.resolve(dark, null, c.color).colors.accent
        else -> c.color
    }

    private fun offered(spec: ThemeSpec, dark: Boolean, group: List<Accents.Choice>, chosen: String = ""): List<String> =
        if (spec.accentRule == AccentRule.IGNORES) group.map { it.id }
        else AccentOffer.kept(group.map { shown(spec, dark, it) }, group.indexOfFirst { it.id == chosen }).map { group[it].id }

    @Test fun labOfKnownColors() {
        val white = AccentOffer.lab(0xFFFFFFFF.toInt())
        assertEquals(100.0, white[0], 0.01); assertEquals(0.0, white[1], 0.02); assertEquals(0.0, white[2], 0.02)
        val red = AccentOffer.lab(0xFFFF0000.toInt())
        assertEquals(53.24, red[0], 0.05); assertEquals(80.09, red[1], 0.05); assertEquals(67.20, red[2], 0.05)
    }

    @Test fun theChosenColorIsKeptFirstAndTheOrderStays() {
        val gray = { v: Int -> 0xFF000000.toInt() or (v * 0x010101) }
        val group = listOf(gray(100), gray(104), gray(140), gray(143))
        assertEquals(listOf(0, 2), AccentOffer.kept(group, -1))
        assertEquals(listOf(0, 3), AccentOffer.kept(group, 3))
        assertEquals(listOf(1, 2), AccentOffer.kept(group, 1))
        assertEquals(listOf(0, 1, 2, 3), AccentOffer.kept(group, -1, limit = 0.0))
    }

    @Test fun noTwoSwatchesOfAGroupAreNearerThanTheLimit() {
        for (spec in Themes.ALL) for (dark in listOf(false, true)) {
            if (spec.accentRule == AccentRule.IGNORES) continue
            for (group in groups) {
                val kept = offered(spec, dark, group).map { id -> AccentOffer.lab(shown(spec, dark, Accents.byId(id)!!)) }
                for (i in kept.indices) for (j in i + 1 until kept.size) {
                    assertTrue("${spec.id} $dark", AccentOffer.distance(kept[i], kept[j]) >= AccentOffer.LIMIT)
                }
            }
        }
    }

    /** Prints what "The theme's own" leaves out, for the record. */
    @Test fun leftOutWithTheThemesOwn() {
        for (spec in Themes.offered(false)) for (dark in listOf(false, true)) {
            val out = groups.flatMap { g -> g.map { it.id } - offered(spec, dark, g).toSet() }
            println("LEFTOUT ${spec.id} ${if (dark) "dark" else "light"}: $out")
        }
    }

    @Test fun blackChosenOnPaperIsOfferedOnEveryThemeWithNoneNearIt() {
        for (spec in Themes.ALL) for (dark in listOf(false, true)) {
            val mono = offered(spec, dark, Accents.MONO, "black")
            assertTrue(spec.id, "black" in mono)
            if (spec.accentRule == AccentRule.IGNORES) continue
            val black = AccentOffer.lab(shown(spec, dark, Accents.byId("black")!!))
            for (id in mono - "black") assertTrue("${spec.id} $dark $id", AccentOffer.distance(black, AccentOffer.lab(shown(spec, dark, Accents.byId(id)!!))) >= AccentOffer.LIMIT)
        }
    }

    @Test fun theSetStaysUntilTheKeyChangesAlsoAcrossARecreation() {
        val m = AccentOffer.Memory()
        assertEquals(setOf("a", "b"), m.offered("k", null) { setOf("a", "b") })
        assertEquals(setOf("a", "b"), m.offered("k", "b") { error("decided again") })
        val again = AccentOffer.Memory().apply { restore(m.save()) }
        assertEquals(setOf("a", "b"), again.offered("k", "a") { error("decided again") })
        assertEquals(setOf("c"), again.offered("other", null) { setOf("c") })
        assertEquals(setOf("d"), again.offered("other", "d") { setOf("d") }) // the chosen color is always to be seen
        again.clear()
        assertEquals(setOf("e"), again.offered("other", null) { setOf("e") })
    }
}
