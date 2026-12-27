> Frozen copy of the question log of rounds 1 to 14, kept verbatim below. Which answer covers what:
> items 1-5 answer 001; 6-10 answer 002; 11 answer 003; round 4 and 5 notes answer 004 (items 2 and 3); round 14 FYI 1 and 4
> are settled by answer 007 (section 1 "Leaving automatic"; section 2 leaves the snap range to us); round 13 FYI 1 and round 11 FYI
> are obsolete (provisional strip removed, answer 007 section 3); rounds 7 and 8 FYI 1 need no answer. The FYI items that no
> released answer covers were carried over to the new docs/QUESTIONS.md.

# Questions for the spec team

Numbered; answered questions are kept and marked. Questions 1–5 and 6–10 were answered in `handoff/answers/001-questions-1-5.md` (marked below).

1. **Status: answered (answer 001).** Example only; ICU Any-Latin + accent folding accepted, fallback on API 26–28 accepted. Spec 01 §3 says "Яндекс" files under `Y`. The platform's ICU "Any-Latin" transliteration
   renders `Я` as `Â`, which folds to `A`, so on a real device this label would go under `A` (and "yan" would
   not match it through transliteration). Is `Y` a requirement (then a Russian/BGN-style scheme is needed),
   or an example? Current choice: ICU Any-Latin, then accent folding. On Android 8–9 (API 26–28) the ICU
   Transliterator class does not exist, so non-Latin labels use the spec's fallback (filed under `#`,
   matched directly on their own characters).
2. **Status: answered (answer 001).** Interpretation accepted; "spotfy" must find "Spotify". Spec 04 §3 tier 5 compares the query with "the label's prefix of the same length". With that
   literal rule "spotfy" (6 letters) is 2 edits from "Spotif", so it would not find "Spotify" although the
   acceptance criteria say it must. Current choice: compare with label prefixes (from the start and from each
   word start) whose length is the query length ±the allowed edits, and take the smallest distance.
3. **Status: answered (answer 001).** Best tier applies (word start). "map" in "Google Maps" fits both tier 3 (word start) and tier 4 (substring). Current choice:
   the best tier applies (3), as spec 04 §3 says.
4. **Status: answered (answer 001).** Drop at once if the package is definitely not installed in that profile; keep 14 days only when present-but-unavailable. Implemented. Spec 01 §6: if an app is uninstalled while the launcher is not running, the launcher cannot
   tell that from "temporarily unavailable". Current choice: its favorite slot is kept for 14 days like any
   unavailable app (it is not shown). Should uninstalls detected at start be dropped at once?
5. **Status: answered (answer 001).** Swipe up accepted, provided it does not fight favorites scrolling (already the case: only when the favorites list is at its end). Spec 04 §1 asks for a way to open search when the swipe-down setting is "notification shade".
   Chosen: swipe up on Home (see DECISIONS). Is that acceptable next to the favorites list's own scrolling?

## Task 002

6. **Status: answered (answer 002: either is fine; record the choice in DECISIONS).** **05 §7:** the menu panel covers the bottom-right corner, so the button's shake/halo is hidden when the menu opens.
   Should the button be drawn above the panel while it is open, or is the halo alone enough? (Current: panel on top.)
7. **Status: answered (answer 002: confirmed, screen-reader double tap behaves like a tap and opens the picker).** **05 §2/§5:** with the tap action unassigned, a screen-reader double tap opens the picker like a tap. Confirm.
8. **Status: answered (answer 002: hide the row when no installed app can handle it; keep the package-visibility entries).** **07 §6.2 / 04 §8:** on devices without a handler for `market://search` the app-store row is hidden even when "no apps
   match" is shown. Intended?
9. **Status: answered (answer 002: not needed this milestone; listed as optional in STATUS).** **06:** the optional panel thumbnails and last-messages list are not built; wanted for this milestone?
10. **Status: answered (answer 002: yes, re-check access at the moment of the tap; if granted, switch on, show previews, no dialog).** **06 §1:** after granting access, tapping "Turn on" on the Home hint once showed the explanation dialog although access was
    granted (not reproduced). Is re-checking access at tap time the right behavior?

Questions 6–10 were answered in `handoff/answers/002-questions-6-10.md` (marked above). The same answer file confirms that the Cyrillic index letter (QA r2 part 1) stands as covered by answer 001 item 1.

