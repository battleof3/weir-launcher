# Worker r4-core: notes (task 001 visual and layout items, round 3 leftovers)

Emulator `phone` (swiftshader), port 5554. Tools: `tools/coldstart.sh <serial> <runs> <outdir> [favourites]` (cold start: START-line
markers from logcat plus screen recording analysed by `tools/coldstart_analyze.py`), `tools/firsttouch.sh <serial> <runs> <wait_s>`
(first strip touch), `tools/gen-bulk.sh` (writes `samples/src/bulk{1,2,3}` manifests: 3 packages x 159 launcher aliases + the
main activity = 160 each; flavours `bulk1..3` in `samples/build.gradle.kts`). With 3-button navigation set
`COLDSTART_DOT=900,2100,1070,2270` for the dot region.

## Cold-start method
Per run: open Settings, force-stop the launcher, `screenrecord` (6 s), Home key. Markers (LauncherPerf) are ms after the system's Home
START line. Recording analysis (frame times relative to the first frame after the Home press that the screen reacts to; strip =
x 1000-1080, favourites = x 60-800 / y 1000-1700, dot = bottom right): for each region the "coverage" of its settled content
(brightness at the pixels that carry it, relative to the darkest value seen there = bare wallpaper) must be >= 10 % and stay so;
the first such frame is the appearance frame. "same frame" = all three regions have the same frame index; "within one frame" =
indices differ by at most 1; gap = max-min of the three appearance times. `favs_stable`: region within a small diff of the settled
frame (real icons drawn). 10 runs per cell, base = build 479cbe6 (/tmp/r4core-base.apk), new = this branch.

## Results (10 runs per row; median / range)
Plain: gesture navigation, no work profile, ~125 launcher entries. WP: work profile + 3 bulk packages (1,100+ rows), 3-button navigation.

| condition | build | favsReveal ms | strip,favs,dot same frame | within 1 frame | gap strip..dot ms | favs placeholders -> real icons |
|---|---|---|---|---|---|---|
| plain, 7 favs | base | 871 / 656-1058 | 0 of 10 | 1 of 10 | 288 / 172-342 | icons late (grey circles until entries) |
| plain, 7 favs | new | 694 / 656-952 | 4 of 10 | 10 of 10 | 32 / 0-96 | no placeholders in any run |
| plain, 25 favs | base | 836 / 684-993 | 0 of 10 | 0 of 10 | 260 / 193-403 | as above |
| plain, 25 favs | new | 814 / 707-1142 | 9 of 10 | 10 of 10 | 0 / 0-0 | none |
| WP+1100 rows, 7 favs | base | 768 / 706-1092 | 0 of 10 | 4 of 10 | 287 / 144-569 | as above |
| WP+1100 rows, 7 favs | new | 718 / 651-1057 | 8 of 10 | 10 of 10 | 0 / 0-35 | none |
| WP+1100 rows, 25 favs | base | 776 / 668-909 | 0 of 10 | 1 of 10 | 274 / 212-369 | as above |
| WP+1100 rows, 25 favs | new | 845 / 698-1118 | 10 of 10 | 10 of 10 | 0 / 0-0 | none |

In each "new" row some runs (up to 1, "n=9") could not be scored for one region by the analyser; counts are of 10 runs. The remaining
runs that are not in the same frame differ by one frame (up to 96 ms, in plain 7 favs: 6 runs) with the strip first; I did not find the
cause (all three start their 150 ms fade in the same call; on this emulator a frame takes 25 to 200 ms). Strip and dot never lag.
Why the base looked like "strip first, favourites later": favourites drew grey placeholders (the platform icon calls) for 0.2-0.6 s
after the reveal, the dot button was shown independently of the reveal, and the first fill of the favourites list ran its item-add
animation again after the reveal. Screenshot of 4 consecutive frames of a new run: docs/screenshots/r4-core-coldstart-frames.png
(empty wallpaper, then strip + favourites with real icons + dot in one frame).
Home is not drawn earlier than before (favsReveal is about the same): the cost moved from "after" into the shared reveal.

## First strip touch after a cold start (item 3)
Before the fix (WP env, wait 4 s): touch to first list frame median 329 ms (180-436), to first bulge frame 358 (204-521). Cause: the
main thread rebuilt and re-sorted the 1,100-row model on every list open (refreshListModel 150-200 ms at the first touch), and the
bulge's first frame was 0 (animator). After (12 runs, wait 4.5 s): list 46 ms (28-148), bulge 52 ms (32-156), 11 of 12 under 85 ms.
A touch that comes before the entry list is loaded (1.2-2.6 s after start with 1,100 rows) still waits for the entries (pendingSelect
from round 3); the bulge is there in 33 ms but the list appears when the entries do. Not solved: loading 1,100 entries takes that long.

## Items
1. 3-button "..." (more marker) 45 px short: reproduced with the base build (work profile + 1,100 rows, extra section ending in a work
   row: last row 2215-2325 under the bar). Fix: `keepAtEnd()` (see DECISIONS r4-core 6). After: last row 2170-2280 in 3 of 3 runs,
   also after force-stop; gesture navigation: last row ends at 2400. I could not find the exact layout step that left the list short
   (the plain env never reproduced it), so the fix is a post-layout end correction, not a cause removal. Screenshots
   r4-core-3btn-more-end.png, r4-core-gesture-more-end.png.
2. Cold start build-up: see table and DECISIONS r4-core 1, 2.
3. First touch: see above.
4. Reorder (25 favourites, Alarm moved two rows down, Back): Home shows "Bulk 1" at the top, list at its top (r4-core-reorder-home-top.png).
5. Lift-off: DOWN at C, MOVE to W, UP reported at Z: list ends at Z (Z first row at the list centre), strip emphasises Z
   (r4-core-liftoff-z.png); DOWN at M, MOVE, UP at the favourites marker, and `input swipe` M to star in 150 ms: Home
   (r4-core-liftoff-star.png; the two screenshots were pixel-identical).
Regression checks (manual, 3-button env and gesture env): criteria 20-31 (list opens positioned at the touched letter, centring,
tick/bulge, drag, release, star returns Home, fast slides) behaved as before; unit tests and lint ran clean (`gradle test lint`).
No new unit tests: the changes are view/timing code (ScrubberView ACTION_UP, scroll fix, icon persistence) that I checked on the device.

## Files touched
HomeActivity.kt (reveal gating on icons, dot after reveal, item animator, model-rebuild skip, closeReorder scroll, keepAtEnd,
favIconsReady), ui/ScrubberView.kt (ACTION_UP, bulge first frame), data/IconLoader.kt (disk persistence), LauncherApp.kt (preload),
samples (bulk flavours), tools/*. Not touched: FavouritesAdapter, dot code.
