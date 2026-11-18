# Round 17 worker notes: media controls on Home (task 006 B)

Choices for DECISIONS (media):
- Source: MediaSessionManager sessions through the launcher's notification listener component. Registered only between Home's
  onStart and onStop, 450 ms after onStart (off the start-up path), only with the setting on and access granted. Revoked access
  is noticed in onResume (`recheck`), a grant in the system screen is noticed on the next onStart.
- Which session: playing (also buffering, skipping, connecting) with the latest "went to playing" time, kept per session token in
  memory. A session first seen while playing is ranked by the platform's order (most recent first).
- Pause grace: 10 minutes after a session pauses, play shown. Debug knob: `--el media_grace_ms N` on the DEBUG_WEATHER broadcast.
  Stopped, errored, none or destroyed sessions: gone at once.
- Place: the slot directly above the first favourite row (answer 007 §1 rule as in the lead's groundwork). Not in the app list or search.
- Card: 70 dp x size factor (about 1.6 favourite rows of 44 dp), rounded dark card 0xF2262B32, artwork square at the start (no artwork:
  no image slot), title bold one line, artist one line (hidden when absent), previous / play-pause / next as 48 dp targets
  (not scaled up beyond 54 dp so the title keeps room at the largest size). Previous/next only when PlaybackState actions allow.
- RTL: card content (artwork, text) mirrors; the transport group keeps the usual order previous, play, next left to right, icons unmirrored.
- Open: sessionActivity PendingIntent (background start allowed on API 34+), else the package's launch intent.
- Keyguard: hidden while `isKeyguardLocked` or the screen is off (receiver for SCREEN_OFF / SCREEN_ON / USER_PRESENT while registered).
- Privacy: no Log call touches track data; nothing persisted; artwork only the session's bitmap.
- Animations: fade in/out Motion.FAST / Motion.EXIT, track change fades the content in (Motion.FAST); instant when animations are off.
- Settings: "Media controls on Home" in the Notifications group. The row shows as on only with the setting on AND access; with no access
  the summary says access is needed; tapping opens the explanation dialog, which does not turn the notifications switch on.
