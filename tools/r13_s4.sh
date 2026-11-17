#!/bin/bash
# usage: s4.sh out.mp4 [fromY] [toY]
export ANDROID_SERIAL=${SER:-emulator-5554}
F=${2:-2090}; T=${3:-2129}; X=${X:-1040}
adb shell input keyevent BACK; sleep 0.5; adb shell input keyevent BACK; sleep 1.5
adb shell "screenrecord --bit-rate 6000000 --time-limit 7 /sdcard/r.mp4" & RP=$!
sleep 1
adb shell input motionevent DOWN $X $F; sleep 1
adb shell input motionevent MOVE $X $T; sleep 1.2
adb exec-out screencap -p > ${1%.mp4}-hold.png
adb shell input motionevent UP $X $T; sleep 1.2
wait $RP
adb pull /sdcard/r.mp4 $1 >/dev/null 2>&1
