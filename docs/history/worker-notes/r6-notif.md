# Round 6, worker notif (QA r6 part 3: B06.8 a11y actions, 3-button panel, stable order, spoken labels, RTL)

Branch work/r6-notif, emulator 5558 (Android 14, 1080x2400, 3-button navigation with bar from y=2280 after `setprop qemu.hw.mainkeys 0; stop; start` as root, Hebrew via
`cmd locale set-app-locales ... --locales he`). Screenshots: docs/screenshots/r6/notif/.

## Per feedback item

1. **B06.8 screen-reader actions.** I could NOT reproduce the missing actions with `:a11yprobe` (TOUCH_EXPLORATION on, flags as a screen reader): on the
   unchanged code the probe lists `Dismiss, Channel settings, Snooze` on every dismissable entry and only `Channel settings` on the ongoing call, from Home and the
   app list, after re-opening and after updates. The probe prints `actionList` labels; the QA probe may have read the old bitmask `getActions()` (standard actions only, which is
   exactly "click, long click, focus, select"). To be robust either way: Dismiss is now the STANDARD `ACTION_DISMISS` (label "Dismiss", node `isDismissable`) in addition to the
   custom Channel settings and Snooze actions (the old duplicate custom Dismiss id was removed so it is not announced twice). Verified: probe dump of all entries (rows
   `Dismiss, Channel settings, Snooze`), `perform ... --es label Snooze` opened the snooze chooser (`a11y-snooze-action-opens-chooser.png`), `perform ... Dismiss` removed the
   notification from the shade (`cmd notification list`) and from the panel; the favourite/app-list row actions ("Open notifications", "Dismiss notification") untouched.
   **If QA still sees nothing, ask them which API their probe uses** (see QUESTIONS proposal below).
2. **3-button navigation.** Could not reproduce a panel under the bar with the base code: a 7-entry panel opened from the first favourite ends at y=2260 (bar 2280), and
   scrolls to its end clear of the bar (`3btn-panel-scrolled-to-end.png`). Actual change: the panel now also keeps clear of the dot button (it used to cover it): the bottom limit is
   `insetBottom + dot.bandReserve` when the dot is shown (`bottomReserve` in NotificationPanel, set from HomeActivity). Panel ends y=2088, dot button y=2115. Opened from an app-list row near
   the bottom (`3btn-applist-bottom-row-panel.png`): the panel opens above the row. Keyboard case (IME inset includes the bar) already above the keyboard (`rtl-reply.png`, keyboard up).
   Gesture navigation / no bar share the same insets path (inset 0 / 60). Not re-run: gesture-nav screenshot of the long panel.
3. **Stable order while open.** New `notif/PanelOrder.kt` (`stableOrder`, unit tests `PanelOrderTest`): entries already shown keep their relative position and take the new data; removed
   ones disappear; a new entry is placed directly after its predecessor in the §5 order (first in §5 order -> index 0); a fresh open uses the §5 order unchanged. Previews/rows untouched.
   When the list is at its scroll top and a new entry lands at index 0, the list scrolls to 0 (posted, see crashes below) so the user sees it; when scrolled, RecyclerView keeps the
   visible entries anchored. Evidence: three taps on "Update" of the bottom entry: it stays bottom (`order-before-update.png`, `order-after-3-updates.png`); progress updates 55/70/85
   keep the entry in place (`progress-updates-keep-place.png`); new arrival goes to the top (`order-new-arrival.png`). Note: an entry arriving while the user is at the scroll top DOES push
   the others down (by design, it is placed at the top like a fresh open).
4. **Spoken labels.** `PanelText.speech` (no repeated progress phrase if the text already contains it or the percentage) and `PanelText.replySpeech` ("Reply to <notification title>", no repeat
   when equal). Probe: `Download: Progress 40 percent`, button `Reply to Chat`. Scanned all panel nodes via the probe (title+text entries, buttons, progress, call): no other repetitions. Unit tests `PanelSpeechTest`.
5. **RTL.** Panel entries: header start/end (title at start with `setPaddingRelative`, time at the end, gap 8dp on the title side), `textAlignment=VIEW_START` on titles/body/buttons/reply field/panel
   title (English text in an RTL layout otherwise aligns left), group bar on the start edge, action buttons in start-to-end order, reply field + Send mirrored, progress bar fills from the right,
   chooser dialogs are system dialogs (their English items align left in RTL, real Hebrew strings align right; not changed). Rows/previews: **AppRowView preview text was drawn 281 px left of where
   it should be and left-aligned** (StaticLayout draw in RTL): now the lines are drawn by hand from the layout's start edge (right in RTL), matching the title. Swipe directions stay physical:
   right opens the panel in the Hebrew layout (used throughout). Screenshots `rtl-panel.png`, `rtl-reply.png`, `rtl-panel-progress.png`, `rtl-chooser.png`.
6. **Crashes found and fixed on the way (RecyclerView, "Called attach on a child which is not detached").** (a) tapping "Reply" in a Hebrew layout crashed the launcher (reproduced on the base code):
   the reply open/close now re-binds the visible entries by hand instead of `notifyItemRangeChanged`, focus is requested posted, and the list's `onFocusSearchFailed` returns null.
   (b) new arrival at index 0 with a synchronous `scrollToPosition(0)` crashed: the scroll is posted. After the fixes: 3 reply taps in RTL, 15 arrival rounds (2 arrivals + Update tap + cancel all with panel open), 0 crashes.
   One unexplained crash source remains in my harness only: `cmd package set-home-activity` issued while the panel is open (not a user action; not investigated).

## Run counts
- Cold starts with previews (3-button nav, Notifier previews posted, force-stop + Home, front check): **50 of 50 in front, 0 crashes**.
- Unit tests (`gradle :app:testDebugUnitTest`): pass, including 9 PanelOrderTest + 6 PanelSpeechTest cases. Lint runs (report only, not reviewed).
- Not re-run in this round (code untouched except the panel and the AppRowView preview text): criteria 15, 26, 36, T34-T43 full re-checks; T24 row actions only spot-checked with the probe.

## DECISIONS (proposed)
- **Stable panel order.** While a panel is open, existing entries keep their relative positions when they update; new entries are placed right after their §5 predecessor (top if first). A fresh open uses §5. At the scroll top a new top entry is brought into view; when scrolled the visible entries do not move.
- **Dot button clearance.** The panel never covers the dot button: when the dot is shown its band (`bandReserve`) is added to the bottom inset for the panel's height.
- **Dismiss action.** Entries expose the standard dismiss accessibility action (label "Dismiss") plus custom "Channel settings" and "Snooze".
- **RTL text alignment.** Panel and row preview text align to the layout's start edge regardless of the text's own direction.
- Wrong/outdated entries: none found. (STATUS claim "panel entries have Dismiss/Channel settings/Snooze" was true for custom actions; Dismiss is now the standard action.)

## Proposed QUESTIONS
- B06.8: which API does the QA probe use to read custom actions (`actionList` vs `getActions()`)? With `actionList` our entries show Dismiss, Channel settings, Snooze.

## Known gaps
- Gesture-navigation screenshot of the long panel and a reply+keyboard case opened from an app-list row were not captured this round.
- Preview/chevron/dot RTL beyond the preview text were only visually spot-checked (strip on the right as set, previews mirrored).
