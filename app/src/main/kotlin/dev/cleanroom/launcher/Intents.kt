package dev.cleanroom.launcher

/** Extras used between the settings screen and Home. */
object Intents {
    /** Settings → Home: show Home, then open the dot button's options menu (spec 05 §9). */
    const val EXTRA_OPEN_DOT_MENU = "dev.cleanroom.launcher.OPEN_DOT_MENU"
    /** Home → Settings: start the notifications turn-on flow (explanation, then the access screen) (spec 06 §1.4). */
    const val EXTRA_NOTIF_FLOW = "dev.cleanroom.launcher.NOTIF_FLOW"
}
