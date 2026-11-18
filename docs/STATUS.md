# Status

Round 17 (task 006 and QA r13/r14). Commit: see `git log -1` (this file is updated in the round's last commit; the APKs in
`app/build/outputs` are built from it). A home-screen launcher ("Weir", package `dev.cleanroom.launcher`) built from the
released specs: Android Views, minSdk 26, targetSdk 36. `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` is
the full check (use the installed `gradle`; the wrapper cannot fetch Gradle in the build environment). Every APK (app,
notifier, a11yprobe, samples) is signed with the committed debug keystore. Building and test helpers: `docs/BUILDING.md`.
The previous report is `docs/history/STATUS-r16.md`.

## What the build does
- **Home:** favourites list, reached by a Home press; legibility veil; with the defaults the favourites sit low (last row at 90 % of the screen height) and grow upward; a set top-area height places them below the top area.
- **Top area:** nothing, clock and date, clock + date + agenda (next 3 events), or one widget; automatic or set height with a snap point.
- **Weather (off by default):** Open-Meteo (MET Norway fallback, only with a build-time `projectUrl`) for a named place or the coarse device location; at most one automatic refresh per 30 min while Home is in front; faded after 1 h (grey symbol, light number), hidden after 6 h. **New (006 A):** the weather card has "Refresh": one primary-only request at most every 5 minutes, otherwise no request; a short per-condition animation of the symbol when it answers (clear, clouds, rain, snow, thunder, night, unknown), a quiet pulse while it works, a Home message when it fails. Automatic refreshes don't animate; animations off: the value simply updates.
- **Media controls (new, 006 B):** while an app plays (and notification access is granted), a slim card above the favourites with artwork, title, artist and previous / play-pause / next (previous and next only when supported); tap elsewhere opens the app; stays 10 min after a pause; the most recently started session wins. Setting "Media controls on Home" (on) in the Notifications group.
- **Agenda, letter strip, app list, favourites, search, dot button, notifications, settings, look and motion, accessibility:** as in round 16 (see DECISIONS), plus this round's fixes below.
- **Tools:** `:samples`, debug `:notifier` (notifications, test calendar, test widgets, **media sessions A/B**), `:a11yprobe`, the weather stand-in, the traffic observer, scripts in `tools/`, unit tests.

## This round's items
Emulator: Android 14, 1080x2400, 400 dpi, gesture navigation unless stated. Evidence: `docs/screenshots/006/` (task 006) and
`docs/screenshots/r17/` (QA fixes).

### Task 006
| Criterion | State | Evidence / notes |
|---|---|---|
| T1 manual refresh: one primary request, no fallback, animation; second within 5 min: no request, animation | pass | stand-in log: 1 `openmeteo`, 0 `metno`; `WeirNet` "manual: within the limit, no request" on the second, animation in both (frames in `wx-anim-groups-sheet.png`, first row) |
| T2 four or more condition groups | pass | clear, rain, snow, cloudy, thunder from the stand-in (codes 0, 61, 71, 3, 95), each moves differently: `wx-anim-groups-sheet.png` (one row per group, 6 fps frames from 4 s recordings kept in /tmp) |
| T3 primary blocked: no fallback, sign, value kept, Home usable | pass | stand-in log 1 `openmeteo` only, `wx-T3-primary-failed-snack.png`; a tap on a favourite during it launched the app |
| T4 animations off: no animation; touch during animation acts at once | pass | animator scales 0 (and force-RTL): 2 changed frames in a 3 s recording (the value update); with animations on a tap 0.3 s after the request launched the favourite |
| T5 automatic attempts unchanged | pass | refresh 30 s, Home shown every 14 s for 130 s: 5 requests at 30 s spacing (first + one per interval) |
| T6 element, controls reach the helper, tap opens it | pass (worker run) | `media-playing.png`; `NotifierMedia` log shows prev, pause, next, play; icon swaps; card tap opened the helper |
| T7 pause keeps it for the recorded time, stop removes it, track change updates | pass (worker run) | grace shortened to 12 s with the debug knob; `media-paused.png` |
| T8 no prev/next, no artwork/artist | pass (worker run) | `media-minimal.png` |
| T9 placement, nine favourites, automatic and set height | pass | `media-clock-auto-off.png` / `-on.png` (bottom edge unchanged), `media-height200-on.png` (favourites move down); my run with clock + weather + nine favourites: rows identical before/after |
| T10 no media preview, setting live, access revoked | pass (worker run) | `media-notif-no-preview.png`, `media-settings-on.png`, `media-settings-noaccess.png` |
| T11 two sessions: latest started shown | pass (worker run) | `media-two-sessions.png`; after stopping B, A came back |
| T12 RTL, 3-button, animations off, size steps | pass, 3-button by the worker only | `media-rtl-animoff-weather.png` (force-RTL + animations off, card and weather), `media-rtl.png`, `media-size0.png`, `media-size4.png`, `media-3button-noanim.png`; in my run the 3-button overlay did not appear without a framework restart |
| T13 cold start not slower (weather off, nothing playing) | pass within spread | see measurements; DECISIONS "Round 17 size and start-up" |

