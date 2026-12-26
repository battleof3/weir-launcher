package dev.cleanroom.launcher.ui

import java.util.Collections
import java.util.WeakHashMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeakSetTest {
    /** A set whose one element is collected right after its size was read, as in the crash of QA r28 p1 (Home pressed after a dialog). */
    private class Emptied<T> : AbstractMutableSet<T>() {
        override val size get() = 1
        override fun add(element: T) = false
        override fun iterator(): MutableIterator<T> = object : MutableIterator<T> {
            override fun hasNext() = false
            override fun next(): T = throw NoSuchElementException()
            override fun remove() = throw IllegalStateException()
        }
    }

    @Test fun anElementCollectedAfterTheSizeWasRead() = assertEquals(emptyList<Any>(), WeakSet(Emptied<Any>()).snapshot())

    /** The same with the real thing: the collector works while copies are made. */
    @Test fun copiesWhileTheCollectorWorks() {
        val until = System.nanoTime() + 1_000_000_000L
        var gone = 0
        val busy = Thread { while (System.nanoTime() < until) { System.gc(); Thread.yield() } }.apply { start() }
        while (System.nanoTime() < until) {
            val s = WeakSet<Any>(Collections.newSetFromMap(WeakHashMap()))
            s.add(Any())
            for (i in 0 until 200) if (s.snapshot().isEmpty()) { gone++; break }
        }
        busy.join()
        assertTrue("the collector took none", gone > 0)
    }

    @Test fun keepsWhatIsHeld() {
        val a = Any(); val b = Any(); val s = WeakSet<Any>()
        s.add(a); s.add(b); s.add(a)
        System.gc()
        assertEquals(setOf(a, b), s.snapshot().toSet())
        s.clear(); assertTrue(s.snapshot().isEmpty())
    }
}
