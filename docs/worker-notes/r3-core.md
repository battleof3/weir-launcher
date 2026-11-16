# Worker r3-core: notes for DECISIONS.md and what changed

## Cold start before (base build 4360763 plus log markers only)

Method: emulator `phone` (swiftshader, 53 sample apps, 7 favourites, no work profile). Per run: open system Settings,
`am force-stop dev.cleanroom.launcher`, `logcat -c`, `input keyevent HOME`, wait 7 s, read logcat with `-v epoch`.
T0 = the ActivityTaskManager "START u0 {act=MAIN cat=[HOME] cmp=dev.cleanroom.launcher/.HomeActivity}" line (the Home press
as the system sees it). Markers (tag `LauncherPerf`, new `Perf.kt`, each logged once per process): `firstDraw` (first
frame of our window = Home window visible), `favsReveal` (favourites fade starts), `stripDrawn` (first onDraw of the strip
with its letters), `entriesLoaded`, `quickLoaded`. `Displayed` from the system was +748 ms in the one run I looked at.
The script is in /tmp only (r3cold.sh); the numbers are milliseconds after T0, 6 runs:

| marker | median | range |
|---|---|---|
| Home window visible (firstDraw) | 359 | 316 to 475 |
| favourites visible (favsReveal) | 567 | 475 to 904 |
| strip visible (stripDrawn) | 1201 | 965 to 1430 |

So the strip came 0.5 to 0.9 s after the favourites (QA saw 2.2 s on its emulator; the delay was random, see cause).

## Cold start after (same method, 8 runs, same device state)

| marker | median | range |
|---|---|---|
| Home window visible (firstDraw) | 340 | 317 to 350 |
| favourites visible (favsReveal) | 477 | 448 to 490 |
| strip visible (stripDrawn) | 503 | 473 to 537 |

The strip is drawn in the same frame as the favourites (revealDraw and stripDrawn are 3 to 9 ms apart).
The first strip touch after a cold start: the frame after the first bulge draw took 180 to 217 ms before (list and bulge
visible about 0.27 s after the touch, matching QA); after the pre-warm it takes 100 to 150 ms (later touches 30 to 80 ms).
Measured as: force-stop, Home, wait 6 s, `input swipe x y x y 800` on the strip, markers `stripTouch`, `showList`,
`listDrawn`, `bulgeDrawn` plus a temporary main-looper "slow message" log (removed again).

### Cause
1. `updateScrubberVisibility()` computed the strip's visibility before it updated `revealed`, so on the call that revealed
   Home the strip stayed GONE and only appeared on the next unrelated call (any settings, dot or notification update, or the
   600 ms grace timer). That is the random 0.5 to 2+ s gap after the favourites.
2. The strip also waited for the full entry list (needs the whole launcher-apps read, ICU transliteration etc.).
3. First touch: first rasterisation of the enlarged strip glyphs and shadows, the bubble, and the first draw of the list
   layer (plus a full `notifyDataSetChanged` of the list on every open, even when nothing had changed).

### Fix
1. Order fixed (reveal computed first).
2. The strip letters of the last run are cached in `files/strip-letters.txt`; Home builds the strip from them at once and
   reveals favourites and strip together as soon as the favourites resolve (`quickLoaded`), not when all entries are in.
   The cache is rewritten when the real letters differ. A touch on the strip before the entries arrive is remembered and
   applied as soon as they do (`pendingSelect`). First ever run (no cache): same as before, waits for the entries.
3. Pre-warm: 0.7 s after Home is revealed and the entries are in, the list layer is drawn once at alpha 0.004 and the strip is
   drawn magnified at five finger positions at alpha 0.004 (150 to 330 ms), then both go back to normal; a real touch
   ends the warm-up at once. List open no longer rebinds all rows when the model is unchanged (`AppListAdapter.sameRows`).

