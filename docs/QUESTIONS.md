# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. Choices the build has made without
a question are in DECISIONS.md; unverified items are in STATUS.md.

1. **Space between the letter sections** (answer 023). The answer goes from 24 to 32 dp, but the 24 was the value before the size setting: at the default size it was drawn
   at 27.6 dp. The build now draws 32 dp there, as criterion 1 says, so the space grew by 4.4 dp, not by 8. Is that enough, or did the owner have the full step in mind (about 37 dp as drawn)?
2. **Two calendar cards in the recent apps** (feedback, part B). The calendar app on the test image opens a tapped event in a task of its own, whatever the launcher asks for. The only ways around it are to open the calendar at the
   event's day instead of the event, or to leave it. It was left. Would the owner rather have the day?
