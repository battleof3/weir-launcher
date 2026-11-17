# Round 8 (build 9599b3c feedback; answer 006): rules for every worker

You are a worker of the IMPLEMENTATION side of a clean-room project (see ~/.claude/CLAUDE.md, same rules: sources only /work/handoff,
general Android knowledge, Gradle libraries; no web, no curl/wget; paths only under /work/app, /work/handoff, /home/clean, /opt, /tmp).
Never refer to any commercial launcher. Read-only spec: /work/handoff (spec/, tasks/, answers/, feedback/qa-r7-*, qa-r8-*, answers/006).

## Setup
- Your worktree: /work/app/.worktrees/<name>, branch work/<name>. Commit only there (never rewrite history, never touch master).
- Build with the installed Gradle, NOT the wrapper (the wrapper cannot download): `gradle :app:assembleDebug` (also `:notifier`, `:samples`,
  `:a11yprobe` assembleDebug; unit tests `gradle :app:testDebugUnitTest`; lint `gradle :app:lintDebug`). Do not use --offline.
  When you are done run `gradle --stop` (and `./gradlew --stop` is not needed).
- All APKs are signed with the committed debug keystore by the build config; do not change signing.
- Language groundwork is already on master (commit "layout direction from the locale"): `Activity.syncLayoutDirection(cfg)` in ui/Ui.kt sets
  the window's direction from the locale, because `Configuration.layoutDirection` can be stale. NEVER read `resources.configuration.layoutDirection`
  in new code; use the view's `layoutDirection` (or `window.decorView.layoutDirection`).
- Keep your edits to shared files (HomeActivity.kt, strings.xml, SettingsActivity.kt, DECISIONS.md, STATUS.md) small and local so merges are easy.
  New strings go in your own file `app/src/main/res/values/strings_r8_<name>.xml` (and, if the text differs in British English, nothing: all
  user-visible text is US English; the existing values-en-rGB overrides are fine). Put docs in `docs/worker-notes/r8-<name>.md` (what changed per item,
  evidence, run counts, open points) rather than editing STATUS.md; add DECISIONS entries as a short block `## Round 8 (<name>)` appended at the end
  of docs/DECISIONS.md (every value/choice the feedback leaves to you).
- Unit tests for every piece of logic that can be tested without a device.

## Emulators (machine limit: TWO emulators at the same time for the whole team; a QA team shares the machine)
Two slots: A = port 5556, B = port 5558. Acquire a slot with `mkdir /tmp/emu-slot-A.lock` (or B); if it exists, try the other, else do code/unit-test
work and poll (`until mkdir /tmp/emu-slot-A.lock 2>/dev/null || mkdir /tmp/emu-slot-B.lock 2>/dev/null; do sleep 20; done` in a background task).
Record which slot you got (`echo <name> > /tmp/emu-slot-X.lock/owner`). Start:
`emulator -avd phone -read-only -port <port> -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect >/tmp/emu-<name>.log 2>&1 &`, address with
`adb -s emulator-<port>`, `adb -s emulator-<port> root` is available (userdebug) for `setprop`, `settings`, framework restarts.
Release when you are not actively testing: `adb -s emulator-<port> emu kill; rm -r /tmp/emu-slot-X.lock`. The emulator state is NOT kept, so
reinstall the launcher (`adb install -r`; then `cmd package set-home-activity dev.cleanroom.launcher/.HomeActivity`), the notifier, samples and probe
each time. Helper scripts: tools/*.sh. Useful: Hebrew as system language `adb root; setprop persist.sys.locale he-IL; setprop ctl.restart zygote`
(wait for boot); app language `cmd locale set-app-locales dev.cleanroom.launcher --locales he` (`--locales ""` resets); 3-button navigation
`setprop qemu.hw.mainkeys 0` + overlay + framework restart as in docs/worker-notes/r6-notif.md; animations off `settings put global window_animation_scale 0`
(+ transition_animation_scale, animator_duration_scale); 24-hour `settings put system time_12_24 24`.
Check every visual change by screenshot (`adb exec-out screencap -p > /tmp/x.png`, then Read the PNG). Save the screenshots that prove each item under
`docs/screenshots/r10/<name>/` (PNG, keep them small: crop/downscale to 540 px wide where full size is not needed). Where the task needs a screen
recording (`adb shell screenrecord`) keep it short (<= 8 s, low bitrate) and save it as mp4 in the same folder plus 3-6 extracted frames as a PNG strip.

## Test conditions to reproduce yourself when your items name them
3-button navigation, a work profile (`pm create-user --profile-type android.os.usertype.profile.MANAGED --user 0 work`, then install-existing), an
accessibility service (the `:a11yprobe` app), right-to-left (Hebrew: system language, app language, and switching either while the launcher runs),
system animations off, a busy device (a few `sh -c 'while :; do :; done' &` loops via adb shell). Intermittent failures: repeat enough times to show
it is gone and write the run count down.

## Finish
Commit everything on your branch, including docs/worker-notes/r8-<name>.md (per-item table: item, what changed, how verified: emulator / unit test /
not verifiable and why), then reply with a short summary: items done, items not done and why, anything the lead must know for the merge.
