#!/bin/bash
# cold.sh outdir runs  (uses emulator-5554; launcher already home; settings in front then force-stop then HOME)
export ANDROID_SERIAL=${SER:-emulator-5554}
OUT=$1; N=${2:-5}; mkdir -p $OUT
for r in $(seq 1 $N); do
  adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 1.5
  adb shell am force-stop dev.cleanroom.launcher; sleep 0.5
  adb logcat -c
  adb shell "screenrecord --bit-rate 6000000 --time-limit 8 /sdcard/r.mp4" & RP=$!
  sleep 1.2
  adb shell input keyevent HOME
  wait $RP
  adb pull /sdcard/r.mp4 $OUT/rec$r.mp4 >/dev/null 2>&1
  adb logcat -d -v epoch -s LauncherPerf > $OUT/log$r.txt
  echo "run $r $(python3 -I "$(dirname "$0")/r13_gap.py" $OUT/rec$r.mp4)"
done
