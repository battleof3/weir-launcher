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

    // Round 12: the row and the panel change at the same instants, the minute boundaries of the notification's own age.
    @Test fun nextChangeIsTheNextMinuteOfTheAge() {
        val whenMs = 10 * 3_600_000L + 7_000 // posted at 10:00:07
        val midnight = 0L; val tomorrow = 86_400_000L
        assertEquals(whenMs + 60_000, RelativeTime.nextChange(whenMs + 5_000, whenMs, midnight, tomorrow))
        assertEquals(whenMs + 60_000, RelativeTime.nextChange(whenMs + 59_999, whenMs, midnight, tomorrow))
        assertEquals(whenMs + 120_000, RelativeTime.nextChange(whenMs + 60_000, whenMs, midnight, tomorrow))
        assertEquals(whenMs + 120_000, RelativeTime.nextChange(whenMs + 61_000, whenMs, midnight, tomorrow))
        assertEquals(whenMs + 3_600_000, RelativeTime.nextChange(whenMs + 3_599_000, whenMs, midnight, tomorrow)) // "59m" -> clock time
        assertEquals(tomorrow, RelativeTime.nextChange(whenMs + 4_000_000, whenMs, midnight, tomorrow))          // clock time lasts until midnight
        assertEquals(tomorrow, RelativeTime.nextChange(tomorrow - 1, midnight - 1, midnight, tomorrow))
    }

    @Test fun textChangesExactlyAtNextChange() {
        val whenMs = 123_456L
        for (now in listOf(whenMs, whenMs + 30_000, whenMs + 59_999, whenMs + 60_000, whenMs + 61_234, whenMs + 17 * 60_000 + 3)) {
            val t = RelativeTime.nextChange(now, whenMs, 0L, 86_400_000L)
            val before = RelativeTime.kind(t - 1, whenMs, 0L).let { it to ((t - 1 - whenMs) / 60_000) }
            val after = RelativeTime.kind(t, whenMs, 0L).let { it to ((t - whenMs) / 60_000) }
            assert(before != after) { "no change at $t for now=$now" }
        }
    }

    @Test fun hebrewFormsAreResourcesWithBidiMark() {
        val f = java.io.File("src/main/res/values-iw/strings.xml").takeIf { it.exists() } ?: java.io.File("app/src/main/res/values-iw/strings.xml")
        val xml = f.readText()
        fun res(name: String) = Regex("<string name=\"$name\">(.*?)</string>").find(xml)!!.groupValues[1]
            .replace("&#x200F;", "\u200F")
        assertEquals("עכשיו", res("notif_time_now"))
        assertEquals("\u200F5 דק׳", String.format(Locale("he", "IL"), res("notif_time_min"), 5))
        assertEquals("\u200F2 י׳", String.format(Locale("he", "IL"), res("notif_time_days"), 2))
    }
}
