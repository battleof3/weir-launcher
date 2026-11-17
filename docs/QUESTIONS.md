# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. Choices the build has made without
a question are in DECISIONS.md; unverified items are in STATUS.md.

1. **Project address for the weather services (task 005 B3, round 15).** MET Norway's terms ask for a User-Agent that
   names the application and a way to contact its makers. The app sends `Weir/<version> (open-source launcher; <url>)`, and
   `<url>` is the placeholder `https://example.org/weir` (Gradle property `projectUrl`). Which address (project page or
   contact e-mail) should it carry?
2. **Weather terms check (task 005 B3, round 15).** The terms of Open-Meteo and MET Norway could not be read here (no web
   access); CREDITS.md records what we know of them and how the app meets each point. Please confirm against the current
   pages, in particular Open-Meteo's non-commercial condition for the free API and whether its credit must be visible on
   Home whenever a value is shown (the app shows it in the weather card and in settings).
3. **Newly installed rule (01 §6, round 8).** A package that reappears in a profile after being absent (enabled again,
   unsuspended) counts as new again. Was the older "never from availability" rule intended instead?
4. **Stale previews (06 §9.7, round 12).** After an unannounced notification-listener disconnect, previews clear after
   1.2 s unless the listener reconnects (on a cold start the platform connects, drops and reconnects within 0.1-0.5 s).
   Must they vanish at once?
5. **Hebrew forms (round 12 and 15).** Short times are "עכשיו", "N דק׳", "N ש׳", "N י׳"; round 15 adds a full Hebrew
   translation of the interface. Should a native speaker's review be part of QA, or are other forms wanted?
6. **Expand chevron for screen readers (round 14).** On app-list rows it is not its own accessibility node; its function
   is the row's "Open notifications" action. Is a separate node wanted?
7. **Accessibility probe actions (round 6).** QA's probe saw only the standard actions on panel entries; ours sees Dismiss,
   Channel settings and Snooze through `actionList`. Which API and service flags does QA's probe use?
