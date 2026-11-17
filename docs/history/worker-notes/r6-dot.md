# r6-dot notes (branch work/r6-dot, emulator 5556)

## Per item
1. **S1 (profile removed).** `DotLogic.reconcile` got `existing: Set<Long>?` (serials of every profile the platform lists now,
   passed by `AppRepository.loadAll` through `onReconciled`). App and shortcut assignments whose serial is not in it are dropped
   at once; builtins (incl. work pause/resume) are untouched; `null` = unknown = nothing dropped. The profile-removed broadcast
   already triggered a reload, so the clear is immediate; `DotAssignmentsStore` remembers the last reconcile arguments and
   re-applies them once the stored assignments finish loading (start-up race). "Profile exists, app not installed" goes through the
   existing `packageGone` path (cleared at once); present-but-unavailable (paused/locked profile, `packageGone` false) keeps the
   14-day memory. Unit tests (4 new in `DotLogicTest`): removed profile cleared (app, shortcut; builtin kept), recreated profile
   with new serial does not revive, unknown list clears nothing, installed-elsewhere vs unavailable.
   Device: Clock (work, serial 11 here) assigned to swipe right; `pm remove-user 10`: the row vanished from dot.db within 3 s,
   swipe right does nothing (no "Can't open that right now"). Cold path: process stopped, row (serial 12) inserted in dot.db,
   user 11 removed, Home started: row gone, menu says "Not set" for all (`s1-menu-not-set-after-profile-removed.png`).
   Recreated profile got serial 12 (serial changes), nothing stale.
2. **Chooser vs button spot.** `DotIconChooser.setInsets(bottom, spot)`: bottom padding = inset + (margin + touch + 8 dp), as the
   options menu. No bar: tiles end at y 2200 (button 2230); 3-button: tiles end 2080 (button 2118). A tap at the button spot
   (980,2300 / 980,2180) leaves the choice unchanged (meta table empty). `chooser-clear-of-button-spot.png`, `3btn-chooser.png`.
3. **Chooser spoken labels.** All options now use the same wording: name, plus ", Current" only on the chosen one (follow row
   included; the "not selected" string was removed). Code-level change; probe not re-run.
4. **Keyboard before lock dialog.** `DotController.askLockAccess` calls `picker.hideKeyboard()` first. Run: type "lock" in the
   search field, pick Lock the screen: `mInputShown=false` with the dialog up (1 run, RTL; `rtl-lock-dialog-no-keyboard.png`).
5. **Quick-tap loss at start.** No change. The button is only gated on stored assignments (a small db read) and the tap face
   (cached from disk), so there is little to move earlier; making it appear before that would show the wrong face or an
   unassigned state. The remaining window is the core worker's start-up work. No measured runs (not worth the risk).
6. **RTL.** Paddings/margins that were physical are now start/end (menu header and rows, picker bar/title/rows/notes, snack);
   labels use `TEXT_DIRECTION_LOCALE` so English placeholder text aligns like Hebrew would; picker search field is start-aligned;
   chooser follow row "Current" tag gets START gravity. Gesture symbols are not auto-mirrored (swipe arrows keep screen directions);
   back arrow mirrors (autoMirrored). The button keeps physical Gravity.LEFT/RIGHT. Screens in `docs/screenshots/r6/dot/rtl-*.png`
   (menu, chooser, picker, lock dialog, snack). The dialog is the system AlertDialog, mirrored by the framework (title/buttons);
   its English body is LTR text (no Hebrew strings). The picker has no clear control for the search field (none exists), noted.
7. **3-button bar / handle.** `3btn-menu.png`, `3btn-chooser.png`, `3btn-picker-scrolled.png`, `3btn-snack.png`: all clear the bar and
   button. Gesture handle: the menu/chooser use the same band formula (not re-shot).
   Criteria touched and re-checked by screenshot: 2 (button position, 3-button), 28-34 (menu, picker, return), T7, T9, T12 (dialog).
   Not re-run: T8, T16, other criteria (no code change there); unit tests `gradle test` pass.

## Known gaps
Item 5 untouched; no screen-reader probe run for item 3; gesture handle not re-shot.

## DECISIONS (proposed)
* Dot assignments of a profile that no longer exists are cleared at once (reconcile gets the set of existing profile serials);
  the 14-day memory applies only to apps in an existing but unavailable profile.
* Icon chooser spoken labels: name, plus ", Current" only on the chosen option (follow row too).
* Icon chooser keeps the button's band free like the options menu.
No existing DECISIONS entry is invalidated.
