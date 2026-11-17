# r5-core worker notes (branch work/r5-core)

## Built
- Strip touch before the entries are loaded (QA r5 part 1, first strip touch): `HomeActivity.onSelect` now opens the list layer
  at once (empty, bulge on the strip) and remembers the touched strip item (`pendingSelect`, a `StripItem`, not an index);
  `applyPendingSelect()` (called from `onEntriesChanged`) scrolls to that section when the entries arrive, whether or not the
  finger is still down (a quick tap included). Touch on the star marker while loading hides the list again. The list is not
  diff-animated when it is filled for the first time.
- Faster entry loading: `LabelNormalizer` no longer uses Regex for white-space (hand-written `squeeze`), ICU "Any-Latin" is created on
  a spare thread at start (`LauncherApp`). Profile (logcat `LauncherPerf ... span`, ~1,300 rows, work profile, loaded host):
  toEntries 1.3 s of which normalise 0.95 s, label lookup 0.1-0.2 s, query 0.07-0.2 s per profile, reconcile 5 ms. After: normalise
  0.4-0.5 s, whole load 0.9-1.3 s. Perf.span markers stay in (cheap, once per process).
- Not done, by decision: on-disk cache of the entry list (icons and `LauncherActivityInfo` need the live platform data; stale
  entries would be wrong after package changes). Item 3 (wallpaper-only time) and item 4 (placeholder icons): not changed;
  Home reveal is bound by process start + favourites query (quickLoaded ~0.6 s), already one step with cached icons; prefetch of all
  icons already starts when the entries arrive (`IconLoader.prefetch`).
- Item 5: "Weir" appears only in `strings.xml` app_name (manifest labels use @string/app_name) and the README heading. No other
  occurrence in code, file names, tests, tools or docs. The launcher label in system settings was not looked at (resolve-activity ok).
- Item 6: settings screen checked on the emulator (top and bottom, scrolling to the end): readable, no clipping, no change needed.
  Screenshots `docs/screenshots/r5/core-settings-top.png`, `core-settings-bottom.png`. Not re-checked: EXTRA_SHOW_SEARCH_GROUP
  scrolling and 3-button insets (no emulator time), item 7 not re-run for the same reason.

## Verification
| item | result |
|---|---|
| quick tap on G before entries load (force-stop, Home, tap after 1.1 s; work profile + ~1,300 rows) | 10 of 10 runs: touch before entriesLoaded and list opened at the section (`core-quicktap-before-load.png`) |
| hold 1 s on G the same way | 10 of 10 (`core-hold-before-load.png`) |
| unit tests, lint | pass (new `whitespaceRunsCollapse` test) |

## Cold start (tools/coldstart.sh, 10 runs per cell, ms after Home START; emulator-5558, host load average 10 (before) and 15.6 (after) from other workers: not comparable in absolute terms)
| condition | build | firstDraw | favsReveal | stripDrawn | entriesLoaded | strip+favs+dot same frame |
|---|---|---|---|---|---|---|
| plain 7 favs | before 6d14bcf | 462 | 643 | 666 | 1598 | 4/10 (8/10 within a frame) |
| plain 7 favs | after | 696 | 960 | 980 | 2508 | 4/10 (9/10) |
| plain 25 favs | before | 523 | 704 | 788 | 1734 | 9/10 |
| plain 25 favs | after | 610 | 889 | 1069 | 2607 | 8/10 |
| work + ~1,300 rows, 7 favs | before | 487 | 686 | 722 | 2318 | 10/10 |
| work + ~1,300 rows, 7 favs | after | 602 | 812 | 890 | 2368 | 9/10 |
| work + ~1,300 rows, 25 favs | before | 454 | 640 | 777 | 2206 | 8/10 |
| work + ~1,300 rows, 25 favs | after | 502 | 777 | 870 | 2145 | 8/10 |
The after numbers were taken under a heavier host load; the code before the reveal was not changed. Back-to-back A/B of
entriesLoaded (work profile, 10 runs each, builds alternated, load ~16-18): before sorted 1702 1711 1748 1782 1809 2108 2209 3080
3300 3333 (median ~1960); after 1280 1467 1509 1513 1662 1864 1952 2007 2032 2845 (median ~1760).

## DECISIONS (new)
- A strip touch before the entries are loaded opens the list layer immediately (empty) and scrolls to the touched section
  (matched by letter, not index; letter gone: list end) when the entries arrive; a quick tap leaves the list open there.
- Entry list is not cached on disk (stale data and live activity infos needed); load time reduced by cheaper normalisation.
## Questions: none. New dependency/asset: none.
