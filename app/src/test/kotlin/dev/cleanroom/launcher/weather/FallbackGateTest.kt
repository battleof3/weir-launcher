package dev.cleanroom.launcher.weather

import dev.cleanroom.launcher.net.Identity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Answer 008 W1: the placeholder address never reaches the real MET Norway service. */
class FallbackGateTest {
    private val ph = Identity.PLACEHOLDER_URL
    @Test fun placeholderBlocksTheRealService() {
        assertFalse(Identity.fallbackAllowed(ph, debugBuild = false, usingStandIn = false))
        assertFalse(Identity.fallbackAllowed(ph, debugBuild = true, usingStandIn = false))
        assertFalse(Identity.fallbackAllowed(ph, debugBuild = false, usingStandIn = true))
    }
    @Test fun standInAllowedInDebug() = assertTrue(Identity.fallbackAllowed(ph, debugBuild = true, usingStandIn = true))
    @Test fun realAddressAllows() = assertTrue(Identity.fallbackAllowed("https://example.com/p", false, false))
}
