#!/bin/bash
# s2b.sh N tag : hold M on Home, uninstall sample sN everywhere, shot, install (all users) shot, release
export ANDROID_SERIAL=${SER:-emulator-5554}
N=$1; T=$2
for i in 1 2 3; do adb shell input keyevent BACK; sleep 0.5; done; sleep 1
adb shell input motionevent DOWN 1040 ${MY:-1585}; sleep 1.2
adb uninstall dev.cleanroom.sample.s$N >/dev/null; sleep 3
adb exec-out screencap -p > s2-$T-removed.png
adb install -r ${APKDIR:-/tmp}/s$N.apk >/dev/null; sleep 3
adb exec-out screencap -p > s2-$T-installed.png
adb shell input motionevent UP 1040 ${MY:-1585}; sleep 1.5
adb exec-out screencap -p > s2-$T-released.png
