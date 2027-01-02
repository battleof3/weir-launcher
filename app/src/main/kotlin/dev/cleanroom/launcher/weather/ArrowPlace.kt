package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.ui.Box
import dev.cleanroom.launcher.ui.TouchRoom
import kotlin.math.max
import kotlin.math.min

/**
 * Task 029 A2: where the refresh arrow stands at the weather, as pure functions (unit-tested). It uses free space only. A [Spot] is worked out for
 * the settings in force with everything in place that can be ([choose]); [fit] then follows the weather with it.
 */
object ArrowPlace {
    /** In the order in which they are tried (answer 025: the lower corner first); beside the weather first, then above or below it. */
    enum class Spot(val upper: Boolean, val end: Boolean, val beside: Boolean) {
        LOWER_END(false, true, true), LOWER_END_OUT(false, true, false),
        UPPER_END(true, true, true), UPPER_END_OUT(true, true, false),
        LOWER_START(false, false, true), LOWER_START_OUT(false, false, false),
        UPPER_START(true, false, true), UPPER_START_OUT(true, false, false),
    }

    /**
     * What is on the screen around the weather, px. [seen]: symbol and temperature as drawn; [item]: what the weather's own target holds (025 M1),
     * in Glance the tile; [neighbors] keep their whole places, [tight]: the clock's texts give up their empty edges, as M1 has it where the weather
     * has too little room otherwise; [drawn]: everything drawn that the arrow must not touch; [surface]: the tile the arrow has to stand on.
     */
    class Scene(val seen: Box, val item: Box, val neighbors: List<Box>, val tight: List<Box>, val drawn: List<Box>, val room: Box, val surface: Box?, val rtl: Boolean)

    class Fit(val spot: Spot, val arrow: Box, val arrowTarget: Box, val weatherTarget: Box)

    /** The arrow's square: [gap] away from the weather, one edge level with the weather's. */
    fun arrow(w: Box, s: Spot, size: Int, gap: Int, rtl: Boolean): Box {
        val right = s.end != rtl
        val x = if (s.beside) (if (right) w.r + gap else w.l - gap - size) else if (right) w.r - size else w.l
        val y = if (s.beside) (if (s.upper) w.t else w.b - size) else if (s.upper) w.t - gap - size else w.b + gap
        return Box(x, y, x + size, y + size)
    }

    /** 025 M1's target for the weather by itself, and the neighbors as it takes them. */
    fun alone(s: Scene, least: Int): Pair<Box, List<Box>> {
        val a = TouchRoom.grow(s.item, s.room, s.neighbors, least)
        if (a.w >= least && a.h >= least) return a to s.neighbors
        return TouchRoom.grow(s.item, s.room, s.tight, least) to s.tight
    }

    /** The first spot that has the room in every one of [scenes]; null: none has. */
    fun choose(scenes: List<Scene>, size: Int, gap: Int, least: Int): Spot? = Spot.entries.firstOrNull { p -> scenes.all { fit(it, p, size, gap, least) != null } }

    /**
     * Both targets with the arrow at [p]; they share a border and never overlap. Null where the arrow would touch something or one of them stays
     * under [least]; [anyway]: as large as they get (the rows are moving, say; the arrow doesn't come and go with them).
     */
    fun fit(s: Scene, p: Spot, size: Int, gap: Int, least: Int, anyway: Boolean = false): Fit? {
        val a = arrow(s.seen, p, size, gap, s.rtl)
        val (own, near) = alone(s, least)
        if (!anyway) {
            if (own.w < least || own.h < least) return null
            if (!s.room.holds(a) || s.surface?.holds(a) == false || s.drawn.any { it.meets(a) }) return null
        }
        var best: Fit? = null
        // The border lies between the two as drawn: in the middle, else at the edge of one of them.
        for (at in listOf(gap / 2, 0, gap)) {
            val (forWeather, forArrow) = split(s.room, s.seen, a, p, at)
            val w = TouchRoom.grow(s.item.within(forWeather), forWeather, near, least)
            val t = TouchRoom.grow(a, forArrow, near, least)
            val fits = w.w >= least && w.h >= least && t.w >= least && t.h >= least && near.none { it.meets(t) }
            if (fits) return Fit(p, a, t, w)
            if (anyway && best == null) best = Fit(p, a, t, w)
        }
        return best
    }

    /** [room] in two, for the weather and for the arrow, [at] px from the weather. */
    private fun split(room: Box, w: Box, a: Box, p: Spot, at: Int): Pair<Box, Box> = when {
        p.beside && a.l >= w.r -> (w.r + at).let { x -> room.copy(r = x) to room.copy(l = x) }
        p.beside -> (w.l - at).let { x -> room.copy(l = x) to room.copy(r = x) }
        p.upper -> (w.t - at).let { y -> room.copy(t = y) to room.copy(b = y) }
        else -> (w.b + at).let { y -> room.copy(b = y) to room.copy(t = y) }
    }

    private fun Box.holds(o: Box) = o.l >= l && o.t >= t && o.r <= r && o.b <= b
    private fun Box.within(o: Box) = Box(max(l, o.l), max(t, o.t), min(r, o.r), min(b, o.b))
}
