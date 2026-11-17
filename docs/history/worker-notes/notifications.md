# Worker notes: notifications (spec 06)

Branch `work/notifications`. Build: `gradle assembleDebug test lint` (the wrapper download is refused by the proxy in this
environment; the installed `gradle` 8.14.3 works). All three pass. Test app: `:notifier` (debug-only, adb-drivable via
broadcast `dev.cleanroom.notifier.CMD`, see `notifier/.../Notifier.kt`; scenarios group3, auto5, burst20, background4, mixed).

## Per-criterion results
Evidence files are in `docs/screenshots/06-notifications/` (prefix `cNN`). E = verified on emulator, U = also covered by
unit tests in `NotifEngineTest` (engine rules).

| # | Result | Evidence / note |
|---|---|---|
| 1 | E | c01-fresh-no-previews-with-hint (toggle off, no preview/expand control) |
| 2 | E | c02-explanation-dialog, c02-system-access-screen, c02-c07-preview-on-favourite-row |
| 3 | E | c03-back-without-grant-toggle-off |
| 4 | E | c04-revoked-previews-gone, c04-revoked-toggle-off (disallow_listener, then reopen) |
| 5 | E | c05-after-process-kill-previews-back (force-stop then Home) |
| 6 | E | c06-shell-notification-not-on-any-row (shell notification is in `cmd notification list`, no row shows it) |
| 7 | E | c02-c07..., c07-app-list-row-preview |
| 8 | E | c08-row-tap-launches-app |
| 9, 10, 11 | E, U | c09, c10, c11 |
| 12 | E, U | c12-background-only-no-preview, c12-ordinary-becomes-preview, c12-c13-panel-all-listed-no-media |
| 13 | E | c13-media-only-no-preview (media only notification: no preview, no expand control); panel exclusion in c12-c13 |
| 14 | E | c14-dnd-on-no-preview, c14-dnd-off-preview (see decisions: uncommitted-edit review) |
| 15 | E, U | c15-panel-order |
| 16, 17, 18 | E | c16-*, c17-*, c18-no-intent-toast-panel-stays |
| 19 | E, U | c19-panel-opened-high-seen, c19-new-default-is-preview (default posted after panel was opened on a high one becomes the preview) |
| 20, 21 | E | c20-*, c21-* |
| 22, 23, 24 | E | c22, c23-ongoing-springs-back, c24-clear-all-ongoing-left |
| 25, 26 | E | c25-shade / c25-home-preview-gone..., c26-panel-closed-when-last-cancelled |
| 27, 28, 29 | E, U | c27-*, c28, c29 |
| 30, 31, 32, 33 | E, U | c30-*, c31, c32, c33 |
| 34, 35 | E | c34-updated-in-place, c35-ongoing-no-preview |
| 36 | E (final state only) | c36-burst20-final-preview. "No visible jump or flicker" cannot be judged from still screenshots; the store coalesces changes (about 150 ms) and only changed previews are redrawn. |
| 37 | E | c37-home-shows-current-state-at-once |
| 38 | E | c38-toggle-off-no-previews (restore on re-enable seen in later runs) |
| 39 | E | Posted titles/texts with unique markers (ZQXSECRET..., group3 texts), opened the panel, cancelled, then `run-as ... grep -r` over the whole data dir (shared_prefs, launcher.db, files): no match; `logcat -d`: no match. |
| 40 | E | c40-settings-hide-on, c40-hide-row-indicator, c40-hide-panel-full-text |

## Review of the uncommitted edit (NotifConverter)
It adds `!ranking.matchesInterruptionFilter()` to the "hidden by system" test (so a notification that Do Not Disturb
filters out is never shown, even when the platform did not set a suppressed-visual-effect flag, as on the emulator with
"total silence"). Kept; committed. Evidence: c14-dnd-on-no-preview, c14-dnd-off-preview.

## Decisions (items the spec leaves to the implementers)
(The lead should merge these into DECISIONS.md; I did not edit it.)
- Never shown: system-hidden (suppressed list effect, interruption filter, suspended app), auto-summary, media
  (MediaStyle, media session extra, transport category), call (call category, CallStyle, call-type extra), summaries
  without title and text, notifications with no content.
- Background (panel only, never the preview): ongoing, no-clear foreground services, progress, navigation category,
  importance at or below MIN, channel/app with badges off.
- Order: conversation first, then channel importance (high before low), then newer first, then stable key tie-break.
  Group children stay adjacent; groups sit where their best child sits; inside a group, sort keys then newest first.
- Preview: best qualifying notification by the order above, except that after the panel was opened a notification posted
  afterwards ("new") beats ones already seen (seen marker per app, memory only, forgotten on restart). Group summary
  is never the preview when children exist; the best child is used.
- Dismiss: last child of an app-defined group also cancels the summary; auto-summary is never cancelled.
- Row swipe commits past one third of the width or on a fling; slide over a plain row is not a tap.
- Keyguard: previews hidden while `KeyguardManager.isKeyguardLocked`.

## Observations / questions
- First run on a fresh install: tapping "Turn on" on the Home hint right after `allow_listener` showed the explanation
  dialog once, although access was granted (a stale access check or a race with the grant). Toggling in Settings
  afterwards turned the feature on directly. Not reproduced deliberately; low risk, but worth a look: re-check
  `NotificationAccess.isGranted` at the moment of the tap.
- `am force-stop` of the launcher resets the default home app on the emulator (system chooser appears); only an
  emulator artefact.
- The emulator image's AVD had a launcher build with a different signature; I had to uninstall it once.

## Known gaps
- Criterion 36 smoothness and animation quality are not judgeable from screenshots.
- Optional features not built: thumbnails, last-messages list in the panel (the data is captured), channel-settings long
  press if not already present (not verified here).
- Work-profile behaviour (§2.2, §9.8) is not verifiable on this emulator (no work profile).
