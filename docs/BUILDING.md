# Building Weir

Weir is an open-source Android home-screen launcher built around one idea: opening an app should take one thumb
and a second. Home shows a short list of favorite apps; every other app is one gesture away through a
letter strip on the screen edge, and a search panel that matches as you type covers the rest. No pages,
no icon grids, no app-drawer button.

This is a clean-room implementation written from a behavioral specification only.

## License

GPL-3.0-or-later. See [LICENSE](../LICENSE). Third-party components and data sources are listed in [CREDITS.md](CREDITS.md).

## Build

Requirements: JDK 21 (point `JAVA_HOME` at it if it isn't your default), the Android SDK with platform `android-36` and build-tools `37.0.0`.

1. Tell Gradle where the SDK is, either by creating `local.properties` (not committed):

   ```
   sdk.dir=/opt/android-sdk
   ```

   or by exporting `ANDROID_HOME=/opt/android-sdk`.
2. Build: `./gradlew assembleDebug` (or `gradle assembleDebug` with a local Gradle 8.14.3) (the APK is `app/build/outputs/apk/debug/app-debug.apk`).
   After one online run the build also works offline: `./gradlew --offline assembleDebug`.
3. Unit tests: `./gradlew test`. Lint: `./gradlew lint`. American spelling: `tools/spelling.py` (lists what is British outside the exceptions; run it before a commit).
   Debug builds store their code uncompressed (about 11 MB): they run straight from the APK, and unpacking it at every start would slow cold start. 
4. Release build: `./gradlew assembleRelease` (shrunk and optimized; unsigned without a key, see "Signing"). Release builds always talk to the real weather services;
   only debug builds can be pointed at the local stand-in (see "Test helpers" below).

5. Leaving features out. Two Gradle properties leave a feature and its permissions out of any build; they can be combined, and
   the APKs land at the same output paths as the default build:

   | Property | Leaves out |
   |---|---|
   | `-PnoSms` | message search and `READ_SMS` |
   | `-PnoInstaller` | the Arcticons installer (task 010 D7): `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, `ACCESS_NETWORK_STATE`, all download and install code, every request to GitHub and the "Check for icon pack updates" setting. Get Arcticons then opens each variant's F-Droid page |

   ```
   ./gradlew assembleRelease -PnoInstaller
   ./gradlew testDebugUnitTest -PnoInstaller     # the unit tests of that build
   ```

   The default build includes the installer. Its code is in `app/src/installer`, the stand-in for the build without it in
   `app/src/noinstaller`, and the permissions in `app/src/overlay/<sms|nosms>-<installer|noinstaller>/AndroidManifest.xml`.

The application id/package (`dev.cleanroom.launcher`) is set in `app/build.gradle.kts`; the user-visible
name is `app_name` in `app/src/main/res/values/strings.xml`. Each lives in one place.

## Install and set as the home app

```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Press the Home button; Android offers the launcher in its home-app chooser. Choose it and pick "Always".
On its first start the launcher also offers (once, dismissible) to become the default home app. It has
no launcher-icon entry of its own: it is started by the Home button, or with
`adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME`.

## Using it

* **Letter strip** (right edge): touch or slide along it to jump through the app list; the top marker (★)
  returns to Home, the bottom marker (…) goes to the end of the list, which holds the settings entry and
  recently installed apps.
* **Long-press** any app for details, uninstall and favorite actions.
* **Swipe down on Home** opens search (changeable in settings to the notification shade).

## Signing

No signing key and no password is in the repository, and `.gitignore` keeps keystores out.

**Debug builds and the test helpers** are signed with a development key that the build makes on your machine when none is there yet.
It is kept in `~/.weir-dev-keys` (another place: `-PdevKeys=<dir>`) with its random password beside it, and used for every later build
of the launcher, `:samples`, `:notifier` and `:a11yprobe`, so that each APK installs over the one before. The test packs have two keys
of their own there: `testpack`, whose certificate the build gives to the debug launcher to accept, and `testpack-other`, which nothing
accepts. A build signed with a development key proves nothing about who made it. Delete the folder to get new keys; devices then need
the old builds removed first.

**Release builds** are never signed with a development key. Without a key of yours, `gradle assembleRelease` makes
`app/build/outputs/apk/release/app-release-unsigned.apk`. To sign, give the build your key the same way as `projectUrl`, best in
`~/.gradle/gradle.properties`, where it stays out of the shell's history:

```
releaseStoreFile=/path/to/your.keystore
releaseStorePassword=...
releaseKeyAlias=...
releaseKeyPassword=...
```

The result is `app/build/outputs/apk/release/app-release.apk`. Keep that key: Android installs an update only over a build with the
same one.

**Measuring** needs an installable release build: `tools/sign-measure.sh in.apk out.apk` signs one with a throwaway key it makes in
`~/.weir-measure-key`, apart from the development key. Never publish such an APK.

**Coming from a build before 0.6.0.** Those were signed with a key that was in the repository. A device that has one needs it removed
once (`adb uninstall dev.cleanroom.launcher`) before a build with another key installs, which also clears the launcher's data there.
The same goes for the samples, the notifier and the test packs.

## Test helpers

The launcher's debug commands (`DEBUG_WEATHER`, `DEBUG_ICONS`, `DEBUG_STRIP`, `DEBUG_TOUCH`, `DEBUG_LOOK`,
`DEBUG_PARALLAX`, `DEBUG_COMPANION`, `DEBUG_DOT`) exist in debug builds only; their code is in `app/src/debug`, and release builds have the
empty counterparts of `app/src/release`. They are accepted from the shell only (the sender must hold
`android.permission.DUMP`, which `adb shell` and the system have and apps don't), so `adb shell am broadcast` works as before.

* `:samples` builds tiny labeled apps (`gradle :samples:assembleDebug`) so the app list and strip look realistic.
  The flavors `multi`, `multiWithoutOne` and `multiOnlyThree` are one app with three entries, without the first, and with the third only
  (`gradle :samples:assembleMultiDebug :samples:assembleMultiWithoutOneDebug :samples:assembleMultiOnlyThreeDebug`); `tools/entries_test.py` uses them.
  The flavor `shapes` (`gradle :samples:assembleShapesDebug`) is one app with 18 entries whose icons try the dot button's sizes (margins, stray
  pixels, shadows, a ring, a bar, an empty picture and so on). `python3 tools/dot_icons.py SERIAL [--kinds]` sets them on the button with `DEBUG_DOT`
  (its commands are in `DotDebugReceiver.kt`), holds each preview and measures what is drawn.
