# r18 qafix (worker 1)

Emulator note: the lead's emulator held the `phone` AVD without `-read-only`, so worker 1 used the existing `phone1` AVD (same image and settings) on port 5554.

## 1. Media card stale text while locked
- Changed: `media/HomeMedia.kt`, `media/MediaCard.kt`. On ACTION_SCREEN_OFF the card is hidden at once (no animation) and `MediaCard.clearContent()` drops title, artist, artwork, content description and the play button's description (also on every other hide). While the keyguard is locked, sessions are not registered or read (only the screen receiver is on); after unlock the registration happens at once (USER_PRESENT, or a 250 ms retry when the unlock had already finished before Home restarted). A later onStart registers after 30 ms instead of 450 ms (first start of the process keeps 450 ms).
- Verified: PIN 1234, session A playing. `uiautomator dump` cannot run on this lock screen ("could not get idle state", 4 of 4 tries, animated lock screen), so the `:a11yprobe` service dump was used: unlocked, the launcher's card nodes are present (title, "Alpha Song Title, The Artist Name, playing in Notifier"); locked (screen off, on), the dump holds only SystemUI nodes (SystemUI's own lock-screen media widget), no launcher node. 1 run. Not compared with the old build (I did not run the old build while locked).
- Delay after unlock: card in the first screenshot taken about 1.5 s after the ENTER command (adb round trip about 0.4 s of that); the previous screenshot (before) had no card. Before the change the card did not come back at all in one run (found while testing, race between the unlock and Home's restart), fixed by the retry. Screenshot: `docs/screenshots/r18/qa-keyguard-locked.png` (lock screen).
- PIN removed afterwards (`locksettings clear`).

## 2. Set height 400 dp, card shown
- Changed: `HomeActivity.kt` (the list's bottom padding gets the dot button's band when the height is set, the card is shown and the dot is shown; limited so one row still fits).
- Verified: nine favorites, clock content, 400 dp, card playing, scrolled to the end: last row (Contacts) ends about 2200 px, above the dot button (top about 2235 px). `qa-height400-media.png`. 1 run. Gesture/3-button navigation: the emulator had no navigation bar (mainkeys); not checked with 3-button.

## 3. Manual weather refresh timeout
- Changed: `net/Http.kt` (`get` takes connect/read timeouts, `MANUAL_TIMEOUT_MS = 6000`), `weather/WeatherApi.kt` (manual: connect 2 s, read 4 s), `weather/WeatherRepository.kt`. Automatic requests keep 10 s.
- Verified with the stand-in on port 8766 (the shared 8765 belonged to another instance) in block mode: tap to "manual: finished FAILED" 4.3 s measured from the adb command (request sent at 0 s, timeout at 4.0 s); before 3 s test with the first split also worked; was 10 s. The message "Couldn't refresh the weather. Showing the last update." is on screen at 4.6 s (`qa-weather-manual-timeout.png`). 2 runs.

## 4. Title truncation at large steps
- Changed: `media/MediaCard.kt`: artwork stops growing with the size step (44 dp at normal sizes, 36 dp when the card is taller than 80 dp), gap to the text at most 8 dp. Controls stay 48 dp touch targets (minimum), unchanged.
- Result: modest. "Alpha Song Title" still ends in an ellipsis at steps 2 and 4 because the card's width is mostly the three 48 dp controls (144 dp) plus the strip clearance on the strip's side; the card description still carries the full title and artist (checked in the probe dump). Screenshots `qa-mediatitle-step2.png`, `qa-mediatitle-step4.png`. A bigger gain would need a second text line or hiding the artwork; not done (one line with ellipsis was the brief).

## 5. Force-RTL step 0 weather gap
- Not reproduced: with clock, date and weather at step 0 in force-RTL the gap between the weather and the time is about 55 px, the same as at step 1 (about 55 px). No change. `qa-rtl-step0-weather.png` (top step 0, bottom step 1). Force-RTL set back to 0 afterwards.

## Proposed DECISIONS lines
- Media card: content is cleared (not only hidden) at screen off; sessions are neither registered nor read while the keyguard is locked.
- Manual weather requests use a 6 s limit (2 s connect, 4 s read); automatic ones 10 s.
- Media card artwork is capped at 44 dp (36 dp at large steps).
