# r4-dot notes

## Dot button (qa-r4-part2)
* 34 (cold start): face and launch no longer wait for the app list. `DotResolver` saves each resolved face to
  `cacheDir/dot-faces` and reads it at the next start; `AppRepository.resolveDirect/resolveHostDirect` look up the single
  assigned activity through LauncherApps; `DotController.execute` uses it when the list has not loaded; the button is shown
  only when assignments are read and the tap face is known (never the not-set-up symbol while assigned).
  Verification: force-stop (and `kill -9` for 9 runs) + Home, then tap / swipe up (Calendar) / swipe left (work Clock) at
  0.5..2.5 s after Home, with and without 10 favourites; about 100 runs in total. Temporary logging showed the button shown at
  +470..600 ms after process start with the right face (screenshot at 0.5 s: assigned icon). Every touch that reached the
  launcher window (first DOWN at +840..+2900 ms after process start, about 60 of them) ran its action. Runs with no touch
  logged were injected before the launcher window existed (harness timing, not the app). Not done: a full reboot.
* Screen reader, panels: `HomeActivity.applyModalA11y`. Probe dump before: "Turn on", "Dismiss", dot button listed
  while the menu was open; after: only the menu rows (and system UI). Same with the picker open.
* Picker shortcuts control: DiffUtil (same views kept) + immediate state change + announcement. Probe before: FOCUS_CLEARED,
  no focus after, no announcement; after: focus kept, label "Hide shortcuts", state "Shortcuts shown", ANNOUNCEMENT
  "Shortcuts shown"; the collapse action gives "Shortcuts hidden" the same way.
* `:a11yprobe` (debug helper, committed keystore, minSdk 30): enable with
  `settings put secure enabled_accessibility_services dev.cleanroom.a11yprobe/dev.cleanroom.a11yprobe.ProbeService`;
  commands `am broadcast -a dev.cleanroom.a11yprobe.CMD -p dev.cleanroom.a11yprobe --es cmd dump|focus|click|expand|collapse|focused --es text TEXT`; output in logcat tag A11YP.
* Paused work profile (answer 004 item 2): swipe left = work Clock with the profile paused (pause done by a temporary debug
  receiver that called `requestQuietModeEnabled` while Home was in front; not committed) opened the platform "Unpause work
  apps?" dialog, also straight after a process start; assignment kept (`r4-dot-paused-work-swipe.png`).
  Code path unchanged: `launchEntry` like a list tap.

## Search order (qa-r4-part4)
* `SearchStack` and the reversed layout removed; `SearchLayout.build` already produced the spec order. Field kept at the
  bottom (DECISIONS 16). Unit tests: SearchStackTest removed, two layout tests added.
* Screenshots `r4-dot-search-*.png`: "note" (apps, web), "zzqxv" (message, store, web), "testa" (store, contact, web),
  "a" long list with keyboard and scrolled (keyboard hidden, clipped under status bar, web last), 3-button navigation.
  Enter on "note" launched the first app. Not shown: messages (the emulator's Messages app does not write to the SMS
  provider, so "hello"/"tomorrow" could not be staged; order covered by SearchLayoutTest). "hotspot" and "example.com"
  screenshots are saved too (settings / address rows).
