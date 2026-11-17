# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. Choices the build has made without
a question are in DECISIONS.md; unverified items are in STATUS.md.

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
