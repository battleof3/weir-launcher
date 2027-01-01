package dev.cleanroom.launcher.lock

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random

/** Task 032 A: how Home closes before the screen locks. Stored by [id]; an id that isn't known is None. */
enum class LockStyle(val id: String) {
    NONE(""), CRT("crt"), CRT_SIDEWAYS("crt_sideways"), FADE("fade"), SHRINK("shrink"), IRIS("iris"), SHUTTER("shutter"), TILES("tiles"), BLINDS("blinds"), RANDOM("random");

    companion object {
        fun fromId(s: String?) = entries.firstOrNull { it.id == s } ?: NONE
        /** The eight that Random chooses from. */
        val REAL = entries.filter { it != NONE && it != RANDOM }
    }
}

/** Task 032 A, B and D1: the numbers, all of them functions of t, the share of the time that has passed (0..1). Pure. */
object LockMath {
    const val QUICK = 300
    const val RELAXED = 450
    const val FROM = 150
    const val TO = 1500
    const val STEP = 50
    /** B4 with D1: the lock never waits longer than this for the picture, whatever the system's scale is. */
    const val MOST = 3000L
    /** B4: how long after its end the request goes out at the latest. */
    const val LATE = 200L

    /** A stored length, on a stop of the slider. */
    fun length(ms: Int) = (ms.coerceIn(FROM, TO) + STEP / 2) / STEP * STEP
    /** How long it plays with the system's animator duration [scale]; 0: nothing plays. */
    fun plays(ms: Int, scale: Float): Long = if (scale <= 0f) 0 else (length(ms) * scale.toDouble()).toLong().coerceIn(1, MOST)

    fun ease(t: Float) = t * t * (3f - 2f * t)

    // ---- CRT
    /** Until here the content is squeezed; then only the line is left. */
    const val SQUEEZED = 0.58f
    fun squeeze(t: Float) = if (t >= SQUEEZED) 1f else (t / SQUEEZED).pow(2.2f)
    fun white(t: Float) = squeeze(t).pow(2.5f)
    /** The line's share of the screen's width: it draws in fast at first. */
    fun line(t: Float) = if (t <= SQUEEZED) 1f else (1f - (t - SQUEEZED) / (1f - SQUEEZED)).coerceAtLeast(0f).pow(2.6f)
    /** The light goes out in the last sixth. */
    fun light(t: Float) = ((1f - t) * 6f).coerceIn(0f, 1f)

    // ---- Shrink
    fun shrink(t: Float) = 1f - 0.45f * ease(t)
    fun darken(t: Float) = t.pow(1.5f)

    // ---- Iris
    fun farthest(x: Float, y: Float, w: Float, h: Float) = hypot(max(x, w - x), max(y, h - y))

    // ---- Tiles
    const val TILES_ACROSS = 6
    fun rows(w: Int, h: Int): Int { val s = w / TILES_ACROSS.toFloat(); return kotlin.math.ceil(h / s - 0.001f).toInt().coerceAtLeast(1) }
    /** How black the tile is that comes as number [rank] of [count]. */
    fun tile(t: Float, rank: Int, count: Int) = ((t - 0.7f * rank / (count - 1).coerceAtLeast(1)) / 0.3f).coerceIn(0f, 1f)

    const val BANDS = 10
}

/** Random: one of the eight for each lock, never the same twice in a row. */
class LockDice(private val random: Random = Random.Default) {
    private var last: LockStyle? = null
    fun next(): LockStyle = LockStyle.REAL.filter { it != last }.random(random).also { last = it }
    fun resolve(s: LockStyle) = if (s == LockStyle.RANDOM) next() else s
}
