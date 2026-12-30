package dev.cleanroom.launcher.weather

import android.app.Activity
import dev.cleanroom.launcher.data.SettingsStore
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.data.WeatherPlace
import dev.cleanroom.launcher.net.Http
import dev.cleanroom.launcher.net.NetGate
import dev.cleanroom.launcher.settings.PanelScope
import dev.cleanroom.launcher.settings.SectionBuilder
import dev.cleanroom.launcher.settings.SettingItem
import dev.cleanroom.launcher.settings.SettingsCategory
import dev.cleanroom.launcher.settings.SettingsContext
import dev.cleanroom.launcher.settings.expands
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** QA r28 p2 F1 (edition 2, 08 §5): with weather off nothing on the weather settings may lead to a request, the place search included. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class WeatherOffTest {
    private val a = Robolectric.buildActivity(Activity::class.java).get()
    private val store0 = SettingsStore(a, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)
    private var open: String? = null

    private val ctx = object : SettingsContext {
        override val activity get() = a
        override val settings get() = store0.current()
        override val store get() = store0
        override fun str(res: Int, vararg args: Any) = when (res) {
            dev.cleanroom.launcher.R.string.weather_place_ask -> "ask"
            dev.cleanroom.launcher.R.string.needs_on -> "needs"
            else -> "text"
        }
        override fun render() { }
        override fun full(id: String) = true
        override val accentOffer = dev.cleanroom.launcher.theme.AccentOffer.Memory()
        override val picker = dev.cleanroom.launcher.settings.PickerState()
        override fun previewAccent(color: Int?, shown: (Int) -> Unit) { }
        override fun requestPermission(permission: String, onResult: (Boolean) -> Unit) = onResult(false)
        override fun open(category: SettingsCategory, target: String?) { }
        override fun message(res: Int) { }
        override fun expand(id: String?) { open = id }
        override fun expanded(id: String) = id == open
        override fun chooseTopContent(c: TopContent) { }
        override fun widgetList(p: PanelScope) = throw IllegalStateException()
        override fun openNotificationAccess(turnOn: Boolean) { }
    }

    private fun items() = SectionBuilder().apply { WeatherSettings.build(this, ctx) }.items.associateBy { it.id }
    private val where get() = items()["weather_where"] as SettingItem.Choice
    private val show get() = items()["weather_show"] as SettingItem.Toggle

    @After fun closed() { NetGate.turningOn = false; NetGate.weatherOn = false }

    @Test fun thePlaceSearchCannotBeOpenedWhileWeatherIsOff() {
        assertFalse(where.expands)
        store0.update { it.copy(weatherPlace = WeatherPlace("Springfield", 39.8, -89.6)) } // the place is kept when weather goes off
        assertFalse(where.expands)
        store0.update { it.copy(weatherOn = true) }
        assertTrue(where.expands)
    }

    @Test fun theSwitchAsksForAPlaceFirst() {
        assertFalse("off until there is a place", show.onChange(true))
        assertEquals("weather_where", open)
        assertTrue(where.expands)
        assertFalse(store0.current().weatherOn)
    }

    /** Answer 020 §2: while the switch's question is open the row says what to do, not why it is off. */
    @Test fun theRowSaysWhatToDoWhileItAsks() {
        show.onChange(true)
        assertEquals("ask", where.line)
        open = null // left without choosing
        assertEquals("needs", where.line)
        assertFalse(where.expands); assertFalse(store0.current().weatherOn); assertEquals(null, store0.current().weatherPlace)
    }

    @Test fun turningOffClosesTheSearch() {
        store0.update { it.copy(weatherOn = true) }; open = "weather_where"
        assertTrue(show.onChange(false))
        assertEquals(null, open); assertFalse(where.expands)
    }

    @Test fun theGate() {
        for (p in Http.Purpose.entries) assertFalse("$p", NetGate.allows(p))
        NetGate.turningOn = true
        assertTrue(NetGate.allows(Http.Purpose.PLACE_SEARCH)); assertFalse(NetGate.allows(Http.Purpose.FORECAST))
        NetGate.turningOn = false; NetGate.weatherOn = true
        for (p in Http.Purpose.entries) assertTrue("$p", NetGate.allows(p))
    }
}