* `:notifier` is the debug test helper (notification scenarios, test widgets and, since task 005, a local test calendar;
  see its `CmdReceiver.kt` for the commands).
* `:testpacks` has the flavor `sizes` for the same task: its icons give the samples of `shapes` other shapes, and Disc an empty one.
* `:calendars` holds small calendar apps for task 030, one flavor for each way an app can declare its screens (`apart`, `forward`, `once`,
  `ontop`, `ontopone`, `nostart`, `refuses`; package `dev.cleanroom.daybook.<flavor>`). Each screen says in the log (tag Daybook) when it is made
  and shown. `adb shell setprop debug.daybook.late 800` lets the start screen of `forward` appear that many ms late. Install one at a time: with two,
  the system asks which to use.
* `:a11yprobe` is a debug accessibility-service probe (`am broadcast -a dev.cleanroom.a11yprobe.CMD --es cmd dump`, tag
  `A11YP`; each node line includes `heading=`). `--es cmd order` prints where a screen reader stops, in its order;
  `--es cmd walk --es to next --ei n 20` (or `prev`) moves the focus through that order and scrolls a list on at its end.
  `--es cmd forward --es text Hue` (or `back`) moves a slider by one step.

### The letters under the finger (task 026)

Every number of the curve and the tilt is in `ui/StripTuning.kt`. A letter's own share of the tilt is drawn anew at each pass; for pictures that can be compared, fix the draws (debug builds):

```
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_STRIP -n dev.cleanroom.launcher/.ui.StripDebugReceiver --es op shares --es draws fixed   # or random
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_STRIP -n dev.cleanroom.launcher/.ui.StripDebugReceiver --es op state    # tag WeirStrip: place, size and angle of every letter
```

### Themes and wallpapers (task 007)

```
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es theme test      # or default (debug builds)
# The look (tasks 014, 015): theme, light or dark, plate, note color, clock, weather place, wallpaper colors, checks. All commands are
# listed in app/src/debug/kotlin/.../theme/LookDebugReceiver.kt; the script prints the answers.
tools/look.sh --es theme paper --es mode dark --es note mixed --es mixed random --ez shuffle true
tools/look.sh --es accent '#3A6EA5'       # a custom accent color (task 028); a text that is no color is stored as a damaged one
tools/look.sh --es clock 2026-06-21T12:00@America/New_York --es place 40.7128,-74.0060 --es weather on --ez sun true
tools/look.sh --es colors ff0000,00aa00 --ez listening true
tools/look.sh --ez pairs_all true       # the same for every theme, variant, accent and plate over the wallpaper shown (WAIT=6)
tools/look.sh --ez pairs true            # every computed color pair in use: files/pairs.txt, last line = pairs and failures
WAIT=6 tools/look.sh --es sheet all      # plate sheets of every theme and variant: files/plates/<theme>-<variant>.png
# Cold start of several states in turn, and memory; the header of each script says how to make a state
tools/cold_compare.sh 3 6 old=old.apk=settings.xml new=new.apk=settings.xml
tools/pss.sh settings.xml
# Matching wallpapers (tasks 012, 014): render them all into the app's files/wallpapers, then copy them out
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es wallpapers 390x844
adb exec-out run-as dev.cleanroom.launcher cat files/wallpapers/daylight-sand.png > daylight-sand.png
# The notifier helper also answers "view the calendar at a time" (agenda day headings) and shows the date;
# turn that off with: adb shell pm disable dev.cleanroom.notifier/.ViewTimeActivity
adb shell cmd uimode night yes|no                                                     # the test theme's light/dark variant
adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd wallpaper --es color C2185B --es color2 2A0A1A
adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd wallpaper_clear   # system default again
```

A photo-like wallpaper (an evening lake with hills and trees; numpy and PIL; the same `--seed` gives the same picture):

