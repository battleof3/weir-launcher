# Round 8, worker "home"

Emulator slot B (port 5558), gesture navigation unless stated. Evidence: docs/screenshots/r10/home/. Decisions: docs/DECISIONS.md "Round 8 (home)".

| # | Item | What changed | How verified |
|---|---|---|---|
| 1 | Clock wraps in Hebrew 12 h | `FitTextView` (one line, shrinks to the width), day period is a 40 % span; plain TextViews instead of TextClock (ui/TopArea.kt) | Emulator: Hebrew as app language and as system language, 12 h, one line (`item1-*`); US English 12/24 h. A day-period longer than "לפנה״צ" was not available on the emulator; the shrink-to-width logic covers it (not run with such a string). |
| 2 | Clock cut off at small heights | Clock scaled 50-100 % to the area height; minimum height 50 % of natural; 0 dp hides (T15) | Emulator: 32 dp and 60 dp (`item2-*`) |
| 3 | Clock lags a 12/24 switch | ContentObserver on TIME_12_24, receivers for TIME_TICK/TIME_CHANGED/TIMEZONE_CHANGED/LOCALE_CHANGED, refresh in onResume and on configuration change | Emulator: `settings put system time_12_24 24` / `12`, screenshot 0.8 s later shows the new format both ways (`item3-*`) |
| 4 | Contrast on bright wallpaper | `HomeScrim` veil (strength from the brightest wallpaper colour, `WallpaperTone.scrimAlpha`), white status icons always, medium-weight digits, stronger shadow | Emulator with the default wallpaper (near-white top), a plain near-white (250,250,250) wallpaper and a black one (wallpaper file replaced as root, system restarted): `item4-*`. Unit tests for scrimAlpha. Notification preview band over the veil was not re-checked visually (no notification access set up). |
| 5 | Heads-up covers first favourite | Not changeable (system window); documented, advice: choose "Clock and date" / a top-area height | Reasoned, DECISIONS 5 |
| 6 | Motion when Home was covered | Changes while Home is covered (stopped, list, search, reorder) are applied after Home is back, after 160 ms, animated (row slide in/out; top area grows/shrinks with Motion.ENTER, content fades/slides in) | Emulator screen recordings: add favourite from list then Home key (`item6-fav-add*`), remove (`item6-fav-remove-frames.png`), top area Nothing -> Clock via settings (`item6-toparea-change-frames.png`). Animations off: code path (scale 0 = instant), only partly checked on screen |
| 7 | "Analog  (Clock)" | one space, label trimmed (SettingsActivity.kt) | code only (list dialog not opened on the emulator this round) |
| 8 | Reorder opens scrolled | opens at the top; if the chosen favourite would be off screen, three and a half rows above it | Emulator, 25 favourites, from the 16th: `item8-*` shows rows above it |
| 9 | Cold start | No change (see below) | tools/coldstart.sh, 10 alternating runs per build |
| 10a | Swipe launches an app | Root cause: DOWN and UP arrive with no MOVE when the main thread is busy (a 700 ms frame at about 1.1 s after start); the row saw a "tap" at the UP. Fixed in AppRowView (UP without MOVE and travel > slop = cancel), RootLayout (a DOWN-UP pair is judged by its travel) and the list warm-up lets touches through | Emulator, swipe 900 -> 1600 in 150 ms, after force-stop + Home: BEFORE 15 of 20 runs launched an app (8/10 at 1.25 s, 7/10 at 1.0 s); AFTER 0 of 30 (10 each at 1.0, 1.25, 1.5 s), search open in 25 of the 30; the other 5 (all at 1.0 s) were swipes before Home was ready (ignored) |
| 10b | Search stays open after a setting | Not reproduced: 24 runs (12 with 1.5 s and 12 with 0.4 s between tap and Back) of "search gps, tap Location, Back"; in the 3 runs where search stayed open the tap on the row had not launched Location at all (the result list was still changing). No code change. | Emulator |
| 11 | 3-button, Hebrew system/app language, switching, animations off | | 3-button: clock + list + dot fine (`item11-3button-clock.png`); app language he -> en -> "" while running mirrors/unmirrors at once and the date and day period follow (`item11-app-language-*`); system Hebrew mirrored (`item1-hebrew-system-*`); animations off: no leftover state seen, not exhaustively checked |

## Cold start (item 9)
Method: tools/coldstart.sh, force-stop with Settings in front, Home, 7 favourites, top area Nothing, builds alternated N,B each cycle with
`install -r`. Raw: r8-home-coldstart-before.txt (base a88b513) and r8-home-coldstart-after.txt. 10 runs each (plus an earlier 6-run set, black wallpaper):

| marker (ms after the system's Home start) | before (median, range) | after |
|---|---|---|
| activityCreate | 350 (297-634) | 336 (305-559) |
| firstDraw | 500 (452-1061) | 490 (443-989) |
| favsReveal | 688 (609-1423) | 700 (642-1398) |
| quickLoaded | 684 (607-1420) | 697 (640-1369) |

The difference (+12 ms on favsReveal) is inside the spread; the earlier set gave 709 against 740 (6 runs) on a loaded host. I do not claim it faster
or slower. The screen-recording analysis of tools/coldstart_analyze.py did not find the favourites region on this emulator state for either build, so
only the logged markers are compared.
Where the time goes (LauncherPerf markers plus a main-thread message log, removed again): the favourites are resolved by about +90 ms after
quickStart (7 queries in parallel on the pool), but the main thread is busy with the activity launch (about 200 ms: views, adapters) and the first
frame (about 230 ms: hardware renderer start, first draw), and the quick result is delivered on the main thread only after that frame (the frame
callback was queued at the first requestLayout, before the result). So the wait before the reveal is the launch plus the first frame, about 450 ms
here. Making it shorter means building less in onCreate (list layer, search, reorder, notification panel, dot button could be created after the
reveal: about 70 ms of the 100 ms spent in buildViews) and is a restructuring of HomeActivity that conflicts with the other workers' edits; not done.

## Open points
- A real device may differ from the emulator in the first-frame cost.
- The wallpaper-based veil strength uses WallpaperColors (average colours); a wallpaper that is dark on average but has a bright strip at the top is
  caught only if that strip is one of the three main colours.
