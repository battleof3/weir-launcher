# Worker notes: dot button (spec 05), branch work/dot

Build: `gradle assembleDebug test lint` (the wrapper cannot download Gradle through the proxy redirect; the installed /opt/gradle works). Build, unit tests and lint pass.
Evidence: docs/screenshots/05-dot-button/cNN-*.png (NN = criterion). Emulator: 1080x2400, 400 dpi, gesture navigation, Android 14; touches driven with `input motionevent` for timed gestures (slop 20 px, 3 slops 60 px).

## Per-criterion table
V = verified on emulator, U = unit test (GestureRecognizerTest, DotLogicTest), N = not verifiable (reason).

| # | Result | Notes |
|---|---|---|
| 1 | V | c01-*: button bottom-right above nav bar; strip band ends above its touch area (bandReserve). Touch on the lowest strip item ("...") opens the list, does not trigger the button; touching the button never moves the strip (button consumes its touch; Home's `inStrip` also treats button bounds as "not Home gesture"). |
| 2 | V | c02-*: off removes button, strip extends to full length, gestures entry disabled with note. On again restores assignments (c33). Fixed a bug: the toggle did not re-render the settings screen. |
| 3 | V | c01-c03 (fresh, not set up), c03-many-favourites/-scrolled: 18 favourites, list scrolls, rows stop at the widened side column. |
| 4 | V | c04-*: no button in app list; fades out while strip touched, back after list closed on Home. |
| 5 | V | c05: not-set-up symbol, tap opens picker for tap; after choosing returns to plain Home (not from menu). |
| 6 | V (animation by code) | c06: icon becomes the app's; tap launches. Launch uses ActivityOptions scale-up from the button; the 250 ms before a screenshot is too slow to catch the animation frame, so that part is verified by code only. |
| 7 | V | c07 |
| 8 | V | c08: down (app list, not search), left (shade), right (settings). |
| 9 | V | c09: down 86 px then sideways 51 px, fast sideways release: swipe-down ran. Also U. |
| 10 | V | slow drag of 100 px, stop 0.8 s, lift: swipe-up app launched (no screenshot, checked via dumpsys top activity). U. |
| 11 | V | c11: 2 slops, slow lift: nothing. U. |
| 12 | V | c12 |
| 13 | V | `dumpsys window` shows mSystemGestureExclusion=(900,1650,1080,2010)(910,2230,1050,2370): strip 144 dp + button 56 dp = the 200 dp allowance, button first. Swipes starting on the button (c08 left) ran the action, no system back. |
| 14 | V | c14: menu opens at long-press timeout while finger down. Haptic not observable (see 37). |
| 15 | V | c15: finger moving past the timeout, no menu; swipe ran. U. |
| 16 | V | quick tap (`input tap`) ran the tap action with long press assigned. U. |
| 17 | V (partly) | c17: release at ~200 ms: halo plus long-press action ran. The icon flash is cut short when the action itself hides the button (search): the button fades and resets on hide. For actions that keep Home (shade, camera) the flash shows (U). |
| 18 | V | c18: at ~0.45 s soft halo and search icon on the button; release at 1.0 s opened search. |
| 19 | V (shake not seen) | c19: menu opened at ~1.5 s with bright halo, long-press action did not run. The shake and the returning icon are drawn under the menu panel (see gaps); U covers order of events. |
| 20 | V | c20 |
| 21 | V | c21: registered, moved away, released: search ran, not swipe-up. |
| 22 | V | tap with no double-tap assigned launched within 0.4 s (adb check). U. |
| 23 | V | c23: double tap ran only the double-tap action (quick settings); single tap ran tap action after the wait (c16). |
| 24 | V (partly) | c18/c19 crops: bright halo about 2x as far as soft; c24: at 560 dpi the button and halo are larger (sizes derive from the button's px size). |
| 25 | V | c25: preview of swipe up icon, reversal shows swipe-down icon, near start the normal icon is back. Unassigned direction: U. |
| 26 | V | c26: built-in preview symbol is white, same as the not-set-up/normal built-in symbol, in night and day mode (the button is a dark disc with white symbols in both themes). |
| 27 | V | c25, c34-after-update: normal icon back after release. U for 350 ms/450 ms timers and cancel. |
| 28 | V | c14-c28 |
| 29 | V | c29: pick returns to the menu with the new value; Back in picker returns to the menu unchanged. |
| 30 | V | c30 |
| 31 | V | c31: camera, search (long press), app list (down), shade (left), settings (right), quick settings (double tap) all ran; shortcut "New tab" from Chrome ran; picker shows expandable app shortcuts. |
| 32 | V | c32 |
| 33 | V | c33 |
| 34 | V | c34: force-stop, `adb reboot` and `install -r` of a new build all keep assignments (after the resolver fix below). |
| 35 | V | c35 |
| 36 | V | c36: work and personal 1Password assigned to different gestures; the work one started in user 10 (dumpsys `u10`). |
| 37 | V halo / N haptic | c37: halo still shown with `haptic_feedback_enabled=0`. Haptics use `performHapticFeedback(CLOCK_TICK)`, which honours the setting; no haptic output exists on the emulator to observe. |
| 38 | N / partly | TalkBack exists on the image, but its custom-action menu could not be driven reliably over adb. `uiautomator dump` shows the button as `android.widget.Button` with content-desc "Dot button, not set up. ...". Custom actions (id-based, one per assigned non-tap gesture, plus the menu) are code reviewed only (DotButton.onInitializeAccessibilityNodeInfo/performAccessibilityAction). |

## Fixes made in this session
- Settings: toggling the show-button switch now re-renders so the gestures entry is disabled/enabled at once.
- DotResolver: an assigned app was cached with a placeholder when entries had not loaded yet (cold start, after update/reboot), so names showed as package ids and icons as the not-set-up symbol. Placeholders are no longer cached; the next entries refresh resolves them.
- Picker background made opaque.

## Design decisions (also for DECISIONS.md)
- Button 52 dp drawn, 56 dp touch size, 12 dp from the edge/insets; dark disc (#EB262B33) with a 1 dp light ring; the button's own icon colour is white (monochrome symbols, previews). Icon is 28 dp (mono) or 36 dp (colour).
- Halo: blue ring, soft 2x/80%/520 ms, bright 3x/85%/680 ms, appears at one third of its travel; inner radius 85% of the face radius.
- Shake: 3 swings 12%, 9%, 4.5% of the diameter, 380 ms, drawing only.
- Fade 150 ms; icon cross-fade 140 ms; flash 450 ms; hold after release 350 ms. All timing thresholds (150/300/1300 ms, 1.5/1/3 slops, 400 ms suppression) as in the spec; no changes.
- Extra built-in: quick settings (reflection on the status bar service, like the shade). Not offered: recents, lock, assistant, flashlight (need permissions or an accessibility service).
- Picker has a search field (filters by name, diacritics folded), apps expand to show their shortcuts, a "Remove assignment" row on top and "Current" on the assigned item.
- Menu has a "Hide the button" row (sets the setting off, shows a note on how to bring it back).
- Gesture exclusion: the button's whole touch area; the strip's rect ends above the button's share (height of the button) and is limited to 200 dp minus that.
- Tap on an unassigned button opens the picker for tap and returns to plain Home; from the menu the picker returns to the menu (250 ms, once, within 5 minutes). Settings entry opens the menu after 400 ms.
- Assignments live in their own SQLite table (DotDb), written off the main thread; 14-day clean-up through `reconcile` as for favourites.

## Questions for the spec team
1. Spec 05 §7 says the shake and bright halo play when the menu opens, but the menu panel (a sheet like 01 §5) covers the bottom right corner, so the shaking button is hidden behind the dimmed panel. Should the button be drawn above the panel while it is open, or is the halo alone enough?
2. §2/§5: a screen reader double-tap runs the tap action; with the tap action unassigned we open the picker (same as a tap). Confirm.

## Known gaps
- Shake and button return to its normal icon at hold-for-menu are hidden by the menu panel (question 1); the logic is unit tested.
- Flash on early long press is cut short when the action hides the button (search, app list).
- Screen reader custom actions (38) only reviewed in code.
- The launch animation from the button bounds (6) could not be captured in a screenshot.
- The strip's exclusion rect leaves a button-sized gap at its lower end instead of using the whole 200 dp (conservative reading of "gives way").
