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

## T52 (call button): counts

* Environment: contacts created with `content insert` (Alan Apple, Alba Brook (no number), Albert Crane, Alice Dunn, Alma Zed 555-0101, Smith Jones). Fresh install = uninstall, `adb install -r`, `cmd package set-home-activity`, open search by swipe, type `al`, tap Allow, BACK, reopen, clear, type `alma`, tap (880,405) = centre of the call button, bounds 820-940 x 345-465 exactly as in the QA dump. "OK" = the call-permission dialog (GrantPermissionsActivity) had focus after the tap. Scripts were kept in /tmp (not committed).
* Before (unfixed search code): 15 + 12 runs (delays 0.1 to 3 s, with and without a uiautomator dump before the tap), 8 + 10 under heavy CPU load (16 busy loops): all OK, tap to dialog 0.8 to 3.0 s under load (1.0 s typical unloaded after, 0.3 to 0.8 s); on the master APK at animator scale 1: 15 of 15 OK. Taps at 0.1 s after the last key: 5 of 24 did nothing, because the contact row for a NEW text does not exist yet (the 150 ms debounce plus the query; a recording shows typing at 1.03 s and the row at 1.47 s). Those are not the QA case and also occur after the fix.
* After (final build, animator scale 1): 30 of 30 fresh installs OK at delays 0.5/1/2/3 s; 12 of 12 OK with the tap sent as soon as the call icon is visible (screenshot polling, 0.5 to 1.0 s after the last key, so "deliberately short"); one more run was a harness fault (`input text` dropped the first letter: field showed "lama"). Earlier builds of the same fix at animator scale 4: 40 of 40 and 8 of 8 under load (tap to dialog 0.8 to 1.4 s, before the fix up to 3.0 s).
* T53 (allow: in-call screen at once, no dialer step), T54 (deny: dialer with 555-0101 filled in, `docs/screenshots/r12/home/t54-denied-dialer-number.png`; second denial: dialer; third and fourth tap: dialer without a dialog) re-checked by hand on the final build.
* Honest limit: the exact QA state (row visible in a dump, first tap lost) was not reproduced; the fix removes the two mechanisms found (rows removed and re-added by same-text refreshes, request waiting for a provider query) and the state-dependent drop.

## Measurements for item 1 (favourites' first-row icon top, px of 2400, from screen recordings, gesture navigation, animations on)

Positions of the first favourite per recorded frame (frame times in s), `ys.py`-style detection of the first saturated icon pixel in the icon column:
* Nothing to Clock (top-nothing-to-clock.mp4): 272 (old layout, from 1.03 s) - 404 (1.53) - 540 (1.62) - 536 (1.72). Other runs: 272 - 356 - 452 - 512 - 536; 272 - 348 - 548 - 536; 272 - 408 - 532 - 544 - 536.
* Clock to Nothing (top-clock-to-nothing.mp4): 536 (old layout) - 460 - 356 - 272 (1.46 to 1.83 s). Other runs: 536 - 464 - 320 - 276 - 264 - 260 - 272; 536 - 460 - 404 - 356 - 316 - 276 - 264 - 272.
* Height Automatic to custom 120 dp (top-height-custom.mp4): 272 - 356 - 424 - 476 - 568 - 584 (overshoot) - 572; custom to Automatic: 572 - 488 - 420 - 364 - 324 - 296 - 272.
* Slow motion (animator scale 4; slow4-*.mp4, strip-slow4-*.png): 536 - 516 - 432 - 312 - 288 - 260 - 264 - 272 and 272 - 292 - 312 - 380 - 408 - 432 - 488 - 540 - 544 - 536.
* Hebrew (launcher language he, mirrored): 268 - 340 - 532 - 548 - 544 - 536; 3-button + Hebrew: 536 - 460 - 292 - 272 - 260 - 268.
* Animations off (all three scales 0): 268 to 536 and 536 to 272 in one step (instant, `anim-off-top-nothing-to-clock.mp4`).
* The emulator's frame rate under recording is low (frames 16 to 180 ms apart, gfxinfo median 28 ms), so 1 to 6 intermediate frames show at animator scale 1 and sometimes the first moving frame is already 90 % of the way; at scale 4 every step is visible. First frame after returning to Home is always the OLD layout (see the strips).

## Files in docs/screenshots/r12/home/

top-*.mp4 (scale 1), slow4-*.mp4 and strip-*.png (frame strips from the recordings), reorder-flow.mp4 (scale 1) and reorder-slow4.mp4 + strip-reorder-*.png, he-*, 3btn-*, anim-off-* (Hebrew, 3-button, animations off), t52-*, t54-* (call button), lang-change-log.txt (12 language changes with settings in the background, no exception).

## Not verifiable / gaps

* No in-app "Language" row exists in this build (the launcher has no `localeConfig`, per-app language is only reachable through the platform); the system's App-languages page could not be opened on this image (`android.settings.APP_LOCALE_SETTINGS` resolved to nothing). Verified instead with `cmd locale` (both directions, live recreation of Home and of a settings screen in front).
* A size-step change (Settings, "Size") still recreates Home (existing behaviour, DECISIONS r4), so it is not covered by the slide; not changed.
* Widget content of the top area: the same code path (ghost picture, fade, slide) but no widget host was available on the image to record it.
