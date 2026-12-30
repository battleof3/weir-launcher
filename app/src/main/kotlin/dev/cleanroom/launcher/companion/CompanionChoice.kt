package dev.cleanroom.launcher.companion

import dev.cleanroom.launcher.data.Settings

/** Task 025 D: the companion's switch and "Always use the same one", over the stored forms: "" (off), [Settings.COMPANION_OWN], a companion's id. */
object CompanionChoice {
    fun on(s: Settings) = s.companion.isNotEmpty()
    /** It stays the same with every theme. */
    fun same(s: Settings) = on(s) && s.companion != Settings.COMPANION_OWN

    /** Off keeps the choice for the next time. */
    fun turn(s: Settings, on: Boolean): Settings = when {
        on == on(s) -> s
        on -> s.copy(companion = s.companionKept)
        else -> s.copy(companionKept = s.companion, companion = "")
    }

    /** [now]: the id of the one that shows, the first choice while none was made by name. */
    fun always(s: Settings, same: Boolean, now: String): Settings = when {
        !on(s) || same == same(s) -> s
        same -> s.copy(companion = s.companionName.ifEmpty { now }).let { it.copy(companionName = it.companion) }
        else -> s.copy(companionName = s.companion, companion = Settings.COMPANION_OWN)
    }

    fun pick(s: Settings, id: String): Settings = s.copy(companion = id, companionName = id)
}