## DECISIONS entries (to fold in)
1. Work-profile install times (spec 01 §3/§6): the platform's `LauncherActivityInfo.firstInstallTime` returns the PERSONAL copy's
   time for work entries (it reads the caller's package manager; cross-user `getPackageInfo` is a SecurityException for a normal
   app; checked on the emulator against `dumpsys package`, which does have per-user times). So work entries use the time the
   launcher first saw them (`FirstSeenStore`, `files/work-first-seen.tsv`): the install callbacks arrive while the launcher
   runs, so that is the install time to within about a second. Entries met before their profile was first read live (first
   run after an update, or a profile that appears with the launcher) get time 0 = not new, because nothing says when they
   were installed. An entry missing from a live read is forgotten (reinstall counts as new). Personal entries keep the exact
   platform time. Limitation: a work app installed while the launcher was not running counts as installed when next seen.
2. Paused work profile (spec 01 §5/§7): a tap on a dimmed row launches through `LauncherApps.startMainActivity` like any row;
   the platform shows its own "Unpause work apps?" dialog. The launcher no longer calls `requestQuietModeEnabled` anywhere
   (`AppRepository.requestUnpause` deleted). Dimmed launches are not recorded in usage.
3. Search results stack upward from the field (DECISIONS 16 is now true): `LinearLayoutManager(reverseLayout = true)` and
   `SearchStack.order()` turns the top-down section list into adapter order (apps first, best result at the bottom next to the
   field; each other section reversed so it reads top-down with its header above its rows; the web block moves first when
   no app matched, because then it is the Enter target). `SearchController.go()` still uses adapter position 0.
4. Hint when favourites are saved but all unavailable: "Your favourites are unavailable right now. They come back as soon as
   their apps do." (string `favourites_unavailable_hint`); "No favourites yet" text only when none are saved.
5. Legibility over a light wallpaper: favourite and list labels get one extra wide soft halo pass (10 dp radius, 80 % black)
   under the existing two dense shadow passes. Nothing else changed.
6. Perf markers (`Perf.once`, logcat tag LauncherPerf) stay in the code; they are cheap.

## Files touched (shared)
HomeActivity.kt (reveal order, cached strip, pre-warm, pendingSelect, hint text choice, launchEntry without unpause, Perf
markers), ui/ScrubberView.kt (warmUp, Perf), ui/Adapters.kt (AppListAdapter.sameRows), ui/AppRowView.kt (halo pass),
data/AppRepository.kt (FirstSeenStore use, requestUnpause removed), res/values/strings.xml (one string).
Search layout (small): ui/SearchPanel.kt (one line: reverseLayout), search/SearchController.kt (one line in `render()`:
`SearchStack.order(...)` around `SearchLayout.build(...)`), new search/SearchStack.kt. Nothing in SearchAdapter, SearchLayout,
SettingsSearch or the sources.
New: Perf.kt, data/FirstSeenStore.kt, search/SearchStack.kt, test R3CoreTest.kt.

## Verification (screenshots in docs/screenshots/)
- r3-core-extra-section-work-times.png: extra section with a work copy installed after launcher start listed by its own time
  (Clock, work badge) between the personal Radio (newest) and Quiz; the old work copy of Quiz (personal copy reinstalled
  later) is NOT listed.
- r3-core-paused-work-system-prompt.png: work profile paused (quiet mode flag confirmed in `dumpsys user`), tap on a dimmed
  row: the system's "Unpause work apps?" dialog; logcat shows no launcher call (I used a temporary debug receiver only to
  pause the profile; it is not in the commit).
- r3-core-search-stack.png, r3-core-search-few.png: results above the field, first result (Notes, "Press Go to open") next to it.
- r3-core-3btn-home/list/search.png: three-button navigation (real bar after `adb root`, `setprop qemu.hw.mainkeys 0`,
  `stop; start`), no overlaps: last favourite and the list end above the bar, the dot button above it, search field above
  keyboard and bar.
- r3-core-hint-unavailable.png, r3-core-home.png.
