package dev.cleanroom.launcher.ui

/**
 * Task 017 A, C: how far the panels, plates and fringes of Home and the app list are moved just now. Set by the parallax
 * controller only; all zero at rest and with the parallax settings off, so every painter draws exactly as before. Read by
 * what draws on Home and in the app list (rows, the strip, the dot button, the leather panel); nothing else moves.
 */
object Fx {
    /** Panels, px; positive right and down. */
    var panelX = 0f
    var panelY = 0f
    /** Plates, px. */
    var plateX = 0f
    var plateY = 0f
    /**
     * What is added to copy 1 of a color fringe (copy 2 gets the opposite), in the units 016 A3 gives the fringes (dp on
     * panels and the dot button, a plate's own units on plates).
     */
    var fringeX = 0f
    var fringeY = 0f

    /** The dots of a theme's own cover (Paper), px. */
    var dotsX = 0f
    var dotsY = 0f

    val still get() = panelX == 0f && panelY == 0f && plateX == 0f && plateY == 0f && fringeX == 0f && fringeY == 0f
}
