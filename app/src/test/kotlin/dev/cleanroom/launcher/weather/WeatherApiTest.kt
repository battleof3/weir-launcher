package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.data.CalendarChoices
import dev.cleanroom.launcher.data.WeatherPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherApiTest {
    private val ep = { WeatherEndpoints.REAL }

    @Test fun forecastUrlCarriesOnlyCoordinatesAndFields() {
        val u = OpenMeteo(ep).forecastUrl(52.52437, 13.41053)
        assertEquals("https://api.open-meteo.com/v1/forecast?latitude=52.5244&longitude=13.4105&current=temperature_2m,weather_code,is_day", u)
    }

    @Test fun privacyRoundingIsOneDecimal() {
        assertEquals(52.5, roundForPrivacy(52.52437), 1e-9)
        assertEquals(-71.1, roundForPrivacy(-71.05977), 1e-9)
        assertEquals("52.5", coord(roundForPrivacy(52.52437), 4))
        assertEquals("13", coord(13.0, 4))
    }

    @Test fun searchUrlEncodesText() {
        val u = OpenMeteo(ep).searchUrl("תל אביב", "he")
        assertTrue(u.startsWith("https://geocoding-api.open-meteo.com/v1/search?name=%D7%AA%D7%9C+%D7%90"))
        assertTrue(u.endsWith("&count=8&language=he&format=json"))
    }

    @Test fun parsesOpenMeteoCurrent() {
        val o = OpenMeteo.parseForecast("""{"current":{"time":"x","temperature_2m":-3.5,"weather_code":73,"is_day":0}}""", 99L)!!
        assertEquals(-3.5, o.tempC, 1e-9); assertEquals(WeatherCondition.SNOW, o.condition); assertFalse(o.isDay); assertEquals(99L, o.fetchedAt)
        assertNull(OpenMeteo.parseForecast("""{"latitude":1}""", 0))
        assertNull(OpenMeteo.parseForecast("not json", 0))
    }

    @Test fun parsesGeocoding() {
        val l = OpenMeteo.parseSearch("""{"results":[{"name":"Bern","admin1":"Bern","country":"Switzerland","latitude":46.9,"longitude":7.4},{"name":"x"}]}""")
        assertEquals(1, l.size); assertEquals("Bern", l[0].name); assertEquals("Bern, Switzerland", l[0].detail)
        assertTrue(OpenMeteo.parseSearch("""{"generationtime_ms":0.2}""").isEmpty())
    }

    @Test fun parsesMetNo() {
        val body = """{"properties":{"timeseries":[{"time":"t","data":{"instant":{"details":{"air_temperature":7.1}},"next_1_hours":{"summary":{"symbol_code":"partlycloudy_night"}}}}]}}"""
        val o = MetNo.parse(body, 5L)!!
        assertEquals(7.1, o.tempC, 1e-9); assertEquals(WeatherCondition.PARTLY_CLOUDY, o.condition); assertFalse(o.isDay)
        assertNull(MetNo.parse("""{"properties":{"timeseries":[]}}""", 0))
        assertEquals("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=52.5&lon=13.4", MetNo(ep).url(52.5, 13.4))
    }

    @Test fun metSymbols() {
        assertEquals(WeatherCondition.THUNDER, WeatherCondition.fromMetSymbol("heavyrainandthunder"))
        assertEquals(WeatherCondition.SNOW, WeatherCondition.fromMetSymbol("lightsleetshowers_day"))
        assertEquals(WeatherCondition.CLEAR, WeatherCondition.fromMetSymbol("clearsky_day"))
        assertEquals(WeatherCondition.FOG, WeatherCondition.fromMetSymbol("fog"))
    }

    @Test fun settingsCodecs() {
        val p = WeatherPlace("Tel Aviv; Israel", 32.08, 34.78)
        assertEquals(p, WeatherPlace.decode(p.encode()))
        assertNull(WeatherPlace.decode(""))
        val c = CalendarChoices().with(3, false).with(7, true)
        assertEquals(c, CalendarChoices.decode(c.encode()))
        assertFalse(c.shown(3, true)); assertTrue(c.shown(7, false)); assertTrue(c.shown(9, true)); assertFalse(c.shown(9, false))
    }
}
