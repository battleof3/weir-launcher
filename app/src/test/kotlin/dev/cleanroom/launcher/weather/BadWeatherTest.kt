package dev.cleanroom.launcher.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Task 011 B4: weather answers and the stored record when empty, cut off, nonsense, of wrong types or absurd. */
class BadWeatherTest {
    private val deep = "[".repeat(200_000)
    private fun om(t: String, more: String = "") = """{"current":{"temperature_2m":$t,"weather_code":"x","is_day":[]}$more}"""
    private fun met(t: String) = """{"properties":{"timeseries":[{"data":{"instant":{"details":{"air_temperature":$t}}}}]}}"""
    private val nonsense = listOf("", "{", "[]", "null", "<html>", "{\"current\":5}", "{\"current\":{}}", "{\"properties\":{\"timeseries\":{}}}", deep, "{\"a\":$deep")

    @Test fun forecasts() {
        for (b in nonsense + listOf("\"NaN\"", "1e999", "1e300", "-500", "\"warm\"", "null", "{}").map { om(it) })
            assertNull(b.take(60), OpenMeteo.parseForecast(b, 1))
        for (b in nonsense + listOf("\"NaN\"", "1e300", "true").map { met(it) }) assertNull(b.take(60), MetNo.parse(b, 1))
        val o = OpenMeteo.parseForecast(om("12.5", ""","daily":{"temperature_2m_max":["NaN"],"temperature_2m_min":[1e9]}"""), 1)!!
        assertEquals(12.5, o.tempC, 0.0); assertNull(o.hiC); assertNull(o.loC)
        assertNotNull(MetNo.parse(met("3"), 1))
    }

    @Test fun placeSearch() {
        for (b in nonsense + "{\"results\":{}}") assertEquals(b.take(60), emptyList<PlaceMatch>(), OpenMeteo.parseSearch(b))
        val r = OpenMeteo.parseSearch("""{"results":[5,{"name":"bad","latitude":200,"longitude":0},{"name":"nan","latitude":"NaN","longitude":0},
            {"name":"${"n".repeat(9000)}","latitude":1,"longitude":2}]}""")
        assertEquals(1, r.size); assertEquals(200, r[0].name.length)
    }

    @Test fun storedRecord() {
        for (b in listOf("", "{", "[1]", deep, "{\"a\":$deep")) assertNull(b.take(20), WeatherRepository.parseStored(b))
        val s = WeatherRepository.parseStored("""{"last":"x","key":"k","dev":{"lat":200,"lon":0},"obs":{"t":"NaN","at":5},
            "met":{"lat":"1"}}""")!!
        assertNull(s.obs); assertNull(s.met); assertEquals(false, s.hasDev); assertEquals("k", s.key); assertEquals(0L, s.lastAttempt)
        val g = WeatherRepository.parseStored("""{"dev":{"lat":1,"lon":2},"obs":{"t":4,"c":"SLIME","at":5,"src":7,"hi":"x"},"met":7}""")!!
        assertEquals(WeatherCondition.UNKNOWN, g.obs!!.condition); assertNull(g.obs!!.hiC); assertEquals(true, g.hasDev)
    }
}
