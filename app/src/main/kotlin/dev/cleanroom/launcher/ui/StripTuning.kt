package dev.cleanroom.launcher.ui

/**
 * Task 023: every number of the letter strip's bulge in use that may be adjusted, and nothing else. Lengths are in dp, "slots" are
 * places of letters at rest, angles in degrees. What is made of them is in [StripBulge].
 */
object StripTuning {
    // ---- A. How far the letters come out
    /** Letter travel: the selected letter's largest distance from the strip's edge, in percent of the screen's width. */
    const val TRAVEL_FROM = 30
    const val TRAVEL_TO = 75
    const val TRAVEL_STEP = 5
    const val TRAVEL_DEFAULT = 40
    /** P = P0 + this * d up to the cap (task 013 B1). */
    const val LEAD = 1.15f
    /** Where the cap is reached sooner than this, the letters spread over this distance of the finger instead. */
    const val SPREAD_OVER = 24f
    /** What stays free between the separate indicator and the far edge of the screen. */
    const val INDICATOR_FREE = 4f

    // ---- B. How much of the strip bends: where the sideways offset reaches zero, half a slot past the last letter that moves
    const val REACH_AT_REST = 3.5f
    const val REACH_AT_CAP = 7.5f

    // ---- C. Letters move apart
    /** The distance between the selected letter and its neighbor at the cap for a Letter spread of 100 %. */
    const val APART = 70f
    const val SPREAD_FROM = 50
    const val SPREAD_TO = 150
    const val SPREAD_STEP = 10
    const val SPREAD_DEFAULT = 110
    /** That distance is never more than this share of the screen's height. */
    const val APART_OF_HEIGHT = 0.11f
    /** How slowly the distances shrink outward, in slots: the 3.2 of the task's formula. */
    const val SOFTNESS = 3.2f
    /** Letters fade out over this height before they reach a bar or the cutout. */
    const val FADE = 28f
    /** How many letters on each side of the selected one are never faded; the finger is up to 0.65 slots from the selected letter's center. */
    const val KEPT = 2f
    const val FINGER_OFF = 0.65f
    /** The dot button's touch area from its edge, and over how much more room beside it the letters stop keeping above it. */
    const val BUTTON_SIDE = 68f
    const val BUTTON_EASE = 36f

    // ---- D. Tilt
    const val TILT_TO = 36
    const val TILT_STEP = 2
    const val TILT_DEFAULT = 24
    /** The aim point is at least this much farther out than the selected letter. */
    const val AIM_BEYOND = 80f
    /** The share of the setting's value that points at the finger. */
    const val AIM_SHARE = 0.75f
    /** Upright up to here, the full angle from [TILT_FULL] on, in slots from the finger. */
    const val TILT_NONE = 0.5f
    const val TILT_FULL = 1f
    /** What stays free between two turned letters. */
    const val TURNED_GAP = 0.5f
    /** At most this many different angles to each side for enlarged letters: the platform keeps a picture of every one (task 011 T5). */
    const val ANGLES = 12

    /** Each entry's own amount, as a share of the setting's value: neighbors differ by 0.24 or more, and A to Z add up to 0. */
    private val OWN = floatArrayOf(0.30f, 0.02f, -0.34f, -0.08f, 0.18f, -0.30f, 0.27f, -0.21f, 0.05f, 0.40f, 0.14f, -0.11f, -0.37f,
        -0.02f, -0.27f, 0.37f, 0.11f, -0.14f, -0.40f, -0.05f, 0.24f, -0.18f, 0.08f, 0.34f, -0.24f, 0.21f)
    private const val OWN_FIRST = 0.16f
    private const val OWN_NUMBERS = -0.10f
    private const val OWN_LAST = -0.06f

    /** The own amount of the entry drawn as [glyph]; it depends on nothing else. */
    fun own(glyph: String): Float = when (glyph) {
        "★" -> OWN_FIRST
        "#", "◆" -> OWN_NUMBERS
        "…" -> OWN_LAST
        "" -> 0f
        else -> OWN[Math.floorMod(glyph.codePointAt(0) - 'A'.code, OWN.size)]
    }
}
