# Round 7, worker "home": task 004 B1-B5

## (a) What was built
- **B1** `ScrubberView`: full-width view; touch areas on both side edges (`bothEdges`, default on from settings); the strip is drawn on the touched edge while in use (magnification and bubble mirrored), the rest-side strip fades out meanwhile and back after the 225 ms relax. One gesture-exclusion rect per edge (200 dp limit each; the dot button's reserve applies on its own edge only, `reserveLeft`). Home applies the setting to the view and reserves room on both sides. RTL: sides are physical, as before.
- **B2** Band keeps its bottom (nav area + dot band + 24 dp), top moved down: band = 75 % of the old band (`BAND_SHARE`).
- **B3** Favourites rows use `markerColumn = true` (empty section-letter column); `ListSkeleton` matches (icon x = 50 dp).
- **B4** `ui/TopArea.kt` (+ `TopWidgets` host helper): nothing / clock and date (two `TextClock`s: system 12/24h, locale patterns via `getBestDateTimePattern`; time tap = `ACTION_SHOW_ALARMS`, date tap = `CATEGORY_APP_CALENDAR`; a missing app does nothing) / one app widget (`AppWidgetHost`, start/stop listening in Home's onStart/onStop, package receiver, `onProviderChanged`). Home `layoutFavs` rewritten: favourites start at status bar bottom + top-area height; animated with Motion.ENTER + spring when height/content/hint card change (D2 for the top area, plus slide-fade of the area). Settings: `chooseTopContent` + `pickWidget` (list of installed providers, bind permission via `ACTION_APPWIDGET_BIND` if `bindAppWidgetIdIfAllowed` says no, configure activity via `startAppWidgetConfigureActivityForResult`, cancelled = id deleted, nothing changes), extra row "Choose widget".
- **B5** `onNewIntent` (Home category): search opens when `startedNow && hasWindowFocus() && plainHome()`. The system pauses and resumes the Activity around the Home intent even when it is already in front, so "resumed" is useless; "started" (cleared in onStop) is what separates "already in front" from "coming back from an app".
- Test helper: `:notifier` has two widgets (plain "Test widget" 110 dp, "Test widget (configured)" with `WidgetConfigActivity`), tap counter. Same debug keystore.

## (b) Criteria
| T | Status | Evidence (docs/screenshots/004/home/) |
|---|---|---|
| T7 | verified on emulator | t7-left-edge-scrub.png (strip drawn left, M indicator), t7-after-release.png (back on the right) |
| T8 | verified on emulator | t8-strip-left-right-edge.png (strip set to left, scrubbed from the right edge) |
| T9 | verified on emulator | t9-off-left-edge-no-strip.png (left edge: no strip, the drag is Home's swipe = search), t9-off-own-edge-works.png |
| T10 | verified on emulator (29 items: star, #, 26 letters, more) | t7-*.png, t9-off-own-edge-works.png: top item at ~y 1040 px of 2400, pitch about 39 px (15.5 dp); every letter reachable (A..Z scrubbed in earlier runs, M scrubbed here) |
| T11 | verified on emulator | t12-t11-favs-below-statusbar-aligned.png vs t9-off-own-edge-works.png: icon x identical (105 of 900) |
| T12 | verified on emulator (default, empty top area, favourites at the status bar) | t12-t11-... (7 favourites shown; first row right under the status bar) |
| T13 | verified on emulator | t13-clock-date.png, t13-24h.png (22:45), t13-tap-time-clock-app.png (Clock app opened), t13-tap-date-calendar-app.png (Calendar opened). Missing-calendar case (tap does nothing): by code only |
| T14 | verified on emulator | t14-1-picker.png, t14-2-after-pick-digital.png (platform bind permission dialog), widget's own config screen (t14-3-after-create.png), t14-6-home-widget.png (Clock widget on Home), t14-8/-9 (test widget with config screen), t14-10-widget-works-taps.png (taps counted = host delivers clicks/updates) |
| T15 | verified on emulator | t15-height300-clock.png, t15-height200-nothing.png; settings are written to prefs and the launcher process was force-stopped and restarted for each shot (survives restart) |
| T16 | verified on emulator | t16-after-uninstall.png (notifier uninstalled: area empty, favourites usable: tap launched an app; no crash). Setting stays "widget" (row in settings says unavailable) |
| T17 | verified on emulator, 3-button and gesture navigation | t17-home-on-home-search.png, t17-gesture-nav-search.png; t17b-second-home-closes-search.png (Home in search returns to plain Home) |
| T18 | verified on emulator, both navigation modes | t18-2-plain-home.png, t18-3-search.png, t18-gesture-nav-plain.png, t18-gesture-nav-search.png |
| T19 | verified on emulator, both modes | t19-2-plain-home.png, t19-gesture-nav-plain.png |
| T27 (B4 part) | partly: the motion is implemented (Motion.ENTER + spring); no screen recording made | |
Not verifiable here: calendar-less device behaviour; RTL of the top area and second-edge strip (only by code; no RTL run); 24h/12h change while Home is showing (TextClock handles it itself; only a fresh state was captured).

## (c) DECISIONS to add
- Strip band: bottom as before (above nav area, dot button band and 24 dp); height 75 % of the 172b040-era band (which started at 25 % of the usable height), so the top moves down by a quarter of the old band; pitch about 15.5 dp for 29 items on the 2400 px emulator. Rest letter size unchanged (11 dp).
- Both edges: the band and its geometry are the same on both edges. While the setting is on and the dot button is shown, the band ends above the dot's band on both edges (even if the dot is on the other edge). Gesture exclusion: one rect per edge, 200 dp max each; the dot button's share is taken on its edge only.
- Room for the strip on the second edge: 24 dp (own edge stays 40 dp); the end-side row inset (expand control left of the touch area) applies whenever a strip can be on the end side.
- While in use from the other edge the rest strip fades out (and back in during the 225 ms relax).
- B3: favourites use the app list's column geometry (16 dp padding + 34 dp empty letter column).
- Top area: nothing + automatic = no space; favourites start right under the status bar. Clock auto height = measured clock (56 sp light time, 18 sp date, 8 dp padding, text starts at 50 dp = favourites' icon column). Date pattern "EEEMMMMd" (skeleton, locale), time "hm"/"Hm" skeleton. Widget auto height = max(minHeight, minResizeHeight) of the provider. A set height is capped at 85 % of the usable height and leaves one row plus the dot band below. Top area spans the width between the same side reserves as the favourites; it never covers the dot button (cap), and the strip draws/handles touches above it.
- Empty-state hint sits 16 dp below the top of the favourites area.
- The notification hint card sits below the top area; favourites start under the card as before.
- Reaching settings from Home: long press on the top area (clock, widget or the empty reserved height). With nothing + automatic there is no area; use the app list's "Launcher settings" row or the dot menu. No edit mode (so "plain Home" has nothing extra). The slider in settings sets the height.
- Widget: one widget; choosing "Widget" while the stored widget is still valid keeps it, otherwise starts the picker; "Choose widget" row changes it; old widget id is deleted when replaced; cancelled bind/config deletes the new id. Broken widget (app gone, id unknown) = behaves as nothing; the setting stays "widget".
- B5: "plain Home in front" = started, window focus, mode HOME, no list/search/panel/sheet/menu/picker/reorder. The system pauses/resumes the Activity around a Home intent even when it is in front, so state "started" (not "resumed") is used.
- Top-area change animation: height/favourites pad over Motion.ENTER (220 ms) with the spring interpolator; content change slides/fades in from 16 dp above.

## (d) QUESTIONS
None.

## (e) CREDITS
None.

## (f) Known gaps
- No screen recording for T27's top-area part; no RTL run; unit tests for the strip geometry were not added.
- `AppWidgetHost` ids are allocated by the settings activity with its own host object (same host id, so Home sees them).
- On the emulator the 3-button navigation overlay was on at the start; I switched to gestural for the second T17-T19 run (the emulator was shut down afterwards, the AVD is read-only).
