package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.WeatherApp
import dev.cleanroom.launcher.data.WeatherTapMode
import dev.cleanroom.launcher.weather.AutomaticApp
import dev.cleanroom.launcher.weather.WeatherAnswer
import dev.cleanroom.launcher.weather.WeatherTap
import dev.cleanroom.launcher.weather.WeatherTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Task 024 D1: what a tap on the weather opens. */
class WeatherTapTest {
    private val a = WeatherAnswer("org.example.a", "org.example.a.Weather")
    private val b = WeatherAnswer("org.example.b", "org.example.b.Weather")
    private val chooser = WeatherAnswer("android", "com.android.internal.app.ResolverActivity")
    private val picked = WeatherApp(10, "org.example.c/.Main", "C")

    @Test fun noneFound() = assertEquals(AutomaticApp.None, WeatherTap.automatic(emptyList(), null))

    @Test fun oneAppIsTheAnswerWithOrWithoutADefault() {
        assertEquals(AutomaticApp.Found(a), WeatherTap.automatic(listOf(a), null))
        assertEquals(AutomaticApp.Found(a), WeatherTap.automatic(listOf(a), a))
        assertEquals(AutomaticApp.Found(a), WeatherTap.automatic(listOf(a), chooser))
    }

    @Test fun oneAppWithTwoActivitiesIsOneApp() {
        val second = WeatherAnswer(a.packageName, "org.example.a.Radar")
        assertEquals(AutomaticApp.Found(a), WeatherTap.automatic(listOf(a, second), chooser))
        assertEquals(AutomaticApp.Found(second), WeatherTap.automatic(listOf(a, second), second))
    }

    @Test fun severalNeedADefault() {
        assertEquals(AutomaticApp.Found(b), WeatherTap.automatic(listOf(a, b), b))
        assertEquals(AutomaticApp.Several, WeatherTap.automatic(listOf(a, b), null))
        assertEquals("the system's chooser is no answer", AutomaticApp.Several, WeatherTap.automatic(listOf(a, b), chooser))
    }

    private fun target(mode: WeatherTapMode, app: WeatherApp?, there: Boolean, auto: AutomaticApp) = WeatherTap.target(mode, app, { there }, { auto }, 0)
    private fun card(mode: WeatherTapMode, app: WeatherApp?, there: Boolean, auto: AutomaticApp) = WeatherTap.cardTarget(mode, app, { there }, { auto }, 0)
    private val found = AutomaticApp.Found(a)
    private val autoTarget = WeatherTarget(0, a.component)
    private val pickedTarget = WeatherTarget(10, picked.component)

    @Test fun automaticOpensWhatItFindsElseTheCard() {
        assertEquals(autoTarget, target(WeatherTapMode.AUTO, picked, true, found))
        assertNull(target(WeatherTapMode.AUTO, picked, true, AutomaticApp.None))
        assertNull(target(WeatherTapMode.AUTO, null, true, AutomaticApp.Several))
    }

    @Test fun aPickedAppOpensInItsProfileWhileItIsThere() {
        assertEquals(pickedTarget, target(WeatherTapMode.APP, picked, true, found))
        assertNull("removed or disabled: the card, not another app", target(WeatherTapMode.APP, picked, false, found))
        assertNull(target(WeatherTapMode.APP, null, true, found))
    }

    @Test fun theCardSettingOpensTheCard() = assertNull(target(WeatherTapMode.CARD, picked, true, found))

    @Test fun theCardsActionOpensTheAppTheSettingNames() {
        assertEquals(autoTarget, card(WeatherTapMode.AUTO, picked, true, found))
        assertEquals(pickedTarget, card(WeatherTapMode.APP, picked, true, found))
        assertNull(card(WeatherTapMode.APP, picked, false, found))
        assertEquals(pickedTarget, card(WeatherTapMode.CARD, picked, true, found))
        assertEquals(autoTarget, card(WeatherTapMode.CARD, picked, false, found))
        assertNull(card(WeatherTapMode.CARD, null, false, AutomaticApp.None))
    }

    @Test fun thePickedAppIsStoredWithItsProfileAndName() {
        val app = WeatherApp(10, "org.example.c/.Main", "Rain; or shine")
        assertEquals(app, WeatherApp.decode(app.encode()))
        for (bad in listOf("", "x", "1;noslash;Name", "one;a/b;Name", "1;/b;Name")) assertNull(bad, WeatherApp.decode(bad))
    }
}
