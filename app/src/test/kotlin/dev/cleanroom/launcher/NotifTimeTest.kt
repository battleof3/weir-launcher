package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.NotifHint
import dev.cleanroom.launcher.notif.RelativeTime
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class NotifTimeTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val at0044 = 44 * 60_000L // 00:44 UTC, 1 Jan 1970

    @Test fun skeletonFollowsTheSetting() {
        assertEquals("Hm", RelativeTime.skeleton(true))
        assertEquals("hm", RelativeTime.skeleton(false))
    }

    // The patterns are the CLDR best patterns for skeleton "hm" / "Hm" (what DateFormat.getBestDateTimePattern returns).
    @Test fun usEnglish12And24Hour() {
        assertEquals("12:44 AM", RelativeTime.render(at0044, "h:mm a", Locale.US, utc))
        assertEquals("00:44", RelativeTime.render(at0044, "HH:mm", Locale.US, utc))
        assertEquals("1:30 PM", RelativeTime.render(13 * 3_600_000L + 30 * 60_000L, "h:mm a", Locale.US, utc))
    }

    @Test fun germanAndHebrew() {
        assertEquals("00:44", RelativeTime.render(at0044, "HH:mm", Locale.GERMANY, utc))
        assertEquals("0:44", RelativeTime.render(at0044, "H:mm", Locale("he", "IL"), utc))
    }

    @Test fun relativeForms() {
        val now = 10 * 3_600_000L
        val midnight = 0L
        assertEquals(RelativeTime.Kind.NOW, RelativeTime.kind(now, now - 59_000, midnight))
        assertEquals(RelativeTime.Kind.MINUTES, RelativeTime.kind(now, now - 60_000, midnight)) // "now" advances to "1m" after a minute
        assertEquals(RelativeTime.Kind.MINUTES, RelativeTime.kind(now, now - 59 * 60_000, midnight))
        assertEquals(RelativeTime.Kind.CLOCK, RelativeTime.kind(now, now - 3_600_000, midnight))
        assertEquals(RelativeTime.Kind.DAYS, RelativeTime.kind(now, midnight - 1, midnight))
    }

    @Test fun hintNeverReturnsOnceTheFeatureWasOn() {
        assertEquals(false, NotifHint.doneAfter(false, false))
        assertEquals(true, NotifHint.doneAfter(false, true))   // turned on in settings
        assertEquals(true, NotifHint.doneAfter(true, false))   // later turned off or revoked: stays done
        assertEquals(true, NotifHint.doneAfter(true, true))
    }
}
