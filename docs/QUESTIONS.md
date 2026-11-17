# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. These are FYI choices that no
released answer has confirmed; the build keeps the choice recorded in DECISIONS until told otherwise.

1. **Newly installed rule (01 §6, round 8).** A package that appears in a profile's list after being absent (enabled again, unsuspended) counts as new again, identically for both profiles. Say if the older "never from availability" rule was intended.
2. **Stale previews (06 §9.7, round 12).** After an unannounced notification-listener disconnect previews clear after 1.2 s (unless the listener reconnects), because on a cold start the platform connects, drops and reconnects within 0.1-0.5 s. Say if they must vanish at once.
3. **Hebrew relative times (round 12).** The short forms are "עכשיו", "N דק׳", "N ש׳", "N י׳". Tell us if other forms are wanted.
4. **Settings screen in Recents (round 12).** The settings activity is started with a HOME category so its task has Home's type (needed for per-app language changes); it is not listed in Recents.
5. **Call button with several numbers (003 T52, round 12).** The number picker now comes after the permission answer. The reported lost tap could not be reproduced; if QA sees it again, please send a window dump right before and 0.5 s after the tap.
6. **Halo (05 criterion 24, round 13).** At normal speed the options menu covers the bright halo after 100-150 ms (answer 002 item 6 allows it).
7. **Hebrew-script labels (spec 01, round 13).** They are transliterated for sorting, so the Camera app with a Hebrew label is listed under M.
8. **Not proven fixed (round 13).** The one-off cut name "Pull down" in the picker and the one-off grey icons after pausing the work profile did not reproduce; guards were added.
9. **Heads-up room (answer 007 §1, round 14).** The room is derived from the system UI's own two dimensions plus an 8 dp margin and a font-scale allowance; it was verified on the emulator image only. On a device with a taller card the card may reach the first favourite.
10. **Expand chevron for screen readers (round 14).** On app-list rows it is not its own accessibility node; its function is the row's "Open notifications" action. Tell us if a separate node is wanted.
11. **Accessibility probe actions (round 6).** QA's probe saw only the standard actions on panel entries, ours sees Dismiss, Channel settings and Snooze through `actionList`. Which API and service flags does QA's probe use?
12. **Search store row and web target (round 5).** With Chrome as default browser (which does not handle the web-search action) the web row goes through the unrestricted path; making Chrome run the search itself would need a view of a search URL, which 003 C07.2 rules out.
