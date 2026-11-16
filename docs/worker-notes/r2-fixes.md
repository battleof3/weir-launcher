# r2-fixes worker notes

1. Status bar: `ui/WallpaperTone.kt` (+ test), top scrim in HomeActivity. Pixel reading of the wallpaper is not permitted, so a
   scrim covers the case the colours miss. Screenshot: docs/screenshots/r2-fixes-statusbar-light.png (the default wallpaper has a
   near-white top; icons legible). A separate dark-wallpaper run was not made (no tool to set one); the lower half of this
   wallpaper is dark and the scrim is not visible there.
2. Veil: not reproduced; `settle()` makes the state deterministic (see DECISIONS r2 #2). Stress run left RGB 15,15,25.
3. Cold start: single reveal fade. docs/screenshots/r2-fixes-coldstart-frames.png (screencap is too slow, about 0.7 s a frame, to
   show the fade itself; no frame shows favourites without the strip).
4. Han: not changed, question 11.
5. Hint for unavailable favourites: docs/screenshots/r2-fixes-hint-unavailable.png (three favourites disabled with pm; re-enabled
   they came back).
6. Density: recreate() plus restore. docs/screenshots/r2-fixes-density500-{list,home}.png, r2-fixes-density400-search.png (search
   text kept, scale back to 400).
7. 3-button navigation: not verifiable. The headless emulator keeps no navigation bar (both overlays toggled, navigation_mode 0,
   systemui cannot be restarted from the shell), so insets were 0. Inset code is unchanged apart from the scrim height.
