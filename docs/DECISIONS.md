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
   dark mode, locale and font changes never recreate it). Settings is a separate activity in its own task. The reorder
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
12. **Favourites placement:** the top of the list is at 40 % of the usable height; it grows upward when more room is needed,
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
16. **Search layout:** the field sits at the bottom just above the keyboard and results stack upward from it (first result
    nearest the field), so the Enter target is never covered and everything is in thumb reach. Because of this layout the
    optional "swipe down on results to close" is **not implemented**; results scroll hides the keyboard (criterion 59).
    The optional extra app-store row at the end of a non-empty list is not shown.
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
- Extra built-in action: quick settings (status-bar service by reflection, like the shade). Not offered: recents, lock
  screen, assistant, flashlight (need permissions or an accessibility service).
- Picker has a search field, apps expand to show shortcuts, "Remove assignment" on top; menu has "Hide the button".
- Gesture exclusion: the button's whole touch area; the strip's rectangle gives way by a button height and the sum stays
  within 200 dp. Strip band shortened above the button; favourites side column widened when the dot is shown.
- Unassigned tap opens the picker for tap, then returns to plain Home; from the menu it returns to the menu. Assignments in
  their own SQLite table with the 14-day clean-up used for favourites. Resolver does not cache placeholders.
- Design values changed by 05 §13: strip reserve 40 dp (QA fix) with the dot's wider column when shown.

### Spec 06, notifications
- Never shown: system-hidden (suppressed effects, interruption filter, suspended app), auto-summary, media, call, empty
  summaries. Background (panel only, never the preview): ongoing, no-clear foreground services, progress, navigation,
  importance <= MIN, channels/apps with badges off.
- Order: conversation first, then importance, then newer first, then stable key. Groups stay adjacent and sit where their
  best child sits. Preview: best by that order; after the panel was opened, notifications posted afterwards beat ones
  already seen (memory only). A group summary is never the preview when children exist.
- Dismiss: dismissing the last child of an app-defined group also cancels the summary; auto-summary never cancelled.
  Swipe commits past one third of the width or on a fling; a slide over a plain row is not a tap.
- Previews hidden while the keyguard is locked. Do Not Disturb filter respected. Debug-only `:notifier` app for 06 §13.
- Store coalesces changes (about 150 ms) so a burst of 20 gives one redraw.

### Spec 07, search sources
- 07 §3.2: settings index generated by `tools/settings-index/generate.py` from AOSP Settings tag android-14.0.0_r75 (strings from
  frameworks/base, same tag); 76 screens, 739 items in `app/src/main/assets/settings_index/settings_index.json`. Sub-screens: BFS up
  the link graph at most 3 levels. Licence (Apache-2.0 LICENSE + NOTICE) sits next to the data and ships inside the APK.
- 07 §3.6: entries matching only via their summary are shown.
- 07 §4.1: SMS search is a build switch (`-PnoSms` removes READ_SMS and hides the setting).
- Slower sources debounce 150 ms; settings search is immediate. With matching apps no optional app-store row at the end.
- Permission "refused permanently": an instant answer without rationale goes to app details; else the next tap does.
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
3. Cold start: favourites and strip are revealed together with one 150 ms fade once favourites and the full entry list are
   ready; after a 600 ms grace time whatever is ready is shown (never later than the old behaviour plus the grace time).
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
3. App-defined groups (06 §5.3): the summary is never the preview while children exist; the best child is used (new ones first,
   then the usual order). Without children the summary is an ordinary row. This matches the earlier DECISIONS entry.
4. Settings switch (06 §1.3): the notification switch is reverted at once when the explanation dialog opens; it turns on
   only after access exists (`switchRowChecked`).
5. "Turn on" on the Home hint (answer 10): access is checked at the tap. If granted, the feature is switched on, no dialog or settings
   screen is shown, and the hint is marked as done. Otherwise the hint opens settings with the explanation as before.
   The settings toggle checks access at the tap too.
6. Panel background: solid 0xFF262B32 with elevation (was 95 % alpha). The scrim behind stays translucent.
7. Optional panel extras (thumbnails, last-messages list): left out (answer 9).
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
