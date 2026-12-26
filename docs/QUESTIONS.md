# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. Choices the build has made without
a question are in DECISIONS.md; unverified items are in STATUS.md.

1. **011 T1, the median of 250 ms.** This emulator needs about 480 ms for an app with one text view, and the launcher about 300 with Home complete.
   Should the limit be judged on a phone, as 017 T20a does, or be set relative to 0.5.0 on the same machine?
2. **011 T5, memory after a session within 10 % of the start.** The start is a fresh process with empty caches; after one round through all surfaces
   the memory in use stays level (71.8 MB of native memory after two rounds, 70.8 after four). Should the comparison be made between the first
   whole round and the last?