Recordings: the task asks for one short recording per animation group. Under the standing rule recordings stay out of the
repository: `/tmp/wx_{clear,rain,snow,cloudy,thunder}.mp4` (4 s each, screenrecord) showed the sun turning and swelling, drops
falling under the cloud, flakes drifting with a sway, the cloud drifting out and back, and two soft glows with a shake; the
frame sheet in the repository is made from them.

### QA FAILs
| Item | State | Evidence / notes |
|---|---|---|
| 001 38 hint after crossing back past nine | fixed | cause: the message sat at the bottom, behind the keyboard that comes back after the options sheet (seen once while the keyboard was still animating). Now above the search field. 8 → 9 → 10: hint; then 3 x (remove to 9, add): hint 3 of 3 (`HomeSnack` debug log); `qa-001-38-hint-above-keyboard.png` |
| 005 T11 first swipe up ~1 s after a cold start under load | fixed | load: 4-6 busy host processes (`/tmp/burn.sh`). Old build 465a291: sheet 6, menu 4 of 10 at 1.0 s. Cause (debug log): the down was handled ~1 s late, then the release came with no moves; the held time read as a long press. This build: 20 of 20 sheets at 1.0 s under 6 busy processes (down handled 460-545 ms late in 15 of the 20), plus 10 of 10 under 4; unit test `lateDownThenReleaseWithoutMovesIsASwipe` |
| 06 §9 items 1 and 4, end-of-list block | fixed | cause: an app with two app-list rows only had its first row updated. `qa-06s9-endblock-previews-post-update-cancel.png`: post → "EndA", second post → "EndB" on all three rows, cancel → gone |

