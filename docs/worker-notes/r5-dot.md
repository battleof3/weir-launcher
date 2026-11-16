# r5-dot notes (worker "dot": task 003 Part A, QA r5 part 2)

Branch work/r5-dot. Emulator 5554 (Android 14, 1080x2400 @400 dpi, flash unit present, work profile created with
`pm create-user --profileOf 0 --managed work`, 3-button navigation via overlay + `qemu.hw.mainkeys 0` + framework restart as root).

## What was built
* **FAIL 16 (quick tap right after a start is an early long press).** Root cause: the recogniser compared `uptimeMillis()` at
  the moment the main thread *processed* DOWN and UP. A stall between the two (start-up work: class loading, first layout,
  icon decode; measured UP processing lag up to 400 ms, DOWN lag up to 460 ms) made a 60 ms tap look 150+ ms long.
  Fix (`dot/DotGestures.kt`, `DotButton.kt`): `onDown/onMove/onUp` take the MotionEvent's `eventTime`; every "how long was it held"
  decision uses event times. Timers that ran late are corrected at release: a registered long press with an event-time hold
  under 150 ms becomes a tap (premature tick/halo/icon are taken back), a hold over 300 ms whose timer had not run counts as
  registered, a MOVE that happened before 300 ms cancels a registration the late timer already made, and a plain long press
  whose timer had not run opens the menu. Unit tests: 4 new (stalled tap, early long press by event time, late register timer,
  early move).
* **S1 (picker marks the wrong "Current").** Root cause: the DiffUtil signature of built-in, shortcut and Clear rows did not
  contain the "current" state and the diff survived across visits, so rows kept the previous gesture's tag. Fix
  (`dot/DotPicker.kt`): signatures include the state, and `open()` clears items and signatures and rebinds from scratch.
* **Options menu vs. button spot** (`dot/DotMenuPanel.kt`). The sheet now keeps the band the button occupies (margin +
  touch size + 8 dp above the inset) free of rows: the bottom padding of the sheet is that band, so no row, destructive or
  not, lies over the button. Extra rows come after the gesture rows: change icon, open settings, hide the button (last,
  just above the clear band). Hiding shows a message (`DotSnack`, above the corner) naming the setting. The rows sit in a
  ScrollView (max 62% of the screen height) so small screens can still reach them.
* **A05.1** picker note (`DotPicker.Item.Tip`), shown when the picker opens from the unassigned-tap path (also the screen-reader
  click), never from the menu.
* **A05.2** `HomeActivity.dotLeft` = `dotWithStrip && stripLeft`; `dotWithStripEdge`; `sideReserve(left)` keeps favourites and list
  columns clear of strip and button; strip band reserve and exclusion sharing only on the same edge.
* **A05.3** button on Home and the app list (not search/reorder) via `refreshDot`; fades while the strip is touched; menu/picker
  return goes back to the view the menu was opened from (`DotView`); on the opposite edge the list gets bottom padding
  (`listEndExtra`) so its last row clears the button.
* **A05.4** menu rows, `DotIconChooser` (follow tap action + 10 symbols `ic_sym_*`), choice stored in `dot.db` table `meta`
  (db version 2, `DotAssignmentsStore.icon`), applied by `DotController.normalIcon()`.
* **A05.5/A05.6** `DotSystem.kt`: `TorchState` + `DotTorch` (CameraManager torch callbacks), `LockService` (accessibility service,
  `res/xml/lock_service_config.xml`, manifest entry), `DotWork` (quiet mode request). Picker lists flashlight only with a flash
  unit, lock on API 28+, work action only with a managed profile and API 29+. Lock assignment shows the explanation dialog
  (what it is for, restricted-settings note, buttons "Open Accessibility", "App info", "Not now"). Missing access at gesture
  time: message with "Open settings" (`DotSnack`).
* **A05.7/A05.8** recogniser: plain long press plays tick+shake+bright halo; far distance 5 slops; see DECISIONS.
* Built-in actions that open the current view run from it: see DECISIONS.

