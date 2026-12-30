package dev.cleanroom.launcher.ui

/**
 * Task 026 C: every number of the letter strip's bulge in use that may be adjusted, and nothing else. Lengths are in dp, "slots" are
 * places of letters at rest, angles in degrees. What is made of them is in [StripBulge].
 */
object StripTuning {
    // ---- C1. The curve
    /** Distance from your finger, D: how far beyond the finger the selected letter stands with the finger on the resting line. */
    const val DISTANCE_FROM = 10
    const val DISTANCE_TO = 90
    const val DISTANCE_DEFAULT = 26
    /** P = D + this * d up to the limit (task 013 B1). */
    const val LEAD = 1.15f
    /** Letter travel, the limit: the selected letter's largest distance from the strip's edge, in percent of the screen's width. */
    const val TRAVEL_FROM = 22
    const val TRAVEL_TO = 75
    const val TRAVEL_DEFAULT = 29
    /** What stays free between the separate indicator and the far edge of the screen. */
    const val INDICATOR_FREE = 4f
    /** How many letters bend on each side at P = D, and by how much more P one more bends. */
    const val REACH = 3.5f
    const val REACH_PER = 81f

    // ---- C2. Tilt
    const val TILT_TO = 36
    const val TILT_STEP = 2
    const val TILT_DEFAULT = 24
    /** The aim point is at least this much farther out than the selected letter. */
    const val AIM_BEYOND = 80f
    /** The share of the setting's value that points at the finger. */
    const val AIM_SHARE = 0.75f
    /** A letter's own share of the setting's value is drawn evenly from this much below zero to this much above it. */
    const val OWN_MOST = 0.4f
    /** Upright up to here, the full angle from [TILT_FULL] on, in slots from the finger; and over how many slots it ends at the bulge's edge. */
    const val TILT_NONE = 0.5f
    const val TILT_FULL = 1f
    const val TILT_EDGE = 1.5f
    /** What stays free between two turned letters. */
    const val TURNED_GAP = 0.5f

    /** A share for one pass; [random] is even from 0 to 1. */
    fun own(random: Float): Float = (2f * random - 1f) * OWN_MOST

    /** The fixed shares of the settings' previews, and of the strip after the debug command: neighbors differ by 0.24 or more. */
    private val FIXED = floatArrayOf(0.30f, 0.02f, -0.34f, -0.08f, 0.18f, -0.30f, 0.27f, -0.21f, 0.05f, 0.40f, 0.14f, -0.11f, -0.37f,
        -0.02f, -0.27f, 0.37f, 0.11f, -0.14f, -0.40f, -0.05f, 0.24f, -0.18f, 0.08f, 0.34f, -0.24f, 0.21f)
    fun fixed(glyph: String): Float = when (glyph) {
        "★" -> 0.16f
        "#", "◆" -> -0.10f
        "…" -> -0.06f
        "" -> 0f
        else -> FIXED[Math.floorMod(glyph.codePointAt(0) - 'A'.code, FIXED.size)]
    }
}
