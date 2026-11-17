# Round 12, worker r12-rows (branch work/r12-rows)

Emulator 5554 (Android 14, 1080x2400). Scripts (all in tools/): r12_setup.sh (favourites Notifier/Twin Alpha/Twin Beta + 2 samples, feature on),
r12_cold.sh (cold start + first swipe on the favourite), r12_cold2.sh (first swipe on a panel entry / app-list row), r12_drag.sh (staged drag),
r12_a11y_stress.sh + r12_ui.py (long-run row-actions stress). Raw logs: docs/worker-notes/r12-rows-logs/. Screenshots: docs/screenshots/r12/rows/.
Counting note: the cold-start scripts judged success from temporary `RESULT open/dismiss` log lines in the commit/dismiss callbacks (removed again
before the commit; the shipped build differs from the tested one only by those log lines and by the removed ROWTIME/PANELTIME lines used for item 5)
and, for r12_cold2, from the notification being gone from the shade.

## 1. First fast swipe after a launcher start
**Cause (proven).** Event logs on the unfixed build (5 of 5 cold starts, `am force-stop` + Home + 3-10 s): DOWN, 2-3 early MOVEs (row about 150-200 px along),
then the main thread stalls 0.4-0.9 s (first draw of the swipe indicator on a cold render pipeline; our own onDraw/handle take < 0.5 ms, the stall is
between two frames), and the touch ends as ONE late MOVE followed by the UP at the far end (`swipe up was=true tx=182 ex=650`). `HorizontalSwipe` judged
with `view.translationX` from the last MOVE (182 px, below a third of 850 and no fling) and ignored the UP's own position: spring back. Variant: DOWN, UP
only (DOWN delivered 0.9 s late): the row converted the far UP without MOVE to CANCEL before the swipe saw it.
Second cause found while testing (about 1 start in 3 at 3 s): the platform connects the notification listener, drops that binding and connects again within
0.1-0.5 s after a process start (`onConnected`, `clearAll < onListenerDisconnected < onDestroy < handleStopService`, `onConnected`). The store cleared the previews
at once, so the row had `rp=false` for ~12-230 ms under the finger; `AppRowView` then marked the gesture as a plain drag and swallowed it.
**Change.** `HorizontalSwipe`: on UP the final displacement is the UP's own (UP added to the VelocityTracker, DOWN-UP average speed also counts); a DOWN-UP with
no qualifying MOVE but clearly horizontal travel is a swipe (same commit rule, same directions); `claimsUp()` so `AppRowView` does not cancel such an UP (a far
UP without MOVE on a row without a preview is still not a tap); the exit/open animation starts at the finger's position; pure `SwipeRule` (unit test
SwipeRuleTest). `AppRowView`: a gesture that began on a preview row stays a swipe's if the preview vanishes while the finger is down. `NotificationStore`:
clear after a disconnect is delayed 1.2 s unless the listener reconnects first (DISCONNECT_GRACE_MS; DECISIONS).
**Evidence (first input after `force-stop` + Home, 200 ms swipe at y 190, x 250->900 right / 850->200 left):**
| build | condition | pass |
|---|---|---|
| unfixed (master) | right, wait 3-10 s random | 0 of 20 (before_right200.txt) |
| unfixed | left (dismissable notification re-posted each time) | 0 of 20 (before_left200.txt) |
| swipe fix only (no store change) | right/left, mixed waits | 21/22, 20/22; at wait 3 s: 16/25, 22/25 (the remaining misses were the listener flicker above, seen as `rp=false` in the logs) |
| final | right, random 3-10 s | 22 of 22 (f2_right200) |
| final | left, random 3-10 s | 22 of 22 (f2_left200) |
| final | right / left, wait 3 s | 20 of 20 / 20 of 20 |
| final | slow: right 400 ms, left 400 ms, right 900 ms, left 900 ms | 5/5 each |
| final, 3-button navigation | right / left 200 ms | 6/6, 6/6 |
| final, animations off | right / left 200 ms | 6/6, 6/6 |
| final, panel entry (open the panel with a 900 ms swipe, then a 200 ms left swipe on the entry as first fast swipe) | | 12 of 12 |
| final, app-list row (Notifier, letter N, 200 ms right / left) | | 46 of 47 right (9/10, 15/15, 22/22; the one miss at wait 8 s was not characterised: no event log was kept), 12 of 12 left |
Not covered: Hebrew as system language cold-swipe counts (layout mirrored; the gesture code is screen-direction based and was exercised in RTL by earlier rounds).

