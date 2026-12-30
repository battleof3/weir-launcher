package dev.cleanroom.launcher.dot

import dev.cleanroom.launcher.entry
import dev.cleanroom.launcher.list.DAY_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DotLogicTest {
    private val a = entry("Alpha")
    private val aWork = entry("Alpha", comp = a.key.component, work = true)
    private fun app(e: dev.cleanroom.launcher.model.AppEntry) = DotAction.App(e.key.component, e.key.serial)
    private val ok = setOf(0L, 10L)

    @Test fun presentAppIsKeptAndRecovers() {
        val m = mapOf(Gesture.TAP to DotAssignment(app(a), missingSince = 5L))
        val r = DotLogic.reconcile(m, listOf(a), ok, 100L)
        assertNull(r[Gesture.TAP]!!.missingSince)
    }

    @Test fun uninstalledAppIsClearedAtOnce() {
        val m = mapOf(Gesture.TAP to DotAssignment(app(a)), Gesture.SWIPE_UP to DotAssignment(DotAction.Builtin("open_search")))
        val r = DotLogic.reconcile(m, emptyList(), ok, 100L, packageGone = { _, _ -> true })
        assertEquals(setOf(Gesture.SWIPE_UP), r.keys)
    }

    @Test fun temporarilyUnavailableKeptThenClearedAfterFourteenDays() {
        val m = mapOf(Gesture.TAP to DotAssignment(app(a)))
        val r1 = DotLogic.reconcile(m, emptyList(), ok, 1000L)
        assertEquals(1000L, r1[Gesture.TAP]!!.missingSince)
        val r2 = DotLogic.reconcile(r1, emptyList(), ok, 1000L + 14 * DAY_MS)
        assertEquals(1, r2.size)
        val r3 = DotLogic.reconcile(r1, emptyList(), ok, 1000L + 14 * DAY_MS + 1)
        assertEquals(0, r3.size)
    }

    @Test fun profileNotReadIsLeftAlone() {
        val m = mapOf(Gesture.TAP to DotAssignment(app(aWork)))
        assertEquals(m, DotLogic.reconcile(m, emptyList(), setOf(0L), 5L, packageGone = { _, _ -> true }))
    }

    @Test fun updateFollowsSingleActivityForEveryGesture() {
        val moved = entry("Alpha", comp = "${a.packageName}/.NewMain")
        val m = mapOf(Gesture.TAP to DotAssignment(app(a)), Gesture.SWIPE_UP to DotAssignment(app(a)))
        val r = DotLogic.reconcile(m, listOf(moved), ok, 1L)
        assertEquals(app(moved), r[Gesture.TAP]!!.action)
        assertEquals(app(moved), r[Gesture.SWIPE_UP]!!.action)
    }

    /** Answer 021: it was cleared before. */
    @Test fun severalEntriesLeftKeepsIt() {
        val x = entry("X1", comp = "${a.packageName}/.One"); val y = entry("X2", comp = "${a.packageName}/.Two")
        val m = mapOf(Gesture.TAP to DotAssignment(app(a)))
        assertEquals(mapOf(Gesture.TAP to DotAssignment(app(a), 1L)), DotLogic.reconcile(m, listOf(x, y), ok, 1L))
    }

    @Test fun workAndPersonalAreSeparateAssignments() {
        val m = mapOf(Gesture.TAP to DotAssignment(app(a)), Gesture.SWIPE_LEFT to DotAssignment(app(aWork)))
        val r = DotLogic.reconcile(m, listOf(a, aWork), ok, 1L)
        assertEquals(m, r)
        // Work app removed: only the work assignment goes.
        val r2 = DotLogic.reconcile(m, listOf(a), ok, 1L, packageGone = { _, s -> s == 10L })
        assertEquals(setOf(Gesture.TAP), r2.keys)
    }

    @Test fun removedShortcutIsCleared() {
        val sc = DotAction.Shortcut(a.packageName, "s1", 0L)
        val m = mapOf(Gesture.TAP to DotAssignment(sc))
        assertEquals(m, DotLogic.reconcile(m, listOf(a), ok, 1L))
        assertEquals(0, DotLogic.reconcile(m, listOf(a), ok, 1L, shortcutGone = { _, id, _ -> id == "s1" }).size)
    }

    @Test fun shortcutOfUninstalledPackageIsCleared() {
        val sc = DotAction.Shortcut(a.packageName, "s1", 0L)
        val m = mapOf(Gesture.TAP to DotAssignment(sc))
        assertEquals(0, DotLogic.reconcile(m, emptyList(), ok, 1L, packageGone = { _, _ -> true }).size)
    }

    @Test fun builtinsNeverChange() {
        val m = mapOf(Gesture.TAP to DotAssignment(DotAction.Builtin("launch_camera")))
        assertEquals(m, DotLogic.reconcile(m, emptyList(), ok, 1L, packageGone = { _, _ -> true }))
    }

    @Test fun assignmentOfRemovedProfileIsClearedAtOnce() {
        val m = mapOf(
            Gesture.TAP to DotAssignment(app(a)), Gesture.SWIPE_RIGHT to DotAssignment(app(aWork)),
            Gesture.SWIPE_UP to DotAssignment(DotAction.Shortcut(a.packageName, "s", 10L)),
            Gesture.SWIPE_DOWN to DotAssignment(DotAction.Builtin(DotAction.Builtin.WORK_PROFILE)),
        )
        val r = DotLogic.reconcile(m, listOf(a), setOf(0L), 5L, existing = setOf(0L))
        assertEquals(setOf(Gesture.TAP, Gesture.SWIPE_DOWN), r.keys)
    }

    @Test fun recreatedProfileWithNewSerialDoesNotRevive() {
        val m = mapOf(Gesture.SWIPE_RIGHT to DotAssignment(app(aWork)))
        val cleared = DotLogic.reconcile(m, listOf(a), setOf(0L), 5L, existing = setOf(0L))
        val aWork11 = entry("Alpha", comp = a.key.component, work = true, serial = 11L)
        assertEquals(0, DotLogic.reconcile(cleared, listOf(a, aWork11), setOf(0L, 11L), 6L, existing = setOf(0L, 11L)).size)
    }

    @Test fun unknownProfileListClearsNothing() {
        val m = mapOf(Gesture.SWIPE_RIGHT to DotAssignment(app(aWork)))
        assertEquals(m, DotLogic.reconcile(m, listOf(a), setOf(0L), 5L, existing = null))
    }

    @Test fun profileExistsButAppNotInstalledInItIsClearedButUnavailableKept() {
        val m = mapOf(Gesture.SWIPE_RIGHT to DotAssignment(app(aWork)))
        assertEquals(0, DotLogic.reconcile(m, listOf(a), ok, 5L, existing = ok, packageGone = { _, _ -> true }).size)
        assertEquals(5L, DotLogic.reconcile(m, listOf(a), ok, 5L, existing = ok)[Gesture.SWIPE_RIGHT]!!.missingSince)
    }
}

class TorchStateTest {
    @Test fun offTurnsOnAndOnTurnsOff() {
        val t = TorchState()
        t.onChanged(false); assertEquals(true, t.target())
        t.onChanged(true); assertEquals(false, t.target())
    }

    @Test fun torchTurnedOnElsewhereIsTurnedOff() { // for example from quick settings
        val t = TorchState()
        t.onChanged(true)
        assertEquals(false, t.target())
    }

    @Test fun unavailableTorchHasNoTargetUntilItReportsAgain() {
        val t = TorchState()
        t.onChanged(false); t.onUnavailable()
        assertNull(t.target())
        t.onChanged(false)
        assertEquals(true, t.target())
    }

    @Test fun unknownStateCountsAsOff() { assertEquals(true, TorchState().target()) }
}
