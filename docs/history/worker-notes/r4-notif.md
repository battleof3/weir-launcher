# Worker r4-notif (round 4, spec 06). Branch work/r4-notif

Screenshots: docs/screenshots/r4-notif-*.png. Emulator-5558. Helper: Notifier got two extra launcher aliases "Twin Alpha" and "Twin Beta"
(manifest only) so that three favourites show the same preview, like QA's Twin app. Frame analysis: `screenrecord` + ffmpeg, per-frame layout signature.

## 1. FAIL 5, cold-start crash
- Reproduced first: `am start Notifier; am force-stop launcher; Home key`, 2.2 s apart, notifications on, Notifier + Twin Alpha + Twin Beta previews. Previous build (master APK): 7 crashes in 70
  cold starts (installing before each batch of 5 makes starts slow and the crash likely), 1 in 60 in a plain loop. (Note: after a crash the role/preferred home is lost, so loops must
  re-set it with `cmd package set-home-activity --user 0 ...`; early loops of mine that did not do this were invalid and are not counted.)
- Logged adapter notifications and layouts: sequence is `notifyItemRangeInserted(0,4)` -> layout -> `notifyItemChanged(i, "preview")` x3 -> layout -> crash at position 0.
  Disabling predictive layout did not help (9 in 50); with no item animator 0 in 50. So: payload change while the insert animation runs.
- Fix (Adapters.kt): `PreviewHost.update` updates on-screen rows in place (no adapter notification); fallback to `notifyItemChanged` otherwise. `PreviewItemAnimator`
  (change animations off, no move animation for fallback changes). `endInset` no longer uses notifyDataSetChanged.
- Verification with final code, notifications on, Notifier + Twin favourites with previews: 80 cold starts gesture navigation (16 x [install, 5 starts]), 40 cold starts 3-button navigation
  plain loop + 40 after reinstalls, 40 cold starts 3-button with a managed work profile running (user 10, Notifier installed there, work notification posted). 0 crashes in 200.
  Not done: crash loop with the TalkBack service on.

## 2. FAIL 3, quick Back on the access detail screen
- Removed the 2.5 s rule and the result-callback machinery (NotificationAccess, SettingsActivity). `openAccessScreen(a, checkListener)`: list if the listener
  component is disabled/unresolvable, else detail screen.
- Toggle -> Continue -> Back after 0.3, 1, 1.5, 2, 3 s, 3 times each (15 runs, uiautomator-driven): every time the top activity after Back is launcher SettingsActivity, no further screen (r4-notif-access-detail-screen.png,
  r4-notif-after-quick-back-settings.png).
- Health row with listener `pm disable`d (root): opens the general list `NotificationAccessSettingsActivity` (r4-notif-health-row-disabled-listener-list.png).
  Healthy listener: the toggle flow (same code path with the check) opens `NotificationAccessDetailsActivity`. The health row cannot be shown with a healthy listener (row only appears when broken).
  After the disable/enable cycle I reinstalled the app (see r3 note).

## 3. N1 / N2 / round-3 issue 3
- Causes: (a) the 120 ms move animation of the rows below (DefaultItemAnimator) lagged behind a changed row; (b) previews arriving > 400 ms after resume (first snapshot after cold start, unlock) were animated
  with content drawn clipped into a growing row, a few frames on a slow device.
- Changes: see Fix above plus HomeActivity.applyPreviews: animation only if `previewAnimOk && snapshotSeen && keyguard state unchanged`. HomeActivity edits are small (animator, gating flags, one panel line).
- Frame-by-frame (screenrecord, per-frame layout signature): cold start 10 runs (force-stop+Home): first launcher frames plain or already full height, then one jump, no squeezed/clipped/overlapping frame in
  any run (r4-notif-coldstart-*.png). PIN unlock 10 runs: plain rows while the keyguard leaves, then one frame to full height, never squeezed (runs 3 and 8 repeated with a longer recording).
  Criterion 37 setup (Settings in front, post 3, cancel 2, Home) 10 runs: the first launcher frame is already the final layout in 10/10. Live arrival with Home in front still grows smoothly with rows in lockstep (r4-notif-live-arrival-growing-row.png).
- Not mine: grey placeholder icons and the 4th (non-notification) row appearing a frame later on cold start belong to the core worker's reveal work.

## 4. Last-messages setting (answer 004 item 3)
- `Settings.showLastMessages` (default false), switch in the notifications group, `PanelText.body(n, showLast)`; unit tests PanelTextTest (both modes, ordering unchanged).
  Screenshots: r4-notif-panel-last-messages-off.png ("Bob / Latest"), -on.png (Bob with last three messages), settings row r4-notif-settings-last-messages-on.png. Switching applies at next panel open without restart.
  DECISIONS round 2 item 7 and the round 3 entry corrected in place.

## Quick pass of other criteria (3-button navigation, final build)
7 (chevron opens panel, row launches), 20 (swipe dismisses previewed only, other becomes preview), 22/23 (panel swipe dismisses, ongoing stays), 24 (Clear all removes dismissable, panel stays with ongoing only and no Clear all),
36 (burst of 20: ends at one layout), 40 (hide text: only "has notifications", dot): pass.
