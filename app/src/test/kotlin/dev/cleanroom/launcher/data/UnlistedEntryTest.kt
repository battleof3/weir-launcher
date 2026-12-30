package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.dot.DotAction
import dev.cleanroom.launcher.dot.DotAssignment
import dev.cleanroom.launcher.dot.DotLogic
import dev.cleanroom.launcher.dot.Gesture
import dev.cleanroom.launcher.entry
import dev.cleanroom.launcher.model.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Answer 021: an entry that isn't listed while its app is installed costs neither the favorite nor the dot button's action. */
class UnlistedEntryTest {
    private val one = entry("One", comp = "multi/.One")
    private val two = entry("Two", comp = "multi/.Two")
    private val three = entry("Three", comp = "multi/.Three")
    private val mail = entry("Mail")
    private val ok = setOf(0L)
    private fun favs(vararg e: AppEntry) = e.map { Fav(it.key, it.packageName) }
    private fun rec(f: List<Fav>, now: Long, vararg listed: AppEntry) = FavoritesLogic.reconcile(f, listed.toList(), ok, now)

    @Test fun oneOfThreeSwitchedOffAndOnAgain() {
        val before = favs(one, mail, two)
        val off = rec(before, 1000, two, three, mail)
        assertEquals(before.map { it.key }, off.map { it.key })
        assertEquals(1000L, off[0].missingSince)
        assertEquals(before, rec(off, 2000, one, two, three, mail))
    }

    @Test fun theDotButtonKeepsItsAction() {
        val m = mapOf(Gesture.TAP to DotAssignment(DotAction.App(one.key.component, 0)))
        val off = DotLogic.reconcile(m, listOf(two, three), ok, 1000)
        assertEquals(1000L, off.getValue(Gesture.TAP).missingSince)
        assertEquals(m, DotLogic.reconcile(off, listOf(one, two, three), ok, 2000))
    }

    @Test fun aFavoriteThatMovedToTheLastEntryComesBack() {
        val before = favs(mail, one)
        val moved = rec(before, 1000, two, mail)
        assertEquals(listOf(mail.key, two.key), moved.map { it.key })
        assertEquals(before, rec(moved, 2000, one, two, mail))
    }

    @Test fun twoFavoritesAndOneEntryLeft() {
        val before = favs(one, mail, two)
        val left = rec(before, 1000, three, mail)
        assertEquals("the first one moves, the other is remembered", 3, left.size)
        assertTrue(left[0].key == three.key && left[2].missingSince == 1000L)
        assertEquals(before, rec(left, 2000, one, two, three, mail))
    }

    private val days = 14 * dev.cleanroom.launcher.list.DAY_MS

    @Test fun reorderedMeanwhile_itGoesBackAtItsNewPlace() {
        val moved = rec(favs(one, mail), 1000, two, mail)
        val turned = FavoritesLogic.reorder(moved, listOf(mail.key, two.key))
        assertEquals(favs(mail, one), rec(turned, 2000, one, two, mail))
    }

    @Test fun removedMeanwhile_nothingReturns() {
        val moved = rec(favs(one, mail), 1000, two, mail)
        val removed = FavoritesLogic.remove(moved, two.key)
        assertEquals(favs(mail), rec(removed, 2000, one, two, mail))
        assertEquals("added again it is a new one", favs(mail, two), rec(removed + favs(two), 2000, one, two, mail))
    }

    /** Two favorites, one entry left, and the user removes what stands there: the other one doesn't take the place, but does return. */
    @Test fun theRememberedOneDoesNotTakeTheRemovedOnesPlace() {
        val left = FavoritesLogic.remove(rec(favs(one, mail, two), 1000, three, mail), three.key)
        val later = rec(left, 2000, three, mail)
        assertEquals(listOf(mail.key, two.key), later.map { it.key }); assertEquals(1000L, later[1].missingSince)
        assertEquals(favs(mail, two), rec(later, 3000, one, two, three, mail))
    }

    @Test fun afterFourteenDaysItStaysWhereItMoved() {
        val moved = rec(favs(one, mail), 1000, two, mail)
        assertEquals("within the time", favs(one, mail), rec(moved, 1000 + days, one, two, mail))
        assertEquals(favs(two, mail), rec(moved, 1001 + days, one, two, mail))
        assertEquals("forgotten, then listed", favs(two, mail), rec(rec(moved, 1001 + days, two, mail), 1002 + days, one, two, mail))
    }