11. **Status: answered (answer 003: keep pinyin for Han characters whatever the device language; no Japanese dictionary or hand-made table; recorded in DECISIONS).** **01 §2 step 2 (Han characters):** the spec asks for "their usual Latin romanisation" for kana and Han characters. The platform
    transliterator only knows the Chinese (pinyin) reading of Han characters, so "東京 Metro" is filed under D ("dong jing"), not T (Japanese "Tokyo"/"Toukyou").
    Choosing the Japanese reading needs a Japanese dictionary (several thousand entries) that we do not want to ship. Which reading is intended: the
    device-language reading, always pinyin, or is a small hand-made Japanese table acceptable for the most common label words? Current choice: pinyin.

## Round 4
No new questions. Answer 004 settled three points (search result order, dot gesture for an app in a paused work profile, optional notification-panel
extras); QUESTIONS 9 is superseded by answer 004 item 3 (the last-messages list is kept behind an off-by-default setting; thumbnails stay out).

## Round 5
No blocking questions. For the record (chosen, see DECISIONS "Round 5"): Chrome, the default browser on the emulator image, does not handle the web-search action, so with the Chrome default the web row
goes through the unrestricted path (the system picks a handler, here the Google app) as task 003 C07.2 prescribes; if the owner wants Chrome to run the search itself, the row would need a view of a search URL, which
C07.2 rules out. (The far-distance rule of A05.8 is withdrawn by task 004 A3; hold-for-menu opens the menu wherever the finger is.) Swipe directions in right-to-left layouts mean screen directions (B06.1).

## Round 6
- Task 003 B06.8 / round 6 part 3: panel entries expose Dismiss, Channel settings and Snooze as accessibility actions in our probe (`actionList`), but QA's probe saw only the standard actions. Which API does QA's probe use to read actions (`actionList` / `getActions()`), and which accessibility-service flags? Dismiss is now additionally the standard dismiss action.

## Round 7 (task 004)
None open. Choices left to us are in DECISIONS "Round 7".

## Round 8
No blocking questions. For the owner/spec team, FYI: (1) a heads-up notification covers the first favorite when the top area is "Nothing"; it is system UI and T12 forbids a top gap, so it is documented, not changed (DECISIONS "Round 8 (home)"). (2) The "newly installed" rule now treats a package that appears in a profile's list after being absent as new again (01 §6 "became available"), identically for both profiles; say if the older "never from availability" rule was intended.

## Round 11
No blocking questions. FYI: the provisional strip on a fresh install shows letters that may have no apps for 1-3 s (02 says the strip lists letters with apps); (Superseded in round 13: the provisional strip is now touchable from the moment it is drawn; see DECISIONS "Round 13 (list)".)

## Round 12
No blocking questions. For the owner/spec team, FYI (choices recorded in DECISIONS "Round 12"):
1. 06 §9.7 ("no stale previews"): after an unannounced notification-listener disconnect the previews are now cleared after a 1.2 s grace (unless the listener reconnects), because on a cold start the platform connects, drops and reconnects the listener within 0.1-0.5 s and clearing at once made the row lose its preview under the finger. Say if the previews must vanish at once instead.
2. The launcher's settings screen is now started through an explicit HOME-category intent so that its task has the same activity type as Home (otherwise the per-app language cannot be changed while settings sits in the background). Side effect: the settings task is not listed in Recents.
3. Contact call button with several numbers: the number picker now comes after the call-permission answer (the permission request is made in the tap itself). 003 T52 could not be reproduced here; the fix removes the two mechanisms we found (contact rows rebuilt on same-text refreshes; permission request waiting for the number lookup). If QA sees it again, please send a window dump taken right before and 0.5 s after the tap.
4. Relative times in Hebrew use the short forms "עכשיו", "N דק׳", "N ש׳", "N י׳". Tell us if other forms are wanted.

## Round 13
No blocking questions. For the owner/spec team, FYI:
1. *(Obsolete since round 14: there is no provisional strip any more, answer 007 §3.)* A touch on the provisional strip (fresh install, list not yet loaded) on a letter without apps goes to the next section that has apps (02 §1 says letters without apps are not shown; the provisional strip lists every letter until the entries are known). Say if you would rather keep the strip undrawn until the letters are known.
2. 05 criterion 24: at normal speed the options menu covers the bright halo after 100-150 ms (answer 002 item 6 allows it); the halo gradient was made to reach further so the two sizes are visible in the frames before that.
3. Hebrew-script labels are transliterated for sorting (spec 01), so the Camera app with a Hebrew label is listed under M; unchanged.
4. Two items could not be proven fixed here because they did not reproduce: the one-off cut name "Pull down" in the picker, and the one-off gray icons after pausing the work profile (guards added, see STATUS).

