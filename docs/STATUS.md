# Status — task 001 (proof of concept)

Updated 2026-11-15.

## What was built

A Kotlin / Android Views launcher implementing specs 00–04: edge-to-edge single-instance Home activity with
favourites, the letter strip (scrubber) bridging Home and the alphabetical app list, an options sheet, favourite
reordering, package-change handling for all profiles, app search with tiered matching, and a four-setting
settings screen. See `docs/DECISIONS.md` for all choices and `docs/QUESTIONS.md` for open questions.

## How to build

See `README.md`. In short (`ANDROID_HOME=/opt/android-sdk` or `local.properties` with `sdk.dir`):

* `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
* `./gradlew --offline assembleDebug`, `./gradlew test`, `./gradlew lint`

## Verification actually done

* `./gradlew assembleDebug`, `test` and `lint` succeed (lint: 0 errors, about 30 warnings), also **offline** from a fresh
  `git clone` into `/tmp` with only `ANDROID_HOME` set.
* 40+ unit tests (offline) cover: normalisation and index letters, natural and tie-break sort order, most-used order, list
  sections / extra section / strip mapping, matching tiers, initials not matching, typo thresholds, ranking, the 50-result cap,
  the empty-query suggestion merge (sources, 15-minute and 14-day windows, de-duplication, trimming order), and the favourites
  reconcile rules (14-day memory, restore in place, single-activity migration, profile read failure).
* **No emulator or device was available in this environment, so nothing was run on Android.** Every UI criterion below is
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
