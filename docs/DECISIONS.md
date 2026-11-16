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
