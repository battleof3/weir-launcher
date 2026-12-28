package dev.cleanroom.launcher.search

import java.util.EnumSet

/**
 * Task 021 B4: the slower sections come together, when all sources have answered or [WAIT_MS] after the last change of the query.
 * Plain data; the clock is the caller's.
 */
class Answers {
    private val open = EnumSet.noneOf(Section::class.java)
    private var held = false
    /** The rows of the slower sources that are not shown yet are held back. */
    val waiting get() = held

    /** The query has changed and [asked] are looking for it. */
    fun ask(asked: Collection<Section>) { open.clear(); open.addAll(asked); held = open.isNotEmpty() }
    /** Returns whether this was the last answer waited for: the step is now. */
    fun answered(s: Section): Boolean { open.remove(s); return held && open.isEmpty().also { if (it) held = false } }
    /** The time is over. Returns whether anything was still held. */
    fun over(): Boolean = held.also { held = false }

    companion object { const val WAIT_MS = 300L }
}
