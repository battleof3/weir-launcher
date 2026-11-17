#!/bin/bash
# pauseloop.sh N outdir : toggles work profile via dot tap N times (list open at M), screenshots at 1.5s and 4s after each toggle
export ANDROID_SERIAL=${SER:-emulator-5554}
N=$1; OUT=$2; mkdir -p $OUT
for i in 1 2 3; do adb shell input keyevent BACK; sleep 0.5; done; sleep 1
adb shell input tap 1040 1530; sleep 1.5
for i in $(seq 1 $N); do
  adb shell input tap 980 2180; sleep 1.5
  adb exec-out screencap -p > $OUT/t$i-a.png
  sleep 2.5
  adb exec-out screencap -p > $OUT/t$i-b.png
  echo "toggle $i: $(python3 -I "$(dirname "$0")/r13_icons.py" $OUT/t$i-a.png) | $(python3 -I $(dirname "$0")/r13_icons.py $OUT/t$i-b.png)"
done
