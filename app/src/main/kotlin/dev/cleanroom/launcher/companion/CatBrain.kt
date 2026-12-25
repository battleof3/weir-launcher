package dev.cleanroom.launcher.companion

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Task 018 G: the cat, as a small state machine of this project's own. It holds no timer: [nextAt] says when [tick] is due, and
 * whoever owns it asks then. Positions are its center in px, [dp] px per dp; times are ms on one clock.
 */
class CatBrain(private val dp: Float, var random: () -> Float) {
    enum class State { SITTING, STARTLED, RUNNING, YAWNING, SLEEPING, SCRATCH_SELF, SCRATCH_EDGE }
    /** What it goes after: the dragging finger, its place at the strip, or a screen edge (one idle act). */
    enum class Target { NONE, FINGER, PLACE, EDGE }
    enum class Edge(val turn: Float) { TOP(0f), RIGHT(90f), BOTTOM(180f), LEFT(270f) }

    var x = 0f; var y = 0f
    var state = State.SITTING
        private set
    var target = Target.NONE
        private set
    var tx = 0f; private set
    var ty = 0f; private set
    private var edge = Edge.TOP

    /** The picture to show. */
    var pose = CatPose.SIT
        private set
    var picture = 0
        private set
    /** Facing left (the sideways pictures are drawn facing right). */
    var mirrored = false
        private set
    var turn = 0f
        private set

    /** When [tick] is due next; [NEVER]: nothing happens by itself. */
    var nextAt = NEVER
        private set
    private var until = 0L
    private var satSince = 0L
    /** Steps taken (debug output). */
    var steps = 0
        private set

    /** Sleeps on in one picture, with nothing due. */
    fun still() { picture = 0; nextAt = NEVER }

    fun sit(now: Long) {
        if (state != State.SITTING) satSince = now
        state = State.SITTING; target = Target.NONE; nextAt = NEVER
        show(CatPose.SIT)
    }

    private fun show(p: CatPose, turned: Float = 0f, mirror: Boolean = false) { pose = p; picture = 0; turn = turned; mirrored = mirror }

    private fun startle(now: Long) {
        state = State.STARTLED; nextAt = now + STARTLED_MS
        show(CatPose.STARTLED)
    }

    private fun arrival() = if (target == Target.FINGER) ARRIVE_FINGER * dp else 0f
    /** Whether the target is far enough to set off for. */
    private fun far(t: Target, x1: Float, y1: Float): Boolean {
        val d = hypot(x1 - x, y1 - y)
        return when (t) { Target.FINGER -> d > AWAY_FINGER * dp; Target.PLACE -> d > PLACE_NEAR * dp; else -> d > 0.5f }
    }

    /** A drag or a scrub leads it, or a release sends it to its resting place. */
    fun chase(t: Target, x1: Float, y1: Float, now: Long) {
        val isFar = far(t, x1, y1)
        target = t; tx = x1; ty = y1
        when (state) {
            State.YAWNING, State.SLEEPING -> startle(now)
            State.SITTING -> if (isFar) { if (now - satSince >= RESTED_MS) startle(now) else run(now) }
            State.SCRATCH_SELF, State.SCRATCH_EDGE -> if (isFar) run(now)
            State.STARTLED, State.RUNNING -> Unit
        }
        // Close enough: it takes a place at the strip exactly.
        if (!isFar && state == State.SITTING && t == Target.PLACE) { x = x1; y = y1 }
    }

    private fun run(now: Long) {
        state = State.RUNNING; nextAt = now + STEP_MS
        face(); picture = 0
    }

    /** The drag ended with it detached: it sits where it is. */
    fun release(now: Long) {
        if (state == State.RUNNING) sit(now) else target = Target.NONE
    }

    fun tap(now: Long) {
        when (state) {
            State.YAWNING, State.SLEEPING -> { target = Target.NONE; startle(now) }
            State.SITTING -> scratch(now)
            else -> Unit
        }
    }

    /** Picked up: it stays sitting until the finger is far enough, and a sleeping one wakes. */
    fun pickup(now: Long) { sit(now); satSince = now - RESTED_MS }

    fun scratch(now: Long) {
        state = State.SCRATCH_SELF; until = now + SCRATCH_SELF_MS; nextAt = now + SCRATCH_SELF_STEP
        show(CatPose.SCRATCH_SELF)
    }

