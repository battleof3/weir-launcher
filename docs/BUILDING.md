# Building Weir

Weir is an open-source Android home-screen launcher built around one idea: opening an app should take one thumb
and a second. Home shows a short list of favourite apps; every other app is one gesture away through a
letter strip on the screen edge, and a search panel that matches as you type covers the rest. No pages,
no icon grids, no app-drawer button.

This is a clean-room implementation written from a behavioural specification only.

## Licence

GPL-3.0-or-later. See [LICENSE](../LICENSE). Third-party components and data sources are listed in [CREDITS.md](CREDITS.md).

## Build

Requirements: JDK 21, the Android SDK with platform `android-36` and build-tools `37.0.0`.

1. Tell Gradle where the SDK is, either by creating `local.properties` (not committed):

   ```
   sdk.dir=/opt/android-sdk
   ```

   or by exporting `ANDROID_HOME=/opt/android-sdk`.
2. Build: `./gradlew assembleDebug` (or `gradle assembleDebug` with a local Gradle 8.14.3) (the APK is `app/build/outputs/apk/debug/app-debug.apk`).
   After one online run the build also works offline: `./gradlew --offline assembleDebug`.
3. Unit tests: `./gradlew test`. Lint: `./gradlew lint`.
4. Release build: `./gradlew assembleRelease`. Release builds always talk to the real weather services;
   only debug builds can be pointed at the local stand-in (see "Test helpers" below).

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
* **Long-press** any app for details, uninstall and favourite actions.
* **Swipe down on Home** opens search (changeable in settings to the notification shade).

## Signing

Every module (launcher, `:samples`, `:notifier`) and every build type is signed with the committed throwaway
development key `keystore/debug.keystore` (password `android`, alias `androiddebugkey`). It is not a secret and not a
release key; it only makes each new APK install over the previous one (`adb install -r`).

## Test helpers

* `:samples` builds tiny labelled apps (`gradle :samples:assembleDebug`) so the app list and strip look realistic.
* `:notifier` is the debug test helper (notification scenarios, test widgets and, since task 005, a local test calendar;
  see its `CmdReceiver.kt` for the commands).
* `:a11yprobe` is a debug accessibility-service probe (`am broadcast -a dev.cleanroom.a11yprobe.CMD --es cmd dump`, tag
  `A11YP`; each node line includes `heading=`).

### Themes and wallpapers (task 007)

```
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es theme test      # or default (debug builds)
adb shell cmd uimode night yes|no                                                     # the test theme's light/dark variant
adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd wallpaper --es color C2185B --es color2 2A0A1A
adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd wallpaper_clear   # system default again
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
$N --es cmd alarm_set --ei minutes 90         # a next alarm in 90 minutes; alarm_clear removes it
L="adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER"      # debug builds
$L --es theme glass                           # daylight, night, pure_black, wallpaper_tint, paper, glass, default, test
$L --el steps_fake 4200                       # stands in for the step counter's reading (the emulator has none); -1 = the sensor
adb shell dumpsys battery set level 37        # also: unplug, set ac 1, set status 2; "dumpsys battery reset" when done
adb shell appops set dev.cleanroom.launcher GET_USAGE_STATS allow       # usage access; ignore = taken away
```

`adb install -g` also grants the steps and usage permissions; install without `-g` to check the first-use questions.
The weather stand-in returns a high and low when the request asks for daily values (Dashboard only).

### Weather stand-in (task 005 B4, debug builds only)

The weather feature talks to Open-Meteo (forecast, geocoding) and MET Norway. Debug builds can be pointed at a local
stand-in instead; release builds always use the real services.

```
python3 tools/weather-standin.py --port 8765 --log /tmp/standin.jsonl &      # on the host
adb reverse tcp:8765 tcp:8765        # the device reaches it as 127.0.0.1:8765
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es base http://127.0.0.1:8765
# shorter durations for tests: refresh interval, fresh (normal look) and hide times in ms
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --el refresh_ms 60000 --el fresh_ms 30000 --el hide_ms 90000
adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --ez reset true   # back to the real services and durations
```

The stand-in logs every request (JSON lines) and can make each service fail or hang separately:
`/_control?service=openmeteo|geo|metno&mode=ok|fail|block|refuse|empty`, `/_log`, `/_reset` (see the script's header).
Debug builds also log each request in logcat under the tag `WeirNet`.

The User-Agent sent to the weather services names the app and the project's address, taken from the Gradle property
`projectUrl`, supplied by the owner at build time and not stored in the repository:
`./gradlew assembleRelease -PprojectUrl=https://...` (or `projectUrl=...` in `~/.gradle/gradle.properties`). While it still
holds the placeholder `https://example.org/weir` the app never contacts the real MET Norway service (the fallback counts as
failed); the primary source is unaffected. Debug builds pointed at the stand-in may still use the fallback.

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
receives (play, pause, next, previous, stop) under the tag `NotifierMedia`:

```
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd play [--es s A|B] \
    [--es title T --es artist A --es art red|blue|green|none --ez prevnext true|false]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd pause|stop|status [--es s B]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd track --es title T [--ez noartist true] [--es art none]
adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd prevnext --ez on false
adb logcat -s NotifierMedia
```

Two sessions at once: start "A", then `--es s B`. The launcher reads sessions only with notification access
(`adb shell cmd notification allow_listener dev.cleanroom.launcher/dev.cleanroom.launcher.notif.LauncherNotificationListener`).
Debug knobs on the weather broadcast: `--el media_grace_ms N` (how long a paused session stays), `--ez manual true` (a manual
weather refresh, as the card's control), `--el manual_ms N` (the manual-refresh limit, normally 5 minutes).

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
