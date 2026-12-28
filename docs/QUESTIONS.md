# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. Choices the build has made without
a question are in DECISIONS.md; unverified items are in STATUS.md.

1. **021 C1, a keyboard's separate suggestions bar.** On the Android 14 emulator image the window's visible area ends above such a bar only if the keyboard's window begins higher than the bar. If it begins
   exactly at the bar, which is the platform's own default layout, the keyboard's visible inset is 0 and the platform drops it: the visible area then ends at the keys, the reported height does so too, and no public call
   tells the app that the bar is there. The field is then behind the bar, in both orders and in every app. T5a is met for the reported case only. Is that enough, or should the field leave
   a fixed room when it cannot know?
