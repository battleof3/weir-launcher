package dev.cleanroom.launcher.companion

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Task 018 F: reactions to a tap and idle acts, each a function of the share of its time that has passed. Offsets are in dp,
 * angles in degrees, clockwise.
 */
object Acts {
    enum class Act { REACT, IDLE }

    class Look {
        var dx = 0f; var dy = 0f; var angle = 0f; var scaleX = 1f; var scaleY = 1f; var alpha = 1f
        /** The sun's rays. */ var rays = 1f
        /** The kite's tail, degrees. */ var tail = 0f
        /** The bee's wings are blurred. */ var wings = false
        fun reset() { dx = 0f; dy = 0f; angle = 0f; scaleX = 1f; scaleY = 1f; alpha = 1f; rays = 1f; tail = 0f; wings = false }
    }

    /** Seconds; the cat's are in G and not here. */
    fun duration(k: CompanionKind, a: Act): Float {
        val react = a == Act.REACT
        return when (k) {
            CompanionKind.BEE -> if (react) 0.7f else 1.3f
            CompanionKind.PENCIL -> if (react) 0.7f else 1.0f
            CompanionKind.BUBBLE -> if (react) 0.6f else 0.8f
            CompanionKind.NEEDLE -> if (react) 0.7f else 0.8f
            CompanionKind.PAW -> if (react) 0.5f else 0.3f
            CompanionKind.SUN -> if (react) 0.7f else 1.0f
            CompanionKind.MOON -> if (react) 0.7f else 1.2f
            CompanionKind.KITE -> if (react) 0.7f else 1.0f
            CompanionKind.SPARK -> if (react) 0.4f else 1.0f
            CompanionKind.CAT -> 0f
        }
    }

    /** Adds the act at [t] seconds to [out]. */
    fun sample(k: CompanionKind, a: Act, t: Float, out: Look) {
        val d = duration(k, a); if (d <= 0f) return
        val p = (t / d).coerceIn(0f, 1f)
        val react = a == Act.REACT
        fun wave(n: Float) = sin(2f * PI.toFloat() * n * p)
        val hump = sin(PI.toFloat() * p)
        when (k) {
            CompanionKind.BEE -> if (react) { // one loop
                val r = 13f
                out.dx += r * wave(1f); out.dy -= r * (1f - kotlin.math.cos(2f * PI.toFloat() * p))
                out.angle += 18f * wave(1f); out.wings = true
            } else { // lifts 4 dp, hovers 1 s, lands
                val rise = min(1f, min(t / 0.15f, (d - t) / 0.15f)).coerceAtLeast(0f)
                out.dy -= 4f * rise + 1f * rise * sin(2f * PI.toFloat() * 2f * t); out.wings = rise > 0f
            }
            CompanionKind.PENCIL, CompanionKind.NEEDLE -> when {
                react -> out.angle += 10f * wave(3f)
                k == CompanionKind.NEEDLE -> out.dy += 6f * hump // one stitch
            }
            CompanionKind.BUBBLE -> if (react) { // pops in 0.18 s, grows back in 0.42 s
                val s = if (t < 0.18f) 1f - t / 0.18f else ((t - 0.18f) / 0.42f).coerceIn(0f, 1f)
                out.scaleX *= s; out.scaleY *= s
            } else { val w = 0.06f * wave(2f); out.scaleX *= 1f + w; out.scaleY *= 1f - w }
            CompanionKind.PAW -> { val s = 1f - 0.1f * abs(sin((if (react) 2f else 1f) * PI.toFloat() * p)); out.scaleX *= s; out.scaleY *= s }
            CompanionKind.SUN -> {
                if (react) out.angle += 45f * (p * p * (3f - 2f * p))
                out.rays *= 1f + (if (react) 0.25f else 0.1f) * hump
            }
            CompanionKind.MOON -> out.angle += if (react) 15f * wave(2f) else 5f * wave(1f)
            CompanionKind.KITE -> if (react) { out.dy += 10f * hump; out.tail += 14f * wave(1f) } else out.tail += 22f * wave(1f)
            CompanionKind.SPARK -> if (react) { val s = 1f + 0.4f * hump; out.scaleX *= s; out.scaleY *= s } else out.alpha *= 1f - 0.4f * hump
            CompanionKind.CAT -> Unit
        }
    }
}
