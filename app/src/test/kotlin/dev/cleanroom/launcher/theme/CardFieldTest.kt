package dev.cleanroom.launcher.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/** QA r41 part B, F3: in every theme, light and dark, the field on a settings card can be told from the card. */
class CardFieldTest {
    @Test fun everyFieldIsSeenOnItsCard() {
        for (spec in Themes.ALL) for (dark in listOf(false, true)) {
            val t = spec.resolve(dark, null); val card = HomeKit.cardColor(t)
            val fill = Contrast.ratio(Contrast.over(t.colors.field, card), card); val edge = Contrast.ratio(Contrast.over(HomeKit.fieldEdge(t), card), card)
            assertTrue("${spec.id} dark=$dark fill $fill edge $edge", !HomeKit.fieldNeedsEdge(t) || edge >= HomeKit.EDGE_APART)
        }
    }
}
