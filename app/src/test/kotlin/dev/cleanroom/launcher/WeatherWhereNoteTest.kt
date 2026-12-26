package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.WeatherWhere
import dev.cleanroom.launcher.weather.WeatherSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** QA r28 p2 O2: the row said nothing when the location permission was taken away. */
class WeatherWhereNoteTest {
    @Test fun theNoteSaysThatAccessIsMissing() {
        assertEquals(R.string.weather_where_device_note, WeatherSettings.whereNote(WeatherWhere.DEVICE, true))
        assertEquals(R.string.weather_where_device_no_access, WeatherSettings.whereNote(WeatherWhere.DEVICE, false))
        assertNull(WeatherSettings.whereNote(WeatherWhere.PLACE, false))
    }
}
