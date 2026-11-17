# Round 8, worker list (answer 006, indicator on the second edge, "newly installed")

Branch work/r8-list, emulator slot A (5556), Android 14 1080x2400. Screenshots and recording: docs/screenshots/r10/list/.
Sample set: the 50 `:samples` apps (J: Jotter; short M: Mail, Maps, Maps Lite, Messages), notifier, work profile user 10 (`pm create-user --profileOf 0 --managed work`).

| Item / criterion | What changed | Verified |
|---|---|---|
| S1 section gap | 24 dp (x size step) above the first row of every section incl. `#` and the extra section (item decoration in HomeActivity, `isSectionStart` in AppListAdapter); picker: same above each letter's first app (DotPicker `gapAbove`) | emulator: S5-hash-release.png (`#`/A/B), S5-more-release.png (Y/Z and the extra section), S1-picker-top/sections.png |
| S2 | Setting on: strip touch jumps the list to the final position and hides all rows outside the section (adapter alpha mask); change J to M in one frame | S2-J-only.png, S2-M-only.png, scrub-spotlight.mp4, frames-section-change.png (J to M is a single frame step) |
| S3 short M | Release fades the other sections in over 100 ms, nothing scrolls | S3-M-release.png (M with L above, N below), frames-release.png (Olmuhle stays at the same y in every frame) |
| S4 | More marker: only the extra section, list at its end; favourites marker: Home | S4-more-only.png, S4-favourites-home.png |
| S5 | `#` release at the top, more release at the end, no blank space | S5-hash-release.png, S5-more-scrub.png, S5-more-release.png |
| S6 picker | Same mechanism and setting; letter = that section's apps, top marker = built-in actions only | S6-picker-*.png |
| S7 setting off | Setting `scrub_only_section` (default on, SettingsActivity row, read at touch-down, no restart); off = earlier behaviour with the centred first entry | S7-setting-row.png, S7-off-*.png (toggled live in the settings screen) |
| Pure placement function + tests | `list/SectionPlacement.kt`, `SectionPlacementTest` (centre, top and end exceptions, short content, variable heights, ranges) | unit tests pass |
| Indicator, second edge (qa-r8 visual 4) | On the edge where rows begin (left LTR, right RTL) the round indicator is drawn at the opposite edge; end-side edge unchanged | ind-home-left-ltr.png, ind-list-left-ltr.png, he-right.png (Hebrew system language, right edge), he-left.png |
| "Newly installed" asymmetry | `InstallTimes.timeFor`: "became available" rule, identical for both profiles; stale callbacks (> 2 min) ignored; bulk (> 30 packages) ignored; remembered | emulator with work profile, clock +4 days, `pm disable-user`/`pm enable` of one package in both profiles: both copies listed (newly-installed-both-profiles.png), same after a force-stop (newly-installed-after-restart.png); unit tests in R3CoreTest (InstallTimesTest) |
| Regression: strip criteria 19-34, T7-T10 | Not run in full; exercised: strip from both edges on Home and in the list, tap and scrub, `#`/letter/more/favourites, hidden-on-Home untouched, 3-button (nb-*.png: strip above the bar, more marker ends above the bar), animations off (anim-off-*.png), Hebrew system language (right-to-left rows, both edges) | emulator |

## Notes for the merge
- Shared files touched: HomeActivity.kt (decoration, spotlight functions, scrub listener, `scrollListTo` now uses `placementOffset`), Adapters.kt (AppListAdapter spotlight/mask), AppRowView.kt (`setSpotAlpha`), Stores.kt (`scrubOnlySection` last in `Settings` and in `read()`), SettingsActivity.kt (one switchRow), DotPicker.kt, ScrubberView.kt (indicator only), strings_r8_list.xml.
- Rows outside the spotlight are only hidden (alpha), never removed: the full list is the one that was scrolled, so there is no rebind and no jump on release.
- Section change is instant (no crossfade); the release fade is 100 ms (`SPOT_RETURN_MS`).
- Known gaps: criteria 19-34 / T7-T10 were not re-run item by item (spot checks above); the work profile "became available" rule counts a package that reappears after a transient missing read during an update as new (not seen on the emulator). A spotlight with a model change during the touch re-places the section (not exercised). No Hebrew string for the new setting (the app has no translations).
- Not done: the recording is of the English build, gesture navigation; Hebrew/3-button were checked with screenshots only.
