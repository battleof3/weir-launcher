# Worker r3-notif (round 3, spec 05 / 06). Branch work/r3-notif

Screenshots: docs/screenshots/r3-notif-*.png. All checks on emulator-5556, 3-button navigation (120 px bar) where relevant.

## DECISIONS entries (for the lead to fold into DECISIONS.md)

- **Listener health timing (06 §1 item 7, QA finding A).** `NotificationStore.checkHealth` runs every time Home resumes while the feature
  is on and access is granted. If the listener is not connected, it waits `WAIT_BIND_MS` = 4 s, then asks the platform to reconnect
  (`NotificationListenerService.requestRebind`), waits `WAIT_REBIND_MS` = 6 s more, and if still not connected sets `broken`
  (about 10 s after Home came to the front; this is the "not reaching the launcher" row QA saw). One rebind attempt per Home
  resume, no endless loop. `onConnected` cancels the wait and clears `broken`; `onDisconnected` clears all previews at once. The
  settings screen reads `broken` when it is drawn and shows the row "Notifications are not reaching the launcher. Tap to open
  notification access."
- **Last-messages list IS built (QA finding B).** The panel shows a conversation entry as the sender's name plus its last messages (the last
  three are shown, each with sender). This is the optional extra of 06 §7 "What it lists" item 3 and was kept because it works and was accepted by QA.
  STATUS must say "built", not "left out". Picture thumbnails are not built (answer 9: not needed now).
- **Health row tap (QA finding C).** `NotificationAccess.openAccessScreen` falls back to the general notification-access list when the
  detail screen cannot be started (ActivityNotFoundException, SecurityException, any other start failure) and also when the detail screen
  ends within `DETAIL_MIN_LIFETIME_MS` = 2.5 s of being opened (the system closes it at once when the listener component is unusable;
  detected through the result callback of `SettingsActivity`). Cost: a user who backs out of the detail screen in under 2.5 s also gets the
  list; acceptable. Verified with the component disabled (`pm disable`): list opens. With a healthy listener the detail screen stays.
- **Keyguard (06 §10.2).** Previews are hidden only while `KeyguardManager.isKeyguardLocked`. Home re-evaluates it in `onResume`, on
  window focus gain, on `ACTION_USER_PRESENT`/`SCREEN_OFF` (already) and by polling every 150 ms while the keyguard is still reported and
  the feature is on (the unlock animation can end without any broadcast reaching a stopped activity). `addKeyguardLockedStateListener`
  was tried and rejected: it needs a signature permission (SecurityException).
- **Return to Home (06 §9.6).** Preview height changes animate only after Home has been resumed for 400 ms (`previewAnimOk`); while stopped
  or just resumed, text and row height change in the same frame. Padding animation of the favourites follows the same flag.
- **Dot menu row description (05 §6, §11).** "<gesture>, <assignment>"; "Not set" only when unassigned. The default text is now set
  before the resolver is asked (the resolver can answer synchronously from cache and its answer was overwritten: that was the regression).
- **Picker (05 §11).** The shortcuts control says "Hide shortcuts" when open, "Show shortcuts" when closed, has a state description
  ("Shortcuts shown"/"Shortcuts hidden") and exposes ACTION_EXPAND / ACTION_COLLAPSE.

## What changed (files)

1. Keyguard: HomeActivity (applyPreviews poll, onWindowFocusChanged, onResume), no other file.
4. NotificationAccess.kt, SettingsActivity.kt (result launcher for the detail screen).
5. NotificationPanel.show: used `resources.displayMetrics.heightPixels` (excludes the navigation bar) as parent height when the panel had never
   been laid out (first open after start), which put the card 120 px too low with 3-button navigation; now uses the parent's real height.
6. SettingsActivity: every row uses a plain grey `RippleDrawable` (no `list_selector_background`, no focus highlight).
7. Adapters.kt (`animatePreviews` callback), HomeActivity (`previewAnimOk`).
8. DotMenuPanel.kt (+ DotRowDescriptionTest). 9. DotPicker.kt, strings.xml.

## Verification

- 1: PIN set, sleep, wake, unlock: lock screen without launcher, then Home with previews at once (r3-notif-keyguard-locked-pin-unlocked-sequence.png).
- 5: force-stop, Home, expand control of the last favourite: first panel above its row (r3-notif-3button-first-panel-home-above-row.png), same in the app list (…-list-above-row.png).
- 6: long press frame of the toggle row: grey highlight (r3-notif-settings-toggle-grey-press.png).
- 7: 12 consecutive screencaps after Home press: first Home frame already full height with preview (r3-notif-return-to-home-first-frames.png).
- 8: uiautomator dump content-desc: seven assigned ("Swipe up, Open Calendar", ...) and seven unassigned ("Tap, Not set", ...); r3-notif-dot-menu-assigned.png.
- 9: dump shows "Hide shortcuts" on the open row, "Show shortcuts" on the others (r3-notif-dot-picker-hide-shortcuts-expanded.png).
- 4: r3-notif-health-row-fallback-access-list.png (system access list in front after tapping the health row, component disabled).

## Not verified / caveats

- After a `pm disable` / `pm enable` cycle of the listener component the emulator's system stopped delivering user-0 notifications to the
  listener (active list held only system ones) until the launcher was uninstalled and installed again. Platform behaviour in that artificial
  state; unrelated to the launcher's code. Note for QA: do not reuse an emulator after the disable test without reinstalling.
- The keyguard bug was not reproduced before the fix (no baseline run); the fix was verified after.
- Work-profile PIN case not run.
