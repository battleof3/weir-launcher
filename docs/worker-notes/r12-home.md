# Round 12, worker "r12-home"

Emulator 5556, gesture navigation unless stated, English unless stated. Evidence: docs/screenshots/r12/home/. Decisions: docs/DECISIONS.md "Round 12 (home)".
Environment note: the AVD started with all three animation scales at 0 (nothing animates then; every motion check below was made after setting them to 1, or to 4-5 for slow motion, and the "animations off" checks with 0). Running `cmd locale set-app-locales ... he` on this AVD also left the system language on Hebrew (`settings get system system_locales` = he-IL); it was set back to en-US with a framework restart.

## 1. 004 T27 top-area change

* Causes: (a) `TopArea.setContent` swapped the content at once while Home was still covered (Clock to Nothing: an empty band before the favourites moved; Nothing to Clock: old layout without clock); (b) the deferred flush called `refreshFavourites()`, whose `layoutFavs()` laid out unanimated, before `layoutFavs(animate = true)`, so the favourites jumped in one frame; (c) the hint card's margin jumped to its final value.
* Change (HomeActivity, TopArea): `pendingTop` flag while covered; on return `applyTopContent` (ghost picture of the old look fades/rises, new content fades in) + `layoutFavs(animate)` applies the final layout once and animates `translationY` of favourites / hint card / empty-state hint to 0 (spring, 220 ms), the animator starting in a pre-draw callback after the layout pass. Height changes use the same path (`ghostTop` is also made in `layoutFavs` when the height changes). Scale 0: instant. Cold start: nothing animates (needs `revealedOnce`).
* Evidence: see section "Measurements" below and the MP4/PNG files `top-*`.

## 2. D2 favourites being reordered

* Found: opening and closing the reorder screen switched `visibility` at once (Home vanished in one frame with the wallpaper bare, the panel appeared fully). Row moves while dragging (rows slide aside), drop settle and Home's update after closing were already animated.
* Change: panel rises 24 dp + fades in; Home fades out under it (never a bare wallpaper), panel fades out with a drop and takes no touches while leaving (`passThrough`).
* Evidence: `reorder-*` files.

## 3. 003 T52 call button

See "T52" below.

## 4. Usability: per-app language with settings in the background

* Reproduced on the unfixed build: settings opened (from the search menu), Home pressed, `cmd locale set-app-locales dev.cleanroom.launcher --locales he` threw `java.lang.IllegalStateException: Can't change activity type once set: {... mActivityType=home ...} activityType=standard` at `ConfigurationContainer.applyAppSpecificConfig` / `PackageConfigurationUpdaterImpl.updateConfig` (system_server). `dumpsys activity activities` showed Home's task `type=home` and the settings task `type=standard`; with both tasks `type=home` the call succeeds.
* Fix: `Intents.settings(context)` (ACTION_MAIN + CATEGORY_HOME, explicit component) used for every start of `SettingsActivity` (6 places in HomeActivity). Verified: with the settings task in the background and Home in front, `he`, `""`, `en-GB`, `fr`, `he`, `""`, `he`, `""`, `he`, `""` all accepted (no exception, `get-app-locales` follows); settings in front gets recreated in the new language (RTL layout seen after `he`); the in-app Language choice not re-tested beyond that (it uses the same platform call path).
