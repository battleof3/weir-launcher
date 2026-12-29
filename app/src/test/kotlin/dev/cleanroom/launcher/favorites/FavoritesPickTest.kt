package dev.cleanroom.launcher.favorites

import dev.cleanroom.launcher.data.Fav
import dev.cleanroom.launcher.data.FavoritesLogic
import dev.cleanroom.launcher.entry
import dev.cleanroom.launcher.favorites.FavoritesPick.Part
import dev.cleanroom.launcher.favorites.FavoritesPick.Row
import dev.cleanroom.launcher.list.AppListBuilder
import dev.cleanroom.launcher.model.EntryKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 024 A: the parts of the favorites page, slips, and the slots of favorites that can't be shown now. */
class FavoritesPickTest {
    private val apps = listOf("Alarm", "Bank", "Camera", "Drive", "Email", "Files", "Gallery", "Hue").map { entry(it) }
    private val key = apps.associate { it.label to it.key }
    private val byKey = apps.associateBy { it.key }
    private val model = AppListBuilder.build(apps, false, emptyMap(), 0L)
    private fun k(vararg s: String) = s.map { key[it] ?: EntryKey("gone.$it/.Main", 0) }
    private fun FavoritesPick.list(p: Part) = rows(model, byKey, null).filterIsInstance<Row.App>().filter { it.part == p }.map { (if (it.on) "" else "-") + it.entry.label }

    @Test fun partsInOrder() {
        val p = FavoritesPick(); p.stored(k("Files", "Bank"))
        p.suggest(apps, mapOf(key["Alarm"]!! to 1, key["Files"]!! to 9, key["Camera"]!! to 3, key["Drive"]!! to 3, key["Email"]!! to 2, key["Gallery"]!! to 4, key["Hue"]!! to 1))
        assertEquals(listOf("Files", "Bank"), p.list(Part.FAVORITES))
        assertEquals(listOf("-Gallery", "-Camera", "-Drive", "-Email", "-Alarm"), p.list(Part.SUGGESTIONS))
        assertEquals(listOf("-Alarm", "Bank", "-Camera", "-Drive", "-Email", "Files", "-Gallery", "-Hue"), p.list(Part.ALL))
        assertEquals(listOf(Part.FAVORITES, Part.SUGGESTIONS, Part.ALL), p.rows(model, byKey, null).filterIsInstance<Row.Title>().map { it.part })
        assertEquals("A", p.rows(model, byKey, null).filterIsInstance<Row.App>().first { it.part == Part.ALL }.letter)
    }

    @Test fun noSuggestionsWithoutLaunches() {
        val p = FavoritesPick(); p.stored(k("Files")); p.suggest(apps, emptyMap())
        assertEquals(2, p.rows(model, byKey, null).count { it is Row.Title })
    }

    @Test fun suggestionsStayWhileThePageIsOpen() {
        val p = FavoritesPick(); p.stored(k("Files")); p.suggest(apps, mapOf(key["Bank"]!! to 2))
        p.stored(k("Files", "Bank")); p.suggest(apps, mapOf(key["Hue"]!! to 9))
        assertEquals(listOf("Bank"), p.list(Part.SUGGESTIONS))
    }

    @Test fun anUncheckedFavoriteKeepsItsRowAndItsSlot() {
        val p = FavoritesPick(); p.stored(k("Files", "Bank", "Hue"))
        p.slip(key["Bank"]!!); p.stored(k("Files", "Hue"))
        assertEquals(listOf("Files", "-Bank", "Hue"), p.list(Part.FAVORITES))
        assertTrue(p.slippedNow(key["Bank"]!!)); assertEquals(key["Files"], p.before(key["Bank"]!!))
        p.stored(k("Files", "Bank", "Hue"))
        assertFalse(p.slippedNow(key["Bank"]!!)); assertEquals(listOf("Files", "Bank", "Hue"), p.list(Part.FAVORITES))
    }

    @Test fun severalSlipsKeepTheirOrder() {
        val p = FavoritesPick(); p.stored(k("Files", "Bank", "Hue"))
        for (n in listOf("Files", "Bank")) p.slip(key[n]!!)
        p.stored(k("Hue"))
        assertEquals(listOf("-Files", "-Bank", "Hue"), p.list(Part.FAVORITES))
        assertEquals(null, p.before(key["Bank"]!!))
        p.settle(); assertEquals(listOf("Hue"), p.list(Part.FAVORITES))
    }

    @Test fun aRemovedAppLeavesNoRow() {
        val p = FavoritesPick(); p.stored(k("Files", "Bank")); p.stored(k("Bank"))
        assertEquals(listOf("Bank"), p.list(Part.FAVORITES))
    }

    @Test fun unavailableOnesAreNotShownButHoldTheirSlot() {
        val p = FavoritesPick(); p.stored(k("Files", "Away", "Bank"))
        assertEquals(listOf("Files", "Bank"), p.list(Part.FAVORITES))
        assertEquals(k("Away").first(), p.before(key["Bank"]!!))
        assertEquals(listOf(1, 2), p.rows(model, byKey, null).filterIsInstance<Row.App>().filter { it.part == Part.FAVORITES }.map { it.place })
    }

    @Test fun textShowsMatchesOnlyInTheListsOrder() {
        val p = FavoritesPick(); p.stored(k("Files"))
        val r = p.rows(model, byKey) { "a" in it.label.lowercase() }
        assertEquals(listOf("Alarm", "Bank", "Camera", "Email", "Gallery"), r.map { (it as Row.App).entry.label })
        assertTrue(r.none { (it as Row.App).handle })
    }

    // ---- the order with unavailable favorites (A3)
    private fun f(vararg s: String) = k(*s).map { Fav(it, it.component.substringBefore('/')) }

    @Test fun anUnavailableFavoriteStaysBehindTheOneItFollowed() {
        assertEquals(f("Bank", "Files", "Away", "Hue"), FavoritesLogic.reorder(f("Files", "Away", "Bank", "Hue"), k("Bank", "Files", "Hue")))
        assertEquals(f("Hue", "Bank", "Away", "Gone"), FavoritesLogic.reorder(f("Bank", "Away", "Gone", "Hue"), k("Hue", "Bank")))
    }
    @Test fun orFirstIfItFollowedNone() = assertEquals(f("Away", "Hue", "Bank"), FavoritesLogic.reorder(f("Away", "Bank", "Hue"), k("Hue", "Bank")))

    @Test fun theHintComesOncePerCrossing() {
        assertTrue(FavoritesLogic.crosses(9, 10)); assertFalse(FavoritesLogic.crosses(10, 11)); assertFalse(FavoritesLogic.crosses(8, 9)); assertFalse(FavoritesLogic.crosses(10, 9))
    }
}
