# Round 13, worker r13-home (QA round 9 parts 1 and 2: Home, picker, menu, top area, halos)

Branch work/r13-home. One emulator (5556), system language Hebrew (RTL) with the launcher's own language switched with `cmd locale set-app-locales`; work profile user 10 created for the "Pause or resume work apps" row. Evidence under `docs/screenshots/r13/home/`, raw logs in `docs/worker-notes/r13-home-raw/`, scripts `tools/r13_*.sh`.

## 1. 004 T14: chosen widget empty (clock app "Digital")
- **Reproduced on 7863c2c** with a scripted flow (`tools/r13_widget_run.sh`: dot menu, launcher settings, Top area = Widget, "Digital (Clock)", Create, style, Home), set height 120 dp: 3 of 3 empty (`t14-before-digital-120dp-empty.png`). With automatic height the flow showed the widget (3 of 3 unloaded, 4 of 4 with CPU load), so the failure is the case in which the area already has its size when the widget view is created (set height unchanged, or a size that does not change): `TopArea` told the provider its size only from `onSizeChanged`, which does not run then, so the provider (the clock app logs `widgetSizePx=0x0`) never learned the size.
- **Change:** `TopArea.pushWidgetSize()` is called when the view is created, from `onLayout` and `onSizeChanged`, once per distinct size; `pxToDp` rounds (unit tested, `TopAreaSizeTest`).
- **After:** Digital, set height 120 dp: 11 of 12 + 25 of 25 + 3 + 9 = widget shown in every run where the setting really was "widget"; one run (batch of 12, run 11) showed an empty area with the setting at "widget" and no evidence captured (not reproduced in the following 25 runs, where the script saves logcat/window dump on such a run). Automatic height: 8 of 8 (3 further runs of the 12 had the script itself fail to select the widget; counted out, the setting file read "nothing"). Analog (Clock), "Test widget" (set 120 dp) and "Test widget (configured)" (config screen, then widget, tap counter 0): shown at once, one run each.

## 2. F2 / 02 §5 / 004 B1: picker indicator
`ScrubberView.indicatorBesideStrip` (set by `DotPicker`): the round indicator sits beside the strip on the edge being touched, on the centre side, at the finger's height, clamped; mirrored for the second edge and in RTL. App list unchanged (its round-8 rule stays). Verified: English right edge and left (second) edge, Hebrew right and left edge, 3-button + animations off (`picker-indicator-*.png`, `picker-3button-hebrew-animations-off-indicator.png`). The bubble floats over the icon column of the row at the finger (it is 190 px wide strip clearance, the bubble reaches 325 px) - by design (floating indicator).

## 3. Visuals 2/3: cut-off names
- Menu: the assignment value was `maxLines=1`, `maxWidth=170dp`, ellipsized ("Pause or resume work ap…" in Hebrew system language, where the gesture labels are longer). Now two lines, `maxWidth=200dp`, end-aligned. Verified with the real "Pause or resume work apps" assignment (work profile present): one line in Hebrew system language; at font scale 1.5 it wraps to two lines, nothing cut (`menu-hebrew-*.png`).
- Picker "Pull down" (once after a fresh install): **not reproduced** - 12 of 12 `pm clear` + first open show whole names, 0 log lines of the new self-check; also not seen on the unfixed build in those runs (22 fresh installs in QA, one occurrence). Mechanism believed: the name's text layout made at another width than the final one (row measured twice by the weighted layout), keeping a one-line height. `Row.onLayout` now measures the row again, once per bind, when the name's layout is taller than its view (and logs "name layout did not fit its view"). Not proven fixed: no occurrence to prove it against.

