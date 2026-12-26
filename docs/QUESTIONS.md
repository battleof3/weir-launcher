# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. Choices the build has made without
a question are in DECISIONS.md; unverified items are in STATUS.md.

1. **Accent swatches that look alike (012 B, 014 E1).** In Frosted glass's light variant Gray, Graphite and Black resolve to nearly one gray (`#9f9f9f`,
   `#a09f9e`, `#a19f9e`), and Clay and Umber to two close browns (`#ca9379`, `#c2967a`), because every accent is moved until it keeps 014 E1's contrast.
   012 B asks for the adjusted color in the swatch. Telling them apart needs a lower contrast there, a swatch that shows the unadjusted color, or fewer
   swatches in that theme. Which one?