```
python3 tools/photo_wallpaper.py /tmp/wallpaper.png [--seed 7] [--size 1080x2400]
adb shell run-as dev.cleanroom.notifier mkdir -p files
adb exec-in "run-as dev.cleanroom.notifier sh -c 'cat > files/wallpaper.png'" < /tmp/wallpaper.png
adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd wallpaper --ez file true
```

Colors go without `#` (the device shell would read it as a comment). The settings screen is not exported; with `adb root`
it can be opened directly: `adb shell am start -n dev.cleanroom.launcher/.SettingsActivity -a android.intent.action.MAIN -c android.intent.category.HOME`.
The build runs `lookCheck` (the hard-coded look check) before every assemble.

### Themes, clock layouts and extras (task 008)

Leave steps or screen time out of a build (permission and feature are then not in the manifest, and the setting says
"Not available in this build"): `gradle assembleRelease -PnoSteps -PnoScreenTime`.

```
N="adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver"
$N --es cmd wallpaper --es kind white         # white, black, red, blue, busy
$N --es cmd wallpaper --ez file true          # the picture in the helper's files/wallpaper.png (adb exec-in run-as dev.cleanroom.notifier)
$N --es cmd alarm_set --ei minutes 90         # a next alarm in 90 minutes; alarm_clear removes it
L="adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER"      # debug builds
$L --es theme glass                           # daylight, night, pure_black, wallpaper_tint, paper, glass (Frosted glass), clear_glass (Glass), aero, skeuomorphic, hive, cat_cafe, default, test
$L --el steps_fake 4200                       # stands in for the step counter's reading (the emulator has none); -1 = the sensor
adb shell dumpsys battery set level 37        # also: unplug, set ac 1, set status 2; "dumpsys battery reset" when done
adb shell appops set dev.cleanroom.launcher GET_USAGE_STATS allow       # usage access; ignore = taken away
```

`adb install -g` also grants the steps and usage permissions; install without `-g` to check the first-use questions.
The weather stand-in returns a high and low when the request asks for daily values (Glance only).

### Weather stand-in (task 005 B4, debug builds only)

The weather feature talks to Open-Meteo (forecast, geocoding) and MET Norway. Debug builds can be pointed at a local
stand-in instead; release builds always use the real services.

```
python3 tools/weather-standin.py --port 8765 --log /tmp/standin.jsonl &      # on the host
adb reverse tcp:8765 tcp:8765        # the device reaches it as 127.0.0.1:8765
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es base http://127.0.0.1:8765
# all of the weather's times (interval, limits, looks) divided by one factor: 600 makes an hour 6 seconds
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --el weather_speed 600
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --ez reset true   # back to the real services and times
```

