# Round 14: answer 007 (favourites low, height snap, first-launch fade) and QA round 10 part 3 (build 7863c2c)

Build: `gradle assembleDebug testDebugUnitTest lintDebug` passes on the merged master (the wrapper cannot fetch Gradle here: use the installed `gradle`; daemons stopped at the end). App, notifier, a11yprobe and samples are signed with the committed debug keystore (checked with `apksigner verify`: SHA-256 `9087ae59...3230c`, one v2 signer each). Worked alone (no workers, one emulator). Evidence: `docs/screenshots/r14/`; scripts `tools/r14_*.sh`.
Emulator notes: system language English (en-IL: only en-IL could be added through the language screen), Hebrew checked as the launcher's app language and, for U1/U2, as the system language; 3-button navigation needed `qemu.hw.mainkeys=0` plus a framework restart to get a bar (without it the image has no navigation bar at all, so the earlier screenshots in `u1-*-favourites.png` have none; the `-3button` ones do). Animation scales were 0 at the start of the session and were set to 1 for the motion checks, 0 for the animations-off checks.

## Cold start (before = 92dbc49 = `/tmp/base.apk`, after = this round; `tools/r14_cold.sh`, 7 favourites, 3 interleaved cycles of 5 runs per build, same emulator, host loaded by the QA team; ms after Home press; raw: `docs/worker-notes/r14-cold/`)
| pooled median of 15 runs | before | after |
|---|---|---|
| firstDraw | 444 | 441 |
| favsReveal | 619 | 614 |
| entriesLoaded | 795 | 683 |
| favourites in their final look (recording) | 830 | 863 |
Not slower: first draw and reveal are equal; the final look differs by 33 ms, inside the run-to-run spread (cycle ranges 763-1089 ms). A first version read the system UI's resources on the main thread at every layout; the first cycle showed firstDraw +30 ms, so the read moved to a worker thread started 1.5 s after Home (`HeadsUp.preload`) and the layout uses the same values as fallbacks until then.

