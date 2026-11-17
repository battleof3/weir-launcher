#!/bin/bash
# Round 8: panel entries' actions when a screen reader is turned on AFTER the panel was opened once. Usage: r8_a11y_repro.sh <reps>
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5556}
NC=/work/app/.worktrees/r8-notif/tools/r8_nc.sh
SVC=dev.cleanroom.a11yprobe/dev.cleanroom.a11yprobe.ProbeService
bad=0
# with the service on, touch exploration is on: open the panel with the row's own screen-reader action
OPEN() { adb shell am broadcast -a dev.cleanroom.a11yprobe.CMD --es cmd perform --es text Entry_2: --es label Open >/dev/null; }
for r in $(seq 1 ${1:-10}); do
  adb shell settings delete secure enabled_accessibility_services; adb shell settings put secure accessibility_enabled 0
  adb shell am force-stop dev.cleanroom.launcher; $NC cancelall; sleep 1
  $NC post 1 Entry_1; $NC post 2 Entry_2; sleep 1
  sleep 6   # the system restarts Home by itself after the force-stop (starting it again would count as Home on Home = search)
  adb shell input swipe 200 220 800 220 120; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 0.7   # open once with no service, close
  adb shell settings put secure enabled_accessibility_services $SVC; adb shell settings put secure accessibility_enabled 1; sleep 4
  if [ $((r % 2)) = 0 ]; then OPEN; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 0.7; fi  # every second run: reopen once more
  OPEN; sleep 1.5
  adb logcat -c -s A11YP; adb shell am broadcast -a dev.cleanroom.a11yprobe.CMD --es cmd dump >/dev/null; sleep 1.5
  out=$(adb logcat -d -s A11YP | grep "NODE" | grep "Entry_" | grep -v "Notifier")
  nd=$(echo "$out" | grep -c "Dismiss")
  echo "rep $r: entries=$(echo "$out" | grep -c .) with-Dismiss=$nd; $(echo "$out" | head -1 | grep -o "actions=.*")"
  [ "$nd" != 2 ] && bad=$((bad+1))
  adb shell input keyevent KEYCODE_BACK; sleep 0.5
done
echo "SUMMARY reps=${1:-10} bad=$bad"
adb shell settings delete secure enabled_accessibility_services; adb shell settings put secure accessibility_enabled 0
