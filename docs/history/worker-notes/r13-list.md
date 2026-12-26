# Round 13, worker r13-list (QA round 9, list and strip items)

Branch `work/r13-list`, one emulator (`emulator-5554`, 1080x2400 at 400 dpi, work profile user 10, the 50 samples + bulk1 + notifier). Base for all "before" runs: master 7863c2c. Evidence: `docs/screenshots/r13/list/`; raw results: `docs/worker-notes/r13-list-raw/`; lab scripts `tools/r13_*` (zsh does not split `$cfg`: use bash or `${=cfg}`).
Host load average 14-28 (QA runs in parallel), so absolute times are slower than in earlier rounds.

## Per item

### 1. 006 S2: rows of other sections appear when a package changes mid-scrub
- **Cause.** Package changes arrive as a new model after the first one (`onEntriesChanged(null)`), applied with `animate = true`: DiffUtil dispatched inserts/changes, the item animator's alpha animation (0 to 1) overrode the hidden rows' alpha 0, and rows that had no adapter position yet were counted as shown (`pos < 0`). Reproduced on 7863c2c by holding M and uninstalling/installing "Lyrics" (section L, two sections above M's visible window with this sample set; the K case of the report needs K rows inside the screen, which depends on the length of L).
- **Change.** `HomeActivity.applyModel` holds a model that arrives while the strip is touched (`heldModel`) and applies it after the release, after the other sections have faded back in (`endSpotlight(then)`); the strip's letters were already held (02 §9), so rows, section indexes and letters now stay consistent for the whole touch. `AppListAdapter.applySpot`: rows without a position are hidden while a spotlight is active.
- **Evidence.** Before: `s2-install-while-scrubbing-before.png` (middle frame: Lyrics rows above M while the finger holds M). After: `-after.png` (same steps, only M in all three phases; after the release the whole list is back and contains Lyrics again). Counts: 7 of 7 runs (hold M, uninstall L app everywhere, 3 s, install, 3 s) show no row of another section, measured by icon color in the screenshot (`r13_icons.py`, red = Lyrics icon: 0 pixels); plus 3 of 3 in Hebrew + 3-button + animations off. 1 of 1 reproduced on the old build. Adjacent N / far sections are the same code path (the held model covers every change); not separately screenshotted (their rows are below the screen here).

### 2. 006 S4: more marker shows the extra section centered, then jumps
- **Cause.** `SectionPlacement` centered the first row of any section that can be centered; the extra section (settings row plus up to 10 new apps) is long enough to be centered, so the first frame had it centered and `keepAtEnd()` (0/50/200 ms) then scrolled it to the end: jump of 153 px (213 px with the 3-button bar).
- **Change.** `SectionPlacement.firstEntryTop/layoutOffset(toEnd = true)` for the more marker (always the list at its end); used by the spotlight and by the scroll with the setting off. Unit tests in `SectionPlacementTest`.
- **Evidence.** `s4-more-marker-before.mp4` / `-after.mp4` (+ `-3button-`, `-hebrew-3button-noanim-after`), frame sheets `s4-frames-before.png` / `-after.png`. The row's top y in every frame after the move (`r13_topy.py`): before 1216 then 1063 (gesture nav, 3 of 3) and 1156 then 943 (3-button, 3 of 3); after: 1063 from the first frame (8 of 8) and 943 (4 of 4, 3-button, animations off), 3 of 3 in Hebrew system language. Raw: `s4-new.txt`, `s4-base.txt`. Moving to `#` or the favorites marker is unchanged (the section is clamped to the top, Home).

### 3. 02 §1/§2 (F1): provisional strip drawn but untouchable on a fresh install
- **Choice: the strip works from the moment it is drawn** (DECISIONS "Round 13 (list)"). `ScrubberView.inert` removed; a touch on the provisional strip uses the cached-letters path (`pendingSelect`, skeleton), and a letter without apps leads to the next section (`stripIndexAfter`, unit tested); the highlight after the release follows the touched letter.
- **Evidence.** Fresh installs (uninstall, install, role, Settings, force-stop, Home; a burst of `input tap` on the strip at M from the HOME press, 3 runs old build, 5 runs new): the first processed strip touch (`stripTouch` in the perf log) came after `entriesLoaded` in 3 of 3 runs on 7863c2c (inert strip), and before `entriesLoaded` in 3 of 3 runs on the new build where the entries loaded after the first touch (new 3/4/5 in `docs/worker-notes/r13-list-raw/`; `fresh-install-strip-touch-after.mp4`); in the other new runs the entries loaded first. The strip was drawn in all of them. Because `input tap` takes 0.2-1 s to start on this loaded host the exact first-touch latency after the first strip frame cannot be given; `hits()` no longer has any condition on the load state.

### 4. The strip vanishing on every cold start
- **Cause.** `HomeActivity.warmList()` (700 ms after Home appears, once the entries are loaded) called `scrubber.warmUp()`, which sets the visible strip's alpha to 0.004 for about 330 ms (glyph-cache warm-up). Hence "drawn, absent 0.15-0.66 s, drawn".
- **Change.** The warm-up runs on a hidden twin (`ScrubberView.warmTwin`, added under the strip, no touches, no exclusion rects, removed after 600 ms); the visible strip is never dimmed.
- **Evidence.** 15 cold starts per build (force-stop with Settings in front, Home, 8 s screen recording, `tools/r13_gap.py` finds frames where the strip's glyph pixels are absent after Home appeared): 7863c2c: gap in **14 of 15** runs (0.24-1.72 s long, starting 0.7-1.8 s after Home appeared); new build: **0 of 17** valid runs (15 + 5 reruns minus 3 runs whose recording did not catch Home, they are in `gap-new2.txt`). Recordings: `coldstart-strip-gap-before.mp4`, `coldstart-strip-stays-after.mp4` (+ `-2`). Fresh installs: the strip present in all recorded runs (6).

### 5. 003 T2 with both edges on
- **Cause.** `scrubber.extraBottom` (band shortened above the button) was set whenever a strip touch area shared an edge with the button, i.e. also for the second edge; the band is one for both edges, so the own edge was shortened.
- **Change.** `extraBottom` only when the strip's own edge is the button's edge (`dotWithStripEdge`); the button's edge keeps its touch exclusion through `buttonBottom` (strip touches never start inside the button's area, also on the second edge, where the band is longer) and the exclusion rect still gives way (`exclusionReserve`).
- **Evidence** (strip glyph extent from screenshots, `r13_bandy.py`): left strip, both on: 1124-2327 (button right); left, both off: 1124-2327; left + "move button with strip": 1069-2139 (shortened, button left); right, both on: 1069-2139; right, both off: 1069-2139. 3-button: left both on 1068-2208 (bar at 2280), right 1013-2020. Taps (gesture nav): left edge y 2330 opens the list at the end, second edge (right) y 2150 opens the list, y 2290 is the button; 3-button: left y 2215 list, right y 2070 list, right y 2130 button; Hebrew system language: left y 2215 list. Sheets `t2-*.png`. The gesture-exclusion rectangles themselves could not be dumped on this image (`dumpsys window` lists no exclusion regions): **not verifiable here**; they come from the same `touchRect`/`exclusionReserve` code (unit-free geometry).

### 6. Gray placeholder icons after pausing the work profile
- **Cause (probable; not reproduced).** The work copies share package names with the personal apps; every availability callback (profile paused: "unavailable" for all work packages) went through `touched` -> `IconLoader.evict(pkg)`, which removed the icons of both copies and bumped the generation, so every visible row went back to the placeholder and reloaded ~100 icons through three workers, a load that can also fail for a moment while the profile changes state (a failed load is not retried until the next published list).
- **Change.** Availability callbacks (`onPackagesAvailable/Unavailable` unless replacing, suspend, unsuspend) no longer evict the icon cache (`AppRepository.availabilityChanged`, `onPackageTouched(pkg, iconChanged)`); `IconLoader` retries a failed load by itself after 1, 2, 3 s and the rows draw again (`onRetry`).
- **Evidence.** Not reproduced on the old build either (6 of 6 pause/resume toggles fine); new build: 12 of 12 toggles (list open) and 10 of 10 "toggle, open the list 0.3 s later, screenshot 1.5 s after" show icons (blue/red icon pixels present, none gray-only), also with 3-button + animations off. The state change itself now shows in the list within 1.5 s every time (before, 1 of 6 toggles was still undimmed at 1.5 s). The original failure is **not proven fixed**; the eviction was the only path found that blanks every row.

### 7. Usability (part 1)
1. **Sections return 0.1-0.2 s after the lift.** The fade was linear over 100 ms (the first half invisible). Now decelerating over 140 ms (`SPOT_RETURN_MS`, like the strip's return), started in `onScrubEnd` as before. With animator scale 5 the fade starts together with the bulge's shrinking on both builds (frames in this note's raw run), and the new one is front-loaded; real-time timing between the lift and the first frame cannot be resolved with this emulator's sparse recording frames (see `rel.py` runs, not saved).
2. **Strip on the left: first rows centered higher.** Not required by the specs (003 A05.3 only asks that the last row can be scrolled clear of the button), so changed: sections are centered in the whole area including the bottom room for the button (`centerExtra`); with strip left and both edges on, "Mail" is centered at y 1187-1272 icon rows (1230 center), as with the strip on the right (`strip-left-list-center.png`). The end of the list still clears the button.
3. **Extra section order for entries enabled within a second.** Cause: everything read in one pass has the same time and ties fell back to the alphabet. `noteArrival` gives each returning package its own callback time (the same package in the other profile within 2 s keeps the same time). Evidence: `pm enable` of "Podcasts" and "Quiz" in one shell call: old build Podcasts above Quiz, new build Quiz above Podcasts (`extra-section-order-before-after.png`, left old, right new); with 0.3 s between the calls both builds were already right. Unit test `InstallTimesArrivalOrderTest`.

### 8. Cold start (`tools/coldstart.sh`, 7 favorites, 6 runs per block, interleaved blocks; ms after the system's Home start line)
Six interleaved blocks per build (cycles 1-3 base first, 4-6 new first), 36 cold starts each, host load average 14-28 (QA runs in parallel; everything is about 4x slower than in round 12). Median (range), ms:

| | 7863c2c (before) | this branch (after) |
|---|---|---|
| firstDraw | 602 (426-2409) | 648 (410-1639) |
| favsReveal | 928 (628-2968) | 912 (667-2282) |
| stripDrawn | 996 (675-3054) | 989 (700-2448) |
| entriesLoaded | 1022 (692-3060) | 1020 (704-2471) |

Per block the firstDraw medians were 570/692 (cycles 1-3) and 622/618 (cycles 4-6): the difference in the first block is noise (nothing on the path to the first draw was changed). Not slower; raw summaries in `docs/worker-notes/r13-list-raw/cs-*.txt`.

## Merge notes
- HomeActivity: `warmStrip`, `heldModel/applyHeldModel`, `releaseIndex/touchedItem`, `provisionalStrip` branch of `updateScrubberVisibility`, `placementOffset(toEnd)`, `applyInsets` (`extraBottom`, `buttonBottom`). ScrubberView: `hits`, `warmTwin`, `buttonBottom`, `inert` removed. Adapters: `applySpot`, `endSpotlight` interpolator. IconLoader/AppRepository/LauncherApp: icons. `SPOT_RETURN_MS` is shared with the picker (`DotPicker`).

## DECISIONS
New entries are in `docs/DECISIONS.md`, section "Round 13 (list)"; corrected in place: round 11 "Strip missing after a fresh install" (provisional strip no longer untouchable), round 4 B1 band shortening, round 8 spotlight (return fade, more marker), round 4 A05.3 (centering). The round-8 entry "Letter indicator on the second edge" belongs to the picker/indicator worker and is untouched.

## Not verified
- Gesture-exclusion rectangles (no dump on this image).
- The original "gray discs" failure (not reproduced).
- Strip/touch latency to the exact first frame on a fresh install (injection latency).