## Round 14
No blocking questions. For the owner/spec team, FYI (choices in DECISIONS "Round 14"):
1. Unticking "Automatic" in the top-area height dialog keeps the height the content had by itself and switches to the placement directly below the top area (answer 007 §1 "Leaving automatic"). With "Nothing" that height is 0, so the favorites move up to just below the status bar at that moment. Say if the control should start from something else (for example the current distance of the favorites from the top).
2. The heads-up room is derived from the system UI's own two dimensions plus an 8 dp margin; it is verified on the emulator image only. On a device whose system UI draws a taller card (bigger system font, other vendor skin) the card may reach the first favorite's row; the font-scale allowance is an estimate and was not checked at other font scales here.
3. The expand chevron of an app-list row is still not its own node for a screen reader (QA r10 part 3, usability 3); its function is the row's "Open notifications" action. Tell us if a separate node is wanted.
4. Snap range of the height slider: 10 dp each side of the clock's height (the slider moves in 1 dp steps).

## Answered in round 16 (answer 008)
- Project address for the weather services: supplied by the owner at build time (`projectUrl`); placeholder blocks the real MET Norway fallback.
- Weather terms check: done by the spec team on 2026-11-17; table in CREDITS.md matches; credit must be a link next to the data.

## Answered in round 23 (answer 011)
The questions as they stood at the end of round 22:

1. **Newly installed rule (01 §6, round 8).** A package that reappears in a profile after being absent (enabled again,
   unsuspended) counts as new again. Was the older "never from availability" rule intended instead?
2. **Stale previews (06 §9.7, round 12).** After an unannounced notification-listener disconnect, previews clear after
   1.2 s unless the listener reconnects (on a cold start the platform connects, drops and reconnects within 0.1-0.5 s).
   Must they vanish at once?
3. **Hebrew forms (round 12 and 15).** Short times are "עכשיו", "N דק׳", "N ש׳", "N י׳"; round 15 adds a full Hebrew
   translation of the interface. Should a native speaker's review be part of QA, or are other forms wanted?
4. **Expand chevron for screen readers (round 14).** On app-list rows it is not its own accessibility node; its function
   is the row's "Open notifications" action. Is a separate node wanted?
5. **Accessibility probe actions (round 6).** QA's probe saw only the standard actions on panel entries; ours sees Dismiss,
   Channel settings and Snooze through `actionList`. Which API and service flags does QA's probe use?
6. **Theme fonts (008 A, T16).** Can DM Sans and Atkinson Hyperlegible (OFL files) be supplied through the handoff? Until then
   Wallpaper tint and Paper use the platform font.
7. **Arcticons versions (010 D).** Is the app's `versionName` always the same as its release tag? The update check compares the
   two; if not, updates are missed or offered again.
8. **Appearance summary (010).** Should the Appearance line in the settings overview also name the icon pack? It shows theme and
   size now.

Answers: 1. a returning package is not new; new is 3 days from the first install in that profile. 2. The short wait is fine, but only
while access is granted and the feature is on. 3. No review, no other forms. 4. No separate node; the action's name is enough.
5. Closed: QA uses this project's probe. 6. Supplied in the handoff, both in use. 7. Usually equal, not promised: compare as numbers,
no offer for anything else. 8. Yes, the pack's name follows theme and size; nothing with System icons.
Answer 010 also renamed the clock layout "Dashboard" to "Glance".

## Round 32, answered by answer 020
**Accent swatches that look alike (012 B, 014 E1).** In Frosted glass's light variant Gray, Graphite and Black resolve to nearly one gray (`#9f9f9f`,
   `#a09f9e`, `#a19f9e`), and Clay and Umber to two close browns (`#ca9379`, `#c2967a`), because every accent is moved until it keeps 014 E1's contrast.
   012 B asks for the adjusted color in the swatch. Telling them apart needs a lower contrast there, a swatch that shows the unadjusted color, or fewer
   swatches in that theme. Which one?

**Answer:** offer fewer: those that can be told apart. See DECISIONS, "Task 012", B.
