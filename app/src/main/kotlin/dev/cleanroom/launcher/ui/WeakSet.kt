package dev.cleanroom.launcher.ui

import java.util.Collections
import java.util.WeakHashMap

/**
 * Remembers things without keeping them alive. The collector may take one away at any moment, also between a look at the size and the
 * step to the first element; `toList()` does just that with a single element and throws then (QA r28 p1, 011 T8). So a copy is made
 * only by [snapshot], which asks before every step and never relies on the size. [set] is given by tests only.
 */
class WeakSet<T : Any>(private val set: MutableSet<T> = Collections.newSetFromMap(WeakHashMap())) {
    fun add(t: T) { set.add(t) }
    fun clear() = set.clear()

    /** What is still there, held by the list from now on. */
    fun snapshot(): List<T> {
        val out = ArrayList<T>()
        for (t in set) out.add(t)
        return out
    }
}
