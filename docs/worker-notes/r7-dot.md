# Round 7, worker dot (task 004 part A, D2 and B6 for dot/*)

## (a) Built
- A3: `DotGestures.kt` restored to the released rule (05 §6, criterion 21). Far-distance code removed (`FAR_SLOPS`, far preview, menu skip, release-as-swipe) and `EARLY_RUN_DELAY_MS` removed: an early long press (150-300 ms) runs its action at the release. After registration the preview stays the long-press icon; hold-for-menu opens the menu wherever the finger is. The late-timer correction (a move before 300 ms by event time still cancels the long press) is kept.
- A1: `DotPicker` has its own `ScrubberView` over the list (new `StripItem.Actions` top marker, glyph a small diamond). Strip = top marker + letters that have an app. Releasing only scrolls. `bothEdges`/`leftSide` come from `app.settings.state` at open. The list reserves the strip's touch width + 4 dp on its edge and 44 dp on the other edge when both edges is on. Resting highlight follows the list's top section.
- A2: `DotShortcuts.withShortcuts()`: one broad query per user (fallback: per package) in a background pass at each picker open; result cached in the picker between visits. Chevron only for packages in the set.
- D2: picker: slide (40 dp) + fade-in with spring via `Motion.slideFadeIn`, exit 24 dp + fade (`slideFadeOut`); options menu: scrim fade + sheet rise 72 dp with spring, exit fade + 48 dp. A closing panel passes touches through and `isOpen` is false at once; a generation counter protects against reopening during an exit. Home button / hand-over between panels / drag-dismiss close instantly. Animator scale 0: instant (Motion.enabled).
- B6: picker rows use `sdpi`/`UiScale.factor` (row min height, icon 36, chevron 48, text sizes). The dot button is not scaled.
- Small edits outside dot/*: `list/AppListModel.kt` (+`StripItem.Actions`), `ui/ScrubberView.kt` (glyph and 0.85 size for Actions).

## (b) Criteria
| Criterion | Status | Evidence (docs/screenshots/004/dot/) |
|---|---|---|
| T1 | verified on emulator | picker-strip.png, t1-scrub-M.png (M shown, picker open, nothing assigned) |
| T2 | verified on emulator | t2-top-marker.png (scrolled to head: actions) |
| T3 | verified on emulator | t3-search-notifier-no-chevron.png (Notifier no chevron), t1-scrub-M.png (Maps, Messages have one) |
| T4 | verified on emulator | t4-slide-far-up-runs-longpress-action.png (settings opened, not quick settings); also unit test |
| T5 | verified on emulator | t5-hold-menu-while-away.png; unit test |
| T6 | verified on emulator (press 200 ms opened the settings at once, t6-press-200ms-runs-longpress-action.png) and unit test (no clock advance needed) |
| T28 picker part | verified on emulator | t28-picker-mid-opening.png (mid-fade), t28-result-menu-after-mid-animation-tap.png (item tapped during the animation was assigned: Swipe right = Open camera); picker-open-tap.mp4 (recording) |
| T28 Back/Home during animation | by design (isOpen false at once, touches pass); not separately recorded |
| T29 (picker/menu part) | not run on emulator; code path `Motion.enabled` false = instant |
Emulator note: adb `input` starts take 0.3 s+ under load, so a "tap during animation" needs a slowed animator scale (used 10) to be reliable.

## (c) DECISIONS to add
- Strip of the picker: top marker is a new item (diamond glyph) meaning "head of the picker = built-in actions"; no end marker, because nothing follows the last letter (shortcuts are inline rows under their app).
- The strip is hidden while the search field has text (the list is short and filtered); rows then get no strip room.
- Strip jumps: top marker scrolls to position 0 (Clear/tip rows then the Actions header); a letter scrolls its first app row to the top.
- Picker list room: strip touch width + 4 dp on the strip edge; 44 dp on the other edge while both edges is on. Picker strip view is full width over the list (touch only in the two edge zones).
- Gesture exclusion: the picker's strip declares its own rect (ScrubberView); Home's strip is under the opaque picker and has the same edge, so rects overlap and the platform limit is not exceeded in the union (not measured).
- Expand control: resolved in one background pass at picker open, cached between visits; unknown (first ever visit before the answer, or a service that refuses) = no control; late answer rebuilds rows (typically before the fade-in has visibly progressed). The "shortcuts none / unavailable" note rows stay as a fallback.
- A3: a release between 150 and 300 ms runs the action at the release, flash and halo still play.
- Motion values: picker enter 220 ms spring (40 dp rise), exit 150 ms (24 dp); menu scrim fade 140 ms, sheet 220 ms spring 72 dp rise, exit 150 ms 48 dp. Instant with animations off.
- Picker rows scale with the size setting (row 56 dp, icon 36 dp, chevron 48 dp, text 12 to 16 and 13 to 16 sp each times the factor).
## Entries that no longer apply (lead removes from docs/DECISIONS.md, "Dot button (r5-dot)")
- Item 2 (Far distance A05.8) and item 3 (Hold-for-menu beyond the far distance): both removed.
- Item 1 (event-time decisions) still applies. Item 4 (plain long press A05.7) unchanged. Also remove any STATUS rows for 003 T18-T20 and any text mentioning FAR_SLOPS or the 120 ms early-run delay (`EARLY_RUN_DELAY_MS`, spec 05 §8 "action starts this long after release").
## (d) Questions: none.
## (e) Credits: none.
## (f) Known gaps
- The strip band in the picker uses ScrubberView's current band; it will follow the home worker's B2 change after merge. The picker uses a full-width ScrubberView; if the home worker's both-edges implementation needs a different view setup, check the picker after merge (it only sets `leftSide`, `bothEdges`, `insetBottom`, `items`).
- Both-edges (mirrored drawing) in the picker not verified here (home worker's part is not in this branch).
- T29 and Back/Home-during-animation not exercised on the emulator.
