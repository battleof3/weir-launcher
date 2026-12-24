#!/bin/bash
# Round 24: is a new notification shown after a work profile was removed (QA r22 p2)? Usage: r24_profile_removed.sh <tag> [GAP=3]
# Needs the notifier app as a favorite and notifications on. Removes EVERY other user of the emulator and makes a new work profile.
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
N="$(dirname "$0")/r8_nc.sh"; T=$1
has(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q "$1" && echo yes || echo no; }
$N cancelall
for u in $(adb shell pm list users | grep -o '{[0-9]*' | tr -d '{' | grep -v '^0$'); do adb shell pm remove-user $u >/dev/null; done; sleep 3
adb shell am force-stop dev.cleanroom.launcher; adb shell input keyevent HOME; sleep 4
U=$(adb shell pm create-user --profileOf 0 --managed Work | grep -o '[0-9]*' | tail -1); adb shell am start-user -w $U >/dev/null; sleep 4
$N post 1 Before$T; sleep 2; b=$(has Before$T)
adb logcat -c
adb shell pm remove-user $U >/dev/null; sleep ${GAP:-3}
$N post 1 First$T; sleep 2; f=$(has First$T)
sleep 5; $N post 2 Second$T; sleep 2; s=$(has Second$T)
echo "run $T: before=$b first=$f second=$s pid=$(adb shell pidof dev.cleanroom.launcher)"
