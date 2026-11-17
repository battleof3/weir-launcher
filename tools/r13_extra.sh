#!/bin/bash
export ANDROID_SERIAL=emulator-5554
adb shell pm disable-user --user 0 dev.cleanroom.sample.s20 >/dev/null; adb shell pm disable-user --user 0 dev.cleanroom.sample.s21 >/dev/null; sleep 4
adb shell "pm enable --user 0 dev.cleanroom.sample.s20; pm enable --user 0 dev.cleanroom.sample.s21" >/dev/null; sleep 4
adb shell input tap 1040 2011; sleep 1.5
adb exec-out screencap -p | ffmpeg -v error -y -i - -vf scale=270:600 $1
for i in 1 2 3; do adb shell input keyevent BACK; sleep 0.4; done
