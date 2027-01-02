# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. Choices the build has made without
a question are in DECISIONS.md; unverified items are in STATUS.md.

1. **Space between the letter sections** (answer 023). The answer goes from 24 to 32 dp, but the 24 was the value before the size setting: at the default size it was drawn
   at 27.6 dp. The build now draws 32 dp there, as criterion 1 says, so the space grew by 4.4 dp, not by 8. Is that enough, or did the owner have the full step in mind (about 37 dp as drawn)?
2. **The refresh arrow in the default layout** (answer 025). With Standard and the favorites low, the arrow still stands above the weather, at the upper end. The date line under the
   weather takes touches over its whole width, also where no letters are, and leaves 29 dp where the arrow needs 48. If the empty part of the date line gave way (its letters would keep
   their touches), the arrow could stand at the bottom right there too. 029 A2 doesn't allow that, and answer 025 keeps those rules. Should it?
