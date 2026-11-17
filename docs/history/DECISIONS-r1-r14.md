# Decisions

Dated entries for choices where the spec left room. Criterion numbers refer to the task 001 acceptance list.

## 2026-11-15

1. **UI toolkit: Android Views with custom-drawn views** (no Compose, no Material library). The letter strip,
   rows and bulge are drawn on a canvas for per-frame control and cheap long lists. Rows are fixed height (48 dp;
   60 dp for search results) so the strip can centre sections exactly.
2. **Persistence:** SQLite (favourites, launch history, search history) written by one IO thread right after each
   change; settings in SharedPreferences. Home waits (blank, wallpaper only) until settings and favourites are
   read, so a hidden strip is never flashed.
3. **Single Home activity** (`singleInstance`, portrait only, handles its own configuration changes, so rotation,
   dark mode, locale and font changes never recreate it). Settings is a separate activity in its own task, started with the HOME category so that task has Home's activity type (round 12, item 4). The reorder
   screen is an overlay inside Home so that the Home button and Back leave it correctly. There is no launcher-icon
   entry, so the launcher does not list itself.
4. **Section markers** are a letter shown beside the first row of each section (not separate header rows). The first
   row's centre is therefore exactly what is centred when scrubbing.
5. **Extra section:** first row is the settings entry (sliders icon, "Launcher settings") marked with "…", then up to
   10 newly installed apps (first install in the last 3 days, newest first, from the system's first-install time).
6. **Strip glyphs:** favourites marker ★, more marker …. Magnification as suggested by the spec (7 letters, cosine
   fall-off to 3.5 slots, 2.25x, offset two letter widths, 100 ms in / 225 ms out); a separate round bubble with the large
   letter is also drawn beside the finger. Hysteresis 15 % of a slot; haptic tick (`CLOCK_TICK`) at most every 30 ms.
   Touch area 72 dp wide from the edge, band = lower three quarters of the usable height. The lower 200 dp of the band
   is declared as a gesture-exclusion region (API 29+).
7. **List following:** target within one screen height → smooth decelerating scroll of 90–140 ms; further → direct jump
   (`scrollToPositionWithOffset`). Opening from Home jumps, so the list appears positioned. List/Home change is a 150 ms fade.
8. **Never reorders on screen:** the usage snapshot used for most-used ordering is taken when the list is opened; package
   changes while open are applied with row insert/remove animations (120 ms) and keep that snapshot.
9. **Pull-down at the top of the app list returns to Home** (criterion 29 design choice): drag of more than 1/8 of the screen
   height starting at the top.
10. **Strip highlight while scrolling by hand** (criterion 28): the strip item of the section under the list centre is drawn
    bold in the accent colour; the more marker once the end of the list with the extra section is visible.
11. **Options sheet:** a bottom dialog. Uninstall for system apps is **shown disabled with an explanation** (criterion 13).
    Uninstall uses `ACTION_DELETE` with `EXTRA_USER` for work apps (permission `REQUEST_DELETE_PACKAGES`). App info uses
    the launcher-apps service.
12. **Favourites placement:** *(superseded: first by task 004 B4 in round 4, now by answer 007 §1 in round 14, see "Round 14"; the 40 % rule is gone)* the top of the list is at 40 % of the usable height; it grows upward when more room is needed,
    then scrolls. Empty state: a hint at that position; tapping it opens the app list (criterion 2/35).
13. **Soft limit hint:** a toast whenever an add moves the count from 9 (or fewer) to above 9 (criterion 38).
14. **Not pre-filling favourites** on first run (optional in spec 03 §2).
15. **Swipe down setting.** Search: swipe down more than 1/8 of the screen height, or fling down faster than the platform
    minimum fling velocity (after 2× touch slop), starting anywhere except the strip's touch area. On the favourites
    list it counts only when the list is already at its top. **Notification shade mechanism:** reflection on the platform
    status-bar service (`expandNotificationsPanel`, permission `EXPAND_STATUS_BAR`); if that call fails a toast is shown.
    **Alternative search entry in shade mode (criterion 48): swipe up on Home** (counts only when the favourites list
    can't scroll further down). Hardware search key, `onSearchRequested` and hardware-keyboard typing on Home also open
    search.
16. **Search layout (revised in round 4, answer 004 item 1):** the field stays at the bottom just above the keyboard
    (or the navigation bar), the result list above it reads top to bottom in spec order: apps (best match first, at the
    top, where Enter's target is never covered by the keyboard), contacts, device settings, messages, web last. With no app
    match: the "no apps match" message only if no other section but web has rows, then the app-store row, then the other
    sections, then web. Short lists therefore sit at the top with free space above the field; long lists scroll and the
    keyboard hides on scroll (criterion 59). The upward stacking of round 3 (reversed layout, `SearchStack`) is removed. The
    optional "swipe down on results to close" is still not implemented. The optional extra app-store row at the end of a
    non-empty list is not shown.
17. **Typo tier details:** see QUESTIONS 2. Matching of non-Latin scripts runs on the transliteration and, for queries
    containing non-ASCII characters, also on the lower-cased original characters (CJK: 1 edit from 4 characters).
18. **Ranking inside a tier:** usage (28-day count) descending, then (typo tier only) fewer edits, then alphabetical, as
    listed in spec 04 §4. Results are capped at 50.
19. **Normalisation implementation:** ICU `Any-Latin` (API 29+), lower-case with `Locale.ROOT`, then NFD accent stripping plus
    a small table (ß→ss, ø→o, æ→ae, œ→oe, đ/ð→d, ł→l, þ→th, ı→i). Word starts are computed per word / camel-case piece
    before joining. Accent folding is applied even when transliteration is unavailable (so "Éclair" is still under E).
20. **Usage:** launches from favourites, the list and search are recorded with the 60 s rule; the search history
    (suggestions) is a separate table, recorded for every search launch. Old rows are pruned after 30 days.
21. **Package changes:** every callback or profile broadcast triggers a debounced (120 ms) full re-read of all profiles; a
    profile that fails to read keeps its previous entries. A package removal is confirmed after 2.5 s (the app still has
    no launcher activity) before its favourite slot is dropped, so updates that report a removal keep their position.
22. **Locked profile** is treated like an unavailable one (entries hidden, favourites remembered). A paused work profile's
    entries are drawn dimmed.
23. **Dark mode / colours:** the launcher draws white text with a shadow over the wallpaper and over a 60 % black scrim in the
    app list; the sheet, settings and reorder screens use a fixed dark style in both light and dark system modes
    (themes are out of scope this round).
24. **Home prompt:** shown once, only if the launcher doesn't hold the home role; uses `RoleManager` (API 29+) or
    `ACTION_HOME_SETTINGS`.
25. **Coming back from an app:** the launcher resets to plain Home when it stops after launching something, and on a Home press.


## Round 2 (feedback 001, answers 1–5)

- **Package visibility (blocker).** When the launcher is not the default home, the platform hides most other
  packages from it, so LauncherApps returned only a handful of apps. Fix: a `<queries>` entry for
  `MAIN`/`LAUNCHER` activities in the manifest. `QUERY_ALL_PACKAGES` is deliberately *not* used (lint flags it,
  and it was not needed: checked on the emulator with 50 sample apps, and with a managed profile).
- **Transliteration (answer 1).** Platform ICU Any-Latin, then accent folding; Cyrillic `Я` therefore files under
  `A`, not `Y`. Android 8–9 has no ICU Transliterator: non-Latin labels go under `#` and match on their own
  characters.
- **Uninstalled favourites (answer 4).** At every reload a favourite whose package is definitely not installed in
  an unlocked, non-quiet profile (`getApplicationInfo` throws NameNotFound) is dropped at once. The 14-day memory
  only applies to present-but-unavailable apps.
- **Opening search without swipe-down (answer 5).** Swipe up on Home, only counted when the favourites list cannot
  scroll further down, so it never fights scrolling of a long favourites list.
- **Strip band.** Top at 25% of the height, bottom 24 dp above the navigation bar inset. Rest letters 13 dp, 85%
  white. Bulge: selected letter 2.5x, pushed 2.4 letter-widths from the edge, reach 3.5 slots.
- **List rows.** 44 dp rows, 30 dp icons, 16 sp labels, 34 dp section-letter column, 16 dp start padding; the
  right side keeps 56 dp for the strip.
- **First run.** Touches are swallowed for 400 ms after the "use as home" dialog closes, so the dismiss tap cannot
  reach the strip or the list.


## Task 002 (specs 05, 06, 07; full lists in docs/worker-notes/)

### Spec 05, dot button
- Button 52 dp drawn / 56 dp touch, 12 dp from edge and insets; dark disc (#EB262B33) with 1 dp light ring; symbols white
  in both themes; icon 28 dp (mono) / 36 dp (colour).
- Halo: soft 2x/80%/520 ms, bright 3x/85%/680 ms. Shake: 3 swings 12/9/4.5% of the diameter, 380 ms. Fade 150 ms, icon
  cross-fade 140 ms, flash 450 ms, hold after release 350 ms. Timing thresholds as in the spec (no change).
- Extra built-in action: quick settings (status-bar service by reflection, like the shade). Not offered: recents,
  assistant. Flashlight, lock screen and work-profile pause are offered since round 5 (task 003, see "Round 5 (r5-dot)").
- Picker has a search field, apps expand to show shortcuts, "Remove assignment" on top; the menu's extra rows are listed under "Round 5 (r5-dot)".
- Gesture exclusion: the button's whole touch area; the strip's rectangle gives way by a button height and the sum stays
  within 200 dp. Strip band shortened above the button; favourites side column widened when the dot is shown. Since round 5
  this holds only while button and strip are on the same edge (see "Round 5 (r5-dot)").
- Unassigned tap opens the picker for tap, then returns to plain Home; from the menu it returns to the menu. Assignments in
  their own SQLite table with the 14-day clean-up used for favourites. Resolver does not cache placeholders.
- Design values changed by 05 §13: strip reserve 40 dp (QA fix) with the dot's wider column when shown.

### Spec 06, notifications
- Never shown: system-hidden (suppressed effects, suspended app), auto-summary, media, empty summaries; since task 003
  also ongoing notifications and foreground-service notifications (B06.3), and call and progress notifications unless the
  setting "show call and progress" is on (B06.6; with it on they are ordinary, even when ongoing). Background (panel only,
  never the preview): navigation, importance <= MIN, channels/apps with badges off.
- Order: conversation first, then importance, then newer first, then stable key. Groups stay adjacent and sit where their
  best child sits. Preview: best by that order; after the panel was opened, notifications posted afterwards beat ones
  already seen (memory only). A group's text follows the group-preview setting (task 003 B06.4, see Round 5 r5-notif).
- Dismiss: dismissing the last child of an app-defined group also cancels the summary; auto-summary never cancelled.
  Swipe commits past one third of the width or on a fling; a slide over a plain row is not a tap.
- While the keyguard is locked rows keep their height but show no notification content (Round 5). Do Not Disturb filter respected. Debug-only `:notifier` app for 06 §13.
- Store coalesces changes: a quiet period of 250 ms after the last change, at most 700 ms after the first (Round 5), so a burst of 20 gives one redraw.

### Spec 07, search sources
- 07 §3.2: settings index generated by `tools/settings-index/generate.py` from AOSP Settings tag android-14.0.0_r75 (strings from
  frameworks/base, same tag); 76 screens, 739 items in `app/src/main/assets/settings_index/settings_index.json`. Sub-screens: BFS up
  the link graph at most 3 levels. Licence (Apache-2.0 LICENSE + NOTICE) sits next to the data and ships inside the APK.
- 07 §3.6: entries matching only via their summary are shown.
- 07 §4.1: SMS search is a build switch (`-PnoSms` removes READ_SMS and hides the setting).
- Slower sources debounce 150 ms; settings search is immediate. With matching apps no optional app-store row at the end.
- Permission "refused permanently" (replaced in round 5): see the round 5 search decisions: asked flag plus no rationale means refused permanently, the next tap goes to app details (contacts, messages) or the dialer (call) without asking.
- Notification hint: one-time, on Home, never returns once dismissed or acted on (06 §1 item 7 choice).

## 2026-11-16 Round 2 – task 001 and cross-cutting

1. Status-bar icons over a light wallpaper: the platform colour hints (and the overall colours) describe the whole picture, and
   reading the pixels needs READ_EXTERNAL_STORAGE (denied), so the top strip cannot be measured. On the QA wallpaper the colours are
   dark overall while the top is near white. Decision: icons are dark when the hint says dark text or the weighted luminance of the
   wallpaper colours is >= 0.5 (`WallpaperTone`); otherwise white icons sit on a soft top scrim (black 45% to transparent over the
   status-bar height + 24 dp, Home only). Over a dark top the scrim is invisible; over a light top it makes the icons legible.
2. Grey veil: not reproduced (stress run: list open/close and Home pressed during fades, settings launched during a fade; dark
   area stayed RGB 15,15,25). Defence: `settle()` cancels the list, Home and search fades and sets alpha/visibility from the current
   mode on onStop, onResume, onNewIntent and window focus.
3. Cold start: favourites, strip and dot button are revealed together with one 150 ms fade once the favourites (with their real
   icons, see Round 4 r4-core) and the strip letters (cached from the last run) are ready; after a 600 ms grace time whatever is
   ready is shown.
4. Han characters: platform ICU only offers the Chinese reading (Han-Latin); no general Japanese solution without a large
   dictionary. Behaviour kept ("東京" files under D). Question 11 added to QUESTIONS.md.
5. Hint with unavailable favourites: the hint shows whenever no favourite is on Home (none saved, or all saved ones temporarily
   unavailable). It is only text; stored favourites are untouched and return in place. While the entry list is still loading the
   hint stays hidden, so it cannot flash on cold start.
6. Display size / font size change: HomeActivity still handles the configuration itself but calls `recreate()` when density or font
   scale changes, restoring the open list (section) or search (query). Reorder screen and menus close. The dot button is rebuilt
   with the Activity (r2-dot may add its own handling inside dot/).
## 2026-11-16 Round 2 – search sources

1. NFC gate: `FeatureGate.requiredFeature` marks every settings entry that is NFC related (action, title, keywords or key contain "nfc": the curated page, the NFC screen items, contactless payments, "Launch via NFC", developer NFC logs) as needing `android.hardware.nfc`; `SettingsSearch.canOpen` drops them when `hasSystemFeature` is false. Other hardware pages (Bluetooth, Wi-Fi, telephony) are not gated: 07 §3.4 only names NFC and they resolve on the emulator; a resolve check remains the general rule.
2. Settings screens now open with `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK`, so an already open screen is replaced and gets the new highlight extras. Side effect: Back from that screen returns to Home.
3. "Auto-rotate screen" highlight: we send key `auto_rotate` on the Display screen, the same two extras as for working entries ("Screen timeout" is highlighted by the same code). This Settings build does not scroll to / highlight that item; nothing more is under our control, left as is.
4. All search rows share one icon column (centre 43 dp) and one title start (70 dp): contact photo and message icon were re-padded to match the app row layout.
5. The app-store row is a standard row (new original vector `ic_store`, title in the common column, no subtitle). It stays hidden when nothing handles `market://search` (answer 8); `<queries>` unchanged.
6. The search panel's menu button opens launcher settings with `EXTRA_SHOW_SEARCH_GROUP`; the settings screen scrolls so the Search group header is at the top (clamped to the end of the scroll range, so the group sits at the bottom).
7. "Show N more" uses the chevron-down drawable (`ic_dot_chevron`), not the three-dot icon (kept only for the panel's menu button).
8. 3-button navigation: the bottom inset already feeds the search panel padding (`bars` max IME); the emulator does not draw a bar even with the overlay enabled (headless), so this is verified by code reading only.
## 2026-11-16 Round 2 – dot button
1. Early long press: the action starts 120 ms after the release (DotTiming.EARLY_RUN_DELAY_MS) so the icon flash is visible; tick and soft halo still play at release.
2. Swipe commit by speed uses the average speed over the final 100 ms of samples (ReleaseSpeed, incl. historical points), or the VelocityTracker value if higher; either above the platform minimum fling velocity commits.
3. Halo view now sits below the options menu and picker; it fades out within 80 ms when an assigned action starts. Answer 6: the menu panel stays on top of the button/halo; the panel opening is the feedback.
4. Spoken labels: menu rows are "Gesture, Action" (also for assigned rows); work-profile copies add ", work profile" (string dot_work_label) in picker rows, menu rows and custom actions.
5. Display size: DotButton sizes are read live; DotController.onConfigurationChanged() re-applies sizes and margins (called from HomeActivity.onConfigurationChanged).
## Round 2 – notifications (2026-11-16)
1. Expand control (06 §6.5): 52 dp wide, full row height (at least 52 dp), in its own column. Both lists reserve the
   letter strip's touch area (72 dp + 4 dp from the screen edge) at the row's end: `AppRowView.endInset` =
   max(0, 76 dp - the list's right padding). The control sits fully left of the strip, in the app list and on Home
   (Home's favourites were also overlapped by the strip's touch area, which made the usable width about 43 dp). No inset when the
   strip is on the left. Preview text and the time label shrink to make room.
2. Do Not Disturb (06 §3.1/§3.4): the interruption filter (`matchesInterruptionFilter`) is no longer used. A notification
   is hidden only when the ranking carries the suppressed effect "notification list" (the display option that hides it from the shade),
   or when its app is suspended. A merely silenced notification stays in the shade and stays eligible.
3. App-defined groups (06 §5.3): superseded by task 003 B06.4 (group-preview setting: summary by default, newest or oldest child);
   an automatic group still shows a real child (new ones first, then the usual order). Without children the summary is an ordinary row.
4. Settings switch (06 §1.3): the notification switch is reverted at once when the explanation dialog opens; it turns on
   only after access exists (`switchRowChecked`).
5. "Turn on" on the Home hint (answer 10): access is checked at the tap. If granted, the feature is switched on, no dialog or settings
   screen is shown, and the hint is marked as done. Otherwise the hint opens settings with the explanation as before.
   The settings toggle checks access at the tap too.
6. Panel background: solid 0xFF262B32 with elevation (was 95 % alpha). The scrim behind stays translucent.
7. Optional panel extras: the last-messages list is built and sits behind a launcher setting, off by default (answer 004 item 3, see Round 4 r4-notif); picture thumbnails are not built.
8. Three-button navigation: insets are taken from `systemBars()`, so the favourites, panel (`insetBottom`), dot button and hint
   already respect a bottom navigation bar. Could not be run on the emulator (see worker notes).

## 2026-11-16 Round 2 – lead (merge)

1. **Grey veil on Home (QA r2 part 1, "seen once")** was reproduced on the merged build: type a character in search, then
   press Home. Cause: after key events the focus moved to the full-screen favourites `RecyclerView`, and the platform's default
   focus highlight (about 12 % white) was drawn over the whole screen. Fix: `defaultFocusHighlightEnabled = false` on every
   `RecyclerView`. The `settle()` work of r2-fixes stays (harmless) but was not the cause. Verified twice on the emulator
   (dark area stays 15,15,25).
2. After `recreate()` on a density change (r2-fixes) the dot button is rebuilt too, so r2-dot's own density hook only runs for
   other configuration changes.

# QA round 3

* **Han characters (question 11, answer 003).** The platform transliterator's reading (pinyin) is used for Han characters whatever the
  device language. No Japanese dictionary and no hand-made table. "東京 Metro" therefore files under D.
* **Signing.** One committed throwaway debug keystore (`keystore/debug.keystore`) signs every build type of `:app`, `:samples`
  and `:notifier`, so each new APK installs over the previous one.

## Round 3 (r3-core)
1. Work-profile install times (spec 01 §3/§6): CORRECTED in round 6, see "Round 6 (core)" (FirstSeenStore and "forgotten when missing from a live read" no longer exist).
2. Paused work profile (spec 01 §5/§7): a tap on a dimmed row launches through `LauncherApps.startMainActivity` like any row;
   the platform shows its own "Unpause work apps?" dialog. The launcher no longer calls `requestQuietModeEnabled` anywhere
   (`AppRepository.requestUnpause` deleted). Dimmed launches are not recorded in usage.
3. (Removed in round 4: search results no longer stack upward; see item 16.)
4. Hint when favourites are saved but all unavailable: "Your favourites are unavailable right now. They come back as soon as
   their apps do." (string `favourites_unavailable_hint`); "No favourites yet" text only when none are saved.
5. Legibility over a light wallpaper: favourite and list labels get one extra wide soft halo pass (10 dp radius, 80 % black)
   under the existing two dense shadow passes. Nothing else changed.
6. Perf markers (`Perf.once`, logcat tag LauncherPerf) stay in the code; they are cheap.


## Round 3 (r3-notif)

- **Listener health timing (06 §1 item 7, QA finding A).** `NotificationStore.checkHealth` runs every time Home resumes while the feature
  is on and access is granted. If the listener is not connected, it waits `WAIT_BIND_MS` = 4 s, then asks the platform to reconnect
  (`NotificationListenerService.requestRebind`), waits `WAIT_REBIND_MS` = 6 s more, and if still not connected sets `broken`
  (about 10 s after Home came to the front; this is the "not reaching the launcher" row QA saw). One rebind attempt per Home
  resume, no endless loop. `onConnected` cancels the wait and clears `broken`; `onDisconnected` clears all previews at once. The
  settings screen reads `broken` when it is drawn and shows the row "Notifications are not reaching the launcher. Tap to open
  notification access."
- **Last-messages list (answer 004 item 3, replaces answer 002 item 9 for this list).** Built, as an optional setting "Show last messages of
  conversations in the panel" (SettingsActivity, notifications group), default OFF. Off: a conversation is listed like any other notification
  (title and text row, 06 §7 item 3). On: the entry shows the last three messages, each with its sender. Entry order is the same in both modes
  (06 §5). Read when the panel binds an entry (the panel is built at open), so a change applies without restart. Picture thumbnails are not built.
- **Health row tap and settings toggle flow (QA r4 FAIL 3).** The "detail screen ended within 2.5 s, so open the list" rule (`DETAIL_MIN_LIFETIME_MS`)
  is removed: it also fired when the user declined by pressing Back quickly. `NotificationAccess.openAccessScreen` now decides beforehand:
  if the listener component is disabled or not resolvable (`getComponentEnabledSetting`, `queryIntentServices`) it opens the general
  notification-access list, otherwise the detail screen; the list is also used if starting the detail screen fails. Nothing observes what the user does on the
  detail screen: a Back, quick or slow, returns to launcher settings with the toggle off and nothing else happens. Both the toggle flow and the health row use this check.
- **Keyguard (06 §10.2).** Previews are not drawn or spoken (rows keep their height since Round 5) only while `KeyguardManager.isKeyguardLocked`. Home re-evaluates it in `onResume`, on
  window focus gain, on `ACTION_USER_PRESENT`/`SCREEN_OFF` (already) and by polling every 150 ms while the keyguard is still reported and
  the feature is on (the unlock animation can end without any broadcast reaching a stopped activity). `addKeyguardLockedStateListener`
  was tried and rejected: it needs a signature permission (SecurityException).
- **Return to Home (06 §9.6).** Preview height changes animate only after Home has been resumed for 400 ms (`previewAnimOk`) or after the cold-start
  reveal (Round 5); a change right after returning from the background applies in the same frame. Padding animation of the favourites follows the same flag.
- **Dot menu row description (05 §6, §11).** "<gesture>, <assignment>"; "Not set" only when unassigned. The default text is now set
  before the resolver is asked (the resolver can answer synchronously from cache and its answer was overwritten: that was the regression).
- **Picker (05 §11).** The shortcuts control says "Hide shortcuts" when open, "Show shortcuts" when closed, has a state description
  ("Shortcuts shown"/"Shortcuts hidden") and exposes ACTION_EXPAND / ACTION_COLLAPSE.


## Round 3 (r3-search)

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



## Round 4 (r4-core)
1. Favourite icons are persisted (`files/fav-icons/*.png`, the bitmaps the rows draw) and read into the icon cache at process start on
   the IO thread. Home is revealed only when every visible favourite has its icon in the cache (or after the 600 ms grace time), so
   there are no grey placeholders. `IconLoader.keepOnDisk` keeps exactly the current favourites on disk and, once per process,
   reloads each icon from the platform and replaces a persisted one that differs (an app updated while the launcher was dead).
2. The dot button is shown only after Home is revealed (`refreshDot` checks `revealed`), so it fades in with strip and favourites.
   The favourites list has no item animator until the reveal has finished (the first fill used to fade rows in a second time).
3. Opening the list from the strip no longer rebuilds and re-sorts the model when entries, order setting, (in most-used mode) usage
   and the "new" section's next expiry are unchanged. The rebuild cost 150 to 200 ms on the main thread at the first touch.
4. At touch-down the strip bulge starts at 30 % so it is visible in the first frame (the animator's first frame is 0).
5. Lift-off: ACTION_UP's own y decides the selected item (spec 02 §4) even when the last MOVE differs; sliding up to the favourites
   marker with one fast swipe therefore leaves the list.
6. More marker: after the centring scroll, `keepAtEnd()` scrolls any remaining distance (at 0, 50, 200, 450 ms, when idle), so the
   list ends at its true end whatever the layout did meanwhile (QA: 45 px short with 3-button navigation and a work profile).
7. Leaving the reorder screen puts the favourites list back at its top.

## Round 4 (r4-dot)

1. **Dot button before the app list has loaded.** The button face (icon, names, spoken label) of every assignment is saved
   in `cacheDir/dot-faces` when it is resolved and read back synchronously at the next start; it is re-resolved once per
   process (stale copies are replaced). Resolving and launching an assigned app go straight to `LauncherApps`
   (`AppRepository.resolveDirect`, and for a paused profile the entry remembered on disk) instead of the loaded list. The
   button is not shown until the stored assignments are read and, if tap is assigned, its face is known, so the
   not-set-up symbol never appears while an assignment exists. An assigned app that really is gone keeps the 14-day rule and
   the "Can't open that right now" message.
2. **Dot gesture on an app in a paused work profile (answer 004 item 2):** launches exactly like a tap on its list entry (the
   platform's "Unpause work apps?" dialog); the assignment is kept. Checked on the emulator, also right after a process
   start. The "does nothing, with a short message" rule of spec 05 section 10 applies to the other temporarily unavailable
   cases of 01 section 6 only.
3. **Screen readers and panels:** while a full-screen panel (app list, search, reorder, dot menu, dot picker, notification
   panel) is open, every root child below it in z-order gets NO_HIDE_DESCENDANTS (`HomeActivity.applyModalA11y`), restored
   on close. The options sheet is a dialog window and was left as is.
4. **Picker shortcuts control:** the list is updated with DiffUtil instead of notifyDataSetChanged so the row and control
   keep their view (and accessibility focus); the control's label and state change at once (before shortcuts load) and the
   new state is announced.

## Round 4 (r4-notif)

- **Cold-start crash ("Called attach on a child which is not detached", QA r4 FAIL 5).** Cause: a preview change was sent to the favourites
  list as `notifyItemChanged` while the item animator was still running the insert animation of the freshly added rows; the next layout pass
  then got a holder from scrap that was no longer attached. Reproduced on the previous build in 7 of 70 and 1 of 60 cold starts (slow starts right after install are worst);
  with the item animator removed it did not occur (0 of 50), with the fix 0 of 200 (r4-notif.md). Fix: rows that are on screen are updated in place
  (`AppRowView.setPreview`, no adapter notification; the rows below follow when the row's own height changes); `notifyItemChanged` is only the
  fallback for rows not on screen or while adapter updates are pending. `PreviewItemAnimator` turns change animations off and does not
  animate the moves of other rows for such a fallback change. The letter-strip inset change no longer uses `notifyDataSetChanged`.
- **No clipped or overlapping preview rows (QA r4 N1, N2, round 3 issue 3).** The platform's move animation of the rows below (120 ms) lagged behind the
  changed row (preview text over the next label). Preview changes now never go through it. A row grows smoothly (own 160 ms height animation, content
  drawn clipped to the growing row) when a preview arrives while Home is in front. Since Round 5 the cold-start snapshot is awaited before the reveal (see Round 5) and the keyguard keeps the rows' height,
  so these two cases no longer change height at all; a change right after returning from the background is applied in one frame at full height.

## Round 5 – QA round 5 fixes and task 003 (2026-11-16)

Task 003 amends specs 05, 06 and 07; where it differs from an earlier entry above, this section wins (favourites rows have no expand control; no clear-all in the panel; no engine setting or open-address row; contact search on by default; ongoing notifications never shown).

### Lead / groundwork
- Name: **Weir**, only in the `app_name` string resource and the README heading (answer 005); package name unchanged.
- Contact search default is now on. It uses a new preference key (`search_contacts_v2`) so an earlier stored value, which was only the old default, is not carried over.
- All new settings are in `Settings`/`SettingsStore` and read live (no restart). `Settings.webEngine` was removed with the engine list (C07.2).
- Hide notification text, last-messages and the other notification switches sit together in the Notifications group of the settings screen.

### Core (r5-core)
- A strip touch before the entries are loaded opens the list layer immediately (since round 6 over a loading skeleton, not an empty list) and scrolls to the touched section
  (matched by letter, not index; letter gone: list end) when the entries arrive; a quick tap leaves the list open there.
- Entry list is not cached on disk (stale data and live activity infos needed). Still true; since round 6 only labels and icons are cached (APK-stamp validated), see "Round 6 (core)".

### Dot button (r5-dot)
1. **Quick tap after a start (QA r5 16).** Gesture timing decisions use the MotionEvent's `eventTime`, never the time the main thread
   processed the event; timers that fire late are corrected at release (see notes). Thresholds unchanged (150/300/1300 ms).
2. *(Withdrawn by task 004 A3: far distance, preview beyond far, and no menu beyond far. See Round 7.)*
3. *(Withdrawn by task 004 A3.)*
4. **Plain long press (A05.7):** tick, shake and bright halo at the platform long-press timeout, then the menu.
5. **Button side (A05.2):** `dotLeft = dotWithStrip && stripLeft`. Favourites keep a side column clear of the button on the button's edge
   (68 dp = 12 dp margin + 56 dp touch) and of the strip on the strip's edge (40 dp), both over the full height. Strip band shortening and the
   shared exclusion allowance apply only when both are on the same edge.
6. **App list (A05.3):** same corner and fade as Home. Same edge: list side column widened like favourites. Opposite edge: the list keeps its width
   and gets bottom padding of button column + 4 dp (list not clipped to the padding) so the last row can be scrolled clear of the button. Round 13: sections are still centred in the whole area (`centreExtra`), so a section sits at the same height whichever edge the strip is on.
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

### Notifications (r5-notif)
- **Sideways swipes, directions (B06.1).** Directions are screen directions, not layout directions: swipe right (dx > 0) opens the panel, swipe left dismisses, also in right-to-left layouts (the launcher's own list is not mirrored). Commit rule unchanged: more than one third of the row width or a fling in that direction; otherwise it springs back. After a committed right swipe the row springs back and the panel opens. A non-dismissable preview resists a left swipe (25 % travel) and springs back, but a right swipe still opens the panel.
- **App-list rows.** Setting appListSwipes on: same as favourites (`RowPreview.split`). Setting appListPreview = indicator: the row shows only the accent dot next to the label, row height 52 dp (same as hide-text rows); chevron/swipes/custom actions unchanged; spoken description keeps the preview text (only hide-notification-text silences it).
- **Ongoing (B06.3).** Excluded = `ongoing` flag or `FLAG_FOREGROUND_SERVICE`; navigation-category notifications that are not ongoing stay "background" (panel only).
- **Call/progress (B06.6).** A notification is call/progress if category call, CallStyle or call-type extra, or progress extras (max > 0 or indeterminate). The row preview shows its title and text only; the panel shows the bar (determinate: max/value; indeterminate: moving bar).
- **Group preview (B06.4).** A group competes with the app's other notifications as before (best eligible child, new ones first). Once the group has at least two eligible children (not min importance, not badges off): summary = the app's own summary text if it has a title or text, else the newest child; newest/oldest = by post time among eligible children. With one eligible child the child is shown. App-defined = a non-automatic summary exists and the system did not set the group key: swiping the preview dismisses summary and all children (all cancelled explicitly). Automatic group: only the shown notification.
- **Action buttons / reply (B06.5).** Actions without title or intent and contextual (system-generated) actions are hidden; an action whose remote inputs offer only choices is hidden. Up to all actions in one row of equal-width buttons. Sending uses `ActivityOptions` with `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` on API 34+. A cancelled intent shows "That action is no longer available". Reply: field with IME action Send, Send control dimmed and ignored while blank; success closes the field, shows a toast "Sent"; failure toast "Could not send the reply", text kept. The reply text lives only in the EditText; it is cleared when the panel reopens.
- **Panel position with keyboard.** With the keyboard up the card sits directly above it (bottom aligned, max 60 % of the screen height or the space), otherwise anchored to the row as before.
- **Long press (B06.8).** Chooser (system dialog) lists "Channel settings" and "Snooze" and leaves out an option that cannot be carried out (channel settings: no channel or other profile; snooze: not dismissable or listener not connected). Snooze opens a second list: 1 minute, 15 minutes, 1 hour, 4 hours (1 minute is deliberately short so that the return can be verified). Screen-reader custom actions on each entry: Dismiss, Channel settings, Snooze (same availability).
- **Coalescing.** Quiet period 250 ms after the last change, ceiling 700 ms after the first change of a burst; the snapshot on listener connect, settings changes and the launcher's own dismissals publish at once. A single post is therefore on the row about 0.3 s after it arrives.
- **Cold-start reveal.** With notifications on, the favourites reveal also waits for the first notification snapshot (`NotificationStore.synced`), but never longer than the existing 600 ms grace. Row growth that arrives later animates 160 ms.
- **Keyguard (06 §10.2).** While `isKeyguardLocked`, rows with a preview keep their final height and draw only the label; no title, text, time, chevron or dot, no swipes, no spoken notification text. At the end of the keyguard the content appears without any layout change.
- **Screen readers.** `applyModalA11y()` is also called directly when the panel opens and closes.


### Search (r5-search)
- Web search: no search engine or URL of our own; `ACTION_WEB_SEARCH` with `SearchManager.QUERY` (trimmed). Default browser found with the https view probe (browsable, default activities); restricted to it only if it handles the web-search action; Google app target restricted to its package when installed and handling the action, else same as the browser path. Row hidden when no activity handles the action (`<queries>` already lists the action). Row subtitle: target app label ("Web" when unrestricted).
- Enter with no app results: the hint sits on the first Contact, Setting, Message or Web row in display order and Enter performs that row's tap; computed from the rows on screen at the time of the press (never waits).
- Permission memory: per permission "asked" flag (prefs `search_permissions`, key `asked/<permission>`); permanent refusal = asked and no rationale. Contacts/messages rows: request, and a denial that returns within 700 ms (`INSTANT_MS`) without rationale opens App info in the same tap. Call button: permanent refusal goes to the dialer without asking (round 12: the request is made in the tap, the number lookup runs after the answer). Flags are dropped on grant and once per process end with reason PERMISSION_CHANGE (API 30+). App info is opened with CLEAR_TASK.
- First-use contacts request: when the query reaches 2 characters, contact search is on, permission missing and `contactsPermissionAsked` false: set the flag, request; on grant the search re-runs with the current text; the permission row is shown meanwhile and afterwards.
- "No apps match" is a regular row with an empty icon column (same 150 px height, title column).
- Hint on contact, setting and message rows is a second text line "Press Go to open" in the accent colour; contact rows grow by one line when carrying it.

DECISIONS.md edit made in place: the line 'Permission "refused permanently": an instant answer without rationale goes to app details; else the next tap does.' replaced by a pointer to the new rule. Entry 16's "optional extra app-store row ... not shown" is unchanged (the store-row setting concerns the row at the end of the apps area for no-match; with matches the row is still not shown, see T58 apps-match shot).


## Round 6 – QA round 6 (2026-11-16)

### Lead (right-to-left foundation)
- Right-to-left convention for the whole app: every view follows the layout direction (rows, panels, headers, action rows, text aligned to the start edge, chevrons/handles at the end), EXCEPT the letter strip and the dot button, which sit on the physical screen edge named by their setting ("right"/"left" are screen directions), and swipe gestures (screen directions). Row end insets for the strip apply on the logical end side only when the strip is there (`endInsetFor`).

### Core (r6-core)
- Newness time of an entry in either profile = the platform's first install time; 0 from the platform (package not installed for the personal user) = time of the launcher's install callback / first sighting (old if met at the first live read of the profile). A witnessed install more than 60 s after the platform time, of a package new to that profile and not just removed, uses the callback time. Decisions persist (`install-times.tsv`, `InstallTimes`; replaces `FirstSeenStore`) and are dropped only when the package is gone, never on disable/enable or pause. Ties: newest first, then label, personal before work. **Superseded in part by "Round 8 (list)" item on newly installed: decisions are no longer kept across disable/enable of a package that appears in a profile read where it was missing.**
- Entry labels (and normalised forms) are cached on disk per component with an APK stamp (same SDK, locales, build); icons of all entries likewise (40 MB memory cache, demand-first queue). The entry list itself is never cached (live query every start), so uninstalled/disabled apps cannot appear.
- A strip touch before the entries are loaded shows a skeleton list (`ListSkeleton`, "Loading apps" for screen readers) and cross-fades (140 ms) to the rows at the touched section.
- While the notification hint card shows, the favourites' scroll area starts below it (160 ms animation); the card is touch-opaque.
- Home messages use the launcher's own pill (`HomeSnack`, 2.5 s) above the navigation area and the dot button's band instead of system toasts (search and notification panels still use system toasts).
- Texts in rows/sheets/settings use view-start alignment and relative padding.

### Dot button (r6-dot)
- Dot assignments of a profile that no longer exists are cleared at once (reconcile gets the serials of existing profiles); the 14-day memory applies only to apps in an existing but unavailable profile. The work pause/resume action assignment is kept.
- Icon chooser spoken labels: name, plus ", Current" only on the chosen option (the follow row too); no "not selected" wording.
- The icon chooser keeps the button's band free of tiles, like the options menu.

### Notifications (r6-notif)
- Stable panel order: while a panel is open existing entries keep their positions when they update; a new entry goes right after its §5 predecessor (top if first); at scroll top a new top entry is brought into view, when scrolled the visible entries do not move. A fresh open uses §5.
- The panel never covers the dot button: when the button is shown its band is added to the panel's bottom inset.
- Dismiss on panel entries is the standard accessibility dismiss action (label "Dismiss"); "Channel settings" and "Snooze" are custom actions.
- Panel and row preview text align to the layout start edge regardless of the text's own direction.

### Search (r6-search)
- The search field bar follows layout direction (clear control inside the field at its end, menu button beyond); text aligned to the start even for LTR text in RTL.
- All result rows and headers use start-relative padding (one icon column for every row type); 12 dp extra bottom gap below the search field in non-gesture navigation while the keyboard is down.

## Round 7 – task 004 (hands-on feedback, 2026-11-16)

Task 004 wins over earlier specs, tasks and answers where they differ.

### Lead / groundwork
- **Settings and storage:** `stripBothEdges` (on), `topContent` nothing/clock/widget (nothing), `topHeightDp` (-1 = automatic), `topWidgetProvider` + `topWidgetId`
  (the widget choice; kept when the widget cannot be shown), `homeOpensSearch` (on), `sizeStep` (index 2). Same SharedPreferences file and keys style as the existing
  settings; all read live. `sizeStep` is also read straight from the file by Home's `onCreate` (`SettingsStore.sizeStepNow()`) so the rows are built at the right size
  without waiting for the settings flow.
- **Size steps (B6):** factors 0.90, 1.00, **1.15 (default)**, 1.30, 1.50 (`UiScale.STEPS`). Step 1.00 is the size of 172b040 (rows 44 dp, icon 30 dp, label 16 sp-equivalent).
  The factor scales row height, icon size and the text sizes of rows (`sdp`/`sdpi` helpers); the system font scale still applies on top as before. A change of step
  recreates the Home activity (not the process) and restores an open list or search, like a density change; no app restart is needed.
- **Motion values (D2):** `Motion.FAST` 140 ms (fades), `ENTER` 220 ms (slides, pops: overshoot interpolator with tension 1.1, about 4 % overshoot), `EXIT` 150 ms
  (decelerate), `ROW` 200 ms (row-level changes). Durations are scaled by the platform's animator duration scale, so with animations off everything is instant;
  `Motion.enabled()` is for code that also skips its own delays.

### Dot (r7-dot): part A, D2 and B6 in dot/*
- **A3:** the released rule of 05 §6 applies again: after the long press registers the finger may move anywhere, release runs the long-press action, the hold-for-menu threshold opens the
  menu wherever the finger is. Far-distance code, preview and tests removed; the early long press (150-300 ms) runs its action at the release with no added delay (flash and halo may still play).
- **A1 picker strip:** top marker is a new strip item (diamond glyph) for the built-in actions at the head of the picker, then `#` and the letters with an app; no end marker (shortcuts are inline under their app).
  The strip is hidden while the picker's search field has text. The top marker scrolls to the built-in actions, a letter scrolls its first app row to the top; releasing only scrolls.
  Room for the strip in the picker list: touch width + 4 dp on the strip edge, and (corrected in round 11) the same on the other edge while both edges is on; it was 44 dp, which left picker rows inside the second edge's touch area. The picker's strip declares its own exclusion rect.
- **A2:** one background pass per picker open finds which apps have shortcuts, cached between visits; unknown = no expand control; a late answer rebuilds the rows.
- **Motion (picker, menu):** picker enter 220 ms spring, 40 dp rise, exit 150 ms 24 dp; menu scrim fade 140 ms, sheet 220 ms spring 72 dp rise, exit 150 ms 48 dp. Touch during the opening acts at once; Home and hand-overs close instantly.
- **Size in the picker:** row 56 dp, icon 36 dp, chevron 48 dp, text sizes times the factor; the dot button itself is not scaled.

### Home (r7-home): B1-B5
- **B2 strip band:** bottom as before (above the navigation area, the dot's band and 24 dp); height 75 % of the 172b040 band (which started at 25 % of the usable height), so the top moves down by a quarter of the old band;
  pitch about 15.5 dp for 29 items on the 400 dpi emulator. Rest letter size unchanged (11 dp).
- **B1 both edges:** same geometry on both edges. The band ends above the dot's band only on the edge the dot button shares with the strip's own edge; with the button on the other edge the band keeps its full length (corrected in round 13: it was shortened on both edges whenever both edges was on, 003 T2). A strip touch on the button's edge never starts inside the button's area, also when the band is longer there. Exclusion: one rect per edge, 200 dp at most each; the dot's share is taken on its edge only.
  Room for the strip on the second edge 24 dp (own edge 40 dp); the end-side row inset for the expand control applies whenever a strip can be on that side. While in use from the other edge the rest strip fades out and back in during the 225 ms relax.
- **B3:** favorites use the app list's column geometry (16 dp padding + 34 dp empty letter column).
- **B4:** *(corrected in round 14: with the height on automatic the favourites sit low, see "Round 14"; only a set height places them directly below the top area, and a set height of 0 starts them just under the status bar)* Clock: 56 sp light time, 18 sp date, text at 50 dp (favorites' icon column); skeletons `hm`/`Hm` and `EEEMMMMd`, locale-formatted.
  Widget automatic height = max(minHeight, minResizeHeight). A set height is capped at 85 % of the usable height and leaves one row plus the dot band below. Empty-state hint 16 dp below the top of the favorites area.
  The notification hint card sits below the top area. Settings from Home: long press on the top area; with nothing + automatic there is no area (use the list's settings row or the dot menu). No edit mode.
  Widget: one; choosing "Widget" keeps a still valid stored widget, otherwise starts the picker; replaced or cancelled ids are deleted; a broken widget behaves as "nothing" while the setting stays "widget".
  Top area changes: (round 12: superseded, see "Round 12 (home)") the new layout is applied at once and the favourites, hint card and empty-state hint slide back with `translationY` over 220 ms with the spring; the old top-area look leaves as a picture, the new content fades in from 16 dp above; the swap itself waits until Home is back.
- **B5:** "plain Home in front" = started, window focused, mode Home, nothing else open. The system pauses/resumes the activity around a Home intent even when it is in front, so "started" (not "resumed") is used;
  a Home press returning from an app arrives while the launcher is stopped and shows plain Home.

### Look (r7-look): B6, C, D
- **Size text** uses sp times the factor (system font size on top); row heights are dp times the factor, so at the largest font and step text can exceed the row; accepted.
- **C1:** base `values/` is US English; `values-en-rGB` overrides the 10 differing strings; no other regional variants (en-AU etc. fall back to US).
- **Relative times** in the panel: "now" / "Nm" under an hour, the system-format clock time for the rest of today (12/24 h aware), "Nd" for earlier days.
- **D1:** commit point = a third of the row width (same as release). Indicator: cross (dismiss) or card-with-lines (panel), only for a direction that has a result (a non-dismissable preview shows none); committed = filled accent disc, radius 15 dp x (0.5..1 with reveal) x 1.3,
  140 ms spring emphasis. Next preview arrives with a 200 ms fade after a dismissal. Panel opens from the row (pivot at the row's centre x), 140 ms scrim fade + 220 ms pop with overshoot, 150 ms leave.
- **D2:** options sheet 220 ms slide-up with overshoot, 150 ms down; favorites rows 200 ms add/move, 150 ms remove, 28 dp slide along the start side; preview text 200 ms; height change 200 ms decelerate.
  Home / app list / search transitions untouched (quick fade).

## Round 8 (notif)
- **Panel list without item animations.** The notification panel's list has no item animator and no predictive animations (the crash "Called attach on a child which is not detached" came from the insert pre-layout of a wrap_content list). Entries appear/disappear at once; a swiped entry has already slid out, and the card resizes in one frame.
- **Screen-reader actions on panel entries** (and, since round 12, on favourite and app-list rows: no delegate there either) are the view's own overrides (`onInitializeAccessibilityNodeInfo` / `performAccessibilityAction` of the entry view), not an accessibility delegate: independent of when the service starts.
- **Home hint.** Once the feature has been on (any route: hint, settings toggle, data from before) the one-time hint is marked done and never returns (`NotifHint.doneAfter`, applied in `SettingsStore.update` and when Home sees the feature on).
- **Times.** Clock form uses `DateFormat.getBestDateTimePattern(locale, "Hm"|"hm")` with `is24HourFormat`; rows, panel entries refresh on TIME_TICK, TIME_CHANGED, TIMEZONE_CHANGED, LOCALE_CHANGED and a ContentObserver on Settings.System.TIME_12_24 while Home is started (and once at start). (Round 12: the minute tick is only a safety net now; the "now"/"Nm" text changes at the notification's own minute boundaries, see 'Round 12 (rows)'.)
- **Swipe indicator before the commit point:** dark translucent disc (0xB3101820) + thin light ring (1.4 dp, 0xCC white) + white symbol; at the commit point the ring fades and the disc becomes the accent (as before).
- **Row side clip.** The two row lists clip at the top and bottom padding only (`RowRecyclerView`), never at the sides, so a dragged row slides to the screen edge.
- **Panel session** starts at the top (scrollToPosition(0), no animation) on every open.
- **Chevron:** a touch that starts on the chevron is a tap if it stays, a swipe if it moves sideways.
## Round 8 (list)

- **Section gap (answer 006 S1):** 24 dp at the default size (scaled with the size setting, `sdpi`) above the first row of every section
  of the app list (`#`, letters and the extra section; not above the very first row). Implemented as an item decoration, so rows keep
  their own height and the section letter keeps its marker design (the letter sits beside the first row). In the action picker the same
  24 dp (scaled) sits above the first app of each letter (the first letter follows the "Apps" header and has none).
- **Placement:** one pure function, `SectionPlacement.firstEntryTop/layoutOffset` (unit-tested): first entry's row centred in the visible
  list area (rows' own heights incl. notification previews and the gaps), clamped to the list's top and end (02 §4 exceptions). It
  is used for the spotlight, for the release position and, with the setting off, for the scroll targets (so the first entry, not the gap,
  is what is centred).
- **Spotlight (S2-S7):** the full list stays in place and is jumped (no animation) to the section's final position at every selection
  change; the rows outside the selected section are drawn at alpha 0 (adapter-level mask applied on bind/attach). The selected section
  therefore is where it will be after release by construction. Section change: instant (no crossfade; well within 100 ms). Release: the
  other sections fade back in (decelerating, `SPOT_RETURN_MS` = 140 ms since round 13, so most of it is visible within 100 ms like the strip's return), nothing scrolls. More marker: the extra section only, placed by the same
  function with `toEnd` (round 13: always the list at its end; before, a long extra section was first centred and then jumped by `keepAtEnd()`). Favourites marker: Home as before. A tap = down+up: same path.
- **Setting:** "Show only the selected section while scrubbing", key `scrub_only_section`, default on, in `Settings`/`SettingsStore`, row in
  SettingsActivity after "Letter strip from both edges"; read at touch-down, so it applies without a restart. Off: the earlier smooth/jump rules.
- **Picker (S6):** same mechanism and setting; a letter shows that section's apps only (with expanded shortcut rows), the top marker shows
  only the built-in actions (and the clear/tip rows) without the "Apps" header. The picker keeps its own placement (first app at the top, T1).
- **Letter indicator on the second edge:** where the touched edge is the edge rows begin at (left in LTR, right in RTL), the centre side holds
  icons and first letters, so the round indicator is drawn at the opposite edge (in the empty end column, at the finger's height). On the
  end-side edge it stays beside the finger on the centre side as before. **This applies to the app list only (corrected in round 13).** The action
  picker keeps its rows clear of both strips' touch areas (190 px), so its indicator is always drawn beside the strip being touched, on the
  centre side, at the finger's height, mirrored for the second edge and in right-to-left (`ScrubberView.indicatorBesideStrip`, 02 §5, 004 B1).
- **"Newly installed" (01 §3/§6):** a package that appears in a profile's live list although that profile's previous live list did not hold
  it (installed, enabled again, unsuspended, installed into the work profile later) is new at that moment, identically for personal and
  work copies; remembered decisions are replaced. Time = a fresh (<= 2 min) install callback, else the time of that load (one value per load,
  so copies tie and sort personal first); a platform time within 60 s of it (a real fresh install) is used as is. Callbacks older than 2 min
  are ignored (a stale work install callback was the cause of the asymmetry after disable/enable). More than 30 new packages in one read
  (profile coming back, restore) is a bulk change and counts as nothing new.
## Round 8 (home)

1. **Clock on one line, every locale and format.** Time and date are plain TextViews (no TextClock). The time is a `FitTextView`: one line, 56 sp, shrunk
   (down to 24 sp) until it fits the width it has. The day period ("AM", "לפנה״צ", any length) is a span at 40 % of the digit size, so it cannot
   take a second line. Pattern from `DateFormat.getBestDateTimePattern(locale, "hm" / "Hm")`, 12 or 24 hour from `DateFormat.is24HourFormat`.
2. **Top area height smaller than the clock (revised in round 13).** The clock keeps its natural layout and is scaled (pivot at its start edge, so it stays in the
   favourites' icon column) between 30 % and 100 % to the height the area has. The area always has the height the user set (task 004 B4: "a height the user
   set is kept", T15: favourites move with the setting): the earlier minimum of 50 % (about 53 dp, the same for every set height from 1 to 52 dp, QA r9
   usability 4) is gone. Where even 30 % does not fit (set heights below about 32 dp) the clock is not drawn and the area stays empty at that height,
   because half a clock is worse than none. 0 dp hides the area (T15). Widget and "nothing" are unchanged.
3. **Clock follows system changes at once.** ContentObserver on `Settings.System.TIME_12_24`, receivers for TIME_TICK, TIME_CHANGED, TIMEZONE_CHANGED and
   LOCALE_CHANGED (registered while the clock is shown and Home is started), a refresh in Home's `onResume` and on configuration changes. The date uses
   the locale's own pattern ("EEEMMMMd" skeleton).
4. **Legibility on a bright wallpaper.** Home draws a soft black veil (`HomeScrim`) behind the status-bar zone, the top area and the favourites (to the end of
   the last row, then fading out over 56 dp); it never changes the layout. Its strength follows the BRIGHTEST of the wallpaper's three main colours
   (`WallpaperTone.scrimAlpha`: 25 % for dark wallpapers up to 55 % for near-white ones or a wallpaper that asks for dark text), because Home's top part may be
   far brighter than the average colours. Because a veil is always behind the text, Home keeps WHITE status-bar icons on every wallpaper (the dark-icon
   mode would put dark icons on a darkened bar). Clock digits are medium weight instead of light, shadows are stronger (8 dp / 90 %).
   Not changed: labels' own shadow (already 5 dp black), notification preview band (it sits on the veil).
5. **Heads-up notifications over the first favourite.** *(corrected in round 14)* The launcher still cannot reach beneath a system window: a heads-up takes the touches where it is drawn. What it can do, and since answer 007 does, is keep the first favourite out of its way: with the untouched default the list stops growing upward below the heads-up's area ("Round 14", heads-up room). A swipe on a favourite while a card is showing still reaches the card where the card is; the card no longer covers a row of the default layout. The earlier reason for not reserving room (T12, favourites directly below the status bar) is withdrawn by answer 007.
6. **Changes made while Home is covered play when it is back.** A favourite added/removed (from the list, search, the sheet's reorder) or the top
   area's content or height changed in settings is not applied to the visible Home until Home is uncovered (activity started, list/search/reorder closed);
   then, after a 160 ms delay (the cross-fade or window transition), the new row slides in or out (the row animator of D1/D2) and the top area changes as in "Round 12 (home)" (the old content stays on Home until then, so the first frame after returning is the old layout). Not played when system animations are off (Motion/ValueAnimator scale 0 = instant).
7. **Widget list label** is `label (app)` with one space.
8. **Reorder screen** opens at the top; only when the chosen favourite would be off screen it is placed with three and a half rows above it.
9. **Cold start:** see docs/worker-notes/r8-home.md (root cause found; no change that makes it faster without restructuring Home's start-up).
10. **Taps that follow a swipe.** A row ignores an UP far from its DOWN when no MOVE was seen between (a busy main thread delivered them together), except when that UP ends a clearly sideways swipe on a row with a preview (round 12: the swipe judges it by the UP's own position), and
    Home's root recognises such a DOWN-UP pair as a swipe by its travel. While the list is drawn once invisibly (warm-up) touches pass through to Home.
## Round 8 (search)
- Store row setting: with matching apps the optional row (04 §8, design choice) stays NOT shown (as since round 3, accepted by QA criteria 2, 3); the setting's description now says what it does: "When no app matches, a row that searches the app store for the query."
- British spellings: "Battery optimization" is the title of the curated page; the keywords keep "optimisation", "colour", "aeroplane" so both spellings find the page. `SpellingTest` scans res/values, search titles/keywords and Kotlin string literals (Db.kt's SQL table name `favourites` is exempt: renaming needs a migration).
- Message row who/when: two TextViews in a horizontal layout (name weight 1 at the start, time at the end), so the layout direction, not the script of the name, decides the sides; the "·" separator is dropped.
- Store and web titles: the typed query is ellipsized on its own (reading-order end) and wrapped in FSI..PDI before it is put into the template.


## Round 11 (QA round 8 part 2)
- **Picker follows the strip settings live (F1).** Cause: `DotPicker.open` stored the new strip side and both-edges values but only re-padded the list when the strip's visibility changed, so the row padding of an earlier setting survived until a process restart. Now `applyStripSettings()` sets the scrubber and the row padding together; it is called on every open and from Home's settings observer (so also while the picker is open, and after an activity recreation).
- **Second edge in the picker (visual 1, usability 1).** Rows leave the full touch width + 4 dp (190 px at 400 dpi) on both edges while both edges is on, so no row lies in a strip touch area and a tap on a row can no longer scroll the picker. Action names may take two lines (max 2, then ellipsis) so names such as "Pause or resume work apps" are not cut off in the narrower rows.
- **Strip missing after a fresh install (visual 2).** *(superseded in round 14: no provisional strip any more; the strip is not drawn until the apps are known and then fades in, answer 007 §3)* Cause found with logs: with no saved letters (first run) the strip waits for the app list, which took 1.4–2.6 s after Home appeared on a loaded emulator. Now, once Home is revealed and the letters are still unknown, a provisional strip (favourites marker, `#`, A–Z, more marker) is drawn; it is untouchable (`ScrubberView.inert`) until the real list replaces it, so scrubbing never works on wrong letters. It shows once per install: afterwards the saved letters are used as before.
  **Superseded in round 13 and again in round 14:** `ScrubberView.inert` is gone, and so is the provisional strip itself; see "Round 14" below.
- No entry of earlier rounds was removed; the 44 dp statement above was the only one that no longer matched.

## Round 12 (home)
- **Settings task type (QA r9 usability 1).** Cause (reproduced, system_server text "Can't change activity type once set"): Home runs in a task of type "home"; `SettingsActivity`, started with a plain intent from the singleInstance Home, got its own task of type "standard". A per-app language change walks all tasks of the package and copies one override configuration over the next; with two different activity types the platform throws, so the language stays unchanged while the settings task is alive in the background. Fix: every launch of the settings screen goes through `Intents.settings()`, an explicit intent with ACTION_MAIN + CATEGORY_HOME, which gives the settings task the "home" type too (both tasks sit in the home root task). Not exported, no HOME filter, so only this app can start it that way. Consequences: the settings task is not listed in Recents (home-type tasks never are) and Home returns to the front on the Home key; Back from settings returns to Home as before. 6 changes (he, back to system default, en-GB, fr) with settings in the background and Home in front, no exception; the in-app Language choice still works.
- **Top-area change (T27, D2).** Causes: (1) `TopArea.setContent` rebuilt the content at once when settings changed, while Home was still covered, so the first frame after returning showed an empty band (Clock to Nothing) or the old layout without the clock; (2) the deferred path called `refreshFavourites()` which laid the favourites out unanimated before `layoutFavs(animate = true)` could animate, so they jumped in one frame; (3) the hint card's margin was set to its final value at once. Now: while Home is covered only a flag is kept (`pendingTop`); when Home is back (after the existing 160 ms hold) `applyTopContent` makes a picture of the old top area (`ghostTop`, fades out and rises 16 dp over `Motion.EXIT`), swaps the content, fades the new one in (`Motion.slideFadeIn`) and `layoutFavs(animate = true)` applies the final layout in one pass and shifts the favourites, the notification hint card and the empty-state hint back with `translationY`, which then runs to 0 over `Motion.ENTER` with the spring. The animator starts in a pre-draw callback after that layout pass so the heavy frame does not eat the start of the motion. Same path for a height change and for a live change while Home shows. With animations off (scale 0) everything is applied at once; a cold start animates nothing (only a change with `revealedOnce`). Input is never held: the animations are view animations, no touch is intercepted or delayed.
- **Reorder screen (D2).** It rose from nothing: `visibility` was switched at once. Now it rises 24 dp and fades in (`Motion.slideFadeIn`), Home stays drawn and fades out under it (so the wallpaper never shows bare), and it fades out with a 24 dp drop; while it leaves it takes no touches (`passThrough`) so a tap reaches Home at once. Row moves while dragging, the drop settle and the Home update after closing (rows slide to the new order) were already animated (`PreviewItemAnimator(slide = true)`, round 8 flush) and now also benefit from the top-area/flush fix.
- **Call button (T52).** Not a lost click on the button itself (the row's views are stable under DiffUtil, `itemAnimator = null`, no view is replaced). Two real causes found. (1) *Contact rows vanish and come back.* `SearchState.begin` threw the contact rows away on every `refresh`, even for the same text; `refresh(lastText)` runs without a keystroke: after the contacts permission is granted (result callback AND `onResume` each re-run it: two runs 40 ms apart, seen in a log), and after every settings change while search is open. After such a run the rows are missing for about 0.35 s (the 150 ms debounce plus the provider query; the first query after a fresh install is slower), and a tap at the place of the call button lands on nothing. The gap itself was measured (recording: typing at 1.03 s, row back at 1.47 s; a fixed-point tap 0.1 s after the last key did nothing in 5 of 24 runs, which also happens with the fix because a row for a NEW text cannot exist yet, so those runs are not evidence of the bug). The QA state (row visible in a dump, then the first tap lost) was NOT reproduced in 59 fresh installs of the unfixed search code (tap delays 0.1 to 3 s after the results; 18 of them under heavy CPU load), so this mechanism is the best explanation found, not a proven cause. Now `begin` keeps the old contact rows when the text is unchanged, and, while typing, the rows whose name still matches the new text (every typed word starts a word of the name; spec 07 §1.3 allows rows that still match), so an existing row never disappears and reappears. (2) *The request waited for a provider query.* The permission request came after the number lookup (a provider query on a worker thread, 0.25 to 0.7 s on a loaded device); under CPU load the dialog took up to 3.0 s after the tap, so a screenshot 2 s later showed nothing. The request is now made in the tap itself and the number is looked up after the answer. A tap is only ignored while the request this launcher made is in flight (under 8 s old); an exception in the number lookup shows the failure toast. With several numbers the picker now comes after the permission answer, not before.
## Round 12 (rows)
Details, counts and evidence: docs/worker-notes/r12-rows.md.
- **First fast swipe after a launcher start (003 B06.1, T21/T22).** Proven cause (event logs, 5 of 5 unfixed cold starts): the main thread stalls for 0.4-0.9 s right after the first drag frame (first draw of the swipe indicator on a cold render pipeline), so the touch arrives as DOWN, an early MOVE (row about 150-200 px along) and then an UP at the far end with no MOVE in between. `HorizontalSwipe` judged with the row's offset from the last MOVE it saw and ignored the UP's own position. Now the gesture is judged from where the finger ended: on UP the offset is the UP's displacement (and the UP joins the velocity tracker; the average speed DOWN-UP also counts), a DOWN-UP with no qualifying MOVE but a clearly horizontal displacement (more than 1.5 slops, at least twice the vertical) is a swipe too, and `AppRowView` no longer turns such an UP into a cancel (a far UP without MOVE on a row without a preview is still not a tap). The commit rule is unchanged (more than one third of the row width, or a fling of at least 4 x the minimum fling velocity in the direction of the movement; right opens the panel, left dismisses, anything else springs back); it is now the pure `SwipeRule` (unit-tested).
- **Listener double connect at a start.** The platform connects the notification listener, drops that binding and connects again within about 0.1-0.5 s on roughly every third cold start. `NotificationStore.onDisconnected` cleared the previews at once, so rows collapsed and grew back under a finger that had just touched one. The clear now follows 1.2 s after the disconnect unless a new connection arrives first (the listener reference is dropped at once, so nothing acts on a stale notification; turning the feature off or revoking access in the launcher still clears at once). This bounds the "stale previews must never stay on screen" rule (06 §9.7) to 1.2 s after an unannounced disconnect. A gesture that began on a preview row also stays a swipe's if the preview vanishes and returns while the finger is down.
- **Screen-reader actions on app-list and favourite rows (06 §6).** Actions are the row view's own `onInitializeAccessibilityNodeInfo`/`performAccessibilityAction`, computed from the current preview at every query (no delegate that a RecyclerView item delegate or a service started later could replace); when the preview's action set changes (none / open only / open and dismiss) and a service is on, the row tells the parent (`notifySubtreeAccessibilityStateChanged`) so a cached node is refreshed.
- **Indicator flicker (004 D1).** The emphasis animation uses the spring (overshoot) interpolator, so `emphasis` went to about 1.04; `blend()` then produced a channel above 255, which wrapped the alpha byte of the disc and symbol (near-transparent) while the ring alpha went to 0 - the ring-only frames. Colours and alphas use emphasis clamped to 0..1 and `blend` clamps every channel; only the size keeps the overshoot.
- **Relative times (06 §6.2, 004 T23).** The row used to show the text of the last system minute tick (wall-clock :00), the panel the text computed when it opened: up to a minute apart. One timer in `HomeActivity` is now set to the earliest change among the rows and panel entries on screen (`RelativeTime.nextChange`: the next whole minute of the notification's own age, midnight for clock time and day counts), re-set after every refresh, preview change and panel open; the minute tick stays as a safety net. The clock-time and day forms are unchanged.
- **Hebrew times.** `values-iw/strings.xml` carries "עכשיו", "N דק׳" and "N י׳" (a right-to-left mark in front of the digits so digits and unit keep their order in any layout); other strings fall back to the default resources as before (the launcher has no other translation yet). Spoken text of rows does not contain the time.
- **Heads-up over the first favourite (usability 3).** Re-checked: a heads-up is a system window above ours and takes the touches there; nothing in the launcher can reach beneath it. *(Round 14: the default layout now keeps the first favourite below the card, see "Round 14".)*
## Round 13 (list)
- **Provisional strip works (02 §1/§2, QA r9 part 2 F1).** *(Removed in round 14: answer 007 §3 asks for a strip that is not drawn until it can be used and then fades in; the placeholder letters are gone. The touch handling for CACHED letters during the load, `pendingSelect` and `stripIndexAfter`, stays.)* Chosen: the strip stays drawn from the first frame of Home on a fresh install (every letter, as in round 11) *and is touchable from that frame*, instead of waiting until it can work: a touch behaves as on the strip drawn from saved letters (list layer over its skeleton, the list goes to the touched section when the entries arrive, `pendingSelect`). A letter that turns out to have no apps leads to the next section after it, the more marker after the last (`stripIndexAfter`); the letters shown are replaced after the release. Not drawing it until the labels are known was rejected: on a fresh install that takes 2.5-3.5 s (labels are loaded without a cache) and QA r8 reported the missing strip. After the release the highlighted item follows the touched letter, not its old index (`releaseIndex`).
- **Strip vanishing after every cold start (QA r9 part 2, visual 1).** Cause: the glyph warm-up (`ScrubberView.warmUp`, 700 ms after Home appears) drew the visible strip at alpha 0.004 for 330 ms. It now runs on a hidden twin view (`warmTwin`, no touches, no exclusion rects) that is removed afterwards; the visible strip is never dimmed.
- **Package change while scrubbing (answer 006 S2).** A new list model that arrives while the strip is touched is held (`heldModel`) and applied after the release (after the other sections have faded back in). Before, it was dispatched as animated inserts/changes: the item animator's alpha animation overrode the hidden rows' alpha, and rows without an adapter position were treated as shown. Rows and strip letters therefore stay consistent for the whole touch (02 §9). Rows without a position are now hidden too while a spotlight is active.
- **Extra section order (QA r9 part 1, usability 3).** Packages that come back (enabled again, unsuspended, changed) get their own arrival time from the callback (`noteArrival`, the same package in the other profile within 2 s ties so the copies stay a pair); before, everything read in one pass tied and was ordered by label.
- **Grey icons after pausing the work profile (QA r9 part 2, visual 5).** Availability callbacks (profile paused/resumed, suspend, unsuspend) no longer evict the icon cache (the work copies share package names with the personal ones, so every row lost its icon and reloaded it); a failed icon load is retried by itself after 1, 2 and 3 s and the rows draw again (`IconLoader.onRetry`).
- **Strip on the left with the button on the right (QA r9 part 1 usability 2):** the list's bottom room for the button stays (A05.3), but sections are centred in the area including it, so first rows sit at the same height (y 1107-1233 with no bar) with either strip side.
- **Release fade** is decelerating (140 ms) so the sections come back with the strip's return (usability 1).


## Round 13 (home/picker worker)
- **Widget size (004 T14).** `TopArea` pushes the widget's size to its provider (`updateAppWidgetSize`) when the view is created, after every layout and when the size changes, once per distinct size. Before, only a size change did it, so an area that already had its size (a set height that did not change) never told the provider and the clock app's widget stayed empty at 0x0.
- **Picker indicator (02 §5, 004 B1).** The action picker draws the round letter indicator beside the strip on the edge being touched (centre side, finger height, clamped), also for the second edge and in right-to-left; its rows clear both strip areas, so nothing is pushed to the far edge there. The app list keeps its round-8 rule (see "Letter indicator on the second edge").
- **Menu assignment names.** The dot menu's assignment text wraps to two lines (max 200 dp wide) instead of one ellipsized line.
- **Picker row heal.** If a row's name layout is taller than its view after layout, the row is measured again once per bind (QA saw "Pull down" on one line once after a fresh install; not reproduced, so this is a guard, not a proven fix).
- **Label direction.** Picker rows and the menu's assignment name use the text's own first strong letter for the paragraph direction (layout direction when there is none), aligned to the layout's start, instead of the locale direction: "#Tags" and "7 Minutes" read correctly in right-to-left. Index letters stay as in spec 01: Hebrew labels are transliterated (a label starting with a Hebrew letter that transliterates to a non-letter goes to `#`; "מצלמה" goes to M).
- **Picker touch area.** The 190 px beside the picker rows are the strip's touch area (spec 02: about 1.5 x the minimum touch size) on both edges while both edges work; a touch there is the strip by 004 B1. Kept; the rows' start padding is 12 dp (was 24) so icons sit closer to it.
- **Halos.** Sizes unchanged (soft 2 x, bright 3 x the inner radius, spec 05 §7). The ring keeps 55 % of its opacity out to 70 % of its width before fading so that its reach is visible.


## Round 14 (answer 007, QA round 10 part 3)
Evidence: `docs/screenshots/r14/`, table in STATUS.md. Pure parts: `LowPlacement`, `HeightSnap` (unit-tested in `R14PlacementTest`); `HeadsUp` reads the system UI.

### Answer 007 §1: favourites low with the top-area height on automatic
- **How the 90 % is measured.** Over the full screen height (`root.height`, 2400 px on the emulator, status and navigation bars included): the bottom edge of the last favourite row is at `0.9 x screen height` = 2160 px. It is the row's own bottom edge, not the middle of its icon. Measured on the emulator (gesture navigation, 3, 6 and 9 favourites): the last icon ends at y = 2139 and its row (126 px high, icon centred) at 2160, the same place for 3, 6 and 9 favourites. The line is `LowPlacement.bottomLine`.
- **Clear of the dot button.** The line is `min(0.9 x height, top of the dot button's band)`, band = `DotController.bandReserve` (button + its margin + 8 dp) above the system bar. With gesture navigation the 90 % line wins; with 3-button navigation (126 px bar) the band is higher (2084 px) and the last row sits just above it, as answer 007 asks. The strip's touch areas are beside the rows (the rows' end inset), not under them.
- **Growing upward.** In the low placement the list's layout manager stacks from the end (`stackFromEnd`, bottom padding = screen height - bottom line, top padding = the upper limit), so rows added or removed move the rows above them and the bottom row stays. When the rows do not fit between the upper limit and the bottom line the list scrolls and starts at its first row (`stackFromEnd` is switched off then; `syncStack` after every layout pass). A set height uses the old placement (top padding = top area, `stackFromEnd` off).
- **Upper limit.** With a clock or widget (its automatic height, top area drawn from the top of the screen as before): directly below it. With "nothing" (or a widget that cannot be shown): below the heads-up room. The notification hint card still pushes the list below it.
- **Heads-up space and margin.** `HeadsUp.bottomPx` = status bar height + `heads_up_status_bar_padding` + `notification_min_height` (both read by name from the system UI's own resources at run time, `<queries>` entry for `com.android.systemui`; fallbacks 8 dp and 88 dp, the emulator image's values) + 36 dp per unit of font scale above 1 (two lines of text grow with the font; not verified at other font scales) + a margin of 8 dp. On the emulator: 60 + 20 + 220 + 20 = 320 px. Measured heads-up card for the test helper's notification (one line of title and one of text, no buttons, high importance): from y = 80 to y = 286 px (82 dp high, 8 dp below the status bar), so the space between the card and the first row is the 8 dp margin plus 6 px of slack plus the row's own top padding. The first row's icon starts at 340 px. A row's own top is 320 px.
- **Switching between automatic and a set height.** Moves the favourites with the same slide as every top-area change (220 ms, spring), computed from where the first row starts (`favTopCur`/`favTopTarget`) because in the low placement that is not the top padding.
- **What the height control shows on automatic.** The slider is disabled and shows the height the content has by itself (the clock's full height; the widget's default height; 0 dp for "nothing"). Unticking "Automatic" keeps that height, so a clock stays as it is and the favourites move up directly below it; with "nothing" the favourites move up to just below the status bar (B4 as answer 007 §1 words it: setting none starts them there). The dialog's checkbox and the row's note say that automatic keeps the favourites low.
- **Empty-state hint** stays where it was (16 dp below the upper limit). **Scrim** (the soft veil behind the status bar zone, top area and favourites) is unchanged and follows the rows, so with few favourites it covers the empty space above them too.
- **T21 / nine favourites.** Nothing + automatic: nine rows (about 126 px each) fit between 320 and 2160 px without scrolling (verified, 9 favourites screenshot). With the clock (upper limit about 320 px) the same space.

### Answer 007 §2: snap at the clock's height
- **Where it is adjusted.** Only in the settings dialog "Top area height" (a slider; there is no drag mode on Home). The slider now has 1 dp steps (was 4 dp) so that the snap point, which is not a multiple of 4, can be reached exactly.
- **Snap point.** The clock's natural height rounded up to whole dp (106 dp on the emulator at the default size), measured by `TopArea.snapPointDp` the way Home measures it. With a widget the widget's own default height is used too (allowed, not required); none for "nothing" (no snap).
- **Range.** +-10 dp (`HeightSnap.RANGE_DP`): heights from 96 to 116 dp settle on 106 dp. Outside it the height is kept exactly (verified: 85, 91, then 106 for several frames, then 121, 127, ... in the recording; the 106 label stays for 6 frames at 4 frames per second). A slider step by key or screen reader that starts on the point jumps past the range so the user never sticks (`HeightSnap.step`). While dragging, the thumb stays on the point as long as the finger is inside the range.
- **What the user sees.** A small mark on the slider at the snap point, and the label reads "106 dp · Clock's full height" while on it; a haptic tick (`CLOCK_TICK`) when the height arrives on the point. The set height, snapped or not, is a set height (not automatic) and survives a restart.
- **Clock below its full height.** Unchanged from round 13: scaled between 30 % and 100 % of its size to the height the area has, not drawn below that; from 97 % up it is drawn at full size (dp rounding). It is clipped to the area (never drawn outside) and, while the favourites slide after a change, to the top edge of the first row (below), so it never covers a row (U6).

### Answer 007 §3: first launch after a fresh install
- Replaces the round 11/13 provisional strip. With no saved letters and no loaded app list the strip is not drawn (not touchable either: there is nothing to touch). Home itself no longer waits for the list: it is revealed as soon as the favourites are ready (`revealed` no longer needs the strip), so Home is never empty because of the list. When the apps are known the strip and the empty-state hint (which names the strip, so it waits too) fade in over **220 ms** (`STRIP_FADE_MS`, decelerating, `HomeActivity.fadeInWhenReady`). The strip is a normal strip from the first frame of the fade, so a touch on it works from then on. With system animations off the parts appear at once. Later starts: the saved letters draw the strip from the first frame as before (U8). The loading skeleton in the list is unchanged.
- Rejected: a short minimum wait before showing Home on a fresh install (would slow the start); a strip that is drawn but ignores touches (what round 11 did).

### QA round 10 part 3
- **Relative times kept the old language after a live system-language switch (FAIL, 004 C1).** Cause: the rows' and the panel's time words ("now", "1m") are made again only by the minute timer and by the LOCALE_CHANGED broadcast, and that broadcast can reach the process before this activity's resources have the new language (the broadcast is sent when the system's configuration changes, the activity's configuration follows); the words were made again with the old language and then not until the next minute. `onConfigurationChanged` now makes them again (`refreshTimes()`), where the configuration is new. Verified with `cmd locale set-app-locales` live (same pid); a live change of the system language itself could not be driven on this image (see STATUS).
- **Row empty for 0.1-0.15 s during a dismissal (visual 1).** After a committed left swipe the whole row (icon, label, preview) left and stayed off screen until the next notification's preview arrived. Now, when the row has left, icon and label come back at once with a 140 ms fade, and only the dismissed notification's text, time and chevron stay hidden until the preview changes (or 1.5 s pass, if the notification could not be dismissed). The row keeps its place and height meanwhile.
- **Clock overlapping the first favourite while the top area changes / reordering overlap (visual 2).** Top area: while the favourites slide, the top area (new content and the picture of the old one) is clipped to the first row's top edge (`clipTopAboveRows`), so the clock and the rows never overlap; the clip is lifted when the slide ends. Re-checked under the low placement (Nothing to Clock with 9 and 16 favourites). Reordering: a row that moves more than 1.5 rows (the one that was dragged) is no longer carried across the others; it appears at its new place, fading in during the second half of the 200 ms while the others slide. Swaps of neighbours are unchanged.
- **Faint dismiss cross after a slowed panel close (visual 3).** The spring back overshoots through zero, so the offset briefly had the other sign and drew the other side's symbol faintly. The symbol is now only drawn on the side the row was last moved to (`swipeSide`).
- **Heads-up cards over the first favourite (usability 2).** Not fixable in the launcher; answered by answer 007 §1 for the default layout (the card does not cover a favourite row, U2). With a set height or a clock the first row can still lie where a card is drawn; the card is the system's.
- **Expand control not in the accessibility tree (usability 3).** Unchanged by choice: the chevron is part of the row's view; its function is offered as the row's action "Open notifications", which QA found working. Making the chevron its own accessibility node would need a virtual-view tree in the row for a duplicate of that action.
- **Test helper.** `Notifier` has a scenario `headsup` (id 801, title "Heads-up", text "One short line of text", high importance channel, no buttons).
