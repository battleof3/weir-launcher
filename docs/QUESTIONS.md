# Questions for the spec team

Open questions only. Answered ones are in `docs/history/QUESTIONS-answered-r1-r14.md`. Choices the build has made without
a question are in DECISIONS.md; unverified items are in STATUS.md.

1. **Matching wallpapers and the system's own enlargement (012 A, T3).** The task says the wallpaper shows without zoom. The launcher sets a
   picture of exactly the screen's size with the full crop, but the emulator's Android 14 shows every wallpaper, from any app, enlarged
   1.1 times around the center while at rest, on Home and on the lock screen: about 91 % of the width and height is seen. Apps have no
   public way to change that. Is this acceptable, or should the pictures be drawn with their contents 1.1 times smaller to make up for it?
   (On a phone whose system doesn't enlarge, they would then look slightly too small.)
