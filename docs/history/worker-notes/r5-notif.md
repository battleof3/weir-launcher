# Round 5, worker notif (task 003 Part B, QA r5 part 3 visual issues)

Branch work/r5-notif. Emulator 5556 (Android 14, 1080x2400). Screenshots: docs/screenshots/003/T<n>-*.png, docs/screenshots/r5/notif-*.png.

## What was built (files)

- Engine (`notif/NotifEngine.kt`, `NotifData` fields): ongoing and foreground-service notifications excluded everywhere (B06.3); call and
  progress notifications excluded unless `showCallProgress` (B06.6, then ordinary even if ongoing); `groupPreview` summary/newest/oldest with
  summary fallback to the newest real child (B06.4); `PreviewInfo.dismissKeys` (app-defined group: summary + all children; automatic group: only the
  shown one); `planDismiss` cancels a summary's dismissable children explicitly; clear all removed (B06.5). `Shown`/`previewShown`.
- `notif/NotifConverter.kt`: actions (title, intent, no contextual ones, reply = free-form RemoteInput, preset-only inputs left out), progress values,
  `autoGrouped`.
- `notif/Coalescer.kt`: debounce 250 ms quiet / 700 ms ceiling (unit tested). `NotificationStore`: coalescing, `setOptions` (live settings),
  `sendAction` (background-activity-start options on API 34+, RemoteInput.addResultsToIntent + SOURCE_FREE_FORM_INPUT, never logged), `snooze`,
  `synced`, first snapshot published at once.
- Panel (`ui/NotificationPanel.kt`): action buttons, reply field (card moves above the keyboard via `applyIme`), live progress bar, no clear all,
  long-press chooser (channel settings / snooze with durations), screen-reader actions Dismiss, Channel settings, Snooze, labelled buttons.
- Rows (`ui/AppRowView.kt`, `HorizontalSwipe.kt`, `RowPreview.kt`, `Adapters.kt`): split swipes (right opens panel, left dismisses), no expand control on
  split rows, indicator-only app-list style, masked rows while the keyguard is up.
- `HomeActivity` (small edits): `previewFor(e, list)`, callbacks carry dismiss keys, IME inset to the panel, `applyModalA11y()` called when the panel opens/closes,
  reveal waits for the first snapshot (within the 600 ms grace), animation rule in `applyPreviews`. `LauncherApp`: `setOptions` on settings change.
- `:notifier`: scenarios and commands documented in the header of `Notifier.kt` (group3slow, ongoing_only, actions, reply, call, progress, progress_indet, `progress` command with value).
  `:a11yprobe`: new `perform` command (custom action by label).
- `tools/r5_coldrun.sh`, `tools/r5_rowgrowth.py`: recording-based row-growth check (cold start and PIN unlock).

## QA r5 part 3 visual issues

1. Cold start plain-then-jump: Home's reveal now waits for the first notification snapshot (cap: the existing 600 ms grace); the connect snapshot is published
   at once (no 150 ms delay). A late snapshot animates (160 ms) instead of jumping. 12 of 12 recorded cold starts had preview-height rows in the first frame that showed the
   favourites (`/tmp` analysis via tools/r5_rowgrowth.py: spacing 90 px scaled, "ready").
2. PIN unlock: while the keyguard is up the rows keep the height they will have (label only, no content, no actions); at the end of the keyguard only the text appears.
   11 of 12 unlock runs analysed "ready" (1 run failed in the automation: PIN entry did not reach Home) plus 9 of 9 in an earlier series = 20 good runs. A late preview arriving after a
   `disallow/allow_listener` grows over 5 recorded frames (smooth).
3. Burst of 20: 13 bursts, each gave exactly one publication (log count) and one visible change straight to "Burst 20" (frame tile docs/screenshots/r5/notif-burst-frames-b10.png).
4. Screen reader: dump with :a11yprobe while the panel is open shows only the panel (and system UI) nodes: no favourite rows, no dot button. Panel entries offer Dismiss, Channel settings, Snooze
   (ongoing ones: only Channel settings). Performing "Dismiss" through the probe removed the notification from the shade. Action buttons are Button nodes with their title as description; reply is "Reply to <title>".

