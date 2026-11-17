# r6-core worker notes (branch work/r6-core, emulator 5554)

Method for all timings: `tools/coldstart.sh` (force-stop, Home, screen recording + LauncherPerf markers, ms after the system's Home START line),
work profile (user 10) + 57 sample packages in both profiles (~1,050 launcher rows after removing the 130-alias "many"), 25 favourites,
gesture navigation, hint card on. Absolute numbers move with host load (other workers' emulators); only interleaved A/B runs are compared.

## Item 1: start-up and loading state
Before (base 97b9640, first measurement, 10 runs, host load ~13): firstDraw 473, favourites/strip/dot revealed 928 (strip drawn 1022),
quickLoaded 802, entriesLoaded 2072 (range 1863-2870). Profile: `loadQuick` = 25 sequential platform queries on the single IO thread
(about 300 ms), then the full load: personal toEntries 740 ms (label lookup ~650 ms of it), work 120 ms, then publish; on the main thread
model build 100-180 ms + `icons.prefetch(entries)` (1,100 coroutines) 100-190 ms right while Home faded in.

What changed:
* `AppRepository`: per-profile reads in parallel (pool of 4), coordinator on its own thread (no longer queued behind the favourites/usage/dot work on the IO thread);
  favourites resolved by parallel per-package queries; the full per-profile queries start right behind them; `publish` (favourites reconcile + hand-over to main) runs
  on the loader thread, only the dot reconcile goes to the IO thread; disk writes (install times, work entries, label cache, icon sweep) after the hand-over.
* **On-disk label cache** (`LabelCache`, `files/label-cache.tsv`): label + normalised label per component, valid only for the same stamp (APK path, mtime, size, split count)
  and the same header (SDK, locales, launcher build time). The entry list itself is NOT cached: it always comes from the live query, so
  uninstalled/disabled apps can never appear. Package callbacks drop that package's cached labels, a locale change clears all. First start after an install/update fills it
  (slower, like before), later starts skip ~1,000 label lookups (the biggest cost) and normalisations.
* App-list model built off the main thread (on the loader thread before the entries are published; fallback thread when most-used order is on);
  main-thread work after the entries arrive dropped from ~300 ms to ~60-80 ms.
* `IconLoader` rewritten: queue with "demand" (newest request first, what is on screen) before "background" prefetch, 3 worker threads, results drained in batches, byte-bounded cache (40 MB),
  favourites' icons pinned, **disk cache of all icons** (`cache/icon-cache`, file name = hash of entry id + stamp + size, swept when entries change). Prefetch is in list order and bounded by the cache room.
  Fixed a lost-wake-up in the result drain found while testing (rows stayed grey for ever).
* (c) Strip touch before the entries are there: the list opens over a skeleton (`ui/ListSkeleton`, icon discs and label bars in the list's geometry, mirrored in RTL, "Loading apps" for screen readers),
  the strip bulge/indicator work as usual, the touched letter is remembered (`pendingSelect`), and when the entries arrive the rows replace the skeleton with a 140 ms cross-fade at the touched section.
  Test hook (debuggable builds only): `files/debug-load-delay` (ms) delays the first publish. Screenshots: `docs/screenshots/r6/core/loading-skeleton.png`, `loading-then-list-at-letter.png`.
* (d) Grey placeholders: caused by the FIFO prefetch queue (visible rows waited behind 1,000 prefetches), a 600-icon LRU thrashing, and the drain bug. Now demand-first + disk cache; after a jump to the end of the list
  (`more-section-icons-loaded.png`) all icons are real 2 s after the touch. Not fixed: the very first start after install has no disk cache yet (icons come from the platform, a second or two for far-away sections).

After (final code, interleaved A/B on the same emulator, same data, 10 runs each, 5 cycles of 2 runs, label/icon caches warm):
| condition | build | firstDraw | favourites+strip+dot revealed | entriesLoaded |
|---|---|---|---|---|
| idle host (load ~5) | base | 395 | 558 | 1420 (1263-1539) |
| idle host | new | 430 | 589 | 1390 (1343-1511) |
| 6 busy shell loops on the device (QA-like starvation) | base | 901 | 1634 | 3614 (3333-3812) |
| 6 busy loops | new | 952 | 1442 | 3223 (2888-3388) |
Reading: under CPU starvation the reveal is ~190 ms (12 %) and the entries ~390 ms (11 %) earlier; the profile read itself finishes at ~0.6 s instead of ~1.35 s (idle), but on an idle host the end result is
no faster because both builds are then bound by the main thread (two Choreographer frames of 400-600 ms on the software renderer right after the reveal and after the list is filled)
and the reveal itself is about 30 ms LATER (firstDraw +30 ms; cause not found: Application.onCreate additions are trivial, noise or class loading of the new classes). Same-frame reveal of strip+favourites+dot: 7-9 of 10 (base 6-8 of 10).
Honest summary: the "entries loaded after 4-8 s" case is improved by a modest amount, not by the factor I hoped for; the remaining time is main-thread first-frame cost (software rendering, cold JIT). Ideas not done: baseline profile / AOT hints, drawing fewer favourites rows in the first frame, moving the list layer's first layout after the reveal.
Wallpaper-only time: reveal needs the favourites resolved; now ~0.58 s idle (was ~0.56 in the same A/B for base): not reduced on an idle host, reduced under load (1.63 -> 1.44 s). I could not make it shorter without drawing Home before the favourites are resolved.
Quick dot taps in the start-up window: not measurable with `input tap` (8 loaded runs, tap at +0.95 s: indistinguishable screenshots; the tap action itself leaves no visible trace in this setup), the gesture code is the dot worker's; the earlier reveal and the cheaper main thread after it (60-80 ms instead of ~300 ms) can only help.

## Item 2: hint card over favourites
`layoutFavs`: while the card is visible the favourites' scroll area starts below it (`cardBottom`), animated on dismiss/appearance (160 ms), list kept at its top; the card consumes touches (`isClickable`) so a tap never reaches a row behind it.
Verified with 25 favourites: `hint-25favs-top.png` (first row fully below the card), tap on the card text (300,150): Home stays, ✕ dismisses (`hint-dismissed.png`), also 3-button (`3btn-hint-25favs.png`) and RTL (`rtl-home-strip-right.png`, `rtl-home-strip-left-dot-with-strip.png`; card padding now relative).

## Item 3: "newly installed" (work vs personal)
Cause: work copies got `FirstSeenStore` time = "first seen by the launcher" (platform time is the personal copy's); an app that was disabled/re-enabled in the work profile left the live list and was FORGOTTEN, so on re-enable it was "first seen now" = newer than everything,
and for apps installed in both profiles the work copy was seen a moment after the personal copy's platform time, so it was always above it.
Fix (`InstallTimes`, replaces FirstSeenStore; file `files/install-times.tsv`, the old file is ignored): the platform's firstInstallTime is the base for EVERY entry of both profiles. Verified on the device with `dumpsys package`: for a package that is not installed for the personal user the platform answers 0;
only then (work-only apps) the time is the install callback / first sighting (and 0 = old for entries present at the first live read of the profile). One more correction for both profiles: a package already installed in the other profile long ago and installed into this one later
(a witnessed "added" callback > 60 s after the platform time, package not in this profile's previous list, no removal callback in the minute before = not an update) uses the callback time. Decisions are remembered and only forgotten when the package is really gone (`packageGone`), never on disable/enable or pause.
Order in the extra section: newest first, then label, then personal before work (unchanged `AlphabeticalOrder`), now actually reachable. Unit tests: `InstallTimesTest` (5), `NewlyInstalledOrderTest`.
Device: disable+enable "Calendar" in both profiles: not in the extra section; "Podcasts" reinstalled in both profiles: personal then work at the top (`newly-installed-both-profiles-tie.png`); "Radio" installed in the work profile only: at the top (`newly-installed-work-only.png`).

## Item 4: toast over the dot button
`ui/HomeSnack` (own pill, centred, bottom margin = navigation inset + the dot button's band `dot.bandReserve`, touches pass through, fades, 2.5 s, screen-reader live region) replaces all `Toast`s in HomeActivity (10th-favourite message and the failure messages); text and counting rules unchanged (`snack-10th-favourite.png`, clear of the button). Search/notification-panel toasts are other workers' files and still system toasts.

## Item 5: RTL (he app locale)
Checked: Home (favourites, notification hint card, strip right and left, dot button with "move with strip"), app list (marker column at the strip side of the icon, work badge, section letters, bulge/indicator on the strip's side), options sheet, reorder screen (handle at the end), settings screen.
Fixed: options sheet (rows were left-aligned, header title gap physical: `textAlignment=VIEW_START`, relative padding), hint card padding, reorder panel bar, settings header/groups/rows/switch rows (relative padding and start alignment); the back arrow already auto-mirrors.
Everything else was already correct after the lead's foundation (screenshots `rtl-*.png`). Not checked: expand chevron / previews in RTL (needs the notifier flow), search panel and dot panels (other workers' files; the QA remark about the search clear control sitting over the typed text in RTL belongs to the search worker).

## Item 6: 3-button navigation, gesture navigation, regressions
3-button (overlay + mainkeys + framework restart): Home, hint + 25 favourites, favourites bottom, list end with the more marker (last row ends at the bar top), strip, button above the bar: `3btn-*.png`. Gesture navigation: favourites bottom (`gesture-favs-bottom.png`), `#` and `Z` jumps, G jump (list opens at G with the section's first row at the centre).
Regression-touched criteria re-checked visually: 5 (rows from both profiles, no duplicates), 19-22 (strip letters, jump positions, `#`/Z ends), 27-33 (strip, more section, settings entry), 38 (10th favourite message), 39/45 (25 favourites scroll to the last), 44 (<=9 favourites at ~41 %), 46, 63 (cold start numbers above). Unit tests: all pass.

## DECISIONS (proposed)
* Newness time of an entry in either profile = the platform's first install time; 0 from the platform (package not installed for the personal user) = time of the launcher's install callback / first sighting (old if met at the first live read of the profile). A witnessed install more than 60 s after the platform time, of a package new to that profile and not just removed, uses the callback time. Decisions persist (`install-times.tsv`) and are dropped only when the package is gone. Ties: newest first, then label, personal before work.
* Entry labels (and their normalised forms) are cached on disk per component with an APK stamp; the entry list is never cached (live query every start). Icons of all entries are cached on disk with the same stamp. Stale data is therefore limited to labels/icons of an unchanged APK.
* A strip touch before the entries are loaded shows a skeleton list (not the half-empty list) and cross-fades to the rows at the touched section when they arrive.
* While the notification hint card shows, the favourites' scroll area starts below it; the card is touch-opaque.
* Home messages use the launcher's own pill (`HomeSnack`) above the navigation area and the dot button's band instead of system toasts.
* RTL convention for text: texts in rows/sheets/settings use `TEXT_ALIGNMENT_VIEW_START`, paddings relative.
DECISIONS entries now wrong: Round 3 #1 ("work entries use the time the launcher first saw them (`FirstSeenStore`, `files/work-first-seen.tsv`) ... An entry missing from a live read is forgotten (reinstall counts as new)" -> replaced by the first bullet);
Round 5 (r5-core) "Entry list is not cached on disk (stale data and live activity infos needed)" -> still true for the list, but labels/normalised labels and icons are now cached (second bullet); the r5 "strip touch before the entries are loaded opens the list layer immediately (empty)" -> now over the skeleton.

## Known gaps
* Idle-host cold start is not faster (reveal +30 ms, entries -30 ms); gains only under CPU starvation (about 11-12 %). Main-thread first frames dominate.
* Quick dot taps in the start-up window not measured (see above).
* First start after install/update has cold caches (labels and icons from the platform).