The stand-in logs every request (JSON lines) and can make each service fail or hang separately:
`/_control?service=openmeteo|geo|metno&mode=ok|fail|block|refuse|empty`, `/_control?delay=SECONDS` (slow answers), `/_log`, `/_reset` (see the script's header).
Debug builds also log each request in logcat under the tag `WeirNet`.

The User-Agent sent to the weather services names the app and the project's address, taken from the Gradle property
`projectUrl`, supplied by the owner at build time and not stored in the repository:
`./gradlew assembleRelease -PprojectUrl=https://...` (or `projectUrl=...` in `~/.gradle/gradle.properties`). While it still
holds the placeholder `https://example.org/weir` the app never contacts the real MET Norway service (the fallback counts as
failed); the primary source is unaffected. Debug builds pointed at the stand-in may still use the fallback.

The same address, where it is a project on GitHub (`https://github.com/<owner>/<project>`), is where **Report a problem** (035) leads: `<projectUrl>/issues/new`, with the forms in
`.github/ISSUE_TEMPLATE`. In any other build the button "Open on GitHub" isn't there; Share and Copy are. Tests and documents use `https://github.com/example/project`.

`tools/report_check.py -s emulator-5554 text long marker crash line keep browsers` checks the page, the addresses, the stored crash and the browsers on a device with a debug build
made with `-PprojectUrl=https://github.com/example/project`; `browsers` needs `gradle :samples:assembleWebADebug :samples:assembleWebBDebug :samples:assembleHubDebug`. The debug
commands are in `ReportDebugReceiver` (a crash now, in another thread, at the start of the process, without memory; the address into a file).

### The settings (task 025)

Debug builds take `DEBUG_SETTINGS` and answer in logcat under `WeirSettings`:

```
R="adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_SETTINGS -n dev.cleanroom.launcher/.settings.SettingsDebugReceiver"
$R --es mode simple                                    # or advanced
$R --es op open --es page clock --es target weather --ez expand true   # a page, a row, its section open
$R --es op list --ez all true                          # every row into files/settings-rows.tsv, while settings is open
$R --es op layout                                      # texts cut off and views that overlap on the page shown
$R --es op size --ei step 4                            # the size step
$R --es op search                                      # files/settings-queries.txt: what each finds, into files/settings-hits.tsv
$R --es op fill                                        # every setting to a value other than its default; fill090: every stored value of 0.9.0
$R --es op one                                         # one setting per page changed
$R --es op effect --es pack <package>                  # every row in effect; nothing: as few as possible
$R --es op reset                                       # all back to the defaults
```

`tools/settings_check.py emulator-5554` compares the built pages with the table in DECISIONS, counts the rows of both modes, and checks
"More in Advanced", the reasons of dimmed rows and the search. It needs one chosen icon on the device (row 25 is not there without): `tools/state.py -s SERIAL pick.com.android.settings=own`, then Home once.

`tools/touch.sh --es op weather` measures the weather's touch target in every clock layout (025 M1; lines under `WeirTouch`).
`tools/touch.sh --es op arrow [--es layouts big,glance] [--es case TEXT]` checks the refresh arrow in every clock layout, alignment, clock size and placement
of the favorites (029 T1), at the size step and direction in use.
The launcher also keeps room for the media controls where they may show; the check knows only what is there. Run it with `media_on_home=false` (`tools/state.py`), or it calls a few cases with low favorites wrong.
`tools/touch.sh --es op swipes [--es part decide|curve|fingers|early|back|list]` checks the swipe that opens search (031 G) with touches that carry
their own times, in the direction that is set. `list` needs favorites that scroll. `--es op search` writes what is where in search (031 A), in dp:
field, first and last row, list, keyboard, focus and cursor; `--es op place --es at top|bottom` changes the field's place and `--es op message --es text ...`
shows a message, both also while search is open.

### Start-up, speed, memory and long sessions (task 011)

All of these work on release builds, on a rooted emulator with nothing else running, and wait for a quiet moment of the host before each
start. They need the samples, the test packs `light`, `big` and `huge`, and the notifier with four copies of it
(`gradle :notifier:assembleDebug -PnotifierSuffix=n1`, and so on to `n4`; copy each APK away before the next build).

"Everything on" uses Glass's dark wallpaper from `/data/local/tmp/walls/clear_glass-beam-dark.png`: set it once from the theme page, pull
`/data/system/users/0/wallpaper_orig`, and push it under that name.

| Script | What it does |
|---|---|
| `tools/state.py` | puts the launcher into a state (settings, favorites, icons chosen, dot button) by writing its files; `everything` is the task's "everything on" |
| `tools/entries_test.py` | answer 021: favorites, icons and dot button actions while entries of their app aren't listed; parts for a running and a stopped launcher, 15 days, switching entries, uninstalling, framework restarts and reboots |
| `tools/start_bench.py` | cold starts in every state of part A1 |
| `tools/speed_bench.py` | part A2: reaction times and missed frames, two builds interleaved |
| `tools/type_bench.py` | 021 T20: from a typed letter to its app rows, and missed frames while typing; the build before, results from the top and from the bottom, interleaved |
| `tools/open_bench.py` | 031 E: from the swipe that opens search to its first frame, to a letter handled and to the keyboard, and missed frames of the pull, the spring and the opening; two builds interleaved. Its touches come from `tools/inject/Swipe.java`, which it builds and pushes itself |
| `tools/settings_bench.py` | 025 J: times to open the settings and each page, to switch the mode, and from a letter typed in settings search, two builds interleaved |
| `tools/scrub_bench.py` | 020 T24, T25: 20 s of scrubbing per block, in Default, in Glass and with the letters' tilt, with the Compact strip in both builds: frame times, missed frames, memory after |
| `tools/mem_bench.py` | part A3: memory 15 s after Home, two builds interleaved |
| `tools/session.py` | part B1 and T5 (answer 019): the scripted session over every surface and everything on B1's list, repeatable by its seed; at least 4 whole rounds, then 5 more with a memory reading after each (about 2.5 hours). `-m 35` runs for minutes instead, `-c` goes on in the same process where the script stopped, `-x 3` adds rounds after the end; `-n 4` makes just that many rounds with a reading after each, `-t true` plays music all the time and changes the track every four seconds (task 019). Before: `tools/session_data.sh`, and Glass's wallpaper as below |
| `tools/session_data.sh` | a test contact and a text message for the session's search sources |
| `tools/first_frame.py` | what the main thread and the render thread do from the process's start to the first frame, from a system trace; `-b` keeps that many processors busy |
| `tools/idle.py` | part A3: frames, processor time, sensors and wake locks while nothing happens |
| `tools/monkey.sh` | part B1: random input for the launcher only, by seed |
| `tools/kill_check.py` | part B2: every surface while the process is killed, and while the system's font, display size, language, light or dark, wallpaper, battery saver and animations change |
| `tools/security_check.sh` | part C2: what another app can do to the launcher (tries made by the a11yprobe helper) |
| `tools/bad_data.py` | part B4: broken files, settings and databases |
| `tools/heap_count.py` | part B3: live objects of the launcher's screens and controllers in a heap dump |
| `tools/permission_check.sh` | part C3: every permission taken away while the launcher runs, and all refused from the start |
| `tools/fault_tries.py` | part B: the faults seen once or twice, each repeated with frames recorded (start, look, switch, focus) |
| `tools/log_check.py` | part C5: looks for the test data's own texts in a log |
| `tools/parallax_matrix.py` | 017 T4, T24: plates and contrast in every theme and variant with the switches off, scrolling, tilt and both; `1/4` runs a quarter of the looks, `STATE="key=value"` adds settings, `WALL` picks a wallpaper |
| `tools/companion_path.py` | 018 B4, T5: every place a dragged companion is drawn at, the longest steps and the least distance to the finger |
| `tools/end_pulls.py` | 017 B: pulls that start while a list is still springing back must not open anything |
| `tools/focus_ratio.py` | 016 E: contrast of the keyboard focus mark against what is around it, per theme and wallpaper |

### Icon packs (task 010 F, debug builds only)

`:testpacks` builds small icon packs with original line art (generated by `tools/gen-testpack-art.py`): `gradle :testpacks:assembleDebug`.

| Flavor | Package (`dev.cleanroom.testpack.` +) | What it covers |
|---|---|---|
| `light` | `light`, version 1 | light lines; Bank in a mid blue; a drawable for Gallery that `dark` lacks; the calendar set; a malformed row and a row with a missing drawable; a catalog (`res/xml/drawable.xml`) |
| `lightNew` | `light`, version 2 | the same with another Mail icon, to test updates, and without the Camera icon (no drawable, appfilter row or catalog row) |
| `lightOtherKey` | `light`, version 3 | signed with the second key: refused by the install checks, shown as updated by its store |
| `dark`, `daynight` | `dark`, `daynight` | dark lines, no catalog; lines whose color follows the night flag, the catalog only as `assets/drawable.xml` |
| `adaptive` | `you` | adaptive icons in the system palette's colors (Android 12 and later); Dropbox and Files have a foreground in two colors, Éclair and Files lines too close to their background |
| `colors` | `colors` | a few icons in many colors |
| `big` | `big` | a synthetic appfilter of about 51,000 rows, for measuring the read time |
| `huge` | `huge` | "Test Huge Catalog": 17,000 catalog rows under 13 headings, 16,000 drawables (generated resource aliases of the line glyphs); maps Alarm, Camera and Mail |

The catalogs (`light`, `lightNew`, `lightOtherKey`, `daynight`) have the headings New, Apps, Shapes and Calendar with 83 icons;
Mail and Clock are under two headings, and `ic_not_in_this_pack` names no drawable. Samples with a declared category, left out by
`light`: Contacts (social), Radio (audio), Video (video), Sudoku (game), Notes Plus (productivity), Maps Lite (maps), Photos
(image), Translate (accessibility), News (news); the other samples declare none.

They cover the samples Alarm, Calendar, Camera, Clock, Gallery, Mail, Notes and Taxi; Ölmühle has the malformed row, Übersicht the missing drawable,
and `:samples:assembleMonoDebug` ("Monogram") is an uncovered app with a monochrome layer. `light`, `dark`, `you` and `daynight` form one family in debug
builds. The packs are signed with the keys described under "Signing": `testpack` (accepted by debug builds of the launcher on the same
machine only) or `testpack-other` (`lightOtherKey`; never accepted).

`tools/arcticons-standin.py` answers like GitHub's release listing and serves the test packs as its assets:

```
python3 tools/arcticons-standin.py --port 8766 --log /tmp/arc.jsonl &
adb reverse tcp:8766 tcp:8766
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_ICONS --es base http://127.0.0.1:8766   # the local host only; "real" = GitHub again
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_ICONS --el check_ms 20000               # instead of 7 days
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_ICONS --es metered yes                  # or no, real
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_ICONS --ez reset true
```

The test packs' version names are 1 and 2, so set the listing's version to match: `/_control?version=1`, and `version=2&serve=normal:newer`
for an update. `--control "version=2&serve=normal:newer"` starts the stand-in in that state, without a request. The other settings (wrong or missing digest, wrong size, another key or package, a dropped or slow connection, a rate limit) are
in the script's header. `adb logcat -s WeirIcons` shows every request, the time it took to read an appfilter and the reason of a failed check.

### Holding a touch on the letter strip (task 013, debug builds only)

`StripDebugReceiver` sends touch events through the window's root view, so the strip handles them as a finger's, and leaves
the finger where it is for still screenshots. It takes the action picker's strip while that is open. Only the shell may send it.

```
C="adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_STRIP -n dev.cleanroom.launcher/.ui.StripDebugReceiver"
$C --es op down --es side right --ef d 120 --es letter M   # d: dp from the letters' center line toward the screen's center
$C --es op move --ef d 25 [--es letter P | --ef y 600]     # what is left out stays; y: dp from the top of the screen
$C --es op up                                              # or cancel; state only logs
adb logcat -s WeirStrip                                    # d, P, the cap, reach, the indicator's and finger's places
```

### A finger, parallax and tilt (tasks 017 and 018, debug builds only)

```
tools/touch.sh --es op down --es at 200,600          # a finger that can be held and moved; places in dp
tools/touch.sh --es op move --es by 0,-192 --ef speed 400 ; tools/touch.sh --es op up
tools/parallax.sh --es op set --ez scroll true --ez tilt true --ez full true --ez springy true    # the settings; scroll for the chosen theme
tools/parallax.sh --es op hold --ef p 0.5 --ef s 48 --es end top --ef r 1 --ef q 0 ; tools/parallax.sh --es op release
tools/parallax.sh --es op list | frames [--ez reset true] | wallpaper
WAIT=6 tools/parallax.sh --es op matching --es id clear_glass-beam-dark     # sets a matching wallpaper as the theme page does
tools/parallax.sh --es op tilt --es mode sine|fixed|off                     # scripted tilt
tools/parallax.sh --es op contrast --ef p 1 --ef s 0 --ef r 0 --ef q 0      # contrast of every named text and icon in the picture
tools/tilt_sensors.sh 60                                                    # moves the emulator's accelerometer for 60 s
adb logcat -s WeirTilt WeirSpring                                           # sensor registered or not and why; the spring frame by frame
```

```
tools/companion.sh --es set bee --es animate on --es follow on        # or off, own, a companion's id
tools/companion.sh --es at 200,450                                    # detached there
tools/companion.sh --es act react|idle|yawn|scratch|edge|sit ; tools/companion.sh --es random off | --ei seed 7 --el quiet 70000 | --ei hold 300
tools/companion.sh --es op drag --es to 200,300                       # then tools/touch.sh --es op move|up
tools/companion.sh --es op state | spot
tools/companion.sh --es trace on|off                                  # one line for every place it is drawn at
tools/companion.sh --es sheet all                                     # files/companion/<theme>-<variant>.png
```

`tools/look.sh`, `touch.sh`, `parallax.sh` and `companion.sh` clear the log before each command. A path with spaces needs its own
quotes: `--es path "'10,20 30,40'"`. An accessibility service with touch exploration, such as `a11yprobe`, stops all drags.

### Network traffic observation (task 005 B4)

`tools/net-traffic.sh` counts every packet the launcher's UID sends (iptables/ip6tables owner rules, needs `adb root`) and
records every remote address its sockets connect to (`tools/net_traffic_poll.py` polling `/proc/net`):

```
SERIAL=emulator-5554 tools/net-traffic.sh start    # then use the launcher
SERIAL=emulator-5554 tools/net-traffic.sh report   # packets=N bytes=M remotes=[...]; "no requests" = packets=0, remotes=[]
SERIAL=emulator-5554 tools/net-traffic.sh stop
```

### Test calendar (task 005 C5)

The `:notifier` helper creates and changes a local calendar ("Test calendar", optional "Second test calendar"):

```
adb shell pm grant dev.cleanroom.notifier android.permission.READ_CALENDAR
adb shell pm grant dev.cleanroom.notifier android.permission.WRITE_CALENDAR
adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd cal_setup [--ez second true]
#   other commands: cal_change [--es title T --es new N], cal_add [--es title T], cal_delete [--es title T], cal_clear, cal_list
adb logcat -s NotifierCal     # ids and results
```

It also answers "view event" and "open calendar" when no calendar app is installed (it shows what was asked). Where the
image has a calendar app, `pm disable-user --user 0 <its package>` makes the helper the target.

### Media sessions (task 006 B4)

The `:notifier` helper runs up to two media sessions ("A" and "B") controlled from the shell, and logs every control it
receives (play, pause, next, previous, rewind, fastforward, stop, seek, custom) as `control <name> session=<id>` under the tag `NotifierMedia`:

```
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd play [--es s A|B] \
    [--es title T --es artist A --es art ART --ez prevnext true|false --es actions LIST --ez longtitle true --ez cycle true]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd pause|stop|status [--es s B]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd track --es title T [--ez noartist true] [--es art ART] [--es actions LIST]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd next [--es s B]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd prevnext --ez on false
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd actions|offer --es actions LIST [--es s B]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd take --es actions LIST --ei ms 500 \
    [--es during playing|buffering|skipping|connecting] [--ez endstate false]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd deaf --ez on true|false   # 026 T14: logs a pause and goes on playing
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd state --es during buffering|playing|paused|skipping|connecting   # from now on
adb logcat -s NotifierMedia
```

`LIST` (task 022 C) is a comma-separated combination of `prev`, `next`, `rew`, `ffwd`, `seek` (only `ACTION_SEEK_TO`) and
`custom` (one custom action), or `none`. Play, pause and stop are always offered; a new session offers `prev,next`. `actions`
sets what is offered, `offer` adds to it, and `track` with `--es actions` changes both at the same time. `take` takes actions
back for `ms` milliseconds (0 or less: for good), with the session in the `during` state meanwhile; then the actions and the
earlier state come back. With `--ez endstate false` the state stays. Buffering that never ends:
`--es cmd take --es actions next --ei ms 0 --es during buffering`.

`ART` is `red`, `blue`, `green` (plain covers), `none`, one of `square`, `16x9`, `9x16`, `3x1`, `1x3` (task 019 C:
1000x1000, 960x540, 540x960, 900x300, 300x900; edges red on top, green right, blue bottom, yellow left, so scaling and
cropping show; the platform may scale a large one down, keeping its proportions) or `file:<name>`, a picture from the
helper's own `files` directory (none, with a log line, if it can't be read or is more than 300 times longer than wide, which the platform's session fails on). To put a cover there:

```
adb shell run-as dev.cleanroom.notifier mkdir -p files
adb exec-in "run-as dev.cleanroom.notifier sh -c 'cat > files/cover.png'" < cover.png
```

`--ez longtitle true` gives a title of about 90 characters. With `--ez cycle true` (on `play` or `track`; `false` ends it)
next and previous, and `--es cmd next`, change the picture (`red`, `square`, `16x9`, `9x16`, `3x1`, `1x3`, none) and the
artist (two names, then none) along with the title, for long sessions. Made-up covers and wallpapers to push:
`python3 tools/media_pictures.py <directory>`.

Two sessions at once: start "A", then `--es s B`. The launcher reads sessions only with notification access
(`adb shell cmd notification allow_listener dev.cleanroom.launcher/dev.cleanroom.launcher.notif.LauncherNotificationListener`).
Debug knobs on the weather broadcast: `--el media_grace_ms N` (how long a paused session stays), `--ez manual true` (a manual
weather refresh, as the arrow's).

### Test keyboard (task 021 F)

The `:notifier` helper has a small input method: flat blocks with `a` to `z`, space, delete and `go` (the editor's own action).

```
adb shell ime enable dev.cleanroom.notifier/.TestKeyboard
adb shell ime set dev.cleanroom.notifier/.TestKeyboard
adb shell settings put secure show_ime_with_hard_keyboard 1     # the emulator has a hardware keyboard
K="adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd kbd"
$K --ei height 300              # dp, the keys' view (default 300; 200 and 420 are the other sizes tested)
$K --ei height 420 --ez animate true   # a change while open slides over 250 ms; false (default): at once
$K --ez floating true           # a small panel over the app; reports that it covers nothing
$K --ez bar true                # a 44 dp suggestions bar above the keys (the platform's candidates view)
$K --ez tall true               # with the bar: the window begins 24 dp above it and says so (see below)
$K --ez keys false              # the bar alone
$K --ez reset true              # the defaults again
# back to the image's own keyboard:
adb shell ime reset
adb logcat -s NotifierKbd
```

Values are kept until changed; `animate` too. `adb shell input text` types without the keyboard's keys. On the 400 dpi
emulator, the app's keyboard inset for height 300 is 870 px: 750 px of keys and the 120 px (48 dp) navigation bar that the
system draws under an input method, with gesture and with 3-button navigation. The bar adds 110 px above that: it is not part of
the keyboard inset. The window's visible area ends above it only with `tall true`: with a window that begins exactly at the
bar the platform reports nothing for it (DECISIONS, task 021). For the bar alone, the inset is the navigation bar's 120 px.
Floating, the inset is also the navigation bar's 120 px only. With `show_ime_with_hard_keyboard` 0 no keys show; `bar true`,
set before the field is tapped, then shows the bar alone. Stopping the helper's process (`am force-stop`) makes
the system fall back to its own keyboard: `ime set` again.

Search's own switches for tests (debug builds):

```
L="adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER"
$L --es slow 2000,0,0           # ms by which contacts, settings and messages answer later
$L --ez old_keyboard true       # follow the keyboard as on Android 10 and earlier (our path only, not what those versions report)
$L --ez reset true              # both off
```

### Navigation modes on the emulator

The `phone` image sometimes boots with `qemu.hw.mainkeys=1`, which means no navigation bar at all (neither gesture handle
nor buttons; the bottom inset is 0). To get the 3-button bar:

```
adb root
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton
adb shell cmd overlay disable com.android.internal.systemui.navbar.gestural
adb shell setprop qemu.hw.mainkeys 0
adb shell stop; adb shell start          # restarts the framework; wait for sys.boot_completed again
adb reverse tcp:8765 tcp:8765            # adb root drops earlier reverse rules
```

Back to gesture navigation: enable `...navbar.gestural`, disable `...navbar.threebutton`, restart the framework the same way.

### Right-to-left check

Both are needed, then a restart of the launcher; look at a screenshot to see that the layout is mirrored. Back with 0.

```
adb shell settings put global debug.force_rtl 1
adb shell setprop debug.force_rtl 1
adb shell am force-stop dev.cleanroom.launcher
```

### Work profile and unmounted storage

```
adb shell pm create-user --profileOf 0 --managed Work; adb shell am start-user -w <id>     # remove: pm remove-user <id>
adb shell settings put secure sysui_qs_tiles work,internet      # then the first quick settings tile pauses and resumes it (note the old value first)
tools/r24_profile_removed.sh A                                  # a new notification after the profile was removed
tools/r24_while_down.sh <package> "<shell command>"             # an install or removal while no launcher process exists

adb shell sm set-force-adoptable on; adb shell sm set-virtual-disk true; adb shell sm list-disks
adb shell sm partition disk:7,<n> private; adb shell sm list-volumes private               # the disk that is new in the list only
adb shell pm install --force-uuid <uuid> /data/local/tmp/app.apk
adb shell sm unmount private:7,<n+2>; adb shell sm mount private:7,<n+2>
adb shell sm set-virtual-disk false; adb shell sm forget <uuid>; adb shell sm set-force-adoptable default
```

## Helpers of task 024

Debug only, never part of the launcher.

- The way to the quick settings can be made to fail or to be slow, in debug builds of the launcher (024 B2, answer 022). It holds until the
  launcher's process ends. What a command doesn't name stays as it is; only `quick_forget` forgets what is remembered:

  ```
  tools/touch.sh --es op quick --es fails error     # the ordinary way fails with an error
  tools/touch.sh --es op quick --es fails silent    # the call returns, and no panel opens
  tools/touch.sh --es op quick --es fails no        # as the system does it
  tools/touch.sh --es op quick --ei late 1000       # it is asked for 1,000 ms late; 0: at once
  tools/touch.sh --es op quick --ei fallback_late 800
  tools/touch.sh --es op quick --ei older 25        # the stored mark becomes 25 hours older
  tools/touch.sh --es op quick_forget
  ```

  The log tag `WeirQuick` tells for each request whether it worked, was counted or not and why, and whether it was a retry.
  `tools/quick_way.py` runs the criteria of answer 022 with real swipes, or with `--by dot` on the dot button; `swipes 20` counts what plain swipes open.

- Square widgets (in the notifier): `Square resizable`, `Square fixed`, `Square 2x2 cells`. Frame #FF00FF, square #00C853
  (smaller side less 8 dp), cross #000000; the text is the size the widget was told, also logged as `SquareWidget`.
- `Scrolling list` (in the notifier, Android 12 and later): thirty lines that scroll by themselves, for swipes on Home that start on a widget (031 T12).
- `Six Widgets` (`dev.cleanroom.widgets`): generated preview, preview layout, preview picture, none, a preview that fails, and a
  4000x4000 picture with a long description. The generated preview (Android 15 and later) is published when the app is opened;
  the platform limits how often.
- `bulk01` to `bulk20` (`dev.cleanroom.widgets.bulkNN`): 20 apps with three widgets each (2x1, 2x2, 4x2).
- `Clear Skies` and `Rain Radar` (`dev.cleanroom.sample.weatherA`, `.weatherB`) answer the weather category.

```
gradle :notifier:assembleDebug :widgets:assembleDebug :samples:assembleWeatherADebug :samples:assembleWeatherBDebug

adb install -r notifier/build/outputs/apk/debug/notifier-debug.apk
adb install -r widgets/build/outputs/apk/six/debug/widgets-six-debug.apk
adb shell am start -n dev.cleanroom.widgets/.MainActivity
for n in $(seq -w 1 20); do adb install -r widgets/build/outputs/apk/bulk$n/debug/widgets-bulk$n-debug.apk; done
adb install -r samples/build/outputs/apk/weatherA/debug/samples-weatherA-debug.apk
adb install -r samples/build/outputs/apk/weatherB/debug/samples-weatherB-debug.apk

# disable and enable, one by one
adb shell pm disable-user --user 0 dev.cleanroom.sample.weatherA
adb shell pm enable dev.cleanroom.sample.weatherA
adb shell pm disable-user --user 0 dev.cleanroom.sample.weatherB
adb shell pm enable dev.cleanroom.sample.weatherB
adb shell pm disable-user --user 0 dev.cleanroom.widgets
adb shell pm enable dev.cleanroom.widgets
for n in $(seq -w 1 20); do adb shell pm disable-user --user 0 dev.cleanroom.widgets.bulk$n; done
for n in $(seq -w 1 20); do adb shell pm enable dev.cleanroom.widgets.bulk$n; done
```

## The live preview of the settings (task 025 F)

```
tools/preview_check.py -s emulator-5554 [-p /tmp/pictures] [id ...]   # every setting once: what stands behind the page against the table's mark
tools/preview_rules.py -s emulator-5554 [name ...]                    # what ends the transparent state, the times, and when there is none
adb shell am broadcast -n dev.cleanroom.launcher/dev.cleanroom.launcher.settings.SettingsDebugReceiver --es op hold --ez on true   # hold it for pictures; false lets go
```
Both need a debug build as the home app, with a setup of `tools/state.py` (clock, weather, favorites, notification access). The log tag `WeirPreview`
(debug builds only) says when the page turned transparent, for which setting, after how many milliseconds, and when it was back.

## The theme page, photos and the companion's card (task 025 G to I)

```
gradle :helpers:assembleDebug                                          # three helper apps: wallpapers (answers SET_WALLPAPER), bright (a magenta second launcher), screenoff (only a package name, task 032 E)
tools/sample_photos.py /tmp/photos [-s emulator-5554]                  # very large, very wide, turned, damaged, animated, no picture
tools/theme_page.py -s emulator-5554 [-p /tmp/pictures] [name ...]     # themes, offer, ask, targets, photos, more, card, card2, memory
```
Debug commands (the receiver above): `--es op theme_page [--ez wallpapers true]`, `--es op photo --es file name` (files/name as if picked),
`--es op forget_companion_offer`.

### The lock animation (task 032)

`tools/lock_check.py SERIAL NAME...` locks a rooted emulator (debug build, a lock screen without a PIN, the launcher's accessibility access on, nothing at 540, 800 on
Home) and interrupts, blocks or refuses the lock; `unlock N [pin] [quick]` judges every frame of a recording from before the lock to after the unlock; `times N MS [SCALE]`
prints the first frame and the request. Its list of names is at the top of the file.

What a viewer sees of a lock is recorded from outside the device, because its own recorder goes on after the display is off: `adb emu screenrecord start --fps 60 /tmp/lock.webm`, lock and wake, `adb emu screenrecord stop`.

Debug commands: `am broadcast -a dev.cleanroom.launcher.DEBUG_LOCK -n dev.cleanroom.launcher/.lock.LockDebugReceiver` with `--es style crt --ei ms 300 --ez anyway true` (the
settings), `--ef stop 0.5` (the next lock stands still there, `-1` ends that) and `--ez whole true` (takes it away), `--el block 2000` (the main thread after the first frame),
`--es fails refused|silent|no`, `--es throws system|secure|global|no` and `--ez look true` (the checks for the phone's own animation). The log tag is `WeirLock`.
`gradle :helpers:assembleDebug` builds the empty app with the add-on's package name.