## 2. Screen-reader actions on app-list rows
**Reproduced** with tools/r12_a11y_stress.sh (one launcher process never force-stopped; per rep a random sequence of app-list open/close, posts/cancels,
toggles of the three settings, scroll, then the probe service on, list opened, nodes dumped): unfixed build 3 of 3 (first try) and then 7 of 9 reps lacked
"Open notifications"/"Dismiss notification" on the app-list row (reps 1-2 of the 10-rep run were fine, every later rep bad: once bad, stays bad in that process;
a service started and stopped between reps is part of the history). Sequence content did not matter. The final build: 32 of 32 reps, 3 of 3 before that, all with
both actions (r12_a11y_stress logs a11y_before.txt / a11y_after.txt). Not individually proven: the exact mechanism. The delegate was installed in the constructor
for every app-list row, so a row never lacked it by construction; the loss depends on process history after a service was on once, consistent with the list
view's own per-item delegate bookkeeping (it installs/clears an item delegate on bind/recycle while a service is on, which can replace or remove a delegate
the row set itself); the panel entries had the same symptom in round 8 and the same remedy.
**Change.** Actions are overrides on the row view (`onInitializeAccessibilityNodeInfo`, `performAccessibilityAction`), computed from the current preview at every
query; when the action set changes (none / open / open+dismiss) and a service is on, the row calls `notifySubtreeAccessibilityStateChanged`. Applies to
favourites too. Settings (Use the favorites' swipes, App-list preview style, Hide notification text) were part of the stress (sS, sP, sH) but not the cause by themselves.
Not re-driven on the final build: performing the actions through the probe (the probe stopped answering after the framework restart for 3-button mode); the
action code paths are unchanged apart from where they are declared. The 20+ minute background run was not done separately (the 32-rep run lasted about 35 minutes in one process).

## 3. Time label left alone after a dismissal
**Cause (found with animator scale 10, frame sheets item3-dismiss-slowed-before.png and -after.png):** the committed exit ran to -row width, but the row's
last element, the time (at the row's end edge), was still on the screen at that offset (the row starts at x 60), so it sat at the left edge while the alpha
faded: label, title, text and icon had already left. **Change:** the exit goes to 1.25 x the row width, so the time is off screen as the row fades.
After the exit the next preview fades in as before (arrive animation); with animations off the next frame shows the next preview directly
(item3-dismiss-animations-off.png, 15 frames, no frame with a lone time). While the finger drags far to the left the time is naturally the last thing
on screen (unchanged).

## 4. Indicator flicker
**Cause:** the emphasis animation overshoots (OvershootInterpolator, emphasis up to about 1.04); `blend()` produced a channel of 256+, the alpha byte wrapped to a near-zero
value (disc and symbol vanish), and the ring alpha `(1 - emphasis)` went to 0: ring-only frames. Reproduced on the unfixed build in a staged drag
(`input motionevent`, tools/r12_drag.sh; item4-indicator-before-ring-only-frame8.png frame 8). **Change:** colours and alphas use emphasis clamped to 0..1,
blend() clamps channels. **Evidence:** 3 staged drags across the commit point twice each on the final build, frame sheets item4-indicator-after*.png: every frame has the symbol.

## 5. Relative times
(a) **Cause:** rows refreshed only on the system minute tick (wall clock :00) showing the text of that moment; the panel computed its text when opened: up to a minute
apart. **Change:** `RelativeTime.nextChange` (next whole minute of the notification's age, else midnight) and one timer in `HomeActivity` set for the earliest change of
everything on screen (rows of Home and list, panel entries), re-set after refreshTimes, applyPreviews, panel open; stopped in onStop; the TIME_TICK receiver stays.
**Evidence:** notification posted 06:24:45, panel opened from the row and kept open, row (favourite x3) and panel logged every change: 7 boundaries (1m..7m), each at post time + N x 60 s +
85-95 ms, row and panel within 2 ms; app-list row (list open) at the 8m boundary within 1 ms (logs/times-row-vs-panel.txt; app-list row screenshot item5-applist-row-7m.png).
(b) **Hebrew:** `values-iw/strings.xml`: "עכשיו", "‏N דק׳", "‏N י׳" (RLM before the digits). The app has no other translations; everything else falls back as before.
Hours do not occur (after an hour the clock form is used). **Verified:** app language Hebrew (row "8 דק׳", panel "עכשיו"), system language Hebrew with no app language (row and
panel "1 דק׳"), English unchanged ("now", "7m", "8m"); item5-hebrew-*.png. NotifTimeTest: nextChange cases, boundary property test, Hebrew resource text.
Spoken descriptions of rows do not include the time; the panel entry description does not either.

## 6. Heads-up cards
Re-checked, no change (DECISIONS Round 8 item 5 stays; Round 12 entry added).

## Other
Cold start (tools/coldstart.sh, 8 runs each, 7 favourites): firstDraw 200-233 ms before / after, dot_stable 194 / 190: no change (coldstart-before/after in logs/).
Emulator left with animations on (1), 3-button navigation (framework restart; the AVD is read-only so it reverts on restart), system language Hebrew as it was found.