    fun yawn(now: Long) {
        state = State.YAWNING; target = Target.NONE; nextAt = now + YAWN_MS
        show(CatPose.YAWN)
    }

    /** Runs to the edge, without being startled: (x1, y1) is where its drawing is within 4 dp of it. */
    fun toEdge(e: Edge, x1: Float, y1: Float, now: Long) {
        edge = e; target = Target.EDGE; tx = x1; ty = y1
        if (far(Target.EDGE, x1, y1)) run(now) else arriveAtEdge(now)
    }

    private fun arriveAtEdge(now: Long) {
        state = State.SCRATCH_EDGE; target = Target.NONE; until = now + SCRATCH_EDGE_MS; nextAt = now + SCRATCH_EDGE_STEP
        show(CatPose.SCRATCH_EDGE, edge.turn)
    }

    /** One of the eight directions, the nearest to the way to the target. */
    private fun face() {
        val a = Math.toDegrees(atan2((ty - y).toDouble(), (tx - x).toDouble()))
        val sector = ((a / 45.0).roundToInt() + 8) % 8 // 0 right, 2 down, 4 left, 6 up
        val p = picture
        when (sector) {
            0 -> show(CatPose.SIDE)
            1 -> show(CatPose.SIDE, DIAGONAL)
            2 -> show(CatPose.TOWARD)
            3 -> show(CatPose.SIDE, -DIAGONAL, mirror = true)
            4 -> show(CatPose.SIDE, 0f, mirror = true)
            5 -> show(CatPose.SIDE, DIAGONAL, mirror = true)
            6 -> show(CatPose.AWAY)
            else -> show(CatPose.SIDE, -DIAGONAL)
        }
        picture = p
    }

    /** Does what is due at [now]. True when the picture or the place changed. */
    fun tick(now: Long): Boolean {
        if (now < nextAt) return false
        when (state) {
            State.STARTLED -> if (target != Target.NONE && far(target, tx, ty)) { run(now); step(now) } else {
                if (target == Target.PLACE) { x = tx; y = ty }
                sit(now)
            }
            State.RUNNING -> step(now)
            State.YAWNING -> {
                state = State.SLEEPING; until = now + SLEEP_LEAST + (random() * SLEEP_MORE).toLong(); nextAt = now + SLEEP_STEP
                show(CatPose.SLEEP)
            }
            State.SLEEPING -> if (now >= until) { picture = 0; nextAt = NEVER } else { picture = picture xor 1; nextAt = now + SLEEP_STEP }
            State.SCRATCH_SELF -> if (now >= until) sit(now) else { picture = picture xor 1; nextAt = minOf(until, now + SCRATCH_SELF_STEP) }
            State.SCRATCH_EDGE -> if (now >= until) sit(now) else { picture = picture xor 1; nextAt = minOf(until, now + SCRATCH_EDGE_STEP) }
            State.SITTING -> nextAt = NEVER
        }
        return true
    }

    private fun step(now: Long) {
        val dx = tx - x; val dy = ty - y
        val d = hypot(dx, dy)
        val remain = d - arrival()
        val next = picture xor 1
        face()
        val length = minOf(STEP_DP * dp, maxOf(0f, remain))
        if (d > 0f && length > 0f) { x += dx / d * length; y += dy / d * length; steps++ }
        picture = next
        val left = remain - length
        when {
            target == Target.PLACE && left <= PLACE_NEAR * dp -> { x = tx; y = ty; sit(now) }
            left <= 0.5f && target == Target.EDGE -> arriveAtEdge(now)
            left <= 0.5f -> sit(now)
            else -> nextAt = now + STEP_MS
        }
    }

    companion object {
        const val NEVER = Long.MAX_VALUE
        const val STEP_MS = 130L
        const val STEP_DP = 14f
        const val ARRIVE_FINGER = 44f
        const val AWAY_FINGER = 56f
        const val PLACE_NEAR = 8f
        const val RESTED_MS = 1000L
        const val STARTLED_MS = 400L
        const val YAWN_MS = 1200L
        const val SLEEP_STEP = 800L
        const val SLEEP_LEAST = 15_000L
        const val SLEEP_MORE = 10_000f
        const val SCRATCH_SELF_MS = 1500L
        const val SCRATCH_SELF_STEP = 190L
        const val SCRATCH_EDGE_MS = 1600L
        const val SCRATCH_EDGE_STEP = 230L
        const val DIAGONAL = 20f
    }
}
