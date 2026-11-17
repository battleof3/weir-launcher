package dev.cleanroom.launcher.list

/** Space above the first row of every section at the default size (scaled with the size setting), answer 006 S1. */
const val SECTION_GAP_DP = 24f

/** The other sections fade back in over this long when the strip is released (answer 006; within the ~100 ms budget). */
const val SPOT_RETURN_MS = 100L

/**
 * Where a section sits in the visible list area (spec 02 §4, answer 006). Pure maths, used for the spotlight shown
 * while scrubbing and for the position the full list keeps on release, so that both are the same by construction.
 *
 * Rows are described by their own height and the gap above them (the space between sections is the gap above a
 * section's first row). All values are px.
 */
object SectionPlacement {
    /**
     * Distance from the top of the visible area to the top of row [row] (the first entry of the section, without its gap)
     * when the section is placed as 02 §4 says: the first entry's row centred vertically in [area]; where the list
     * cannot scroll that far (the section is near its start or its end), the list stays at its top or at its end.
     */
    fun firstEntryTop(heights: IntArray, gaps: IntArray, row: Int, area: Int): Int {
        if (heights.isEmpty()) return 0
        val r = row.coerceIn(0, heights.size - 1)
        var above = 0L
        for (i in 0 until r) above += heights[i] + gaps[i]
        val entryTop = above + gaps[r]                 // content coordinate of the first entry's top
        var total = 0L
        for (i in heights.indices) total += heights[i] + gaps[i]
        val wanted = area / 2 - heights[r] / 2         // where the first entry's top should be in the area
        val maxScroll = maxOf(0L, total - area)
        val scroll = (entryTop - wanted).coerceIn(0L, maxScroll)
        return (entryTop - scroll).toInt()
    }

    /** The layout manager's offset for scrollToPositionWithOffset: it positions the decorated row, i.e. including the gap above it. */
    fun layoutOffset(heights: IntArray, gaps: IntArray, row: Int, area: Int): Int =
        firstEntryTop(heights, gaps, row, area) - gaps[row.coerceIn(0, gaps.size - 1)]

    /** Row range [start, end) of the section whose first row is [firstRow]; [starts] are all section starts in ascending order, [rowCount] ends the last. */
    fun sectionRange(starts: List<Int>, rowCount: Int, firstRow: Int): IntRange {
        val i = starts.indexOf(firstRow)
        val end = if (i >= 0 && i + 1 < starts.size) starts[i + 1] else rowCount
        return firstRow until end
    }
}
