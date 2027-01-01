package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.lock.LockAnimation
import dev.cleanroom.launcher.lock.LockDice
import dev.cleanroom.launcher.lock.LockMath
import dev.cleanroom.launcher.lock.LockStyle
import dev.cleanroom.launcher.settings.LockAnimationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Task 032 A, B4, D1 and E, the parts that are numbers and rules. */
class LockAnimationTest {
    @Test fun nothingAtTheStartAndBlackAtTheEnd() {
        for (f in listOf<(Float) -> Float>(LockMath::ease, LockMath::squeeze, LockMath::white, LockMath::darken)) {
            assertEquals(0f, f(0f), 1e-4f); assertEquals(1f, f(1f), 1e-4f)
            var last = 0f
            for (i in 0..100) { val v = f(i / 100f); assertTrue(v >= last); last = v }
        }
        assertEquals(1f, LockMath.line(0.58f), 1e-4f); assertEquals(0f, LockMath.line(1f), 1e-4f)
        assertEquals(1f, LockMath.light(0.8f), 1e-4f); assertEquals(0f, LockMath.light(1f), 1e-4f)
        assertEquals(0.55f, LockMath.shrink(1f), 1e-4f)
        assertEquals(0.5f, LockMath.light(1f - 1f / 12), 1e-3f)
    }

    @Test fun everyTileIsBlackInTime() {
        val n = 84
        for (r in 0 until n) { assertEquals(0f, LockMath.tile(0f, r, n), 0f); assertEquals(1f, LockMath.tile(1f, r, n), 1e-4f) }
        assertEquals(0f, LockMath.tile(0.7f, n - 1, n), 1e-4f)
        assertEquals(1f, LockMath.tile(0.3f, 0, n), 1e-4f)
        assertEquals(14, LockMath.rows(1080, 2400)); assertEquals(6, LockMath.rows(1080, 1080))
    }

    @Test fun theOpeningStartsAtTheFarthestCorner() {
        assertEquals(5f, LockMath.farthest(0f, 0f, 3f, 4f), 1e-4f)
        assertEquals(5f, LockMath.farthest(3f, 4f, 3f, 4f), 1e-4f)
        assertEquals(2.5f, LockMath.farthest(1.5f, 2f, 3f, 4f), 1e-4f)
    }

    @Test fun lengths() {
        assertEquals(150, LockMath.length(10)); assertEquals(1500, LockMath.length(9000)); assertEquals(300, LockMath.length(310)); assertEquals(450, LockMath.length(450))
        assertEquals(0, LockMath.plays(300, 0f)); assertEquals(150, LockMath.plays(300, 0.5f)); assertEquals(3000, LockMath.plays(1500, 10f)); assertEquals(3000, LockMath.plays(300, 10f))
        assertEquals(0, (LockMath.QUICK - LockMath.FROM) % LockMath.STEP + (LockMath.RELAXED - LockMath.FROM) % LockMath.STEP)
    }

    @Test fun randomUsesAllAndNoneTwiceInARow() {
        val dice = LockDice(Random(7))
        val seen = List(50) { dice.resolve(LockStyle.RANDOM) }
        assertEquals(LockStyle.REAL.toSet(), seen.toSet()); assertEquals(8, LockStyle.REAL.size)
        for ((a, b) in seen.zipWithNext()) assertTrue(a != b)
        assertEquals(LockStyle.IRIS, dice.resolve(LockStyle.IRIS))
    }

    @Test fun anUnknownStyleIsNone() {
        for (s in listOf(null, "", "sparkles", "CRT ")) assertEquals(LockStyle.NONE, LockStyle.fromId(s))
        for (s in LockStyle.entries) assertEquals(s, LockStyle.fromId(s.id))
        assertEquals("", Settings().lockStyle); assertEquals(LockMath.QUICK, Settings().lockMs)
    }

    @Test fun thePhonesOwnAnimation() {
        fun says(vararg v: String?) = LockAnimation.says(v.map { s -> { s } })
        assertFalse(says(null, null, null)); assertFalse(says("0", "0", "0.0")); assertFalse(says("on", "", "NaN"))
        for (i in 0..2) assertTrue(LockAnimation.says(List(3) { n -> { if (n == i) "1" else throw SecurityException() } }))
        assertFalse(LockAnimation.says(List(3) { { throw SecurityException() } }))
        assertTrue(says("-1", null, null))
    }

    @Test fun itRestsUntilTurnedOnAndUntilNone() {
        val crt = Settings(lockStyle = "crt")
        assertTrue(LockAnimation.rests(crt, true)); assertFalse(LockAnimation.rests(crt, false)); assertFalse(LockAnimation.rests(crt, null))
        val on = LockAnimationSettings.chosen(crt, LockStyle.IRIS, own = true)
        assertFalse(LockAnimation.rests(on, true))
        assertTrue(LockAnimationSettings.chosen(on, LockStyle.FADE, own = false).lockAnyway)
        val none = LockAnimationSettings.chosen(on, LockStyle.NONE, own = true)
        assertFalse(none.lockAnyway); assertEquals("", none.lockStyle)
        assertFalse(LockAnimationSettings.chosen(Settings(), LockStyle.CRT, own = false).lockAnyway)
    }
}
