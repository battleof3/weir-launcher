package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.DevicePlace
import dev.cleanroom.launcher.icons.PackPictures
import dev.cleanroom.launcher.net.LogSafe
import dev.cleanroom.launcher.search.ProviderAddress
import dev.cleanroom.launcher.weather.WeatherRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 011 part C: the pure rules of the security and privacy audit. */
class SecurityRulesTest {
    @Test fun aLoggedAddressIsItsHostOnly() {
        assertEquals("api.open-meteo.com", LogSafe.host("https://api.open-meteo.com/v1/forecast?latitude=52.5&longitude=13.4"))
        assertEquals("geocoding-api.open-meteo.com", LogSafe.host("https://geocoding-api.open-meteo.com/v1/search?name=Some%20Town"))
        assertEquals("127.0.0.1:8765", LogSafe.host("http://user:secret@127.0.0.1:8765/metno#x"))
        for (bad in listOf("", "not an address", "/only/a/path?q=typed", "https://bad host/q?x=1")) assertEquals(bad, "?", LogSafe.host(bad))
    }

    @Test fun aLoggedFailureIsItsClassOnly() {
        assertEquals("IOException", LogSafe.failure(java.io.IOException("https://example.org/?q=typed")))
    }

    @Test fun theStoredDevicePlace() {
        assertEquals(52.5 to -13.4, DevicePlace.decode("52.5;-13.4"))
        assertEquals("52.5;-13.4", DevicePlace.encode(52.5 to -13.4))
        for (bad in listOf(null, "", "52.5", "52.5;", "a;b", "1;2;3", "91;0", "0;181", "NaN;0", "0;Infinity")) assertNull("$bad", DevicePlace.decode(bad))
    }

    @Test fun theFallbacksCacheKeepsNoSecondCopyOfTheLocation() {
        assertEquals("" to "", WeatherRepository.storedMetPlace("device", "52.5", "13.4", 52.5 to 13.4))
        assertNull(WeatherRepository.storedMetPlace("device", "52.5", "13.4", 48.1 to 11.6))
        assertNull(WeatherRepository.storedMetPlace("device", "52.5", "13.4", null))
        assertEquals("52.5" to "13.4", WeatherRepository.storedMetPlace("p:52.5,13.4", "52.5", "13.4", null))
    }

    @Test fun anotherAppsAddressMustBeContentOfTheProvider() {
        val a = "com.android.contacts"
        assertTrue(ProviderAddress.isContentOf("content://com.android.contacts/contacts/1/photo", a))
        assertTrue(ProviderAddress.isContentOf("content://10@com.android.contacts/contacts/1/photo", a))
        for (bad in listOf("file:///data/data/x/shared_prefs/settings.xml", "content://com.android.contacts.evil/1", "content://evil/com.android.contacts",
            "content://com.android.contacts@evil/1", "android.resource://com.android.contacts/1", "https://com.android.contacts/1", "content:com.android.contacts", ""))
            assertFalse(bad, ProviderAddress.isContentOf(bad, a))
    }

    @Test fun aPacksPictureIsBounded() {
        val nodpi = 0xffff
        assertEquals(1, PackPictures.plan(192, 192, 640, 400))
        assertEquals(1, PackPictures.plan(2048, 2048, nodpi, 400))
        assertEquals(4, PackPictures.plan(4096, 4096, nodpi, 400))
        assertEquals(0, PackPictures.plan(20000, 20000, nodpi, 400))
        assertEquals(0, PackPictures.plan(1, 100_000_000, nodpi, 400))
        assertEquals(0, PackPictures.plan(-1, -1, nodpi, 400))
        // The platform scales a density folder's file up as it decodes it: 1500 px of the base density are 3750 at 400 dpi.
        assertEquals(2, PackPictures.plan(1500, 1500, 0, 400))
        assertEquals(2, PackPictures.plan(1000, 1000, 120, 640))
        // What a sampled decode gives stays within the target.
        for (side in listOf(2049, 3000, 5000, 8192)) assertTrue(side / PackPictures.plan(side, side, nodpi, 400) <= PackPictures.TARGET_SIDE)
    }
}
