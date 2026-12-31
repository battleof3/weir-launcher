package dev.cleanroom.launcher.list

/**
 * Space above the first row of every section, at size factor 1: 32 dp as drawn at the default size step (answer 023), scaled with the size
 * setting (answer 006 S1).
 */
const val SECTION_GAP_DP = 32f / 1.15f

/** The other sections fade back in over this long when the strip is released (answer 006; decelerating, so most of it is visible within 100 ms like the strip's return). */
const val SPOT_RETURN_MS = 140L

/**
 * Where a section sits in the visible list area (spec 02 §4, answer 006). Pure math, used for the spotlight shown
 * while scrubbing and for the position the full list keeps on release, so that both are the same by construction.
 *
 * Rows are described by their own height and the gap above them (the space between sections is the gap above a
 * section's first row). All values are px.
 */
object SectionPlacement {
    /** Answer 009 §2: the first entry's top is placed at this share of the visible area's height, from its top (the placement line). */
    const val LINE_FRACTION = 1f / 3f

    /** The placement line in an area [area] px high (plus [centerExtra], see [firstEntryTop]), from the area's top. */
    fun line(area: Int, centerExtra: Int = 0): Int = ((area + centerExtra) * LINE_FRACTION).toInt()

    /**
     * Distance from the top of the visible area to the top of row [row] (the first entry of the section, without its gap)
     * when the section is placed as 02 §4 says, amended by answer 009 §2: the first entry's top at the placement line ([line],
     * one third of [area] from its top); where the list
     * cannot scroll that far (the section is near its start or its end), the list stays at its top or at its end.
     * [centerExtra] is room at the end of the area that only exists to keep the last row clear of the dot button on the other edge
     * (003 A05.3): sections are placed in the area including it, so they sit where they would with the strip on either edge.
     */
    fun firstEntryTop(
        heights: IntArray, gaps: IntArray, row: Int, area: Int, toEnd: Boolean = false, centerExtra: Int = 0,
        stayTop: Boolean = false, alphaEnd: Int = -1,
    ): Int {
        if (heights.isEmpty()) return 0
        val r = row.coerceIn(0, heights.size - 1)
        var above = 0L
        for (i in 0 until r) above += heights[i] + gaps[i]
        val entryTop = above + gaps[r]                 // content coordinate of the first entry's top
        var total = 0L
        for (i in heights.indices) total += heights[i] + gaps[i]
        val wanted = line(area, centerExtra).toLong()                  // where the first entry's top should be in the area
        val maxScroll = maxOf(0L, total - area)
        // The more marker (answer 006 §2) always means the list at its end, even when the extra section is long enough to reach the line.
        // Answer 009 L4: the first letter leaves the list at its top; the last letters (everything from the section to the end of
        // the alphabetical part fits below the line) scroll the list to its end, so the rows after them (settings, recent apps) show.
        var tail = Long.MAX_VALUE
        if (alphaEnd in 1..heights.size) {
            var end = 0L
            for (i in 0 until alphaEnd) end += heights[i] + gaps[i]
            tail = end - entryTop
        }
        val lastLetters = tail <= area - wanted
        // A letter's own section must stay on screen: when the list's end is further away than the section's start (the rows after
        // the alphabetical part are long), the list stops with the section's first entry at the area's top instead (QA r17 observation).
        val endScroll = if (alphaEnd >= 1) minOf(maxScroll, entryTop) else maxScroll
        val scroll = when {
            stayTop -> 0L
            toEnd || lastLetters -> endScroll
            else -> (entryTop - wanted).coerceIn(0L, maxScroll)
        }
        return (entryTop - scroll).toInt()
    }

    /** The layout manager's offset for scrollToPositionWithOffset: it positions the decorated row, i.e. including the gap above it. */
    fun layoutOffset(
        heights: IntArray, gaps: IntArray, row: Int, area: Int, toEnd: Boolean = false, centerExtra: Int = 0,
        stayTop: Boolean = false, alphaEnd: Int = -1,
    ): Int =
        firstEntryTop(heights, gaps, row, area, toEnd, centerExtra, stayTop, alphaEnd) - gaps[row.coerceIn(0, gaps.size - 1)]

    /** Row range [start, end) of the section whose first row is [firstRow]; [starts] are all section starts in ascending order, [rowCount] ends the last. */
    fun sectionRange(starts: List<Int>, rowCount: Int, firstRow: Int): IntRange {
        val i = starts.indexOf(firstRow)
        val end = if (i >= 0 && i + 1 < starts.size) starts[i + 1] else rowCount
        return firstRow until end
    }
}
