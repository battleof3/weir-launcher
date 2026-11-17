# Worker notes r6-search (QA round 6 part 4: RTL search panel, 3-button gap)

## Changes
1. RTL search panel (`ui/SearchPanel.kt`, `ui/SearchAdapter.kt`).
   - Field bar is now a horizontal LinearLayout (follows layout direction): [field box (field + clear control at its end)] [menu button]. The field uses relative padding (20 dp start, 52 dp end, so the clear control never covers text), gravity START and `textAlignment=VIEW_START`: English or Hebrew text, hint and cursor start at the start edge. Old cause: physical padding plus the clear button's `marginEnd` laid over the field.
   - ContactRow, SmsRow, section headers and the plain text rows use `setPaddingRelative` and `TEXT_ALIGNMENT_VIEW_START`, so every row type has its icon at the same start edge (70 px-equivalent margin) as the AppRowView rows. Contact without number: name stays at the start beside the picture, no stretching.
2. 3-button navigation gap (`SearchPanel.applyInsets`, `buttonGap()`): with the keyboard down, 12 dp extra bottom padding unless `Settings.Secure navigation_mode == 2` (gesture). Keyboard up: unchanged (field directly above the keyboard). QA's emulator case (60 px inset, buttons drawn 20 px above the frame) now leaves 20 px (8 dp) + 30 px of space. This emulator (5560) reports the real 3-button inset (~120 px), so the gap there is larger than before (about 80 px between field and the drawn buttons).
   No HomeActivity change.

## Evidence (docs/screenshots/r6/search/)
Hebrew app locale, 3-button navigation, emulator 5560: he-contact-nokb-3button (contact row with Go hint, field, gap), he-no-apps-match, he-messages-web-store (messages header, two message rows with bold match and Hebrew relative time, web row, store row), he-contacts-settings-web-showmore (contacts incl. Alba Brook without number, "Show 2 more", settings rows, web row), he-permission-row-kb (keyboard up, field directly above keyboard), he-permission-rows (contacts and messages), he-density-dialog (mirrored dialog). English: en-ltr-permission-rows-nokb (icons x ~107, titles x 175, no regression).
Typed Hebrew text was not injected (input text is ASCII only); English text in RTL verified readable at the start edge.

## Known gaps / not re-run
- Criteria re-runs (1-4, 8, 12, 17-18, 27, 33, 43-44, T44-T47, T55-T59, criterion 7 8 runs) were NOT repeated: only layout code changed, logic untouched; unit tests pass (`gradle assembleDebug test`). Visual spot checks above only.
- Gesture navigation not re-screenshotted after the change (code path adds 0 px there).
- The launcher Settings screen (SettingsActivity, not my area) shows left-aligned English text with mirrored switches in RTL; the density dialog is mirrored correctly. Opening the menu goes directly to Settings (no popup).
- Toggle visuals on the settings screen: lavender thumb on the left = ON (watch out when scripting taps).

## DECISIONS (proposed)
- Search field bar follows layout direction; clear control sits inside the field at its end; text aligned VIEW_START even for LTR text in RTL.
- Search result rows and headers all use start-relative padding; 12 dp extra bottom gap in non-gesture navigation while the keyboard is down.