    @Test fun afterSeveralMovesBackToTheOneTheUserChose() {
        val twice = rec(rec(favs(one, mail), 1000, two, mail), 2000, three, mail)
        assertEquals(WayBack(one.key.component, 1000), twice[0].way)
        assertEquals("the one in between returns", three.key, rec(twice, 3000, two, three, mail)[0].key)
        assertEquals(favs(one, mail), rec(twice, 3000, one, two, three, mail))
    }

    /** Remembered first, moved later: the 14 days count from when the chosen entry left. */
    @Test fun theTimeCountsFromWhenItLeft() {
        val moved = rec(rec(favs(one), 1000, two, three), 5000, two)
        assertEquals(WayBack(one.key.component, 1000), moved[0].way)
    }

    @Test fun anAppThatSwitchesItsIconFiveTimes() {
        var f = favs(mail, one)
        for (i in 1..5L) {
            f = rec(f, i * 1000, two, mail); assertEquals(listOf(mail.key, two.key), f.map { it.key })
            f = rec(f, i * 1000 + 500, one, mail); assertEquals(favs(mail, one), f)
        }
    }

    @Test fun theOtherEntryIsAFavoriteAlready() {
        val before = favs(one, two)
        assertEquals(listOf(one.key, two.key), rec(before, 1000, two).map { it.key })
        assertEquals(before, rec(rec(before, 1000, two), 2000, one, two))
        // Added by the user after the move: a favorite of its own; both show when the first returns.
        val moved = rec(favs(one), 1000, two)
        assertEquals(favs(one, three), rec(moved + favs(three), 2000, one, two, three))
    }

    @Test fun nothingListedForAMoment() {
        val before = favs(one, mail, two)
        assertEquals(before, rec(rec(before, 1000), 2000, one, two, three, mail))
        assertEquals("one after the other", before, rec(rec(rec(rec(before, 1000), 1100, three), 1200, two, three), 1300, one, two, three, mail))
    }

    @Test fun onlyAnAppThatIsGoneIsDroppedAtOnce() {
        val before = favs(one, mail, two)
        assertEquals(favs(mail), FavoritesLogic.reconcile(before, listOf(mail), ok, 1000) { p, _ -> p == "multi" })
        val m = mapOf(Gesture.TAP to DotAssignment(DotAction.App(one.key.component, 0)))
        assertTrue(DotLogic.reconcile(m, listOf(mail), ok, 1000, packageGone = { p, _ -> p == "multi" }).isEmpty())
        assertEquals("entries are listed, so it is there", 3, FavoritesLogic.reconcile(before, listOf(three, mail), ok, 1000) { _, _ -> true }.size)
    }

    @Test fun goneOnlyAfterTwoLooks() {
        val l = GoneLooks(1000)
        assertEquals(null, l.look("p", 0, true, 5000)); assertEquals(null, l.look("p", 0, true, 5900)); assertEquals(true, l.look("p", 0, true, 6000))
        assertEquals("another profile", null, l.look("p", 10, true, 6000))
        assertEquals("there again", false, l.look("p", 0, false, 6100)); assertEquals(null, l.look("p", 0, true, 7500))
        l.look("multi", 0, true, 0); l.here(listOf(one)); assertEquals(null, l.look("multi", 0, true, 9000))
    }

    /** The dot button's action moves and returns like a favorite, whatever else uses the entry. */
    @Test fun theActionMovesAndGoesBack() {
        fun act(e: AppEntry) = DotAction.App(e.key.component, 0)
        val m = mapOf(Gesture.TAP to DotAssignment(act(one)), Gesture.SWIPE_UP to DotAssignment(act(two)))
        val moved = DotLogic.reconcile(m, listOf(two), ok, 1000)
        assertEquals(act(two), moved.getValue(Gesture.TAP).action)
        val again = DotLogic.reconcile(moved, listOf(three), ok, 2000)
        assertEquals(m, DotLogic.reconcile(again, listOf(one, two, three), ok, 3000))
        assertEquals("after 14 days it stays", act(two), DotLogic.reconcile(moved, listOf(one, two), ok, 1001 + days).getValue(Gesture.TAP).action)
        val anew = moved + (Gesture.TAP to DotAssignment(act(two)))
        assertEquals("assigned anew", anew, DotLogic.reconcile(anew, listOf(one, two), ok, 2000))
    }
}