## Round-4 crash fix kept intact (run counts)

- Gesture navigation, previews showing on three rows (preview updates posted 0 to 0.7 s after Home in every third run): 105 cold starts (`am force-stop` + Home), 0 launcher crashes, all 105 showed the three preview rows and Home in front.
- With a managed work profile running (user 10, Notifier installed there and a work notification posted): 60 further cold starts, 0 crashes, 60 of 60 correct.
- 3-button navigation: NOT reproducible here. The overlay can be enabled but the bar is only drawn after a framework restart (`stop; start` needs root, "Must be root"), so no cold-start series or panel layout check with 3-button navigation was possible. The panel and rows use the same `systemBars()` insets as in round 4; the new keyboard handling uses the IME inset only while the keyboard is visible.
- Totals: 165 cold starts with previews, 0 crashes. Plus 12 recorded cold starts (analysis, 0 crashes), 12 + 12 PIN unlocks, 13 bursts.

## Criteria

| Crit | Result |
|---|---|
| T21 | emulator, T21-swipe-right-opens-panel.png (notification stays in the shade) |
| T22 | emulator: T22-swipe-left-next-becomes-preview.png (Second removed from the shade, First is the preview) |
| T23 | emulator: no chevron on favourites (T21 shot); short swipes both ways spring back, nothing dismissed: T23-short-swipes-spring-back.png |
| T24 | emulator with :a11yprobe: the row lists the actions "Dismiss notification", "Open notifications"; performing them opened the panel (T24-a11y-open-notifications-action.png) and removed the notification from the shade |
| T25 | emulator: T25-applist-defaults-expand-control.png |
| T26 | emulator: T26-applist-swipes-right-opens-panel.png |
| T27 | emulator: T27-applist-indicator-only.png (list), T27-favourites-full-text-with-indicator-setting.png, panel from the list shows full text |
| T28 | emulator: T28-panel-ordinary-min-nobadge-not-ongoing.png; "before" state had no preview (rows plain) |
| T29 | emulator: T29-ongoing-only-no-preview.png (swipe did nothing) |
| T30 | emulator: T30-update-to-ongoing-removes-preview-and-panel.png |
| T31 | emulator: T31-summary / -newest / -oldest .png (group3slow, children 2 s apart) |
| T32 | emulator: newest and oldest, all 4 notifications gone from the shade (`cmd notification list`), T32-after-swipe-left-group-cleared.png |
| T33 | emulator: T33-auto-group-summary-setting.png ("Auto 5") |
| T34 | emulator: T34-action-update-panel-stays.png |
| T35 | emulator: T35-open-action-activity-opened.png (the Open action started the test app), T35-back-home-panel-closed.png (panel closed on return) |
| T36 | emulator: T36-reply-field-above-keyboard.png, T36-reply-sent-panel-updated.png (blank send does nothing: send control is dimmed and ignores clicks; typed "hello", panel shows "Received: hello") |
| T37 | emulator: no clear all in any panel shot |
| T38 | emulator: T38-call-progress-off-no-preview.png |
| T39 | emulator: T39-T40-call-progress-panel.png, T39-progress-advanced.png (40 to 85 percent live) |
| T40 | emulator: T40-call-swipe-springs-back.png (call stays in the shade, Answer / Hang up shown) |
| T41 | emulator: T41-hide-text-favourites.png, T41-hide-text-panel-full-text.png; spoken "<label>, has notifications" |
| T42 | emulator: T42-long-press-chooser.png, T42-channel-settings.png |
| T43 | emulator: T43-snooze-durations.png, T43-snoozed-removed.png, T43-snooze-reappeared.png (1 minute snooze, notification back after ~65 s and the row's preview again) |

Not verified here: 3-button navigation layout (see above), managed work profile paused/resumed after the changes (the dimmed-row rule `e.dimmed -> no preview` is unchanged from round 4; only the crash series ran with the profile running), RTL layout.

## Known gaps

- Panel entry order jumps when an action updates a notification (it is newer, so it moves to the top). By design of the order.
- The cold-start reveal is held for at most the existing 600 ms grace; if the platform binds the listener later than that, the previews grow in smoothly (160 ms) instead of being there at the first frame.
- Emulator recordings run at 5 to 30 fps, so "smooth" is judged from a handful of frames.

## DECISIONS (new)

### Round 5 r5-notif
- **Sideways swipes, directions (B06.1).** Directions are screen directions, not layout directions: swipe right (dx > 0) opens the panel, swipe left dismisses, also in right-to-left layouts (the launcher's own list is not mirrored). Commit rule unchanged: more than one third of the row width or a fling in that direction; otherwise it springs back. After a committed right swipe the row springs back and the panel opens. A non-dismissable preview resists a left swipe (25 % travel) and springs back, but a right swipe still opens the panel.
- **App-list rows.** Setting appListSwipes on: same as favourites (`RowPreview.split`). Setting appListPreview = indicator: the row shows only the accent dot next to the label, row height 52 dp (same as hide-text rows); chevron/swipes/custom actions unchanged; spoken description keeps the preview text (only hide-notification-text silences it).
- **Ongoing (B06.3).** Excluded = `ongoing` flag or `FLAG_FOREGROUND_SERVICE`; navigation-category notifications that are not ongoing stay "background" (panel only).
- **Call/progress (B06.6).** A notification is call/progress if category call, CallStyle or call-type extra, or progress extras (max > 0 or indeterminate). The row preview shows its title and text only; the panel shows the bar (determinate: max/value; indeterminate: moving bar).
- **Group preview (B06.4).** A group competes with the app's other notifications as before (best eligible child, new ones first). Once the group has at least two eligible children (not min importance, not badges off): summary = the app's own summary text if it has a title or text, else the newest child; newest/oldest = by post time among eligible children. With one eligible child the child is shown. App-defined = a non-automatic summary exists and the system did not set the group key: swiping the preview dismisses summary and all children (all cancelled explicitly). Automatic group: only the shown notification.
- **Action buttons / reply (B06.5).** Actions without title or intent and contextual (system-generated) actions are hidden; an action whose remote inputs offer only choices is hidden. Up to all actions in one row of equal-width buttons. Sending uses `ActivityOptions` with `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` on API 34+. A cancelled intent shows "That action is no longer available". Reply: field with IME action Send, Send control dimmed and ignored while blank; success closes the field, shows a toast "Sent"; failure toast "Could not send the reply", text kept. The reply text lives only in the EditText; it is cleared when the panel reopens.
- **Panel position with keyboard.** With the keyboard up the card sits directly above it (bottom aligned, max 60 % of the screen height or the space), otherwise anchored to the row as before.
- **Long press (B06.8).** Chooser (system dialog) lists "Channel settings" and "Snooze" and leaves out an option that cannot be carried out (channel settings: no channel or other profile; snooze: not dismissable or listener not connected). Snooze opens a second list: 1 minute, 15 minutes, 1 hour, 4 hours (1 minute is deliberately short so that the return can be verified). Screen-reader custom actions on each entry: Dismiss, Channel settings, Snooze (same availability).
- **Coalescing.** Quiet period 250 ms after the last change, ceiling 700 ms after the first change of a burst; the snapshot on listener connect, settings changes and the launcher's own dismissals publish at once. A single post is therefore on the row about 0.3 s after it arrives.
- **Cold-start reveal.** With notifications on, the favourites reveal also waits for the first notification snapshot (`NotificationStore.synced`), but never longer than the existing 600 ms grace. Row growth that arrives later animates 160 ms.
- **Keyguard (06 §10.2).** While `isKeyguardLocked`, rows with a preview keep their final height and draw only the label; no title, text, time, chevron or dot, no swipes, no spoken notification text. At the end of the keyguard the content appears without any layout change.
- **Screen readers.** `applyModalA11y()` is also called directly when the panel opens and closes.

### Edits in place to docs/DECISIONS.md
- Spec 06 list: never-shown/background lists, group summary rule, keyguard, coalescing values.
- Round 2 item 3 (groups), Round 3 keyguard and "Return to Home", Round 4 "No clipped or overlapping preview rows".

### Questions for the spec team
- None blocking. (Snooze durations and RTL direction chosen as above.)

### CREDITS
- No new dependency or asset.
