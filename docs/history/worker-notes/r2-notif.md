# Worker r2-notif (round 2, spec 06). Branch work/r2-notif
Build: `gradle testDebugUnitTest lintDebug assembleDebug` (wrapper download refused by the proxy; installed gradle used). Green.
Notifier test app got a `policy` command (`--ei effects 256` hides notifications from the shade; needs `cmd notification allow_dnd dev.cleanroom.notifier`).
Screenshots in docs/screenshots/r2-notif-*.png.

| Item | Change | Evidence |
|---|---|---|
| 1 Crit. 7, app-list chevron | `AppRowView.endInset` keeps the strip's 72 dp (+4) free; control 52 dp x full row, left of the strip | r2-notif-applist-chevron-left-of-strip, r2-notif-applist-panel-opens (tap at x=885 opens the panel) |
| 2 B, Home width | Same inset (strip touch area was overlapping Home rows too); 52 dp wide, zone x 764-894 px, tap at 770 opens panel | r2-notif-home-preview-chevron, r2-notif-home-panel-opaque |
| 3 A, DND | `NotifConverter` no longer uses `matchesInterruptionFilter`. Priority DND + post: preview shown; total silence: still in the shade, preview shown; display option "hide from list" (effects 256): no preview | r2-notif-dnd-priority-preview-shown, r2-notif-dnd-hidden-option-no-preview |
| 4 C, groups | Summary never the preview while children exist; test `summaryHiddenWhileChildrenPresent` updated | r2-notif-group-shows-child-not-summary (shows "Child 3") |
| 5 D, switch | `switchRowChecked` reverts switch at once | r2-notif-explain-dialog-switch-off |
| 6 Panel opacity | solid colour 0xFF262B32, elevation 12 dp | r2-notif-home-panel-opaque, r2-notif-applist-panel-opens (opens upward over rows, no see-through) |
| 7 Answer 10 | Hint "Turn on" and settings toggle check access at the tap; granted: on, no dialog, hint gone | r2-notif-hint-granted-no-dialog, r2-notif-settings-toggle-granted-no-dialog |
| 8 Three-button nav | NOT verified on device: the overlay `navbar.threebutton` plus systemui restart and `qemu.hw.mainkeys` never produced a navigation bar window in the headless emulator (a reboot would wipe the read-only instance). Code review: all layout insets come from `systemBars()` (bottom bar included): favourites padding, panel `insetBottom`, dot button margin, hint top margin. No change needed | - |

Not fixed: only item 8 (device check), for the reason above. Answer 9: nothing to do (optional extras stay out).
