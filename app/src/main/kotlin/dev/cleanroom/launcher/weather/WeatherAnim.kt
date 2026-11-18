package dev.cleanroom.launcher.weather

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Task 006 A2: pure description of the short symbol animations (no Android types, so it is unit-testable). Progress [t] runs 0..1
 * over [DURATION_MS]; every value is relative to the symbol's size, so it follows the size setting. Horizontal movement is
 * symmetric (out and back), so a right-to-left layout needs no mirroring.
 */
object WeatherAnim {
    const val DURATION_MS = 1400L
    /** The working sign shows at least this long once started (no flash), and stops by itself after [WORKING_CAP_MS]. */
    const val WORKING_MIN_MS = 300L
    const val WORKING_CAP_MS = 15_000L

    enum class Group { SUN, MOON, CLOUD, RAIN, SNOW, THUNDER, UNKNOWN }

    fun group(c: WeatherCondition, isDay: Boolean): Group = when (c) {
        WeatherCondition.CLEAR -> if (isDay) Group.SUN else Group.MOON
        WeatherCondition.PARTLY_CLOUDY, WeatherCondition.CLOUDY, WeatherCondition.FOG -> Group.CLOUD
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN -> Group.RAIN
        WeatherCondition.SNOW -> Group.SNOW
        WeatherCondition.THUNDER -> Group.THUNDER
        WeatherCondition.UNKNOWN -> Group.UNKNOWN
    }

    /** Transform of the symbol: offsets as fractions of its size, rotation in degrees. */
    data class Frame(val dx: Float = 0f, val dy: Float = 0f, val rotation: Float = 0f, val scale: Float = 1f)

    /** A falling drop or flake: position as fractions of the symbol's box, [alpha] 0..1. */
    data class Particle(val x: Float, val y: Float, val alpha: Float)

    private fun swing(t: Float) = sin(2 * PI * t).toFloat()
    private fun bump(t: Float) = sin(PI * t).toFloat()

    fun frame(g: Group, t: Float): Frame {
        val p = t.coerceIn(0f, 1f)
        return when (g) {
            Group.SUN -> Frame(rotation = 28f * swing(p), scale = 1f + 0.08f * bump(p))
            Group.MOON -> Frame(rotation = 12f * swing(p), scale = 1f + 0.06f * bump(p))
            Group.CLOUD -> Frame(dx = 0.14f * swing(p))
            Group.RAIN, Group.SNOW -> Frame(dx = 0.04f * swing(p), dy = -0.03f * bump(p))
            // A decaying shake, starting after the flash.
            Group.THUNDER -> Frame(dx = 0.06f * exp(-5.0 * p).toFloat() * sin(2 * PI * 6 * p).toFloat())
            Group.UNKNOWN -> Frame(scale = 1f + 0.14f * bump(p))
        }
    }

    const val PARTICLES = 3

    /** Drops (rain) fall straight below the cloud; flakes (snow) sway as they drift down. Other groups have none. */
    fun particle(g: Group, i: Int, t: Float): Particle? {
        val (delay, span, sway) = when (g) {
            Group.RAIN -> Triple(0.05f + 0.15f * i, 0.5f, 0f)
            Group.SNOW -> Triple(0.05f + 0.2f * i, 0.65f, 0.05f)
            else -> return null
        }
        val p = (t - delay) / span
        if (p <= 0f || p >= 1f) return null
        val x = 0.3f + 0.2f * i + sway * sin(2 * PI * 1.5 * p + i).toFloat()
        return Particle(x, 0.6f + 0.4f * p, bump(p))
    }

    /** Brightness of the lightning flash (0..1): two quick flashes. */
    fun flash(g: Group, t: Float): Float {
        if (g != Group.THUNDER) return 0f
        return when {
            t < 0.2f -> bump(t / 0.2f)
            t in 0.28f..0.44f -> 0.6f * bump((t - 0.28f) / 0.16f)
            else -> 0f
        }
    }

    /** Alpha of the working sign's pulse at [t] (0..1 per cycle): 0.55 .. 1. */
    fun workingAlpha(t: Float): Float = 0.775f + 0.225f * sin(2 * PI * t).toFloat()

    /** How much longer the working sign must stay up when the answer came [elapsedMs] after it started. */
    fun workingRemainingMs(elapsedMs: Long): Long = (WORKING_MIN_MS - elapsedMs).coerceIn(0L, WORKING_MIN_MS)

    fun workingExpired(elapsedMs: Long): Boolean = elapsedMs >= WORKING_CAP_MS

    internal fun near(a: Float, b: Float) = abs(a - b) < 1e-4f
}