## Verification (emulator-5554 unless noted; screenshots in docs/screenshots/003 and docs/screenshots/r5)
| Item | Result |
|---|---|
| FAIL 16 | Fixed. 45 runs under load (8 busy shell loops): force-stop, Home, 60 ms tap at 1.2-2.7 s via an injector with real event times (`/tmp/inj`, async InputManagerGlobal; event-time hold 60-86 ms). 31 touches reached the button: 31 of 31 ran Clock (tap), 0 ran search; 12 of them had the UP processed 100-400 ms late (old code would take those as early long presses). 14 runs injected before the button existed (not drawn yet, harness timing, as QA's "1 landed before Home was drawn"). Also 8+8 runs without load with the `input swipe` tool (its events are stamped late by the tool itself: held 100-280 ms by event time, so those runs correctly count as early long presses; not used as evidence). |
| S1 | `r5/dot-S1-picker-current-swipe-left.png` (Pull down notifications), `r5/dot-S1-picker-current-swipe-down.png`; sequences: long press picker, Back, swipe left, swipe down, swipe up pickers after a restart and on a fresh DB: each marks only its own assignment. |
| Menu vs. button spot | `r5/dot-menu-corner-clear.png`, `r5/dot-menu-3button-corner-clear.png` |
| T1 | `003/T1-picker-tip.png` (tip shown); picker from the menu (`r5/dot-S1-*`) shows no tip |
| T2, T3 | `003/T2-strip-left-button-right.png`, `003/T3-strip-left-button-left.png` (band full length vs. ends above the button) |
| T4 | `003/T4-applist-button.png`, `003/T4-applist-opposite-edge-end.png` (last row clear of the button); not shown in search (search opens over the list, button hidden by `refreshDot`; seen in T18 screenshot) |
| T5 | `003/T5-tap-in-list-clock.png`, `003/T5-swipe-up-in-list.png` (list jumped to top, nothing opened), `003/T5-button-faded-while-strip-touched.png` / `T5-button-back-after-release.png` |
| T6 | `003/T6-menu-in-list.png`, `003/T6-menu-back-in-list.png` |
| T7 | `003/T7-menu.png` |
| T8 | `003/T8-hidden-message.png`, `003/T8-restored-after-setting-on.png` (assignments intact) |
| T9 | `003/T9-icon-chooser.png`, `T9-heart-symbol.png`, `T9-heart-after-restart.png`, `T9-swipe-preview-over-heart.png`, `T9-after-swipe-heart-returns.png`, `T9-follow-tap-action-clock.png` |
| T10 | `003/T10-settings-opened.png` |
| T11 | Emulator has a flash unit: swipe-down flashlight turned the torch on and off (camera service log "torch status AVAILABLE_ON/OFF"). Not verified: the quick-settings tile case (emulator has no flashlight tile); covered by `TorchStateTest` (state reported elsewhere is toggled off). No-flash device: not verifiable here (picker filter is `torch.hasFlash`). |
| T12 | `003/T12-assign-explanation-dialog.png`, `T12-lock-access-off-message.png`, `T12-open-accessibility-screen.png`, `T12-screen-off.png` (service enabled via `settings put secure enabled_accessibility_services`; `mWakefulness=Asleep`). Real unlock/biometrics: not verifiable. |
| T13 | Picker lists (see `T1-picker-tip.png`) no memory action. |
| T14 | `003/T14-work-paused-list.png`, `T14-work-resumed-list.png` (user flag QUIET_MODE set and cleared). Work lock screen unlock: not verifiable (profile has no lock). |
| T15 | The repository already follows the profile broadcasts (r4); the gesture reads the live quiet state, so after a pause elsewhere it resumes. A pause from quick settings could not be made on this emulator (no work tile); the same code path was exercised by a second gesture. |
| T16 | Picker without work profile: no entry (see T1 shot). `003/T16-no-work-profile-message.png`; profile re-added (user 11): gesture paused it again. |
| T17 | halo and shake seen mid-menu-open in the first screenshot series (plain long press, finger down). Haptic tick not asserted on device (same `performHapticFeedback` call as before); unit test asserts tick+shake+bright halo+menu order. |
| T18-T20 | T18 `003/T18-longpress-small-move.png` (search opened), T19 `003/T19-slide-up-runs-swipe.png` (app list, not search), T20 `003/T20-slide-left-unassigned-nothing.png`; unit tests for all three and the preview rule. |
| 3-button navigation | menu corner shot above; button above the bar |
| Work profile paused/removed/re-added | T14/T16 shots above |
| Screen reader (a11yprobe) | menu rows read "Tap, Open Clock", "Swipe down, Pause or resume work apps"... and the three extra rows; chooser: "Follow the tap action, not selected", "Heart, Current". Picker tip is a plain text view. |

## Known gaps
* Lock via real device unlock, flashlight external state, no-flash device, work-profile credential unlock: not verifiable here.
* RTL not handled for the new rows beyond default layout mirroring.
* The work action's symbol does not show the paused state (optional in A05.6).

## New assets / dependencies for CREDITS
No dependency. 14 original vector drawables (`ic_sym_*` x10, `ic_dot_flashlight`, `ic_dot_lock`, `ic_dot_work`) drawn for this project.

## DECISIONS.md edits made in place (entries of my area)
* "Extra built-in action" entry: no longer says lock/flashlight are not offered.
* "Picker has a search field ..." entry: "Hide the button" menu row now points to the round 5 section.
* "Gesture exclusion" entry: sharing with the strip holds only on the same edge.

## DECISIONS (new)   [paste as "Round 5 (r5-dot)"]
1. **Quick tap after a start (QA r5 16).** Gesture timing decisions use the MotionEvent's `eventTime`, never the time the main thread
   processed the event; timers that fire late are corrected at release (see notes). Thresholds unchanged (150/300/1300 ms).
2. **Far distance (A05.8):** 5 touch slops (100 px at the QA device's 20 px slop, about 40 dp), never smaller than the 3-slop commit distance
   (`DotTiming.FAR_SLOPS >= COMMIT_SLOPS`, unit-tested). Beyond it, release runs the swipe of the dominant axis of the total displacement or,
   if unassigned, nothing (no menu). Preview beyond far: that swipe's icon, or the normal icon when unassigned; back within far: long-press icon.
3. **Hold-for-menu beyond the far distance:** the menu does not open if the finger is beyond the far distance at the 1300 ms threshold
   (and the touch stays a slide); within it, the menu opens as before. Reason: sliding away is the cancel gesture, so it must never end in a menu.
4. **Plain long press (A05.7):** tick, shake and bright halo at the platform long-press timeout, then the menu.
5. **Button side (A05.2):** `dotLeft = dotWithStrip && stripLeft`. Favourites keep a side column clear of the button on the button's edge
   (68 dp = 12 dp margin + 56 dp touch) and of the strip on the strip's edge (40 dp), both over the full height. Strip band shortening and the
   shared exclusion allowance apply only when both are on the same edge.
6. **App list (A05.3):** same corner and fade as Home. Same edge: list side column widened like favourites. Opposite edge: the list keeps its width
   and gets bottom padding of button column + 4 dp (list not clipped to the padding) so the last row can be scrolled clear of the button.
   Menu/picker return reopens the menu in the view it was opened from (Home or app list) only if that view is showing.
   Built-in actions run from the current view: open app list while in the list scrolls it to the top; open search closes the list and opens search;
   settings, camera, shade, quick settings, lock, flashlight, work toggle behave as on Home.
7. **Menu layout (QA r5 visual):** extra rows after the gesture rows in the order change icon, open settings, hide the button; the band of the
   button (margin + touch + 8 dp above the inset) is free of rows. Hide closes the menu and shows a message (6 s with an action, 3.5 s without).
8. **Icon chooser (A05.4):** "Follow the tap action" (default) plus 10 symbols: dot, ring, plus, star, heart, bolt, diamond, moon, sun, drop
   (vector drawables, white strokes/fills tinted by the button's icon colour). Stored in `dot.db` table `meta` (key `icon`), survives restarts and updates
   (db v1 to v2). After choosing or Back the menu returns after 250 ms like after the picker. Label stays the tap action's.
9. **Flashlight (A05.5):** camera with a flash unit (back facing preferred); `CameraManager.TorchCallback` on the main handler, started when the
   action is assigned or Home sees it assigned; a gesture sets the opposite of the reported state; unavailable torch: message "The flashlight isn't
   available right now". Not listed without a flash unit.
10. **Lock (A05.5):** route = accessibility service (`LockService`, Android 9+), declared with no window content, no event types, no gestures.
    Explanation dialog at assignment (assignment is kept if the user says "Not now"); at gesture time with access off: message with "Open settings"
    (Accessibility settings). Device-admin route rejected: it forces PIN rather than biometrics at the next unlock.
11. **Freeing memory: not provided (A05.5).** On Android 14+ an app can only end its own background processes; before that only cached processes could be
    ended, which the system reclaims anyway and apps restart at once (battery, slower next launch). Nothing could do what the name promises, so no action.
12. **Work profile action (A05.6):** `UserManager.requestQuietModeEnabled`; works for the default home app without extra permission from Android 10
    (API 29); not offered below. Listed only with a managed profile (user type "managed" where the platform reports it, API 35+, otherwise any other
    profile). With several managed profiles: if any is running the action pauses all running ones, if all are paused it resumes all. Messages:
    "There is no work profile on this device" (none), "The work profile can't be changed right now" (platform refused). Resume needing the work
    credential: the platform's own unlock screen, no dialog or error from the launcher. Not recorded as usage. Symbol does not show the paused state.