## Per-item table
V-E = verified on emulator, V-U = verified by unit test, N = not verifiable here (reason given).
| Item | What changed | Status |
|---|---|---|
| U1 favourites low, bottom edge at 90 %, growing upward, nine fit | `layoutFavs`: automatic height = low placement (`stackFromEnd`, bottom padding to 90 % of the full screen height or just above the dot button, `LowPlacement`) | V-E (3, 6, 9 favourites: the last row ends at y 2160 = 90 % every time, icons 2054-2139; `u1-{3,6,9}-favourites.png`; Hebrew `-he`; 3-button `-3button`: last row above the dot button's band; launcher language Hebrew); V-U (`R14PlacementTest`) |
| U2 heads-up does not cover the first row | `HeadsUp` (system UI's `heads_up_status_bar_padding` + `notification_min_height` + 8 dp margin = 320 px); test helper scenario `headsup` | V-E (`u2-headsup-16-favourites.png`: card 80-286 px, first row from 320, icon 340; Hebrew `-he`). N: other system UIs and font scales (see QUESTIONS) |
| U3 none / larger / back to automatic, restart, three favourites with a set height | set height = old placement; automatic = low; slide between them from the first row's expected top | V-E (`u3-u4-u6-heights.png`: 0, 300, clock at 60, 106, 140 dp; restart: settings are stored values as before; automatic again = U1 screenshots); N: the restart itself was not driven separately (stored preference, unchanged path) |
| U4 clock with the default: favourites still end at 90 % | upper limit = clock's automatic height | V-E (`u3-u4-u6-heights.png`, Hebrew launcher + 3-button `u4-clock-launcher-he-3button.png`) |
| U5 snap at the clock's full height | `HeightSnap` (+-10 dp), slider in 1 dp steps with a tick mark, label "106 dp · Clock's full height", haptic tick | V-E (`snap-slider.mp4`: 65, 70, 75, 80, 85, 91, then 106 for 6 frames, then 121, 127 ...; `snap-slider-past.png` 219 dp kept); V-U (`R14PlacementTest`); N: the haptic tick cannot be felt on the emulator; the kept height after restart is the stored preference |
| U6 clock inside the area, never over a favourite | clock scaled/clipped to the area; clipped to the first row's top while the favourites slide | V-E (`u3-u4-u6-heights.png` at 60 dp: scaled clock, rows below; `top-nothing-to-clock-9fav.mp4`) |
| U7 fresh install: strip not drawn until usable, fades in, touch works | provisional strip removed; Home not held for the list; strip and hint fade in over 220 ms | V-E (`fresh-launch.mp4`: 50 samples in the personal and the work profile (created with `pm create-user --profileOf 0 --managed`), data cleared: Home without strip, strip fades in over 4 recorded frames about 1.0 s later; `fresh-launch-animations-off.mp4`: one step; taps 1.5-2.2 s after Home open the list at P (`fresh-touch-after-strip-appears.png`), a tap 0.8-1.2 s after Home, before the strip exists, does nothing). N: a touch during the fade itself (4 frames, 130 ms) could not be timed with `input tap` |
| U8 normal cold start: strip from the first frame | cached letters unchanged | V-E (cold start table above; strip and favourites in the same frame in the recordings) |
| QA r10 FAIL: times keep the old language after a live switch | `refreshTimes()` in `onConfigurationChanged` | V-E for a live per-app language change, same pid, both directions (`live-language-switch-times.png`: "עכשיו" then "now"). N: a live change of the SYSTEM language (not scriptable here; same `onConfigurationChanged` path); the old build was not re-run to see the failure |
| Visual 1 row empty during a dismissal | icon and label return at once, only the dismissed text stays hidden | V-E (`dismissal-row.mp4`, `dismissal-row-frames.png`: no frame with an empty row) |
| Visual 2 clock over the first favourite / reorder overlap | top area clipped to the first row's top during the slide; a row that moves more than 1.5 rows fades in at its new place | V-E for the top area (`top-nothing-to-clock-9fav.mp4`; with nine favourites the list does not move in the low placement, so the clock fades in with no overlap); reorder: code only, N: no reorder drag was driven this round |
| Visual 3 faint cross after a slowed panel close | symbol drawn only on the side last moved to | N: needs animator scale 10 and a Back at the right moment; not reproduced here, change is by reading the code |
| Usability 1 times in the old language | same as the FAIL | as above |
| Usability 2 heads-up over the first favourite | answered by U2 for the default layout; system window otherwise | V-E (U2 screenshot) |
| Usability 3 chevron not a node | unchanged by choice, QUESTIONS 3 | N |
| Everything else in qa-r10-part3 (PASS items) | not touched except through the paths above; build, unit tests, lint pass | V-U (293 tests) |

# Round 13: QA round 9 parts 1 and 2 on builds e2f8bce and 845b127 (2026-11-17)

Build: `gradle assembleDebug testDebugUnitTest lintDebug` passes on the merged master (wrapper cannot fetch Gradle here; Gradle daemons stopped at the end). App, notifier, a11yprobe and samples are signed with the committed debug keystore (signing config unchanged).
Workers: **r13-list** (006 S2/S4, provisional strip, strip vanishing, 003 T2, grey icons, list usability) and **r13-home** (T14 widget, picker indicator, cut-off names, bidi "#Tags", picker touch area, top-area heights, halos). Two emulators at most. Lead: merge (only DECISIONS.md conflicted, both sides appended), merged-build re-checks, cold start, docs.
Notes: `docs/worker-notes/r13-list.md`, `r13-home.md`, raw runs in `r13-list-raw/`, `r13-home-raw/`. Screenshots and recordings: `docs/screenshots/r13/{list,home,lead}/` (`list/`: scrubbing onto the more marker before/after, cold start with the strip, fresh-install touch; `lead/`: merged-build runs).
All lead re-runs on the merged build were done with the emulator's system language Hebrew (the earlier worker's setting could not be reset to English here; the English runs are the workers' on their branches). 3-button navigation and animations off: workers' runs (list: S2, S4, T2; home: picker, menu).

## Cold start (before = 7863c2c, after = merged; `tools/coldstart.sh`, 7 favourites, 2 interleaved cycles of 5 runs per build, same emulator, host heavily loaded; ms after Home press)
| | 7863c2c cycle 1 / 2 | merged cycle 1 / 2 |
|---|---|---|
| favourites drawn (median, recording) | 656 / 659 | 648 / 670 |
| entriesLoaded (median, log) | 605 / 739 | 589 / 588 |
| strip stable (median, recording; later = it went missing in between) | 941 / 939 | 548 / 561 |
Not slower. The workers' own larger runs (36 per build for the list worker; 2x6 for the home worker, firstDraw medians within noise) are in their notes. "Strip stable" is much earlier because the strip no longer disappears.

## Merged-build re-checks (lead, `docs/screenshots/r13/lead/`)
- Strip vanishing: 18 of 18 cold starts (10 + 8) with no frame gap (`r13_gap.py`); the old build had gaps in 14 of 15 (list worker).
- 006 S4 more marker: 6 of 6 runs (Z to the more marker, then lift): the extra section is at its final place from the first frame after the move (`s4-2-frames.png`, y 1214 for the Z section, 1068 for the extra section and no other value).
- 006 S2: install and removal of three packages while holding M: only M shown in every screenshot, other sections return after the lift (`s2-strip.png`).
- 004 T14 widget: Digital, automatic height 5 of 5, 120 dp 5 of 5 (`widget-auto/`, `widget-120/`).
- Picker indicator, Hebrew, both edges: beside the strip on the touched edge, centre side (`merged-picker-*-hebrew.png`). In right-to-left the right-edge indicator partly covers the icon of the row at the finger's height; it floats over rows by design (02 §5).

## Per-item table
V-E = verified on emulator, V-U = verified by unit test, N = not verifiable here.
| Report item | Cause / change | Status |
|---|---|---|
| 006 S2 / §2: other sections visible after a package change while scrubbing | A changed model was applied with animated inserts during the scrub (item animator alpha overrode the hidden rows; rows without a position counted as shown). Model held until release; rows without a position hidden during a spotlight | V-E (7 of 7 + 3 of 3 Hebrew/3-button/no-anim on the branch; 3 packages on the merged build). Adjacent L/N sections not separately screenshotted |
| 006 S4 jump onto the more marker | The more marker now always uses the list-at-end position | V-E (8 of 8 + 4 of 4 3-button/no-anim + 3 of 3 Hebrew, merged 6 of 6); V-U (`SectionPlacementTest`) |
| 004 T14 widget empty | Widget size was only pushed from `onSizeChanged` (never fires when the size is unchanged, so the clock app saw 0x0). Pushed on creation, layout and size change | V-E (12 of 12 + 25 of 25 on branch, 10 of 10 merged; Analog and test widgets once each) and V-U (`TopAreaSizeTest`). One unexplained empty run out of the first 12, not seen in 25 later runs: not proven gone. 3-button widget flow N |
| 003 T2 both edges on | Band shortened above the button on both edges; now only on the edge the button shares | V-E (glyph extent in 5 configurations, gesture, 3-button, Hebrew). Exclusion rects N (cannot be dumped on this image) |
| 02 §1/§2 provisional strip untouchable (F1) *(superseded in round 14: no provisional strip any more)* | Chosen: the strip works from the moment it is drawn (`inert` removed; touch uses the cached-letters path, a letter without apps leads to the next section). DECISIONS "Round 13 (list)" | V-E (first touch processed before the list loaded in 3 of 3 fresh installs) and V-U (`stripIndexAfter`). Latency from the first drawn frame not measurable (`input tap` start-up) |
| 02 §5 / 004 B1 picker indicator (F2) | `indicatorBesideStrip`: beside the strip on the touched edge, centre side, mirrored, RTL; DECISIONS entry corrected | V-E (English and Hebrew, both edges, 3-button, animations off; merged Hebrew) |
| Strip vanishing on cold start (part 2 visual 1) | `warmUp()` set the visible strip to alpha 0.004 for 330 ms; now a hidden twin view | V-E (0 gaps in 17 + 18 cold starts; before 14 of 15 had one) |
| Cut-off names, menu (Hebrew "Pause or resume work ap…") | Value text wraps up to 2 lines (200 dp max); checked at font scale 1.5 | V-E |
| Cut-off picker name "Pull down" once (visual 2) | Not reproduced (0 of 12 `pm clear` first opens). Guard: a row whose name layout is taller than its view is re-measured once per bind | Guard V-E only; original failure **not proven fixed** |
| "#Tags" shown as "Tags#" in RTL (visual 4) | Locale direction forced RTL on labels; `LabelDirection` lets the first strong letter decide (picker rows, menu value); app list and search already correct | V-E (before/after Hebrew) and V-U |
| Grey placeholder icons after pausing the work profile (visual 5) | Probable cause: availability callbacks evicted icons shared by package name. Availability no longer evicts; failed loads retry after 1, 2, 3 s | V-E for the new build (12 of 12 toggles, 10 of 10 open-after-toggle); the original failure was not reproduced on the old build either: **not proven fixed** |
| Usability: sections return 0.1-0.2 s after the lift | Decelerating 140 ms return | V-E partly: real delay not resolvable from the emulator's sparse recording frames |
| Usability: strip on the left, sections centred higher | Sections centred in the whole area as with the strip on the right; room for the button kept | V-E |
| Usability: extra-section order of entries enabled within a second | Each returning package gets its own arrival time | V-E and V-U |
| Usability (part 2): picker touch area beside the rows | Kept: the 190 px is the strip's touch area (spec 02, 004 B1); row start padding 24 to 12 dp | V-E; decision in DECISIONS |
| Usability: Camera (Hebrew label) in M | Spec 01 transliterates Hebrew; unchanged | N (by design) |
| Usability 4 (part 1): top-area set heights 1-52 dp | Set heights honoured; clock scales 30-100 %, not drawn below about 32 dp | V-E (4, 28, 40, 56, 120 dp, automatic) |
| 05 criterion 24 halos | Sizes already matched; gradient now keeps 55 % opacity to 70 % of the ring so the bright halo reads larger | V-E at animator scale 8 only (400 dpi clear; 560 dpi inconclusive); at normal speed the menu covers it after 100-150 ms (answer 002 allows). V-U `HaloSizeTest` |
| Part 1: 78 other PASS items (006 S1/S3/S5/S7, 004 T7-T13, T15-T19, task 001) and part 2 PASS items (006 S1/S6, 004 T1-T6, 05, 003 T1-T17) | Not changed except through the paths above; cold start, strip, scrub and picker re-run on the merged build | V-E for touched paths; the rest covered by `testDebugUnitTest` and earlier QA passes |
| Signing | unchanged | V-E: debug keystore for all APKs |

Known gaps: the originals of "Pull down" cut, grey icons and the single empty widget run did not reproduce; gesture-exclusion rects cannot be dumped here; no English re-run of the lead checks on the merged build (the emulator stayed in Hebrew).

# Round 12: QA round 9 (parts 3 and 4) on build e2f8bce (2026-11-17)

Build: `gradle assembleDebug testDebugUnitTest lintDebug` passes on the merged master (the wrapper cannot fetch Gradle here; `./gradlew --stop` / `gradle --stop` run at the end). App, notifier, a11yprobe and samples are signed with the committed debug keystore (unchanged signing config).
Workers: **r12-rows** (swipe, a11y actions, dismissal visual, indicator, relative times, Hebrew times, heads-up note) and **r12-home** (top-area motion, reorder motion, T52 call button, per-app language with settings in the background). Lead: merge, merged-build re-checks, cold start, docs.
Notes: `docs/worker-notes/r12-rows.md`, `r12-home.md`, raw lead runs in `docs/worker-notes/r12-lead/`. Screenshots/recordings: `docs/screenshots/r12/{rows,home,lead}/`. Worker sections follow at the end of this file.

## Cold start (merged vs 845b127, same emulator, interleaved 2 x 6 runs each, `tools/coldstart.sh`, 7 favourites; ms)
| | firstDraw median | favsReveal | stripDrawn | entriesLoaded |
|---|---|---|---|---|
| 845b127 (cycle 1 / 2) | 232 / 232 | 174 / 170 | 257 / 250 | 403 / 398 |
| merged (cycle 1 / 2) | 226 / 242 | 164 / 184 | 251 / 272 | 388 / 406 |
Not slower within the noise (ranges overlap in both cycles). The workers' own before/after runs: r12-home react median 2084 to 2050 ms, r12-rows first draw about 200-233 ms both ways.

## Merged-build re-run of the first-swipe proof (the merge touches HomeActivity)
No logging in the build; result read from the UI (panel node count) / the shade (`tools/` style script kept in `docs/worker-notes/r12-lead/`). Force-stop, Home, wait 3-10 s random, first input is the injected swipe on the Notifier favourite; system language Hebrew (swipe directions are screen directions).
| Swipe | 845b127 (unfixed) | merged |
|---|---|---|
| right 200 ms (opens panel) | 0 of 6 | 22 of 22 |
| left 200 ms (dismisses) | 0 of 6 | 22 of 22 |
| right / left 400 ms | - | 5 of 5 / 5 of 5 |
| right / left 900 ms | - | 5 of 5 / 5 of 5 |
Worker runs (final build, English, incl. panel entries, app-list rows, 3-button, animations off): see r12-rows.md. T27 recordings on the merged build (English): `docs/screenshots/r12/lead/merged-nothing-to-clock*.{mp4,png}`, `merged-clock-to-nothing*.{mp4,png}` (settings -> Top area -> Back: first Home frame is the old layout, the favourites then slide, no jump to an empty band).

## Per-item table
V-E = verified on emulator, V-U = verified by unit test, N = not verifiable here.
| Report item | Cause / change | Status |
|---|---|---|
| 004 T27 top area (Clock to Nothing, Nothing to Clock, from settings seen on return, height change) | New content was built while Home was covered and a deferred layout ran unanimated. Swap now waits until Home is back; old look fades out as a picture, new content fades in, favourites/hint cards slide (spring, 220 ms); instant with animations off; nothing animates on a cold start | V-E (recordings and frame strips r12/home and r12/lead; Hebrew, 3-button, animations off). Widget content: N (no widget host on the image). Emulator frame rate leaves 1-2 intermediate frames at normal speed; all steps visible at animator scale 4 |
| 004 D2 reorder (not checked by QA) | Reorder screen switched visibility at once. Now rises/fades in with Home fading under it, fades out with touches passing through; drag, drop and return already animated | V-E (r12/home reorder recordings, animations off, Hebrew, 3-button) |
| 003 B06.1 / T21-T22 first fast swipe after a start | Main thread stalls 0.4-0.9 s after the first drag frame, so the touch ends as one late MOVE plus an UP at the far end: the swipe ignored the UP's position, and a DOWN-UP without MOVE was turned into CANCEL; second cause: notification listener connects, drops and reconnects within 0.5 s and the store cleared previews at once. Judged from the UP, listener-clear grace 1.2 s, gesture survives a preview flicker; `SwipeRule` | V-E (table above: 0 of 40 before, 84 of 84 + merged 54 of 54 after) and V-U (`SwipeRuleTest`). One app-list right swipe miss in 59 (wait 8 s, no event log): cause unknown |
| 06 §6 app-list rows lost screen-reader actions | Reproduced with a stress script (7 of 9 reps lost them on the unfixed build; once lost stays lost in that process); consistent with RecyclerView's per-item delegate replacing the row's delegate after a service starts (mechanism not proven). Actions are now view-level overrides computed at query time, and the row notifies when its action set changes | V-E (32 of 32 stress reps with both actions). N: performing the actions through the probe on the final build (probe stopped answering after a framework restart) and the 20-minute background run |
| 003 T52 first tap on call button | Not reproduced in 59 fresh installs of the unfixed code. Two mechanisms removed: contact rows were discarded and rebuilt on same-text refreshes (rows missing about 0.35 s twice right after the permission grant); call-permission request waited for a number lookup (dialog up to 3.0 s after the tap). Request now made in the tap | V-E for the fixed build (30 of 30 fresh installs with delays 0.5-3 s, 12 of 12 tapped as soon as the icon showed; T53/T54 re-checked) and V-U (kept-rows test). The original failure itself is **not proven fixed** (not reproduced); see QUESTIONS round 12 |
| Relative time of the favourite row lags the panel | Row refreshed on the wall-clock minute tick, panel computed on open. One timer at the earliest change among rows and panel entries (`RelativeTime.nextChange`) | V-E (7-minute sampling: row and panel change within 2 ms) and V-U |
| "now"/"1m" in Latin under Hebrew | Added `values-iw` ("עכשיו", "N דק׳", "N ש׳", "N י׳") with direction marks | V-E (Hebrew system language and app language: row, panel; the merged build also shows "עכשיו" in the Hebrew run above) and V-U |
| Leftover "now" after a dismissal | The exit stopped at minus one row width while the time sits at the row's end edge; exit now travels 1.25 row widths | V-E (slowed recording before/after, animations off) |
| Swipe indicator flickers when re-crossing the commit point | Spring overshoot pushed emphasis to about 1.04: `blend()` wrapped the alpha byte and ring alpha went to 0. Clamped | V-E (3 staged drags on the final build, frame strips) |
| Part 4 usability 1: per-app language fails with settings in the background | Settings task had type standard, Home's task type home: "Can't change activity type once set". Settings now start through `Intents.settings()` (HOME category) | V-E (12 changes, no exception). N: in-app Language row (none exists), system App-languages page does not open on this image |
| Part 3 usability 3: heads-up cards over the first favourite | System window above ours; nothing the launcher can legitimately change. Decision text re-confirmed | N (by design, DECISIONS Round 8 home + Round 12 rows) |
| Spec 06 criteria 1-40, 003 T21-T43, 004 T20-T23, spec 07, 003 T44-T60 (other items) | Passed in QA; the merged code paths touched (rows, search state, top area, settings launch) were re-run by the workers | V-E for the touched paths; the rest unchanged, covered by unit tests (`testDebugUnitTest`) |
| Signing | unchanged | V-E: all APKs signed with the committed debug keystore |

Known gaps: T52 original failure not reproduced; Size-step change still recreates Home (no slide); the settings task is not listed in Recents; the emulator was left in Hebrew system language by a worker's run (a lead run used it for the Hebrew checks).

# Round 11: QA round 8 part 2 (2026-11-17)

Build: `gradle assembleDebug testDebugUnitTest lintDebug` (wrapper cannot fetch Gradle here; `./gradlew --stop` run at the end) passes; app, notifier, probe and samples signed with the committed debug keystore.
Worked alone (no workers), one emulator. The report was tested on 9599b3c; checked against master e2f8bce first: F1, visual 1, visual 2 and the usability item 1 were still present; every numbered item (004 T1-T6, spec 05, 003 T1-T17) passed there and is untouched by the changes.
Screenshots: `docs/screenshots/r11/`.

| Report item | Change | Status |
|---|---|---|
| F1 picker keeps old row layout after strip side / both-edges change | `DotPicker.applyStripSettings()` (scrubber + padding together) on open and from Home's settings observer | **Verified on emulator**: right+both, then side Left (live, no restart): `picker-right-both.png`, `picker-left-both-live.png`; both edges off (live): `picker-left-single-live.png`; spotlight with the left strip (answer 006 S6, M section only): `picker-spotlight-left.png`; Hebrew system language + 3-button navigation + animations off: `picker-he-3button-noanim.png`, `picker-he-3button-end.png` |
| Visual 1 truncated "Pause or resume work a..." | action names up to 2 lines; rows now 190-890 px | Verified on emulator for the two-line wrap ("Pull down notifications", "Open launcher settings"). The real "Pause or resume work apps" row needs a work profile: not created this round (N: no work profile set up), same code path |
| Visual 2 strip missing after fresh install | provisional untouchable strip until the list is loaded (DECISIONS r11) | Reproduced in logs, not as a lasting absence: old build, loaded emulator: strip drawn 1.4-2.6 s after Home (3 of 3 logged runs; screenshots 2 s after Home showed no strip in 2 of 6); unloaded 12 of 12 runs had it within 2 s. New build: strip drawn at the reveal in 6 of 6 logged runs; about 55 fresh installs in total (uninstall, install, Home) across the session. The original "never drawn" case was seen only once by QA and did not recur. Verified on emulator (logs + screenshots) |
| Usability 1 taps at x 0-180 on picker rows scroll | rows clear the touch area on both edges | Verified on emulator by layout (rows start at x 190; nothing drawn under the strip area). A tap at x 150 now lands on the strip by design |
| Usability 2 "no work profile" message < 1 s | not changed | N: spec gives no duration; the message is the system toast length. Not re-tested (no work profile created) |
| 004 T1-T6, 006 S6 | re-checked: T1/T2 strip scroll and top marker, spotlight S6 (screenshot), picker shows apps with shortcut controls (Maps, Messages) | Verified on emulator for T1, T2, T3 (controls on Maps/Messages only), S6; T4-T6 are long-press code, untouched, not re-run |
| Not verifiable here | no-flash torch message, T11 no-flash case | N: this image has a flash |

Known gaps: 3-button bar needed `setprop qemu.hw.mainkeys 0; stop; start` as root to render; the Hebrew run used `persist.sys.locale he-IL` the same way. Emulator killed and animations/locale restored afterwards.

# Round 8: QA rounds 7 and 8 feedback, answer 006 (2026-11-17)

Updated 2026-11-17. Build: `gradle assembleDebug test lint` (the wrapper cannot download Gradle in this sandbox; with network use `./gradlew ...`). Merged master:
`assembleDebug` (app, notifier, a11yprobe, samples), `testDebugUnitTest` and `lintDebug` pass. Every APK (app, notifier, a11yprobe, samples) is signed with the committed
debug keystore (SHA-256 9087ae59...3230c, checked with apksigner on the merged build). Workers: **notif** (crash, a11y, hint, times, indicator, edge clip, panel scroll, chevron swipe),
**list** (answer 006, second-edge indicator, newly-installed), **home** (clock, contrast, motion, reorder, start-up touches), **search** (spelling + automated check, RTL message rows,
spoken labels, store-row text). Lead: Hebrew/RTL groundwork (`Activity.syncLayoutDirection`, locale-derived direction), merges, deferral of the time listeners, final checks.
Worker notes: `docs/worker-notes/r8-*.md`; screenshots `docs/screenshots/r10/<notif|list|home|search|final>/`; recordings `r10/list/scrub-spotlight.mp4` (scrubbing and release, with
frame strips `frames-section-change.png`, `frames-release.png`).

## The four priority items
| | Result | Evidence |
|---|---|---|
| (a) crash with a notification arriving while a panel of >= 2 entries is open | Cause: item animations/predictive animations of the panel's RecyclerView during measure. Panel list now has no item animator and no predictive animations. **Verified on emulator**: 72 tries by the notif worker (EN gesture 36, Hebrew app language 18, 3-button 18; 2 to 5 entries, 0-2 swipe dismissals first, post right after open / during the open animation / 1.2 s later), 0 crashes, same pid each time. On the merged build: 36 tries (EN) + 30 tries (system Hebrew), 0 crashes, pid unchanged (`final/panel-stress-merged-36.log`, `final/panel-stress-merged-system-hebrew-30.log`, panel screenshots next to them). | r10/notif, r10/final |
| (b) Hebrew as system language not mirrored | Cause: after the launcher's own language was reset to the system default (and similar changes), `Configuration.layoutDirection` stayed left-to-right although the locale was Hebrew; the activity handles language changes itself, so the stale value reached the views. Direction is now taken from the locale and set on the window in `onCreate` and `onConfigurationChanged` (Home and Settings). **Verified on emulator (merged build)**: Hebrew system language cold start; app language he, en-US, then reset to default while running (RTL again at once, was the bug); 3-button navigation; animations off; settings screen. Switching the *system* language while the launcher runs was not driven (no scripted way); the same code path as the per-app switch handles it. | `final/he-*.png` |
| (c) panel entries lose screen-reader actions when a service starts after the panel was opened | Actions now come from the entry view's own overrides, not a delegate that RecyclerView replaces. **Verified on emulator** with `:a11yprobe`: before 4/4 lost, after 10/10 kept (reopen cases included). | r10/notif |
| (d) 12/24-hour and British spelling | Clock, favourite previews, app-list rows and the panel follow the system 12/24 setting and the locale and refresh on tick, time, zone, locale and setting change (unit tests + emulator). "Battery optimization" fixed; `SpellingTest` scans all values resources, the search titles/keywords and Kotlin string literals (fails with file and line, shown by inserting "Colour"). | r10/notif, r10/home, r10/search |

## Feedback items
Legend: E = verified on emulator, U = verified by unit test, N = not verifiable here (reason).
| Source | Item | Status |
|---|---|---|
| r8p3 FAIL 1 | panel crash | E (see (a)) |
| r8p3 FAIL 2 | Home hint returns | E + U (both variants) |
| r8p3 known | a11y actions | E |
| r8p3 visual 1 | indicator contrast over light wallpaper | E (light and dark areas); not re-checked on a dark favourite row |
| r8p3 visual 2 | row cut 50 px before the edge | E (EN and Hebrew, both directions) |
| r8p3 usability 1 | adding a favourite / top-area change show no motion | E (recorded frames for add, remove, Nothing to Clock); not run with animations off (code path skips motion) |
| r8p3 usability 2 | heads-up covers first favourite | Not changeable: system window, a top gap would break T12. Documented in DECISIONS; "Clock and date" or a top-area height avoids it. N |
| r8p3 usability 3, r8p1 usab. 1, r8p4 visual 2 | Hebrew system language / per-app reset not mirrored | E (see (b)) |
| r8p1 visual 1 | clock wraps in Hebrew 12 h | E (system and app language) |
| r8p1 visual 2 | clock clipped at small heights | E (32 dp, 60 dp) |
| r8p1 visual 3 | low contrast at top of Home | E (default, near-white, black wallpaper); preview band not re-checked |
| r8p1 visual 4 | indicator over rows from the second edge | E (Home and list, LTR and Hebrew) |
| r8p1 visual 5 | double space in widget list | U/code only (dialog not opened on the emulator) |
| r8p1 known | reorder screen scrolled past favourites | E |
| r8p1 known | wallpaper-only time before the reveal | **Not improved**: measured, no gain; the time is activity launch (about 200 ms) plus the first frame. Not slower (see cold start). |
| r8p1 known / r7p1 | "newly installed" differs between profiles | Not reproduced on the old code; likely cause fixed (stale callback, "became available" rule); E with a work profile (clock +4 days) + U. Cause not proven. |
| r8p4 T22 | British spelling | E + U (`SpellingTest`) |
| r8p4 T23, visual 1, 3 | preview times 12/24, clock lag, stale "now" | E + U |
| r8p4 known | RTL message rows swap name/time by script | E (Hebrew app language, Latin name, Hebrew name, number) |
| r8p4 known | spoken labels of contact/message rows, buttons | code only (no screen reader run on the search rows) N |
| r8p4 known | store-row setting description | text fixed (behaviour kept, DECISIONS) |
| r7p4 visual 2 | RTL long mixed query ellipsis | E for a long ASCII query in Hebrew; mixed Hebrew/Latin text not typeable by `input` N |
| r7p3 usab. 1, 2 | panel reopens scrolled; swipe on the chevron does nothing | E (still applied on master; fixed) |
| r7p4 other 1 | swipe down 1.0-1.5 s after start launches an app | Reproduced (15 of 20) and fixed: 0 of 30 launches after; the 5 swipes that opened nothing came before Home was ready (1.0 s). E |
| r7p4 other 2 | search stays open after a setting | Not reproduced in 24 runs; no code change. |
| r7p1 | reorder screen, wallpaper-only time, newly installed | see above |

## Answer 006
| | Status |
|---|---|
| S1 section gaps (24 dp x size step; `#`, extra section, action picker) | E (`r10/list/S1-*`) |
| S2 only the selected section, change within one frame | E (`S2-J-only`, `S2-M-only`, recording) |
| S3 short M section, release keeps position, neighbours return (100 ms fade) | E (`S3-M-release`, `frames-release.png`) |
| S4 more marker only extra section; favourites marker Home | E |
| S5 `#` and more release, no jump, no blank space | E |
| S6 action picker | E (`S6-picker-*`) |
| S7 setting off (default on, applies without restart) | E |
| placement maths | U (`SectionPlacementTest`) |
Merged build re-check: scrub and release in Hebrew (system and app language), 3-button navigation and animations off (`final/he-*`); S-criteria in English were checked by the list worker on its branch; the merge did not touch the list code except textual conflicts in `Stores.kt`.

## Cold start (merged vs 9599b3c, same emulator and data, alternating runs, `tools/coldstart.sh`, 7 favourites; ms after the launcher's process start markers)
| | 9599b3c | merged | notes |
|---|---|---|---|
| firstDraw (median of 5) | 156 | 165 | within the run-to-run spread (base 156-259) |
| favourites revealed | 112 | 116 | |
| reveal drawn | 161 | 172 | |
| entries loaded | 636 | 724 | about 80 ms later in the background; the screen is complete earlier |
Before this check the merge showed +20 ms firstDraw (the time listeners were registered in `onStart`); they are now registered 350 ms later. The home worker's own before/after (10 runs, `docs/worker-notes/r8-home-coldstart-*.txt`): reveal 688 vs 700 ms. Per branch (4 runs each) no single worker's branch was slower than base; `entriesLoaded` of the merge is the only number that stayed about 10 % higher. Raw: `docs/worker-notes/r8-coldstart-merged.txt`. Not slower for what the user sees; not faster either.

## Known gaps (round 8)
- Wallpaper-only time on cold start: unchanged (see above).
- System-language switch while the launcher runs was only exercised through the per-app language switch.
- Screen-reader wording of search rows, mixed-script query ellipsis and the widget label are code-only.
- The regression lists (task 001 19-34, T7-T10, spec 07) were exercised, not re-run criterion by criterion, on the merged build.
- Work-profile paused/unpaused flows were not re-run this round beyond the list worker's check.


# Status

Updated 2026-11-16 (round 7: task 004 merged). Build: `./gradlew assembleDebug test lint` (if the wrapper cannot fetch Gradle in a
restricted network, use an installed Gradle 8.14.3: `gradle assembleDebug test lint`). Sample apps: `:samples`; notification
test app: `:notifier` (debug only, broadcast `dev.cleanroom.notifier.CMD`).


# Round 7: task 004, owner's hands-on feedback (2026-11-16)

Lead groundwork first (settings + storage, size scaling `ui/UiScale`, motion helpers `ui/Motion`, `ScrubberView.bothEdges` stub), then three workers on `work/r7-dot`, `work/r7-home`, `work/r7-look`
(notes `docs/worker-notes/r7-*.md`, screenshots `docs/screenshots/004/<dot|home|look|final>/`). Merged without conflicts; the only lead change was `lint { disable += "MissingTranslation" }` (en-rGB overrides only 10 strings).
`gradle assembleDebug test lint` plus `:notifier`, `:samples`, `:a11yprobe` pass on the merged commit. All APKs signed with the committed debug keystore (`install -r` over the previous build worked).
Who did what: **dot** = part A, D2 and size for the picker and dot menu; **home** = B1-B5, top area, widget host, test widgets in `:notifier`; **look** = B6, part C, D1, D2 (panel, sheet, rows, favorites).
Test helper: `:notifier` has two app widgets (plain; with a configuration screen).

## Cold start before / after (`tools/coldstart.sh`, 5 runs, 7 favorites, same emulator; raw: `docs/worker-notes/r7-coldstart-before.txt`)
| ms after Home start (median of 5) | master before round 7 | merged round 7 |
|---|---|---|
| activityCreate | 724 | 496 |
| firstDraw | 1445 | 1019 |
| favorites revealed | 1990 | 1347 |
| entries loaded | 3150 | 1388 |
Not slower. Caveat: the "before" runs were taken while the shared host was busier (QA team running), so the gap is mostly host noise, not a speed-up; no extra start-up work was added (the size step is one `getInt` on the already loading prefs file).

## Task 004 criteria
| # | Status | Evidence (docs/screenshots/004/...) |
|---|---|---|
| T1 | verified on emulator | dot/t1-scrub-M |
| T2 | verified on emulator | dot/t2-top-marker |
| T3 | verified on emulator | dot/t3-search-notifier-no-chevron |
| T4 | verified on emulator + unit test | dot/t4-slide-far-up-runs-longpress-action |
| T5 | verified on emulator + unit test | dot/t5-hold-menu-while-away |
| T6 | verified on emulator + unit test | dot/t6-press-200ms-runs-longpress-action |
| T7 | verified on emulator (also merged build, and in Hebrew) | home/t7-left-edge-scrub, final/t7-left-edge-scrub, final/rtl-list-scrub |
| T8 | verified on emulator | home/t8-strip-left-right-edge |
| T9 | verified on emulator | home/t9-off-left-edge-no-strip, t9-off-own-edge-works |
| T10 | verified on emulator (29-item strip, pitch about 15.5 dp, all items reachable) | home/t7-left-edge-scrub, final/t7-left-edge-scrub |
| T11 | verified on emulator | home/t12-t11-favs-below-statusbar-aligned |
| T12 | verified on emulator (merged build too) | final/t12-top-empty-first-favorite-below-statusbar |
| T13 | verified on emulator (12 h and 24 h; date tap opens a calendar app only if one exists: the no-calendar case is by code only) | home/t13-* |
| T14 | verified on emulator (bind permission, configuration screen, widget works) with the notifier's test widgets | home/t14-* |
| T15 | verified on emulator (height changes, survives restart) | home/t15-height200-nothing, t15-height300-clock |
| T16 | verified on emulator (uninstall of the widget's app) | home/t16-after-uninstall |
| T17 | verified on emulator (gesture and 3-button navigation, merged build too) | home/t17-*, final/t17-home-on-home-search, final/3btn-home-on-home-search |
| T18 | verified on emulator | home/t18-* |
| T19 | verified on emulator | home/t19-* |
| T20 | verified on emulator (default 50.6 dp rows vs 44 dp; every step without restart) | look/t20-default-size-home, t20-size-largest-home-and-search |
| T21 | verified on emulator on the merged build (nine favorites, no scrolling, room to spare) | final/t21-nine-favorites-default |
| T22 | verified on emulator (en-US scan of all screens by the look worker; en-GB override checked) + resource scan | look/c1-en-GB-sheet |
| T23 | verified on emulator for the clock (12/24 h) and by unit test for the notification time forms; a notification old enough to show a clock time was not available on the emulator | home/t13-24h, look/t23-24h |
| T24 | verified on emulator (also Hebrew) | look/d1-dismiss-indicator-committed, d1-rtl-dismiss-indicator |
| T25 | verified on emulator | look/d1-panel-indicator-committed, d1-panel-open |
| T26 | verified on emulator | look/d1-panel-indicator-below-commit |
| T27 | verified on emulator by recording and frame strips for panel, swipe and picker; the options sheet, favorites add/remove/reorder and the top-area change were checked live but not recorded | look/d1-d2-swipe-and-panel, d2-panel-open-close-frames-83ms, dot/picker-open-tap |
| T28 | verified on emulator (picker tap while opening; panel Back while opening is by design: `close()` acts at once) | dot/t28-* |
| T29 | verified on emulator with animation scales 0 (panel, sheet, Back, list, search, strip); the dot picker and menu are instant by code path | look/t29-animations-off-panel-sheet-back, final/t29-anim-off-* |

Changed earlier criteria: task 001 criterion 44 withdrawn (replaced by T12, T15); 003 T18-T20 withdrawn (see A3); 05 criterion 21 applies again in full; task 001 criteria 30/31 re-checked by the look worker (Home/list/search stay a fade).
Final merged-build checks (`final/`): nine favorites at default size, left-edge strip, Home on Home in gesture and 3-button navigation, animations off (list and search), Hebrew Home and list.

## Known gaps (round 7)
Unit tests for the strip geometry were not added; picker strip mirrored drawing on the second edge was only checked via the shared view; the dot menu/picker animations-off case is by code path; B4 has no edit mode (settings are reached by a long press on the top area or from settings);
no calendar-less device to confirm "date tap does nothing"; screenshots for round 7 total about 53 MB.

# Round 6: QA round 6 fixes (2026-11-16)

Feedback: `qa-r6-part1..4`. The lead first merged the right-to-left foundation (strip on the physical edge named by the setting, mirrored rows), then four workers on
`work/r6-core`, `r6-dot`, `r6-notif`, `r6-search` (notes `docs/worker-notes/r6-*.md`, screenshots `docs/screenshots/r6/<worker>/`, merged-build checks `docs/screenshots/r6/merged/`).
Merge conflict only in `AppRepository.kt` (dot's reconcile hook vs core's loader rewrite; resolved by hand). `gradle assembleDebug test lint` plus `:notifier`, `:a11yprobe`, `:samples`: pass on the merged commit.
All APKs (app, notifier, probe, samples) are signed with the committed debug keystore.

## What changed per QA r6 item
* **Part 1 (task 001, 65 PASS)**: RTL strip on the wrong place (also in parts 2-4): fixed (foundation), rows/panels/settings mirrored; strip touch before entries loaded: skeleton list instead of a bare
  "Launcher settings" row; entries load faster (see numbers); hint card no longer lies over / receives taps for the first favourite; "newly installed" counted the same for both profiles
  (platform install time, decisions kept across disable/enable); 10th-favourite toast replaced by an own pill that clears the dot button; grey icons on first list opening (demand-first icon queue, disk icon cache).
  NOT fixed / only partly: wallpaper-only time before the reveal is unchanged on an idle host (~0.55-0.9 s; improved under CPU load); smoothness on a mid-range phone is not judgeable here.
* **Part 2 (spec 05, task 003 A)**: S1 (work assignment kept after its profile was removed) fixed and checked on the merged build (row cleared within 5 s of `pm remove-user`; unit tests); icon chooser no longer
  covers the button's spot; chooser spoken labels uniform; keyboard hidden before the lock explanation dialog; RTL dot panels mirrored. Not changed: quick-tap loss in the start-up window (no cheap safe change; the
  gesture code was fixed in round 5; the window is shorter only through the start-up work above).
* **Part 3 (spec 06, task 003 B)**: panel entries: standard Dismiss plus custom Channel settings / Snooze (the workers' probe already saw custom actions on the round 5 code, QA's did not: see QUESTIONS, so the
  change is a hedge, not a reproduced fix); panel ends above the dot button and the bar (not reproduced under the bar on our emulator: it already ended at y 2260); panel order stable while open; spoken labels
  ("Reply to Chat", progress text once); RTL header spacing/alignment; two RecyclerView crashes in the panel (reply in RTL, arrival at the top) fixed.
* **Part 4 (spec 07, task 003 C)**: RTL search field (clear control inside the field), all result rows follow layout direction with one icon column; gap between the field and the 3-button bar.
  The worker did not re-run the criteria list; see "Known gaps".

## Cold start before / after (this round, `tools/coldstart.sh`, interleaved base 172b040 vs merged build, same emulator, 5 runs x 2 cycles, idle host, 7 favourites, work profile + 53 sample packages)
| build | entries loaded (ms after Home start) | favourites+dot revealed (ms) |
|---|---|---|
| 172b040 | 1356 / 1388 (median per cycle) | 776 / 774 |
| merged | 645 / 618 | 877 / 776 |
Core's own A/B (about 1,050 rows, 25 favourites, 10 runs each): idle host reveal 558 -> 589 ms, entries 1420 -> 1390 ms; with 6 busy loops reveal 1634 -> 1442 ms, entries 3614 -> 3223 ms.
Reading: the entry list arrives about twice as fast with the smaller list and 11 % faster with the big one; the reveal (first visible favourites) is not faster on an idle host and the wallpaper-only time remains.
The recording analyser reports strip/favourites in the same frame 0 of 10 on the merged and the core build in this setup (core's own run: 7-9 of 10); not resolved.

## Final visual check of the merged build
Hebrew app locale: Home, app list (marker column at the strip side), search (field, rows, permission rows), dot menu, notification panel (reply, auto-group, 3-button navigation): `docs/screenshots/r6/merged/rtl-*.png`,
`3btn-rtl-*.png`. 3-button navigation: Home, search with the keyboard hidden (gap above the bar), notification panel above the dot button. S1 re-run on the merged build. Not re-run on the merged build: the
full criteria lists of parts 2-4 (worker runs are in the notes); screen reader probe actions; 255 cold-start crash series (notif worker: 50/50 without crash on its branch).

## Known gaps (round 6)
Wallpaper-only start; quick dot taps in the first 0.2 s after Home; spec 07 criteria were not re-run by the search worker; QA's screen-reader result for custom actions could not be reproduced; the settings screen text
alignment in RTL for English text is start-aligned only where the core worker changed it.

# Round 5: QA round 5 fixes and task 003 (2026-11-16)

Feedback: `qa-r5-part1..4`, task 003, answer 005. Workers: **r5-core** (task 001 feedback, name), **r5-dot** (part A, spec 05 feedback), **r5-notif**
(part B, spec 06 feedback, test notifier), **r5-search** (part C, spec 07 feedback); branches `work/r5-*`, notes `docs/worker-notes/r5-*.md`, screenshots
`docs/screenshots/003/` (task 003) and `docs/screenshots/r5/` (feedback). The lead did the groundwork first (all new settings, storage, settings rows,
name Weir), merged core, dot, notif, search (conflicts only in `strings.xml` and DECISIONS, both additive), and ran `gradle assembleDebug test lint`
(pass; also `:notifier` and `:a11yprobe`). Every APK (app, notifier, probe, samples) is signed with the committed debug keystore; `install -r` over the
previous build worked.

## What changed per QA r5 item
* Part 1 (task 001, all PASS): a strip touch before the entry list has loaded (even a quick tap) now opens the list at once and scrolls to that
  letter when the entries arrive (core; 10/10 quick taps and 10/10 1 s holds in the QA setting, 17 of 18 on the merged build: the miss was the first start after the
  emulator booted). Entry loading is cheaper (label normalisation). Not changed: the wallpaper-only time before the reveal and grey icons on the first
  list opening (both noted by QA as acceptable); no disk cache of the entries (stale data risk).
* Part 2 (spec 05): FAIL 16 fixed (gesture timing used the processing time of events; now `MotionEvent.eventTime`; 31/31 taps under load, 0 early long presses,
  12 of them delivered 100-400 ms late); S1 picker "Current" tag fixed; the options menu keeps the button's corner clear and "Hide the button" is no longer under it.
* Part 3 (spec 06): cold-start and PIN-unlock plain-then-jump fixed (reveal waits up to 600 ms for the first notification snapshot; rows keep their height under the
  keyguard; 12/12 cold starts and 20 unlocks without jump); burst of 20 shows only the final preview (250 ms quiet period, 700 ms cap; 13/13); Home is hidden from
  screen readers while the panel is open and panel entries have Dismiss, Channel settings and Snooze actions. Crash regression: 0 crashes in 105 cold starts
  (gesture navigation) + 60 with a work profile running.
* Part 4 (spec 07): FAIL 7 fixed (the "refused permanently" flag was cleared on every refresh; now an asked flag per permission; 12/12 contacts-row runs and 6/6 messages-row runs
  opened App info on the first tap); "No apps match" row aligned with the other rows (150 px, title at x 175).
* STATUS wording: the last-messages setting is DECISIONS round 2 item 7 plus the round 4 entry (earlier text said "DECISIONS 9" and, in the round 2 / task 002 sections,
  only "the last-messages list IS built"; it is built behind a setting, off by default).

## Task 003 by section
* A05.1-A05.8 (dot button): picker note, button side setting, button in the app list, three extra menu rows with 10 original symbols, flashlight, lock (accessibility
  service), pause/resume work apps, plain long press shakes, (far-distance rule after a long press: withdrawn by task 004 A3). Freeing memory is deliberately not provided (see below).
* B06.1-B06.8 (notifications): swipe right opens / swipe left dismisses on favourites, app-list swipe and preview-style settings, ongoing never shown, group preview setting,
  action buttons, inline reply, no clear all, call/progress setting, hide text required, long press chooser (channel settings, snooze 1 min / 15 min / 1 h / 4 h).
* C07.1-C07.7 (search): Enter with no app results, web search through the browser's own action (engine setting and URL building removed), direct call with permission on first
  tap, contact search on by default with first-use permission, app-store row setting, result density, no open-address row.

## Task 003 criteria (T1-T60)
Screenshots are in `docs/screenshots/003/` (names are prefixes of the files); "notes" = `docs/worker-notes/r5-<worker>.md`.

| Criterion | Status | Evidence |
|---|---|---|
| T1 | verified on emulator | T1-picker-tip |
| T2 | verified on emulator | T2-strip-left-button-right |
| T3 | verified on emulator | T3-strip-left-button-left |
| T4 | verified on emulator | T4-applist-button |
| T5 | verified on emulator | T5-tap-in-list-clock |
| T6 | verified on emulator | T6-menu-in-list |
| T7 | verified on emulator | T7-menu |
| T8 | verified on emulator | T8-hidden-message |
| T9 | verified on emulator | T9-icon-chooser |
| T10 | verified on emulator | T10-settings-opened |
| T11 | verified on emulator (torch on/off via gesture; the image has a flash unit). Torch turned on from quick settings: unit test only. No-flash device: not verifiable here (picker filter `hasFlash`) | T11 via logs; notes r5-dot |
| T12 | verified on emulator (dialog, message, screen off with the service on). Real unlock after lock: not verifiable here | T12-assign-explanation-dialog, T12-screen-off |
| T13 | verified on emulator | T1-picker-tip |
| T14 | verified on emulator (work credential unlock screen: not verifiable, profile has no lock) | T14-work-paused-list, T14-work-resumed-list |
| T15 | not verifiable here: no work-profile tile on the image; the gesture reads the live quiet state and the repository follows the profile broadcasts, exercised via a second gesture | - |
| T16 | verified on emulator | T16-no-work-profile-message |
| T17 | verified on emulator (halo and shake); haptic tick by unit test | notes r5-dot |
| T18 | withdrawn by task 004 A3 | - |
| T19 | withdrawn by task 004 A3 | - |
| T20 | withdrawn by task 004 A3 | - |
| T21 | verified on emulator | T21-swipe-right-opens-panel |
| T22 | verified on emulator | T22-swipe-left-next-becomes-preview |
| T23 | verified on emulator | T23-short-swipes-spring-back |
| T24 | verified on emulator | T24-a11y-open-notifications-action (a11yprobe, not a real screen reader) |
| T25 | verified on emulator | T25-applist-defaults-expand-control |
| T26 | verified on emulator | T26-applist-swipes-right-opens-panel |
| T27 | verified on emulator | T27-applist-indicator-only |
| T28 | verified on emulator | T28-panel-ordinary-min-nobadge-not-ongoing |
| T29 | verified on emulator | T29-ongoing-only-no-preview |
| T30 | verified on emulator | T30-update-to-ongoing-removes-preview-and-panel |
| T31 | verified on emulator | T31-summary/-newest/-oldest |
| T32 | verified on emulator | T32-after-swipe-left-group-cleared |
| T33 | verified on emulator | T33-auto-group-summary-setting |
| T34 | verified on emulator | T34-action-update-panel-stays |
| T35 | verified on emulator | T35-open-action-activity-opened, T35-back-home-panel-closed |
| T36 | verified on emulator | T36-reply-field-above-keyboard, T36-reply-sent-panel-updated |
| T37 | verified on emulator | any panel shot |
| T38 | verified on emulator | T38-call-progress-off-no-preview |
| T39 | verified on emulator | T39-progress-advanced |
| T40 | verified on emulator | T40-call-swipe-springs-back |
| T41 | verified on emulator | T41-hide-text-favourites, T41-hide-text-panel-full-text |
| T42 | verified on emulator | T42-long-press-chooser, T42-channel-settings |
| T43 | verified on emulator | T43-snooze-removed, T43-snooze-reappeared (1 min snooze) |
| T44 | verified on emulator | T44-enter-opens-contact |
| T45 | verified on emulator | T45-enter-opens-setting |
| T46 | verified on emulator | T46-web-row-enter-hint |
| T47 | verified on emulator | T47-enter-launches-top-app |
| T48 | verified on emulator | T48-default-browser-restricted (Chrome, the image default, does not handle the web-search action, so the unrestricted fallback applies) |
| T49 | verified on emulator | T49-T60-web-off-no-address-row |
| T50 | verified on emulator | T50-chooser |
| T51 | verified on emulator | T51-web-row-google-app; "not installed" case checked by disabling the Google app, not uninstalling |
| T52 | verified on emulator | T52-call-permission-dialog |
| T53 | verified on emulator | T53-granted-call-placed |
| T54 | verified on emulator | T54-denied-dialer-filled |
| T55 | verified on emulator | T55-one-char-no-dialog, T55-second-char-dialog; also on the merged build (r5/merged-search.png) |
| T56 | verified on emulator | T56-granted-contacts-shown (weak shot: contacts sit below 50 app rows); contacts also seen in the later runs |
| T57 | verified on emulator | T57-denied-permission-row, T57-reopened-row-no-dialog |
| T58 | verified on emulator | T58-store-off-nomatch, T58-store-off-apps-match |
| T59 | verified on emulator | T59-density-fewest-a/b, -standard, -most-a/b + unit test densityCaps |
| T60 | verified on emulator | T60-example-com-no-address-row |

Amended criteria of specs 05, 06 and 07 (05 #4, #14, #21; 06 #7, #12, #15, #20, #23, #24, #27, #32, #35; 07 #5, #6, #11, #12, #35-42): checked through the T criteria that replace
them and by the unit tests (`GestureRecognizerTest`, `NotifEngineTest`, `SearchSourcesTest`, ...), updated for the new rules. Regressions of task 001: the whole
list was checked by QA on 1cb2f0b; on the merged build the lead re-checked Home, the app list with the dot button, search, the strip touch before load (17 of 18)
and the contacts prompt; the other task 001 criteria were not re-run in full (the code they exercise changed little: strip touch before load, entry loading).

## Not verified here
* 3-button navigation for the new notification panel parts (action buttons, reply field) and a managed work profile paused/resumed after the notification changes (notif);
  the dot menu corner was checked with 3-button navigation. RTL layouts (notif, dot).
* T15, real unlock after the lock action, work-profile credential unlock, no-flash device, flashlight on from quick settings (unit test only).
* The merged build's dot quick-tap-at-start test (31/31 on the dot branch) was not repeated after the merge; the gesture code was not touched by the other branches.

## Not in this round
* **Freeing memory** as a button action: left out on purpose (A05.5): from Android 14 an app can only end its own background processes, before that only cached
  processes could be ended, which the system reclaims itself, and apps restart at once, so no action could do what its name promises. If recent apps is added later
  the user can close apps there.
* Suggested replies and choice-only reply actions in the panel; custom text on the dot button; showing the button in search; picture thumbnails in the panel.

## Cold start (before = 6d14bcf groundwork build, after = r5-core final; tools/coldstart.sh, 10 runs per cell, ms after the system's Home start; emulator, host load about 10 before and 15.6 after, so absolute numbers are not comparable)
| condition | build | first draw | favourites reveal | strip drawn | entries loaded | strip+favs+dot same frame |
|---|---|---|---|---|---|---|
| plain 7 favs | before / after | 462 / 696 | 643 / 960 | 666 / 980 | 1598 / 2508 | 4 / 4 of 10 |
| plain 25 favs | before / after | 523 / 610 | 704 / 889 | 788 / 1069 | 1734 / 2607 | 9 / 8 of 10 |
| work + ~1,300 rows, 7 favs | before / after | 487 / 602 | 686 / 812 | 722 / 890 | 2318 / 2368 | 10 / 9 of 10 |
| work + ~1,300 rows, 25 favs | before / after | 454 / 502 | 640 / 777 | 777 / 870 | 2206 / 2145 | 8 / 8 of 10 |
Honest reading: the code before the reveal was not changed for speed; the "after" medians are later in most cells, which the heavier load alone could explain but this run cannot
prove. The notification reveal wait (up to 600 ms for the first snapshot, only when notifications are on) is not part of these runs (notifications off). Back-to-back A/B of entries
loaded (work profile, 10 runs each, alternated): median about 1.96 s before, 1.76 s after.

Test conditions reproduced this round: 3-button navigation (dot), managed work profile incl. paused/removed/re-added (dot, notif, search), accessibility probe (dot, notif), PIN keyguard
(notif), permanently denied permissions (search). Run counts are given per item above and in the notes files.

# QA round 4 fixes (2026-11-16)

Feedback: `qa-r4-part1..4`, answer 004. Workers: **r4-core** (task 001 items, cold start, first touch), **r4-dot** (spec 05 start-up state and
accessibility, search order), **r4-notif** (spec 06 crash, access flow, row jumps, last-messages setting); branches `work/r4-*`, notes
`docs/worker-notes/r4-*.md`, screenshots `docs/screenshots/r4-*.png`. The lead merged all three (conflicts only in DECISIONS and one
`HomeActivity` block, combined by hand), ran `gradle assembleDebug test lint` (pass) and a final check on the merged build
(`r4-final-home.png`, `r4-final-search.png`).

What changed per area:
* Task 001: more marker on 3-button navigation now reaches the true end (post-layout correction; root layout step not identified); cold-start
  reveal gated on persisted favourite icons, dot shown with the reveal, no placeholder icons; first strip touch (list model not rebuilt when
  unchanged, bulge starts at once); reorder returns Home at the top; strip uses the lift-off (ACTION_UP) position.
* Spec 05: dot state/label and launching an assigned app work from the first frame after a process start (icon cache + direct resolve);
  content behind panels hidden from accessibility; picker shortcuts control keeps focus and announces its state; paused work profile gesture
  launches like a tap (answer 004 item 2, no code change, DECISIONS).
* Spec 06: crash cause was a preview change delivered as `notifyItemChanged` during the item animator's insert animation (fixed by in-place
  row updates); quick Back on the access screen no longer opens the system list (2.5 s rule removed); preview rows no longer squeeze or
  overlap on cold start, PIN unlock and return to Home; last-messages list is behind a setting, default off (answer 004 item 3).
* Spec 07: upward stacking removed; sections read top to bottom apps, contacts, settings, messages, web last (answer 004 item 1).

## Cold start (force-stop, Home; `tools/coldstart.sh`; emulator `phone`; 10 runs per cell)
| condition | build | strip+favourites+dot in the same frame | within one frame | gap strip..dot (median) |
|---|---|---|---|---|
| plain, 7 favs | before (479cbe6, r4-core) | 0 of 10 | 1 of 10 | 288 ms |
| plain, 7 favs | after (worker) / merged (lead) | 4 of 10 / 4 of 10 | 10 of 10 / 9 of 10 | 32 / 16 ms |
| plain, 25 favs | before | 0 of 10 | 0 of 10 | 260 ms |
| plain, 25 favs | after / merged | 9 of 10 / 7 of 10 | 10 of 10 / 9 of 10 | 0 / 0 ms |
| work profile + 1,100 rows, 7 favs | before / after (worker) | 0 -> 8 of 10 | 4 -> 10 of 10 | 287 -> 0 ms |
| work profile + 1,100 rows, 25 favs | before / after (worker) | 0 -> 10 of 10 | 1 -> 10 of 10 | 274 -> 0 ms |
Favourites visible after Home (logcat/recording, median): plain 7 favs 871 -> 694 ms (worker), merged 768 ms (recording frame time, different clock).
First strip touch to first list frame: median 329 -> 46 ms (12 runs). Not same-frame in every run: a remaining one-frame (up to ~100 ms) difference with
the strip first in the other plain runs; cause not found. A touch before the entry list has loaded (1.2-2.6 s with 1,100 rows) still waits for the entries.

Run counts for intermittent items: cold-start crash (06 #5) 0 crashes in 200 cold starts on the notif branch with Notifier + Twin previews
(80 gesture, 80 three-button, 40 three-button + work profile); before: 7 in 70. Dot start-up (05 #34): about 100 force-stop/kill runs, about 60
touches that reached the launcher window, all ran their action. Quick Back on the access screen: 15 runs (0.3-3 s). Preview-row jump: 10 runs
each for cold start, PIN unlock, return to Home. The lead's 30 cold starts on the merged build (no preview rows on screen, my test setup was wrong)
had 0 FATAL lines and the launcher in front 30 of 30; they do not by themselves test the crash fix.

Corrections to earlier claims: STATUS round 3 said strip and favourites appear in the same frame (QA r4: 1 of 15 runs) - now 4-10 of 10 depending on the
condition, not always; "search results stack upward" (round 3) is removed; DECISIONS 9 / round 3 "last-messages list IS built" now agree: built,
optional setting, default off.
Not verified: a full reboot for 05 #34; message rows on screen for spec 07 criteria 1/44 ("hello", "tomorrow"; unit tests only: the emulator's
Messages app does not write the SMS provider); screen-reader probe on search, reorder and the notification panel; health row with a healthy listener.
Test conditions reproduced: 3-button navigation, managed work profile (also paused), accessibility probe, keyguard PIN (notif).

# QA round 3 fixes (2026-11-16)

Feedback: `qa-r3-part1..4`, answer 003 (question 11: keep pinyin; QUESTIONS updated). Workers: **r3-core** (task 001 items,
cold start, search stacking), **r3-notif** (spec 06 + spec 05 accessibility), **r3-search** (spec 07); branches `work/r3-*`, notes
`docs/worker-notes/r3-*.md`, screenshots `docs/screenshots/r3-*.png`. The lead did the shared debug keystore (`keystore/debug.keystore`,
every module and build type), merged all three (no conflicts), ran `gradle assembleDebug test lint` (pass) and the final check
(`r3-final-home.png`, `r3-final-search-stack.png`; installing the same build over itself with `install -r` succeeds). Note: a device
that has a build signed with an older key needs one uninstall; from this build on every APK installs over the previous one.

QA failures fixed: task 001 #32 (work copies' install time), #62 (platform unpause prompt only), #63 (cold start); spec 07 #23
("Sound / Notification category" opened nothing; extras-needing settings entries removed, all index screens fired on the device);
spec 06 §10.2 (previews return after unlock); dot menu row labels and picker "Hide shortcuts" state; search results now stack upward
from the field; 3-button first-panel position, yellow flash on the toggle row, row-height jump on return; contact picture size;
auto-rotate highlight (key `device_state_auto_rotate` on devices with per-device-state rotation); return to search after the Home
activity was destroyed; unavailable-favourites hint wording; label legibility halo; listener health timing recorded; health row falls
back to the general access list.

## Cold start (force-stop, Home; logcat epoch times after the system's Home START line; emulator `phone`, 7 favourites; worker method in r3-core.md)
| | before (6 runs) median / range | after (8 runs) median / range |
|---|---|---|
| Home window visible | 359 / 316-475 ms | 340 / 317-350 ms |
| favourites visible | 567 / 475-904 ms | 477 / 448-490 ms |
| strip visible | 1201 / 965-1430 ms | 503 / 473-537 ms (same frame as favourites) |
The lead's re-check of the merged build (6 runs): activityCreate +220-265 ms, favourites +300-345 ms, first draw +380-425 ms after the START line.
Cause: the strip's visibility was computed before `revealed` was updated, so it showed only on a later unrelated update; plus it waited for
the full entry list. Fixed (order, cached strip letters, pre-warm of list/strip). QA's 2.2 s gap was on its emulator; its absolute wallpaper-window time (0.8 s) is
the system's and was not changed. Smoothness on a mid-range phone cannot be judged on this emulator.

Test conditions QA noted that we reproduced: 3-button navigation (real bar, r3-core-3btn-*.png, r3-notif-3button-*.png), a work profile
(per-profile install times, paused profile prompt), a PIN keyguard. Not run: work-profile PIN; a work app installed while the launcher is
not running is dated by when the launcher first sees it (DECISIONS); keyguard bug had no before-fix baseline; the adaptive-brightness highlight
(07 #17) stays untestable on this image; "Face Unlock" settings entry closes at once on an emulator that reports a face feature without hardware.
Worker division: r3-core did #32/#62/#63, stacking, hint, halo; r3-notif did spec 06 and the dot accessibility items; r3-search did spec 07.

# QA round 2 fixes (2026-11-16)

Feedback: `qa-r2-part1/3/4/5` and answers 002 (questions 6-10, all answered, see QUESTIONS). Workers: **r2-dot**, **r2-notif**,
**r2-search**, **r2-fixes** (branches `work/r2-*`, notes in `docs/worker-notes/r2-*.md`, screenshots `docs/screenshots/r2-*.png`);
the lead merged them (only `docs/DECISIONS.md` conflicted: all sections append at the end), ran build, unit tests and lint
(pass), did the final visual check (`r2-final-*.png`) and fixed the grey veil (below).

QA failures, now fixed: spec 05 #17 (early long press shows no flash), spec 06 #7 (app-list expand control inside the strip's
touch area), spec 07 #22 (NFC page on a device without NFC). Criteria previously *claimed* as passing that QA found failing:
05 #17, 06 #7, 07 #22 (rows corrected in the tables above). Task 001 criteria 1-32: all PASS in QA r2.

Not fixable or not verifiable:
* ~~3-button navigation could not be shown~~ CORRECTION (QA r3 reproduced it, and so did we in round 3): a real 120 px bar appears with `adb root; setprop qemu.hw.mainkeys 0; stop; start` (plus the three-button overlay). Round 2's claim that it could not be shown, and that the insets were right, was wrong: QA found the first notification panel 120 px too low (fixed in round 3).
* "Auto-rotate screen" is not highlighted by this Settings build (it ignores the key; same code path as items that do highlight).
  Criterion 07 #17 stays untestable (no light sensor).
* Han characters filed by the Chinese reading ("東京" under D): QUESTIONS 11. Cyrillic stands (answer 001/002).
* Optional notification panel extras: CORRECTION (QA r3): the last-messages list IS built (conversation entries show the sender and the last three messages); only picture thumbnails are left out (answer 9). The earlier "both left out" claim was wrong.
* TalkBack labels for the dot menu/picker were checked by code and unit tests only (no work profile on the lead's emulator).


# Task 002: dot button, notifications, search sources

Workers: **dot** (spec 05, branch work/dot), **notifications** (spec 06 incl. `:notifier`, branch work/notifications),
**search** (spec 07 incl. settings-index generator, branch work/search); the lead did the groundwork (settings model and
screen, access flow), merged the three branches (conflicts in HomeActivity, AppRowView, LauncherApp, manifest, strings
resolved by hand) and the final check. Per-worker details and every screenshot: `docs/worker-notes/*.md`,
`docs/screenshots/05-dot-button/`, `06-notifications/`, `07-search-sources/`.

## Final check on the merged app (emulator, Android 14, ~275 packages incl. 100+ sample apps)
`assembleDebug`, unit tests and lint pass on the merged tree. On the emulator: `docs/screenshots/final/`
* `f1-home-dot-notif-hint.png`: Home with dot button bottom right, strip shortened above it, one-time notification hint.
* `f2-app-list-strip.png`: task 001 app list and strip still work (sections, strip highlight).
* `f3-search-wi-device-settings.png`: search "wi": apps first, then Device settings section (also web row below).
* `f4-list-row-notification-preview.png`: app list row with sender, text, time and expand control (access granted).
* `f5-dot-tap-unassigned-picker.png`: tapping the unassigned dot opens the picker for "tap".
Merge regressions found and fixed: preview rows must not use the plain-row drag cancel from the QA fixes (it would stop
swipe-to-dismiss); the QA label-halo drawing is used for preview rows too.
Task 001 behaviour re-checked on the merged build: Home/favourites, strip, list, search opening, launching; the earlier
"not exercised" items of task 001 are unchanged (see the task 001 section below).

## Criteria, spec 05 (dot button). V = verified on emulator, U = unit test, N = not verifiable (reason)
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
| 17 | **QA r2: FAIL, fixed in round 2 (see below)** (was claimed V) | c17: release at ~200 ms: halo plus long-press action ran. The icon flash is cut short when the action itself hides the button (search): the button fades and resets on hide. For actions that keep Home (shade, camera) the flash shows (U). |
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

Screenshots: `docs/screenshots/05-dot-button/cNN-*.png`. Gaps: shake hidden behind menu panel (question), flash cut when
action hides the button, TalkBack custom actions only reviewed in code, launch animation not capturable.

## Criteria, spec 06 (notifications). E = verified on emulator, U = unit test
| # | Result | Evidence / note |
|---|---|---|
| 1 | E | c01-fresh-no-previews-with-hint (toggle off, no preview/expand control) |
| 2 | E | c02-explanation-dialog, c02-system-access-screen, c02-c07-preview-on-favourite-row |
| 3 | E | c03-back-without-grant-toggle-off |
| 4 | E | c04-revoked-previews-gone, c04-revoked-toggle-off (disallow_listener, then reopen) |
| 5 | E | c05-after-process-kill-previews-back (force-stop then Home) |
| 6 | E | c06-shell-notification-not-on-any-row (shell notification is in `cmd notification list`, no row shows it) |
| 7 | **QA r2: FAIL (app-list part), fixed in round 2** (was claimed E) | c02-c07..., c07-app-list-row-preview |
| 8 | E | c08-row-tap-launches-app |
| 9, 10, 11 | E, U | c09, c10, c11 |
| 12 | E, U | c12-background-only-no-preview, c12-ordinary-becomes-preview, c12-c13-panel-all-listed-no-media |
| 13 | E | c13-media-only-no-preview (media only notification: no preview, no expand control); panel exclusion in c12-c13 |
| 14 | E | c14-dnd-on-no-preview, c14-dnd-off-preview (see decisions: uncommitted-edit review) |
| 15 | E, U | c15-panel-order |
| 16, 17, 18 | E | c16-*, c17-*, c18-no-intent-toast-panel-stays |
| 19 | E, U | c19-panel-opened-high-seen, c19-new-default-is-preview (default posted after panel was opened on a high one becomes the preview) |
| 20, 21 | E | c20-*, c21-* |
| 22, 23, 24 | E | c22, c23-ongoing-springs-back, c24-clear-all-ongoing-left |
| 25, 26 | E | c25-shade / c25-home-preview-gone..., c26-panel-closed-when-last-cancelled |
| 27, 28, 29 | E, U | c27-*, c28, c29 |
| 30, 31, 32, 33 | E, U | c30-*, c31, c32, c33 |
| 34, 35 | E | c34-updated-in-place, c35-ongoing-no-preview |
| 36 | E (final state only) | c36-burst20-final-preview. "No visible jump or flicker" cannot be judged from still screenshots; the store coalesces changes (about 150 ms) and only changed previews are redrawn. |
| 37 | E | c37-home-shows-current-state-at-once |
| 38 | E | c38-toggle-off-no-previews (restore on re-enable seen in later runs) |
| 39 | E | Posted titles/texts with unique markers (ZQXSECRET..., group3 texts), opened the panel, cancelled, then `run-as ... grep -r` over the whole data dir (shared_prefs, launcher.db, files): no match; `logcat -d`: no match. |
| 40 | E | c40-settings-hide-on, c40-hide-row-indicator, c40-hide-panel-full-text |

Not verifiable here: work profile (§2.2, §9.8; no work profile), "no flicker" in 36 (stills only). Built: last-messages list (earlier text said it was left out; wrong). Not built (optional): picture thumbnails. Screenshots: `docs/screenshots/06-notifications/`.

## Criteria, spec 07 (search sources). E = verified on emulator, U = unit test, N = not verifiable
| # | Result | Evidence |
|---|---|---|
| 1 | E | c01-c27-c28-c29-all-sections.png (contacts, settings, messages, web, each with header) |
| 2 | E+U | c02-c34-web-last-settings-section.png, SearchSourcesTest.oneCharacterShowsOnlyAppsAndWeb |
| 3 | E+U | c13-no-number-no-buttons.png (only contacts+web headers), emptySectionsTakeNoSpace |
| 4 | U | staleResultsDiscarded, contactsDroppedOnNewQueryButPermissionRowKept. App rows are computed synchronously in refresh(); other sources run in cancelled-per-keystroke coroutines with a generation check. Not shot (timing) |
| 5 | E | c05-contacts-off.png |
| 6 | E | c06-contacts-permission-dialog.png (earlier worker); permission row replaced on grant: code path onPermission -> refresh |
| 7 | E | c07-permission-row-opens-app-details.png |
| 8 | E+U | c08-show-more-row.png, c08-expanded-five.png, contactsCapAndShowMore, expansionForgottenOnClearAndClose |
| 9 | E | c09-later-word-smith.png |
| 10 | E | c10-quick-contact-card.png |
| 11 | E | c12-dialer-with-number.png (number filled, no call), c11-message-button-new-sms.png (default SMS app, new message to Alma Zed) |
| 12 | E | c12-number-picker.png; dismissal leaves search open (negative button only) |
| 13 | E | c13-no-number-no-buttons.png |
| 14 | N | no work profile on the emulator. Code: enterprise filter URI plus UserManager badge (ContactsSource, workBadged) |
| 15 | E | c15-bluetooth-page.png |
| 16 | E | c16-gps-location.png |
| 17 | E | c17-adaptive.png, c17-adaptive-opened-highlight.png |
| 18 | E | c18-subscreen-item-row.png ("Android security update", screen "Android version"), c18-parent-screen-link-highlighted.png (About screen opened, "Android version" link highlighted) |
| 19 | E+U | "wi" shows exactly 5 rows (c23-wifi-page-opens.png is the Wi-Fi screen opened from it); capAndRefillSkipUnopenable, duplicateTitlesIgnoringCase |
| 20 | E+U | c20-battery-curated-first.png, curatedBeforeIndividualOnSameTier |
| 21 | E | c21-developer-dev-off.png, c21-developer-dev-on.png, c21-usb-debugging-dev-on.png, c21-usb-debugging-opened-highlight.png |
| 22 | **QA r2: FAIL, fixed in round 2** (was claimed E: NFC rows were shown on a device without NFC) | c22-nfc-none.png |
| 23 | E | tapped all 5 rows for "wi", "display", "sound", "lock" with a script; every tap opened a Settings/permission-controller activity (list in the run: Wifi, ConfigureWifi, MobileNetwork, AppDashboard, Tether, Display, SpaActivity, TextReading, Sound, ZenMode, IccLock, MoreSecurityPrivacy, SafetyCenter). c23-wifi-page-opens.png |
| 24 | E | c24-settings-off-bluetooth.png (settings toggles in c05-c24-c25-all-three-off-settings.png) |
| 25 | E | c25-messages-off.png |
| 26 | E (dialog) / E (row) | c26-sms-permission-dialog.png (earlier worker); grant-through-row path shares onPermission with contacts |
| 27 | E | c01-c27-c28-c29-all-sections.png, c32-... (row: name, "10 min. ago", snippet with bold match) |
| 28 | E | same shot: "5559999 . 1 hr. ago" |
| 29 | E | same shot: "You: I sent this test message hello" |
| 30 | E | c30-four-newest-first.png (6 matches, 4 newest, Yesterday ... 4 days ago) |
| 31 | E | c31-literal-50-percent.png ("now 50 items" not listed) |
| 32 | E | c32-message-opens-default-sms-app.png |
| 33 | E | c33-ellipsis-snippet.png (ellipsis at both ends, one line) |
| 34 | E | c02-c34-web-last-settings-section.png, c01 shot |
| 35 | E (partly) | c36-c41-enter-opens-bing-in-browser.png: Chrome opened with a https://www.bing.com/ data URI. App-link claim by a search app not tested (no such app); code restricts the intent to the resolved browser package |
| 36 | E | c36-engine-picker.png (Off, Bing, Brave Search, DuckDuckGo, Google, Startpage), c36-bing-selected-web-row.png, c36-c41-... |
| 37 | E | c37-engine-off-no-web-row.png |
| 38 | N | only one browser on the emulator. Code: chooser package returns CHOOSER and the plain intent is sent (WebOpener) |
| 39 | E | c39-open-address-row.png (Open example.com above the search row); opening uses the same path as the search row |
| 40 | U+E | enterTargets, webRowNeverEnterTargetWhenAppsExist; go() launches apps[0] (earlier shot c41 / Weather app launched by Enter in this session) |
| 41 | E | c41-enter-opens-browser.png, c41-web-row-enter-hint.png |
| 42 | E | c42-enter-engine-off-nothing.png (keyboard stays, nothing opens) |
| 43 | partly | c43 shows "No apps match" then Web, but NO app-store row: the emulator has no handler for market://search so the row is hidden by 04 §8. Order is covered by unit test noAppsAndNothingElse; not visually verifiable without a market handler |
| 44 | U | noAppsButSettingKeepsStoreAboveSettings; emulator shot c44 shows no "no apps match", settings above web; store row hidden for the same reason as 43 |
| 45 | E | c45-home-after-dialer.png, c45-home-after-conversation.png |
| 46 | E (static) | The app declares no INTERNET permission and no sources use the network; the web rows only start a browser intent. Not run in airplane mode |

Screenshots: `docs/screenshots/07-search-sources/`. Not verifiable: 14 (no work profile), 38 (one browser), 43/44 store row
(no `market://` handler on the emulator; order covered by unit tests).

# Task 001 (proof of concept), kept for reference

## What was built

A Kotlin / Android Views launcher implementing specs 00–04: edge-to-edge single-instance Home activity with
favourites, the letter strip (scrubber) bridging Home and the alphabetical app list, an options sheet, favourite
reordering, package-change handling for all profiles, app search with tiered matching, and a four-setting
settings screen. See `docs/DECISIONS.md` for all choices and `docs/QUESTIONS.md` for open questions.

## How to build

See `README.md`. In short (`ANDROID_HOME=/opt/android-sdk` or `local.properties` with `sdk.dir`):

* `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
* `./gradlew --offline assembleDebug`, `./gradlew test`, `./gradlew lint`

## Round 2: feedback 001 (emulator run)

Fixed: (1) blocker, only ~6 apps visible: package visibility, now a `<queries>` MAIN/LAUNCHER entry in the manifest;
(2) strip band: 25% .. 24 dp above the nav inset, brighter rest letters, stronger bulge (2.5x, clearly visible);
(3) list rows: smaller icons (30 dp), 44 dp rows, tighter marker column / padding;
(4) first-run: dismiss tap can no longer reach Home; (5) answers 1–5 applied (see DECISIONS, QUESTIONS), incl.
favourites of definitely-uninstalled apps dropped at start.

### Verified on the emulator (Android 14, 1080x2400, 50 sample apps from `:samples`, ~25 system apps)
Sample apps: `gradle :samples:assembleDebug`, then `adb install -r` every `samples/build/outputs/apk/*/debug/*.apk`
(one flavour per label: accents, digits, Cyrillic, duplicates). Screenshots in `docs/screenshots/`:
* `01-first-run-prompt.png`, `02-home-empty-hint-strip.png`: first run with zero favourites: prompt, then empty hint and strip.
* `03-app-list.png`: all apps present, every letter on the strip, section letters, smaller icons.
* `04-scrub-magnification.png`: held mid-drag (`input motionevent`): bulge around the finger, letter bubble.
* `05-more-section.png`: more marker, settings entry then new apps; sample app launch from the list worked.
* `06-work-profile-badges.png`: managed profile created with `pm create-user`: work apps appear with badge, without QUERY_ALL_PACKAGES.
* `07-home-favourites.png`: favourites added through the options sheet.
* `08-favourite-dropped-after-uninstall.png`: launcher force-stopped, a favourite app uninstalled, on restart its slot is gone.
* `09-swipe-down-search.png`: swipe down opens search (captured mid-transition).

### Only by unit tests / not exercised
* 39 unit tests (sorting, normalisation, search tiers, favourites reconcile incl. immediate drop). lint 0 errors, build OK.
* Not on the emulator: reorder panel, search ranking/typos in the UI, strip-left setting, hidden-strip setting,
  gesture-exclusion region, haptics, swipe-up search in shade mode, 14-day memory, paused work profile, TalkBack,
  default-home role flow (dialog shown, "Choose" not followed). Full criteria 1–65 run is still to come.

## Earlier verification (round 1)

* `./gradlew assembleDebug`, `test` and `lint` succeed (lint: 0 errors, about 30 warnings), also **offline** from a fresh
  `git clone` into `/tmp` with only `ANDROID_HOME` set.
* 38 unit tests (offline) cover: normalisation and index letters, natural and tie-break sort order, most-used order, list
  sections / extra section / strip mapping, matching tiers, initials not matching, typo thresholds, ranking, the 50-result cap,
  the empty-query suggestion merge (sources, 15-minute and 14-day windows, de-duplication, trimming order), and the favourites
  reconcile rules (14-day memory, restore in place, single-activity migration, profile read failure).
* (Round 1: no emulator was available.) Every UI criterion below is
  therefore "not tested": the code for it exists (marked *implemented*) but has not been exercised. Expect bugs in the
  interaction code (strip drag, crossfades, sheet gestures) that only a device will show.

## Acceptance criteria

Legend: **pass (unit)** = covered by unit tests; **implemented** = written, not exercised on a device; **partial** = see note.

| # | Result | Note |
|---|---|---|
| 1 | implemented | HOME+DEFAULT intent filter, role prompt. Not tested |
| 2 | implemented | hint, strip on the right, no drawer/grid |
| 3 | implemented | Back does nothing; Home on Home scrolls favourites to top |
| 4 | implemented | resets to plain Home when stopped after a launch |
| 5 | implemented | launcher-apps service, all profiles, own home activity excluded |
| 6 | pass (unit) for grouping/order; marker drawing implemented | |
| 7 | pass (unit) | natural order, accents/case ignored |
| 8 | pass (unit) for ordering; flow implemented | 60 s rule in `UsageStore.record` |
| 9 | implemented | usage snapshot taken on open |
| 10 | implemented | `makeScaleUpAnimation` from the row |
| 11 | implemented | |
| 12 | implemented | `startAppDetailsActivity` per profile |
| 13 | implemented | system apps: disabled row with explanation |
| 14 | implemented | |
| 15 | implemented | callbacks + 120 ms debounce |
| 16 | implemented | favourite hidden at once, slot dropped after 2.5 s |
| 17 | pass (unit) for reconcile; flow implemented | |
| 18 | pass (unit) for reconcile; flow implemented | |
| 19 | pass (unit) for strip contents; drawing implemented | |
| 20 | implemented | jump with no scroll animation |
| 21 | implemented | centre via offset; smooth ≤1 screen, jump beyond |
| 22 | implemented | relies on `LinearLayoutManager` end/start gap fixing |
| 23 | implemented | |
| 24 | implemented | 15 % hysteresis, 30 ms tick limit |
| 25 | implemented | selection depends only on y |
| 26 | implemented | |
| 27 | implemented | |
| 28 | implemented | design choice, see DECISIONS 10 |
| 29 | implemented | incl. pull-down at top |
| 30 | implemented | |
| 31 | implemented | |
| 32 | implemented | |
| 33 | implemented | settings apply live through flows |
| 34 | implemented | gesture exclusion only on the lower 200 dp of the band; touches outside the band fall through |
| 35 | implemented | |
| 36 | implemented | |
| 37 | implemented | 120 ms remove animation |
| 38 | implemented | rows 48 dp, grows upward from 40 % |
| 39 | implemented | |
| 40 | implemented | no drag on Home |
| 41 | implemented | overlay with drag handles + accessibility move actions |
| 42 | implemented | |
| 43 | implemented | SQLite, written immediately |
| 44 | implemented | |
| 45 | implemented | separate views |
| 46 | implemented | |
| 47 | implemented | |
| 48 | implemented | reflection on the status-bar service; swipe up opens search |
| 49 | pass (unit) for logic; implemented | |
| 50 | pass (unit) | |
| 51 | pass (unit) | |
| 52 | pass (unit) | |
| 53 | pass (unit) | see QUESTIONS 2 |
| 54 | pass (unit) | |
| 55 | implemented | |
| 56 | implemented | |
| 57 | pass (unit) for merge; implemented | |
| 58 | implemented | |
| 59 | implemented | |
| 60 | implemented | |
| 61 | implemented | `getBadgedIcon` |
| 62 | implemented | |
| 63 | not tested | custom-drawn rows, no work on the main thread |
| 64 | implemented | locale broadcast reloads and re-sorts |
| 65 | implemented | configuration changes handled in place; portrait only |

## Known gaps and risks

* Nothing has been run on a device or emulator (see above).
* Android 8–9 (API 26–28): no ICU transliteration class, so non-Latin labels use the fallback; keyboard inset handling
  with `adjustResize` on those versions is untested.
* Not implemented: pre-filling favourites (optional), swipe-down-to-close on the search results, optional extra store row.
* An app uninstalled while the launcher wasn't running keeps its (invisible) favourite slot for 14 days (QUESTIONS 4).
* Yandex-style Cyrillic examples may file under a different letter than the spec's example (QUESTIONS 1).
* Notification shade uses a reflective call on the status-bar service; vendors may block it (a toast is shown then).
* The licence text in `LICENSE` was taken from the JDK's bundled legal files because downloads were unavailable.

## Notable lint warnings (no errors)

`NotifyDataSetChanged` (list reset when it is hidden or re-opened), `UseKtx` style hints, `LockedOrientationActivity`
(portrait is required), `ObsoleteSdkInt` for the v26 mipmap folder, missing monochrome icon, unused strings, `ViewConstructor`
for programmatically created views.

## Round 12 (home): worker r12-home

Built: (1) top-area change (QA r9 004 T27): the content swap waits until Home is back, the old look fades out as a picture, the favourites, hint card and empty-state hint slide (spring, 220 ms) after one layout pass; same for height changes; instant with animations off; nothing animates on a cold start. (2) D2 reorder screen: rises/fades in with Home fading under it, fades out with touches passing through. (3) 003 T52 call button: contact rows no longer vanish and return on same-text refreshes (and while typing when the name still matches), the call-permission request is made in the tap and the number is looked up after the answer; the exact QA state was not reproduced (see DECISIONS "Round 12 (home)" and docs/worker-notes/r12-home.md for counts). (4) usability: per-app language change with the settings screen in the background no longer throws ("Can't change activity type once set"): settings opens with the HOME category so its task has the same type as Home's (`Intents.settings`).
Evidence: docs/screenshots/r12/home/ (MP4 recordings and PNG frame strips, Hebrew, 3-button, animations off), docs/worker-notes/r12-home.md, cold start before/after: docs/worker-notes/r12-home-coldstart-{before,after}.txt (median react 2084 to 2050 ms, no slower).
Known gaps: the QA lost-tap state was not reproduced; no in-app Language row exists; Size-step change still recreates Home (no slide); a settings task is no longer listed in Recents (home-type task).
## Round 12 (rows), worker r12-rows
Details, counts and evidence: docs/worker-notes/r12-rows.md; decisions: DECISIONS "Round 12 (rows)"; screenshots docs/screenshots/r12/rows/.
First fast swipe after a start (judged from the UP, listener double-connect grace, swipe survives a preview flicker): 0 of 40 before, 84 of 84 after on the favourite
(plus panel entries 12/12, app-list rows 58 of 59); app-list row custom actions as view-level overrides (unfixed build lost them in 7 of 9 stress reps, final 32 of 32);
dismissal exit leaves no lone time label; indicator emphasis clamped (no ring-only frames); row and panel times change at the same instants (exact minute timer);
Hebrew time forms (values-iw). Gaps: see the notes ("not verifiable" paragraphs). Heads-up cards over the first favourite: unchanged by design.
