# Round 7, worker "look": B6 (size, except the dot picker), C (language), D (motion)

## (a) What was built
- B6: text sizes of search results (rows, section headers, contact/SMS rows, photos), search field and clear control, panel (header, entries, buttons text, reply field), options sheet, reorder title are multiplied by UiScale.factor; row/field/header heights use sdpi. AppRowView text now uses `Context.ssp()` (sp, so the system font size still applies, times the factor); the fixed dp offsets inside preview rows (label baseline 26, time 25, text start 32, title lines 13/17) and the subtitle offsets are scaled with sdp. Touch targets (48 dp buttons) are not scaled.
- C: strings.xml now US English (values only; resource names such as `favourites_hint` kept so that other branches still compile). `values-en-rGB/strings.xml` overrides the 10 strings that differ (British spellings). `tools:ignore="MissingTranslation"` added on the base file so lint accepts the partial override. Notification times (`RelativeTime.format(context, now, when)`): "now" and "5m" under an hour (string resources), clock time in the system 12/24 format and region (`DateFormat.getTimeFormat`) for the rest of today, "2d" for earlier days. Message times in search already use the platform relative formatting.
- D1: HorizontalSwipe offsets go through one place (`setOffset`) driven by drag and by ValueAnimators; `onProgress(dx, committed)`. AppRowView draws, clipped to the uncovered space, a cross (dismiss) or a small panel symbol (panel, screen-right, split rows only) in a disc that grows with the revealed width and, past the commit point (a third of the width, same rule as release), turns into a filled accent disc about 30 % larger (140 ms spring); reverses when dragged back. The list's clipChildren is switched off during the swipe. Spring-back (220 ms, overshoot) and dismissal (150 ms slide out) run through the same offset, so the indicator goes with the row. A new preview text arriving after a change (swap after dismissal, new text) fades in and rises 8 dp (200 ms). Row height change animation uses 200 ms decelerate. The panel opens with scrim fade (140 ms) and card pop-in from the tapped/swiped row (scale from 0.88, spring, 220 ms, pivot at the row's centre x and the card edge nearest the row); close: 150 ms fade and shrink to 0.92.
- D2: options sheet (own Dialog subclass): slide up 35 % of its height with fade and overshoot (220 ms), dim fades; dismiss slides down and fades (150 ms) and is idempotent; window animation style removed from the Sheet theme. `PreviewItemAnimator(slide = true)` for the favorites and the reorder list: add = fade + slide in from the start side (28 dp, spring, 200 ms), remove = fade + slide to the start side (150 ms), move = 200 ms with overshoot. The app list keeps its old animator (120 ms fades). Home<->list<->search untouched. With animation scale 0 everything is instant (Motion.enabled and the platform scaling).
- Unit tests: `UiScaleTest` (steps, clamping, nine favourites at default, RelativeTime kinds).

## (b) Criteria
| Criterion | Status | Evidence (docs/screenshots/004/look/) |
|---|---|---|
| T20 | verified on emulator (default rows 50.6 dp vs 44; Largest step on Home and search without restart); unit test of steps | t20-default-size-home.png, t20-size-largest-home-and-search.png |
| T21 | by row-height math and unit test (9 x 50.6 dp = 455 dp of about 950 dp); the lead re-runs after the merge with home's top-area default | UiScaleTest |
| T22 | verified on emulator for sheet, home hint, settings (US spelling); all strings.xml values grepped | c1-en-GB-sheet.png shows the GB variant for contrast |
| T23 | partly: code uses DateFormat.getTimeFormat (reads the 12/24 setting at bind time, refreshed on resume through applyPreviews); could not show a clock time on the emulator because notifications here are always younger than 1 h (no way to set their time or the device clock without root). Unit test covers the form selection. | not verifiable visually here |
| T24 | verified on emulator (dismiss cross on the right side, filled accent disc past commit; release dismisses, next preview arrives) | d1-dismiss-indicator-committed.png, d1-rtl-dismiss-indicator.png |
| T25 | verified on emulator (panel symbol on the left, grows then filled; panel pops up) | d1-panel-indicator-below-commit.png, d1-swipe-right-frames-83ms.png, d1-d2-swipe-and-panel.mp4 |
| T26 | verified on emulator (short drag springs back, nothing happens) | d1-swipe-right-frames-83ms.png (first part) |
| T27 | panel, sheet, preview swap, favorites animator: panel and swipe frames in the mp4 (emulator recording drops static frames, intermediate frames visible); sheet and favorites add/remove not captured as recordings (sheet screenshot only) | d2-panel-open-close-frames-83ms.png |
| T28 (second half) | verified by design: close() works whenever app != null, cancels animations; Back with animations on was exercised right after opening in the recording run. Picker half belongs to dot. | |
| T29 | verified on emulator with all three scales 0: panel, sheet, Back, swipe, search instant | t29-animations-off-panel-sheet-back.png |
RTL (he, per-app locale): swipe indicator verified; en-GB per-app locale verified.

## (c) DECISIONS to add
- Size text uses sp x factor (font size applies on top); row heights in dp x factor, so with the largest font size and step the text can exceed the row; accepted.
- Relative time forms: now / Nm under an hour, clock time for the rest of the day (system 12/24 format), Nd for earlier days; words from resources.
- Indicator rules and values as in (a): commit point = a third of the row width (same as release); emphasis 140 ms spring, disc 15 dp radius x (0.5..1 with reveal) x 1.3 when committed; symbols: cross (dismiss), card with two lines (panel); only drawn when that direction has a result (a non-dismissable preview shows none).
- Panel origin: the row (pivot on the row's centre x, the card edge nearest the row). Panel 140 ms scrim fade, 220 ms pop with overshoot; leave 150 ms.
- Sheet: 220 ms slide-up with overshoot, 150 ms slide-down; favorites rows: 200 ms add/move, 150 ms remove, slide 28 dp along the start side; preview text arrival 200 ms; height change 200 ms decelerate.
- British variant: values-en-rGB provided for the 10 differing strings; nothing for en-AU etc. (they fall back to US).

## (d) QUESTIONS
None.

## (e) CREDITS
None (all symbols drawn in code).

## (f) Known gaps
- T23 clock-time form not shown on the emulator; T27 sheet/favorites recordings not captured; app-list (non-favorites) rows keep the old 120 ms item animator by design.
- Lint passes only because MissingTranslation is ignored in the base strings file (needed for the partial en-GB override).
- Small hunks in HomeActivity.kt: the favorites item animator line only.
