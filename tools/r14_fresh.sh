#!/bin/bash
# Round 14 (answer 007 U7): first launch after clearing the launcher's data, recorded. Usage: tools/r14_fresh.sh <out.mp4> [seconds=9]
export ANDROID_SERIAL=${SER:-emulator-5554}
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 1.5
adb shell pm clear dev.cleanroom.launcher >/dev/null; sleep 1
adb logcat -c
adb shell "screenrecord --time-limit ${2:-9} /sdcard/fresh.mp4" & RP=$!
sleep 1
adb shell input keyevent HOME
wait $RP
adb pull /sdcard/fresh.mp4 "$1" >/dev/null 2>&1
adb logcat -d -s LauncherPerf > "${1%.mp4}-perf.txt" 2>/dev/null