### QA observations (r13, r14)
| Item | State | Evidence / notes |
|---|---|---|
| Right swipe from x 100-150 on a row opened the app list | fixed | second edge waits for intent; `qa-second-edge-right-swipe-x100-x150-panel-x40-nothing.png` (x 100 and 150 open the panel); vertical drag and tap at x 40 still open the list (checked) |
| Agenda sheet ends on a half-cut row (3-button, large sizes) | fixed, gesture navigation checked | `qa-agenda-sheet-whole-rows-step4.png` (step 4: ends on a whole row with a fade); 3-button not driven |
| Faded weather too much like fresh | fixed | grey symbol, light number, alpha 0.5 (code; not photographed in the faded state) |
| Hint over keyboard / system style | fixed | see 001 38 (it is the launcher's own pill) |
| Picker narrow column, "Messag/es" | changed, not re-photographed | rows gain about 125 px (estimate from the paddings; second edge 44 dp and 24 dp extra room in the picker) |
| Picker hint in English in Hebrew | fixed (code) | hint set at every opening; not re-run in Hebrew |
| Bright halo hidden by the menu | changed | it reaches most of its size within ~120 ms; not re-recorded |
| Second edge band only y 1880-2345 (part 2 visual 4) | not reproduced | left-edge taps and drags at y 1500-1900 opened the list in this build (`hits()` uses the full band on the second edge); see the r17 screenshots |
| Options sheet scrim ramps with animations off | fixed | two captures 0.6 s apart: identical brightness from the first |
| Agenda tap area at step 4 | fixed (code) | whole top-area width at the agenda's height |
| App list from the dot opened at the end block | fixed (code) | always opens at the top |
| Back from App info returned to Home | fixed | Back returned to the app list (checked) |
| Wrong-type preference crash loop | fixed (code) | default used instead |
| Lock message fades quickly | changed | 9 s; spoken with its control |
| Settings reopens at old scroll position | fixed (code) | opens fresh from Home |
| Indicator style spoke the text | fixed (code) | "has notifications" only |
| Snooze without confirmation | fixed (code) | "Snoozed for 1 minute" |
| Very fast slide overshoot | changed, not reproducible here | unbuffered dispatch; needs 20 px/ms injection |
| Gesture-exclusion band (platform 200 dp cap) | by platform | DECISIONS |
| 3.4 s wallpaper-only first launch | not changed | answer 007 §3 (hint and strip appear together once the apps are known) |
| Keyboard covers lower search sections | not changed | results end above the field and scroll; web row last (answer 004 item 1) |
| Reply has no separate "sent" sign | not changed | the "Sent" toast exists; QA saw the app's update as the sign |
| Short sideways drag on the expand column starts a swipe | not changed | a drag past a third of the row is a swipe by the released rule |

Right-to-left was checked with the platform's force-RTL option (`setprop debug.force_rtl true`; `settings put global
debug.force_rtl 1` alone did not take effect on this image), then set back.

## Open or unverified items
| Item | Source | State | Notes |
|---|---|---|---|
| Media card on a locked screen | 006 B3 | unverified | hidden while the keyguard is locked (code); no lock screen set on the image |
| 3-button navigation for this round's changes | 006 T12, QA | partly | the worker's media run only; the overlay needs a framework restart here |
| Hebrew for new text | owner 2026-11-17 | by decision | new strings fall back to English in Hebrew |
| Real weather services, real device location | 005 | not verifiable here | stand-in and mock provider only |
| Live change of the system language | 005 T8/T17 | partly | per-app language and force-RTL only |
| Haptic tick at the snap point, touch during the strip fade-in | 007 | not verifiable | emulator |
| Work-profile calendars | 005 C3 | left out | DECISIONS |
| Heads-up room on other system UIs | 007 §1 | unverified | emulator image only |
| Expand chevron as its own accessibility node | QA r10 | open by choice | QUESTIONS 4 |
| Gesture-exclusion rectangles | 02, 05 | by platform | 200 dp per edge |
| Android 8-9 | 01 | unverified | no ICU transliteration there |
| Not built | specs | by choice | swipe-down-to-close on search, extra store row with matches, suggested replies, picture thumbnails, custom dot text |

## Latest measurements (round 17)
Emulator `phone`, 5 favourites, top area "Nothing", weather off, nothing playing, notification access granted (media setting
on by default). Before = 465a291, after = this round; debug APKs, interleaved.

| | before | after |
|---|---|---|
| "Displayed" (ms, 20 runs each, 4 blocks of 5 alternating): median (min-max) | 325 (310-343) | 331.5 (323-345) |
| same, second pair of blocks only | 330 | 328.5 |
| `tools/r14_cold.sh` 3 cycles x 5: first draw, per-cycle medians | 218 / 232 / 226 | 235 / 235 / 226 |
| favourites, strip and dot in final look, per-cycle medians | 596 / 577 / 566 | 589 / 563 / 573 |

- **Memory (TOTAL PSS 15 s after Home, 3 samples):** before 194.7 / 116.7 / 116.1 MB, after 178.4 / 116.3 / 119.6 MB (first sample after install is an outlier in both): equal.
- **APK size:** release 2,903,582 bytes (465a291: 2,869,742; +33.8 KB for task 006, reason in DECISIONS); debug 4,241,613 bytes (incremental build).

## Evidence
Key screenshots are under `docs/screenshots/`, one folder per round or task (`006/` task 006, `r17/` this round's QA fixes,
`r16/` the previous round). Older reports, the decision log, answered questions and worker notes are in `docs/history/`.
