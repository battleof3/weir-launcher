# r17 wxanim (worker notes)

- Refresh control: the weather card's neutral button "Refresh" (tap on the weather still opens the card, credit link stays one tap away). Pressing it closes the card and calls `requestManual()`.
- Working sign: the symbol's alpha pulses 0.55..1 (1.1 s cycle) after `Started`; stays at least 300 ms after `Finished`; stops by itself after 15 s; the refresh animation starts after it ends.
- Animation (1.4 s, `WeatherAnim`, pure and tested; applied to the symbol view only, never the badge, so the faded look and the measured size are untouched):
  sun: rotates +-28 deg and swells 8 %; moon: tilts +-12 deg, swells 6 %; clouds/fog/partly: drift 14 % of the symbol width out and back (symmetric, RTL-safe);
  rain/drizzle: three drops fall below the cloud and fade, cloud sways a little; snow: three flakes drift down with a sway; thunder: two flashes (glow disc) and a decaying shake; unknown: 14 % scale pulse.
- Animations off (animator scale 0): no working sign, no animation. Failure: `HomeSnack` message (also with animations off).
- Cancelled in `onStop` and when the badge detaches. Overlay drawn inside the symbol's box; the badge has clipChildren off for the small transform overdraw.
