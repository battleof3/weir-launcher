# Worker r3-search (round 3, spec 07)

Screenshots: docs/screenshots/r3-search-*.png. Audit log: docs/worker-notes/r3-search-intent-audit.txt.

## Changes
1. Criterion 23 (Sound / Notification category). Generator (tools/settings-index/generate.py) no longer uses entry points that
   need extras a launcher cannot supply: CHANNEL_NOTIFICATION_SETTINGS (ChannelPanelActivity), APP_NOTIFICATION_SETTINGS,
   APP_NOTIFICATION_BUBBLE_SETTINGS, NOTIFICATION_LISTENER_DETAIL_SETTINGS, ZEN_MODE_SCHEDULE_RULE_SETTINGS,
   ZEN_MODE_EVENT_RULE_SETTINGS (rule id). Their 25 items are dropped (739 -> 714 items, 76 -> 70 screens); the index was
   regenerated from the AOSP tag android-14.0.0_r75 (only those items removed, verified by diff). "sound" now lists
   Sound & vibration, Media sounds, Touch sounds, ... (r3-search-sound-no-channel-rows.png).
   Audit: all 76 screens of the old index were fired on the emulator with `am start` (action + CATEGORY_DEFAULT, flags
   NEW_TASK|CLEAR_TASK, or the explicit component where there is no action) and the top resumed activity read back:
   70 open a screen (Security/Privacy/Controls land in Safety Center, Fingerprint in "choose screen lock" when no lock is set,
   both are screens); the 6 that do not were the dropped extras-needing ones. Of the 70 remaining, 3 do not resolve on this
   image (Satellite, Night Light, Color contrast: hidden by the existing canOpen check), Developer options is gated by the
   developer flag, Contactless payments by the NFC feature gate. Known emulator quirk: "Face Unlock" starts and closes
   at once (the image reports the face feature but has no face hardware); it is not gated.
2. Auto-rotate (Display). On this image the Display screen shows the per-device-state link whose key is
   `device_state_auto_rotate`; the switch key `auto_rotate` is not on screen (read from the AOSP source: the two preferences
   are mutually exclusive via DeviceStateAutoRotationHelper). SettingsSearch.highlightKey maps `auto_rotate` to
   `device_state_auto_rotate` when the framework array config_perDeviceStateRotationLockDefaults is non-empty (same test the
   Settings app uses). Verified: the page scrolls to the end and the row is highlighted (r3-search-autorotate-highlight.png).
   Tried first without effect: keys auto_rotate_entry, smart_auto_rotate, auto_rotate_settings, accelerometer_rotation,
   auto_rotate_switch (adb extras only carry the plain-string form).
3. Contact pictures are 30 dp like every other row icon (were 40 dp), start padding 28 dp, title margin 12 dp: icon centre 43 dp,
   title at 70 dp (ContactRow in ui/SearchAdapter.kt). Same ContactRow is used in the expanded list and for the work badge
   (getUserBadgedIcon keeps the bitmap size). Screenshot r3-search-contact-icon-size.png.
4. Return to search after launcher settings. The normal path (state kept in the live Activity) already worked. The missing case is
   the Activity being destroyed while launcher settings are on top (process killed in the background, e.g. right after boot):
   Back then recreated Home with nothing saved and showed plain Home. HomeActivity now saves the open query in
   onSaveInstanceState (only when search is open and nothing was launched) and restores it through the existing
   pendingRestore path. Reproduced and verified with "Don't keep activities" (settings put global always_finish_activities 1):
   search with the query comes back (r3-search-restore-after-activity-destroy.png). `am kill` did not kill the process here.
5. Criterion 17: no cheap check; the highlight key (adaptive_brightness) is from the same generator path as the working ones.
6. Other finding 2: matches the spec, no change.
7. Row changes do not use row order; no layout code touched.

## Shared files touched
HomeActivity.kt: STATE_SEARCH const, savedInstanceState read at the start of onCreate, onSaveInstanceState override (about 10 lines).
