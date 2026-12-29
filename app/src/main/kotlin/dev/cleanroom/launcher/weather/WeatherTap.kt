package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.data.WeatherApp
import dev.cleanroom.launcher.data.WeatherTapMode

/** An activity that answers the platform's weather-app category. */
data class WeatherAnswer(val packageName: String, val className: String) {
    val component get() = "$packageName/$className"
}

/** Task 024 D1: what "automatic" finds. */
sealed class AutomaticApp {
    data class Found(val answer: WeatherAnswer) : AutomaticApp()
    object None : AutomaticApp()
    /** Several apps answer and the user has set no default among them. */
    object Several : AutomaticApp()
}

/** The app to open: a profile's activity. */
data class WeatherTarget(val serial: Long, val component: String)

/** Task 024 D1: which app a tap on the weather opens. Pure, so that it can be tested. */
object WeatherTap {
    /**
     * [answers] are all activities that answer the category; [resolved] is what the platform would start for it. Exactly one app
     * answering is the answer; among several only one the platform resolves to counts, which the system's own chooser never is,
     * because it is not one of [answers]. The launcher never guesses by a name.
     */
    fun automatic(answers: List<WeatherAnswer>, resolved: WeatherAnswer?): AutomaticApp {
        if (answers.isEmpty()) return AutomaticApp.None
        val chosen = resolved?.takeIf { it in answers }
        if (answers.distinctBy { it.packageName }.size == 1) return AutomaticApp.Found(chosen ?: answers.first())
        return if (chosen != null) AutomaticApp.Found(chosen) else AutomaticApp.Several
    }

    /** What a tap opens; null: the weather card. [available] says whether the picked app can be opened now. */
    fun target(mode: WeatherTapMode, picked: WeatherApp?, available: (WeatherApp) -> Boolean, automatic: () -> AutomaticApp, mySerial: Long): WeatherTarget? =
        when (mode) {
            WeatherTapMode.CARD -> null
            WeatherTapMode.APP -> picked?.takeIf(available)?.let { WeatherTarget(it.serial, it.component) }
            WeatherTapMode.AUTO -> (automatic() as? AutomaticApp.Found)?.let { WeatherTarget(mySerial, it.answer.component) }
        }

    /** What the card's "Open weather app" opens; null: the card offers to choose one. With the tap set to the card, a picked app still counts. */
    fun cardTarget(mode: WeatherTapMode, picked: WeatherApp?, available: (WeatherApp) -> Boolean, automatic: () -> AutomaticApp, mySerial: Long): WeatherTarget? {
        if (mode != WeatherTapMode.CARD) return target(mode, picked, available, automatic, mySerial)
        return target(WeatherTapMode.APP, picked, available, automatic, mySerial) ?: target(WeatherTapMode.AUTO, picked, available, automatic, mySerial)
    }
}