## 4. Visual 4: "#Tags" shown as "Tags#" in RTL (also "Minutes 7")
Cause: `textDirection=LOCALE` forced a right-to-left paragraph on app labels. `LabelDirection.textDirection(rtl)`: first strong letter decides, a label without strong letters follows the layout; `textAlignment=VIEW_START`. Applied to the picker rows (name and sub line) and the menu's assignment value. New sample flavours `tags` ("#Tags") and `athome` ("@Home"). Before/after in Hebrew (`bidi-tags-picker-before/after.png`): "Tags#"/"Minutes 7" become "#Tags"/"7 Minutes". The app list, search and favourites draw labels with their own paragraph direction already (search list checked in Hebrew: "#Tags", "@Home" correct). Unit test `LabelDirectionTest` (mapping only; no text layout in unit tests).

## 5. Picker touch layout; Camera in M
- The 190 px beside the rows is the strip's 72 dp touch area (spec 02: about 1.5 x the minimum touch size) plus 4 dp; a touch there is the strip by spec (004 B1: "touching either one starts the strip"). Kept; the rows' start padding went from 24 to 12 dp so the icons sit closer to the strip. Recorded in DECISIONS.
- Hebrew-script label in M: spec 01 §2/§3 says Hebrew is transliterated and the index letter is the first letter of the result ("מצלמה" -> M); labels whose transliteration starts with a non-letter (aleph, "אנשי קשר" -> `'nsy`) go to `#`. The picker and the list use the same normaliser: no change.

## 6. Usability 4 (report 1): set heights 1-52 dp gave the same area
Set heights are honoured now (004 B4: "a height the user set is kept"); the clock scales between 30 and 100 % and is not drawn when even 30 % does not fit (below about 32 dp); `minHeight` removed. Screens at 4, 28, 40, 56, 120 dp and automatic: `top-area-clock-set-heights-4-28-40-56-120-auto.png` (favourites move with the setting).

## 7. 05 criterion 24 (halos)
Sizes already follow the table (soft 2 x, bright 3 x the inner radius; unit test `HaloSizeTest`: past the edge the bright reaches 2.2 x the soft, both scale with the button). QA's frames showed about the same reach because the linear fade made the visible ring end near the button's edge. The gradient now keeps 55 % of the opacity out to 70 % of the ring. Verified with animator scale 8 (soft vs bright side by side: `halo-400dpi-soft-bright-compare-animatorx8.png`, the bright halo clearly larger) and at 560 dpi (`halo-560dpi-bright-animatorx8.png`, the layout was mid-change in that frame; the halo scales with the button by construction). At normal speed the menu still covers the bright halo after 100-150 ms (answer 002 item 6 allows it). Frame analysis at 400 dpi: soft ring visible to 82 px from the centre, bright to 102 px, at equal times the bright is larger.

## 8. Cold start (tools/coldstart.sh, 7 favourites, interleaved base/new, 2 x 6 runs each; heavily loaded host, so all numbers are slower than in round 12; ms)
| | firstDraw median | favsReveal | stripDrawn | entriesLoaded |
|---|---|---|---|---|
| 7863c2c cycle 1 / 2 | 962 / 778 | 1302 / 1006 | 1558 / 1157 | 1312 / 1066 |
| r13-home cycle 1 / 2 | 642 / 878 | 830 / 1171 | 1234 / 1467 | 838 / 1203 |
Ranges overlap in both cycles; not slower beyond the noise (the change touches no start-up path except one size push per widget). Raw: `r13-home-raw/cold-*.txt`.

## DECISIONS entries
- Corrected: "Letter indicator on the second edge" (round 8 list) now says that rule is for the app list only; the picker draws the indicator beside the strip on the touched edge (F2).
- Corrected: "Top area height smaller than the clock" (round 8 home item 2): the minimum of 50 % is gone, see 6.
- New (added to DECISIONS under "Round 13 (home/picker)"): widget size push; menu value wraps; label direction; picker touch area kept; halo gradient; remeasure heal.

## Not verified
Original "Pull down" cut (not reproduced); one unexplained empty widget run in 61; halo at normal speed over the menu (covered by design); 3-button check of the widget flow (picker/menu checked in 3-button + animations off + Hebrew).
